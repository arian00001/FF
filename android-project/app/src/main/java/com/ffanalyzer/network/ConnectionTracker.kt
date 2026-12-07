package com.ffanalyzer.network

import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import android.util.Log
import com.ffanalyzer.data.CaptureDiagnostics
import com.ffanalyzer.data.LiveTrafficMetrics
import com.ffanalyzer.data.MonitoringState
import com.ffanalyzer.database.ConnectionDao
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.DnsDao
import com.ffanalyzer.database.DnsEntity
import com.ffanalyzer.database.HttpMetadataDao
import com.ffanalyzer.database.HttpMetadataEntity
import com.ffanalyzer.database.RuntimeLogDao
import com.ffanalyzer.database.RuntimeLogEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class PacketEvent(
    val timestampMs: Long,
    val isOutbound: Boolean,
    val metadata: ParsedPacketMetadata
)

/**
 * Turns parsed packets into flow records. Every row stores what was actually observed
 * (addresses, ports, DNS answer, TLS SNI, QUIC version) together with an explicit
 * confidence value, so encrypted traffic is never presented as inspected content.
 */
class ConnectionTracker(
    private val context: Context,
    private val connectionDao: ConnectionDao,
    private val dnsDao: DnsDao,
    private val httpMetadataDao: HttpMetadataDao,
    private val scope: CoroutineScope,
    private val runtimeLogDao: RuntimeLogDao? = null
) {
    companion object {
        private const val LOG_TAG = "FFCapture"
        private const val MAX_ACTIVE_FLOWS = 600
        private const val MAX_RECENT_ERRORS = 12
        private const val DNS_DEDUP_WINDOW_MS = 30_000L
        private const val MAX_DNS_SIGNATURES = 400
    }

    private class ActiveFlow(
        val dbRowId: Long,
        val protocol: String,
        var state: String,
        var uploadBytes: Long,
        var downloadBytes: Long,
        var lastSeenMs: Long,
        var lastTcpSeq: Long
    )

    private val dnsObserver = DnsObserver()
    private val eventChannel = Channel<PacketEvent>(Channel.UNLIMITED)
    private val activeFlows = ConcurrentHashMap<String, ActiveFlow>()
    private val seenEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val recentDnsSignatures = ConcurrentHashMap<String, Long>()
    private val recentErrors = mutableListOf<String>()

    private val windowUploadBytes = AtomicLong(0L)
    private val windowDownloadBytes = AtomicLong(0L)
    private val totalUploadBytes = AtomicLong(0L)
    private val totalDownloadBytes = AtomicLong(0L)

    private val rawPacketCounter = AtomicLong(0L)
    private val parsedPacketCounter = AtomicLong(0L)
    private val unsupportedPacketCounter = AtomicLong(0L)
    private val fragmentedPacketCounter = AtomicLong(0L)
    private val droppedPacketCounter = AtomicLong(0L)
    private val duplicatePreventedCounter = AtomicLong(0L)
    private val dnsEventCounter = AtomicLong(0L)
    private val tcpFlowCounter = AtomicLong(0L)
    private val udpFlowCounter = AtomicLong(0L)
    private val dnsFlowCounter = AtomicLong(0L)

    private var currentSessionId: String? = null
    private var targetPackageName: String = ""
    private var targetAppName: String = ""
    private var targetUid: Int = Process.INVALID_UID
    private var workerJob: Job? = null
    private var speedTickerJob: Job? = null

    private val _liveMetrics = MutableStateFlow(LiveTrafficMetrics())
    val liveMetrics: StateFlow<LiveTrafficMetrics> = _liveMetrics.asStateFlow()

    private val _diagnostics = MutableStateFlow(CaptureDiagnostics())
    val diagnostics: StateFlow<CaptureDiagnostics> = _diagnostics.asStateFlow()

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    init {
        startWorker()
        startSpeedTicker()
    }

    fun startSession(sessionId: String, appName: String, packageName: String, uid: Int) {
        currentSessionId = sessionId
        targetAppName = appName
        targetPackageName = packageName
        targetUid = uid
        activeFlows.clear()
        seenEndpoints.clear()
        recentDnsSignatures.clear()
        dnsObserver.clear()
        windowUploadBytes.set(0L)
        windowDownloadBytes.set(0L)
        totalUploadBytes.set(0L)
        totalDownloadBytes.set(0L)
        rawPacketCounter.set(0L)
        parsedPacketCounter.set(0L)
        unsupportedPacketCounter.set(0L)
        fragmentedPacketCounter.set(0L)
        droppedPacketCounter.set(0L)
        duplicatePreventedCounter.set(0L)
        dnsEventCounter.set(0L)
        tcpFlowCounter.set(0L)
        udpFlowCounter.set(0L)
        dnsFlowCounter.set(0L)
        synchronized(recentErrors) { recentErrors.clear() }

        _liveMetrics.value = LiveTrafficMetrics(
            state = MonitoringState.MONITORING,
            activeSessionId = sessionId,
            selectedAppName = appName,
            selectedPackageName = packageName
        )
        _diagnostics.value = CaptureDiagnostics(vpnStatus = MonitoringState.MONITORING)
        log("INFO", "session", "Capture session started for " + packageName)
    }

    fun updateState(newState: MonitoringState, errorMessage: String? = null) {
        _liveMetrics.value = _liveMetrics.value.copy(state = newState, errorMessage = errorMessage)
        _diagnostics.value = _diagnostics.value.copy(vpnStatus = newState)
        if (errorMessage != null) recordParsingError(errorMessage)
    }

    fun recordRawPacket() {
        rawPacketCounter.incrementAndGet()
    }

    fun recordUnsupportedPacket() {
        unsupportedPacketCounter.incrementAndGet()
    }

    fun recordFragmentedPacket() {
        fragmentedPacketCounter.incrementAndGet()
    }

    fun recordDroppedPacket() {
        droppedPacketCounter.incrementAndGet()
    }

    fun recordParsingError(message: String) {
        synchronized(recentErrors) {
            recentErrors.add(message)
            while (recentErrors.size > MAX_RECENT_ERRORS) recentErrors.removeAt(0)
        }
        _diagnostics.value = _diagnostics.value.copy(
            recentParsingErrors = synchronized(recentErrors) { recentErrors.toList() }
        )
        log("WARN", "parser", message)
    }

    fun submitPacket(isOutbound: Boolean, metadata: ParsedPacketMetadata) {
        parsedPacketCounter.incrementAndGet()
        if (metadata.isFragmented) fragmentedPacketCounter.incrementAndGet()
        val result = eventChannel.trySend(PacketEvent(System.currentTimeMillis(), isOutbound, metadata))
        if (!result.isSuccess) droppedPacketCounter.incrementAndGet()
    }

    fun stopSession() {
        currentSessionId = null
        activeFlows.clear()
        _liveMetrics.value = _liveMetrics.value.copy(
            state = MonitoringState.STOPPED,
            activeConnectionsCount = 0,
            uploadSpeedBytesPerSec = 0L,
            downloadSpeedBytesPerSec = 0L
        )
        _diagnostics.value = _diagnostics.value.copy(vpnStatus = MonitoringState.STOPPED)
        log("INFO", "session", "Capture session stopped")
    }

    /** Exact byte and connection totals, read straight from the counters. */
    fun currentTotals(): Triple<Int, Long, Long> = Triple(
        _liveMetrics.value.totalConnectionsCount,
        totalUploadBytes.get(),
        totalDownloadBytes.get()
    )

    private fun startWorker() {
        workerJob = scope.launch(Dispatchers.IO) {
            for (event in eventChannel) {
                try {
                    handleEvent(event)
                } catch (t: Throwable) {
                    recordParsingError(t.message ?: "flow handling failure")
                }
            }
        }
    }

    private fun startSpeedTicker() {
        speedTickerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(1000)
                val upload = windowUploadBytes.getAndSet(0L)
                val download = windowDownloadBytes.getAndSet(0L)
                _liveMetrics.value = _liveMetrics.value.copy(
                    activeConnectionsCount = activeFlows.size,
                    tcpCount = tcpFlowCounter.get().toInt(),
                    udpCount = udpFlowCounter.get().toInt(),
                    dnsCount = dnsFlowCounter.get().toInt(),
                    uploadSpeedBytesPerSec = upload,
                    downloadSpeedBytesPerSec = download,
                    totalUploadBytes = totalUploadBytes.get(),
                    totalDownloadBytes = totalDownloadBytes.get()
                )
                publishDiagnostics()
            }
        }
    }

    private fun publishDiagnostics() {
        _diagnostics.value = _diagnostics.value.copy(
            packetCount = rawPacketCounter.get(),
            parsedPacketCount = parsedPacketCounter.get(),
            unsupportedPacketCount = unsupportedPacketCounter.get(),
            fragmentedPacketCount = fragmentedPacketCounter.get(),
            dnsEventCount = dnsEventCounter.get(),
            droppedPacketCount = droppedPacketCounter.get(),
            duplicateEventsPrevented = duplicatePreventedCounter.get(),
            lastSuccessTimestampMs = if (parsedPacketCounter.get() > 0L) {
                System.currentTimeMillis()
            } else {
                _diagnostics.value.lastSuccessTimestampMs
            },
            recentParsingErrors = synchronized(recentErrors) { recentErrors.toList() }
        )
    }

    private suspend fun handleEvent(event: PacketEvent) {
        val meta = event.metadata
        val now = event.timestampMs
        val sessionId = currentSessionId

        val dnsPayload = meta.dnsPayload
        if (dnsPayload != null) {
            val mappings = dnsObserver.observeDnsPacket(dnsPayload, now)
            if (mappings.isNotEmpty()) {
                dnsEventCounter.incrementAndGet()
                val freshMappings = mappings.filter { mapping ->
                    val signature = mapping.domain + "|" + mapping.resolvedIp + "|" +
                        mapping.recordType + "|" + mapping.responseStatus
                    val previous = recentDnsSignatures[signature]
                    val duplicate = previous != null && (now - previous) < DNS_DEDUP_WINDOW_MS
                    if (!duplicate) {
                        recentDnsSignatures[signature] = now
                        if (recentDnsSignatures.size > MAX_DNS_SIGNATURES) {
                            val cutoff = now - DNS_DEDUP_WINDOW_MS
                            recentDnsSignatures.entries.removeAll { it.value < cutoff }
                        }
                    }
                    !duplicate
                }
                val suppressed = mappings.size - freshMappings.size
                if (suppressed > 0) duplicatePreventedCounter.addAndGet(suppressed.toLong())
                if (sessionId != null && freshMappings.isNotEmpty()) {
                    dnsDao.insertDnsRecords(
                        freshMappings.map { mapping ->
                            DnsEntity(
                                sessionId = sessionId,
                                timestamp = now,
                                queryDomain = mapping.domain,
                                resolvedIp = mapping.resolvedIp,
                                recordType = mapping.recordType,
                                ttlSeconds = mapping.ttlSeconds,
                                responseStatus = mapping.responseStatus
                            )
                        }
                    )
                }
                _liveMetrics.value = _liveMetrics.value.copy(latestObservedDomain = mappings.first().domain)
            }
        }

        val remoteIp = if (event.isOutbound) meta.destinationIp else meta.sourceIp
        val remotePort = if (event.isOutbound) meta.destinationPort else meta.sourcePort
        val localPort = if (event.isOutbound) meta.sourcePort else meta.destinationPort

        val protocolLabel = when {
            dnsPayload != null -> "DNS"
            meta.protocol == TransportProtocol.TCP -> "TCP"
            meta.protocol == TransportProtocol.UDP -> "UDP"
            else -> "OTHER"
        }

        // ICMP and other non TCP/UDP packets carry no ports, so they are counted as
        // unsupported instead of being written as zero-port connections.
        if (meta.protocol == TransportProtocol.OTHER && dnsPayload == null) {
            unsupportedPacketCounter.incrementAndGet()
            return
        }

        val classification = meta.classification
        val sni = meta.tls?.serverName
        val dnsResolution = dnsObserver.resolveDomainForIp(remoteIp, now)
        val domain = dnsResolution?.domain ?: sni ?: meta.cleartextHttp?.host
        val dnsConfidence = when {
            dnsResolution != null -> dnsResolution.confidence
            sni != null -> "TLS_SNI"
            else -> "NONE"
        }

        val http = meta.cleartextHttp
        if (http != null && http.isRequest && sessionId != null) {
            httpMetadataDao.insert(
                HttpMetadataEntity(
                    sessionId = sessionId,
                    destinationIp = remoteIp,
                    destinationPort = remotePort,
                    method = http.method ?: "",
                    url = buildUrl(http.host, http.path, remoteIp, remotePort),
                    path = http.path ?: "",
                    statusCode = http.statusCode,
                    contentType = http.contentType,
                    requestTimestamp = now,
                    responseTimestamp = null
                )
            )
        }

        val uploadDelta = if (event.isOutbound) meta.totalLength.toLong() else 0L
        val downloadDelta = if (event.isOutbound) 0L else meta.totalLength.toLong()
        val flowKey = protocolLabel + "_" + localPort + "_" + remoteIp + "_" + remotePort

        val existing = activeFlows[flowKey]
        if (existing != null) {
            existing.uploadBytes += uploadDelta
            existing.downloadBytes += downloadDelta
            existing.lastSeenMs = now
            existing.lastTcpSeq = meta.tcpSeqNum
            if (sessionId != null) {
                connectionDao.incrementStats(
                    connectionId = existing.dbRowId,
                    deltaUp = uploadDelta,
                    deltaDown = downloadDelta,
                    deltaPackets = 1,
                    timestamp = now,
                    state = existing.state,
                    domain = domain,
                    dnsTimestamp = if (domain != null) now else null,
                    dnsConfidence = dnsConfidence
                )
            }
            addBytes(uploadDelta, downloadDelta)
            return
        }

        if (sessionId == null) return
        if (activeFlows.size >= MAX_ACTIVE_FLOWS) {
            droppedPacketCounter.incrementAndGet()
            return
        }

        val endpointKey = remoteIp + ":" + remotePort + ":" + protocolLabel
        val isRepeated = !seenEndpoints.add(endpointKey)
        if (isRepeated) duplicatePreventedCounter.incrementAndGet()

        val attribution = resolveAttribution(meta, event.isOutbound)
        val connectionState = deriveState(meta)

        val insertedId = connectionDao.insertConnection(
            ConnectionEntity(
                captureEventId = "evt_" + UUID.randomUUID().toString().take(8),
                sessionId = sessionId,
                timestamp = now,
                lastSeenTimestamp = now,
                attribution = attribution.first,
                attributionSource = attribution.second,
                destinationIp = remoteIp,
                destinationPort = remotePort,
                sourcePort = localPort,
                domain = domain,
                dnsTimestamp = if (domain != null) now else null,
                protocol = protocolLabel,
                connectionState = connectionState,
                uploadBytes = uploadDelta,
                downloadBytes = downloadDelta,
                packetCount = 1,
                dnsConfidence = dnsConfidence,
                isRepeated = isRepeated,
                trafficCategory = classification?.category ?: "UNKNOWN",
                applicationProtocol = classification?.applicationProtocol ?: "",
                tlsSni = sni,
                alpn = meta.tls?.alpnProtocols?.joinToString(","),
                tlsVersion = meta.tls?.tlsVersion,
                quicVersion = meta.quic?.version,
                observationConfidence = (classification?.confidence ?: ObservationConfidence.UNKNOWN).name,
                contentVisible = classification?.contentVisible ?: false,
                observabilityNote = classification?.note
            )
        )

        activeFlows[flowKey] = ActiveFlow(
            dbRowId = insertedId,
            protocol = protocolLabel,
            state = connectionState,
            uploadBytes = uploadDelta,
            downloadBytes = downloadDelta,
            lastSeenMs = now,
            lastTcpSeq = meta.tcpSeqNum
        )

        addBytes(uploadDelta, downloadDelta)

        when (protocolLabel) {
            "DNS" -> dnsFlowCounter.incrementAndGet()
            "TCP" -> tcpFlowCounter.incrementAndGet()
            "UDP" -> udpFlowCounter.incrementAndGet()
        }

        _liveMetrics.value = _liveMetrics.value.copy(
            totalConnectionsCount = _liveMetrics.value.totalConnectionsCount + 1,
            activeConnectionsCount = activeFlows.size,
            latestObservedDomain = domain ?: _liveMetrics.value.latestObservedDomain,
            latestEventSummary = protocolLabel + " " + remoteIp + ":" + remotePort +
                (if (domain != null) " (" + domain + ")" else "")
        )
    }

    private fun addBytes(upload: Long, download: Long) {
        windowUploadBytes.addAndGet(upload)
        windowDownloadBytes.addAndGet(download)
        totalUploadBytes.addAndGet(upload)
        totalDownloadBytes.addAndGet(download)
    }

    private fun buildUrl(host: String?, path: String?, remoteIp: String, remotePort: Int): String {
        val authority = host ?: (remoteIp + ":" + remotePort)
        val suffix = if (path.isNullOrBlank()) "/" else path
        return "http://" + authority + suffix
    }

    private fun deriveState(meta: ParsedPacketMetadata): String = when {
        meta.isSyn && !meta.isAck -> "SYN_SENT"
        meta.isSyn && meta.isAck -> "SYN_ACK"
        meta.isRst -> "RESET"
        meta.isFin -> "CLOSED"
        meta.protocol == TransportProtocol.UDP -> "ACTIVE"
        else -> "ESTABLISHED"
    }

    private fun resolveAttribution(meta: ParsedPacketMetadata, isOutbound: Boolean): Pair<String, String> {
        val uid = resolveOwnerUid(meta, isOutbound)
        return when {
            uid == Process.INVALID_UID -> Pair("unknown", "unattributed")
            uid == targetUid -> Pair("selected_app", "connectivity_uid_lookup")
            else -> Pair("excluded_system", "connectivity_uid_lookup")
        }
    }

    private fun resolveOwnerUid(meta: ParsedPacketMetadata, isOutbound: Boolean): Int {
        val manager = connectivityManager ?: return Process.INVALID_UID
        val protocolNumber = when (meta.protocol) {
            TransportProtocol.TCP -> 6
            TransportProtocol.UDP -> 17
            else -> return Process.INVALID_UID
        }
        return try {
            val localIp = if (isOutbound) meta.sourceIp else meta.destinationIp
            val localPort = if (isOutbound) meta.sourcePort else meta.destinationPort
            val remoteIp = if (isOutbound) meta.destinationIp else meta.sourceIp
            val remotePort = if (isOutbound) meta.destinationPort else meta.sourcePort
            manager.getConnectionOwnerUid(
                protocolNumber,
                InetSocketAddress(InetAddress.getByName(localIp), localPort),
                InetSocketAddress(InetAddress.getByName(remoteIp), remotePort)
            )
        } catch (t: Throwable) {
            Process.INVALID_UID
        }
    }

    private fun log(level: String, tag: String, message: String) {
        val priority = when (level) {
            "ERROR" -> Log.ERROR
            "WARN" -> Log.WARN
            else -> Log.INFO
        }
        Log.println(priority, LOG_TAG, tag + ": " + message)
        val dao = runtimeLogDao ?: return
        val entry = RuntimeLogEntity(
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message.take(500)
        )
        scope.launch(Dispatchers.IO) { runCatching { dao.insert(entry) } }
    }
}
