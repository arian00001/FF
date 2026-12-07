package com.ffanalyzer.network

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import android.system.OsConstants
import com.ffanalyzer.data.CaptureDiagnostics
import com.ffanalyzer.data.LiveTrafficMetrics
import com.ffanalyzer.data.MonitoringState
import com.ffanalyzer.database.ConnectionDao
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.DnsDao
import com.ffanalyzer.database.DnsEntity
import com.ffanalyzer.database.HttpMetadataDao
import com.ffanalyzer.database.HttpMetadataEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
 * Coordinates bounded packet-metadata ingestion, duplicate event prevention,
 * UID attribution verification, DNS/HTTP cleartext correlation, and Room batch persistence.
 */
class ConnectionTracker(
    private val context: Context,
    private val connectionDao: ConnectionDao,
    private val dnsDao: DnsDao,
    private val httpMetadataDao: HttpMetadataDao,
    private val scope: CoroutineScope
) {
    private val dnsObserver = DnsObserver()

    private val eventChannel = Channel<PacketEvent>(
        capacity = 4096,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private data class ActiveFlow(
        val dbRowId: Long,
        val protocol: String,
        var state: String,
        var uploadBytes: Long,
        var downloadBytes: Long,
        var lastSeenMs: Long,
        var lastTcpSeq: Long
    )

    private val activeFlows = ConcurrentHashMap<String, ActiveFlow>()
    private val seenEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val pendingDnsBatch = mutableListOf<DnsEntity>()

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

    fun startSession(
        sessionId: String,
        appName: String,
        packageName: String,
        uid: Int
    ) {
        stopSession()
        currentSessionId = sessionId
        targetAppName = appName
        targetPackageName = packageName
        targetUid = uid
        activeFlows.clear()
        seenEndpoints.clear()
        pendingDnsBatch.clear()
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

        _liveMetrics.value = LiveTrafficMetrics(
            state = MonitoringState.MONITORING,
            activeSessionId = sessionId,
            selectedAppName = appName,
            selectedPackageName = packageName
        )

        _diagnostics.value = CaptureDiagnostics(vpnStatus = MonitoringState.MONITORING)

        workerJob = scope.launch(Dispatchers.IO) {
            for (event in eventChannel) {
                val sid = currentSessionId ?: continue
                try {
                    processEvent(sid, event)
                    if (pendingDnsBatch.size >= 10) {
                        flushDnsBatch()
                    }
                } catch (e: Exception) {
                    recordParsingError(e.localizedMessage ?: "Worker processing error")
                }
            }
            flushDnsBatch()
        }

        speedTickerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(1000L)
                flushDnsBatch()
                val upRate = windowUploadBytes.getAndSet(0L)
                val downRate = windowDownloadBytes.getAndSet(0L)
                val now = System.currentTimeMillis()
                if (activeFlows.size > 1024) {
                    activeFlows.entries.removeIf { now - it.value.lastSeenMs > 300_000L }
                }
                if (seenEndpoints.size > 4096) {
                    seenEndpoints.clear()
                }
                val activeCount = activeFlows.values.count {
                    now - it.lastSeenMs < 15_000L && it.state != "CLOSED"
                }
                _liveMetrics.update {
                    it.copy(
                        activeConnectionsCount = activeCount,
                        uploadSpeedBytesPerSec = upRate,
                        downloadSpeedBytesPerSec = downRate,
                        totalUploadBytes = totalUploadBytes.get(),
                        totalDownloadBytes = totalDownloadBytes.get()
                    )
                }
                _diagnostics.update {
                    it.copy(
                        packetCount = rawPacketCounter.get(),
                        parsedPacketCount = parsedPacketCounter.get(),
                        unsupportedPacketCount = unsupportedPacketCounter.get(),
                        fragmentedPacketCount = fragmentedPacketCounter.get(),
                        droppedPacketCount = droppedPacketCounter.get(),
                        duplicateEventsPrevented = duplicatePreventedCounter.get()
                    )
                }
            }
        }
    }

    fun updateState(newState: MonitoringState, errorMessage: String? = null) {
        _liveMetrics.update {
            it.copy(state = newState, errorMessage = errorMessage)
        }
        _diagnostics.update {
            it.copy(vpnStatus = newState)
        }
    }

    fun recordRawPacket() {
        rawPacketCounter.incrementAndGet()
    }

    fun recordUnsupportedPacket() {
        unsupportedPacketCounter.incrementAndGet()
    }

    fun recordParsingError(message: String) {
        _diagnostics.update { diag ->
            diag.copy(
                recentParsingErrors = (listOf(message) + diag.recentParsingErrors).take(20)
            )
        }
    }

    fun submitPacket(isOutbound: Boolean, metadata: ParsedPacketMetadata) {
        parsedPacketCounter.incrementAndGet()
        if (metadata.isFragmented) {
            fragmentedPacketCounter.incrementAndGet()
        }
        val result = eventChannel.trySend(
            PacketEvent(
                timestampMs = System.currentTimeMillis(),
                isOutbound = isOutbound,
                metadata = metadata
            )
        )
        if (result.isFailure) {
            droppedPacketCounter.incrementAndGet()
        }
    }

    private suspend fun flushDnsBatch() {
        val batch = synchronized(pendingDnsBatch) {
            if (pendingDnsBatch.isEmpty()) return
            val copy = pendingDnsBatch.toList()
            pendingDnsBatch.clear()
            copy
        }
        dnsDao.insertDnsRecords(batch)
    }

    private suspend fun processEvent(sessionId: String, event: PacketEvent) {
        val meta = event.metadata
        val now = event.timestampMs

        if (meta.dnsPayload != null) {
            val mappings = dnsObserver.observeDnsPacket(meta.dnsPayload, now)
            for (mapping in mappings) {
                synchronized(pendingDnsBatch) {
                    pendingDnsBatch.add(
                        DnsEntity(
                            sessionId = sessionId,
                            timestamp = now,
                            queryDomain = mapping.domain,
                            resolvedIp = mapping.resolvedIp,
                            recordType = mapping.recordType,
                            ttlSeconds = mapping.ttlSeconds,
                            responseStatus = mapping.responseStatus
                        )
                    )
                }
                _liveMetrics.update {
                    it.copy(
                        dnsCount = it.dnsCount + 1,
                        latestObservedDomain = mapping.domain,
                        latestEventSummary = "DNS ${mapping.domain} (${mapping.responseStatus})"
                    )
                }
                _diagnostics.update {
                    it.copy(dnsEventCount = it.dnsEventCount + 1, lastSuccessTimestampMs = now)
                }
            }
        }

        val remoteIp = if (event.isOutbound) meta.destinationIp else meta.sourceIp
        val remotePort = if (event.isOutbound) meta.destinationPort else meta.sourcePort
        val localPort = if (event.isOutbound) meta.sourcePort else meta.destinationPort

        if (meta.cleartextHttp != null) {
            val http = meta.cleartextHttp
            if (http.isRequest && http.method != null && http.path != null) {
                val hostPart = http.host ?: "$remoteIp:$remotePort"
                httpMetadataDao.insert(
                    HttpMetadataEntity(
                        sessionId = sessionId,
                        destinationIp = remoteIp,
                        destinationPort = remotePort,
                        method = http.method,
                        url = "http://$hostPart${http.path}",
                        path = http.path,
                        statusCode = null,
                        contentType = http.contentType,
                        requestTimestamp = now,
                        responseTimestamp = null
                    )
                )
            }
        }

        if (event.isOutbound) {
            windowUploadBytes.addAndGet(meta.totalLength.toLong())
            totalUploadBytes.addAndGet(meta.totalLength.toLong())
        } else {
            windowDownloadBytes.addAndGet(meta.totalLength.toLong())
            totalDownloadBytes.addAndGet(meta.totalLength.toLong())
        }

        val protocolLabel = when {
            meta.isDnsTraffic -> "DNS"
            meta.protocol == TransportProtocol.TCP -> "TCP"
            meta.protocol == TransportProtocol.UDP -> "UDP"
            else -> "OTHER"
        }

        val flowKey = "${protocolLabel}_${localPort}_${remoteIp}_${remotePort}"
        val dnsResolution = dnsObserver.resolveDomainForIp(remoteIp, now)
        val nextState = deriveConnectionState(meta, activeFlows[flowKey]?.state)

        val existing = activeFlows[flowKey]
        if (existing != null) {
            // Suppress exact duplicate TCP segment retransmissions within 20ms
            if (
                meta.protocol == TransportProtocol.TCP &&
                meta.tcpSeqNum > 0L &&
                meta.tcpSeqNum == existing.lastTcpSeq &&
                (now - existing.lastSeenMs) < 20L
            ) {
                duplicatePreventedCounter.incrementAndGet()
                return
            }

            val deltaUp = if (event.isOutbound) meta.totalLength.toLong() else 0L
            val deltaDown = if (!event.isOutbound) meta.totalLength.toLong() else 0L
            existing.uploadBytes += deltaUp
            existing.downloadBytes += deltaDown
            existing.lastSeenMs = now
            existing.state = nextState
            existing.lastTcpSeq = meta.tcpSeqNum

            connectionDao.incrementStats(
                connectionId = existing.dbRowId,
                deltaUp = deltaUp,
                deltaDown = deltaDown,
                deltaPackets = 1,
                timestamp = now,
                state = nextState,
                domain = dnsResolution?.domain,
                dnsTimestamp = dnsResolution?.observedAtMs,
                dnsConfidence = dnsResolution?.confidence ?: "NONE"
            )
            _diagnostics.update { it.copy(lastSuccessTimestampMs = now) }
            return
        }

        val (attribution, attributionSource) = verifyAttribution(
            meta = meta,
            isOutbound = event.isOutbound,
            localPort = localPort,
            remoteIp = remoteIp,
            remotePort = remotePort
        )

        val endpointKey = "$remoteIp:$remotePort:$protocolLabel"
        val isRepeated = !seenEndpoints.add(endpointKey)

        val upBytes = if (event.isOutbound) meta.totalLength.toLong() else 0L
        val downBytes = if (!event.isOutbound) meta.totalLength.toLong() else 0L
        val eventId = "evt_${UUID.randomUUID().toString().take(8)}"

        val insertedId = connectionDao.insertConnection(
            ConnectionEntity(
                captureEventId = eventId,
                sessionId = sessionId,
                timestamp = now,
                lastSeenTimestamp = now,
                attribution = attribution,
                attributionSource = attributionSource,
                destinationIp = remoteIp,
                destinationPort = remotePort,
                sourcePort = localPort,
                domain = dnsResolution?.domain,
                dnsTimestamp = dnsResolution?.observedAtMs,
                protocol = protocolLabel,
                connectionState = nextState,
                uploadBytes = upBytes,
                downloadBytes = downBytes,
                packetCount = 1,
                dnsConfidence = dnsResolution?.confidence ?: "NONE",
                isRepeated = isRepeated
            )
        )

        activeFlows[flowKey] = ActiveFlow(
            dbRowId = insertedId,
            protocol = protocolLabel,
            state = nextState,
            uploadBytes = upBytes,
            downloadBytes = downBytes,
            lastSeenMs = now,
            lastTcpSeq = meta.tcpSeqNum
        )

        _liveMetrics.update { metrics ->
            metrics.copy(
                totalConnectionsCount = metrics.totalConnectionsCount + 1,
                tcpCount = metrics.tcpCount + if (protocolLabel == "TCP") 1 else 0,
                udpCount = metrics.udpCount + if (protocolLabel == "UDP" || protocolLabel == "DNS") 1 else 0,
                latestObservedDomain = dnsResolution?.domain ?: metrics.latestObservedDomain,
                latestEventSummary = "$protocolLabel $remoteIp:$remotePort"
            )
        }
        _diagnostics.update { it.copy(lastSuccessTimestampMs = now) }
    }

    private fun verifyAttribution(
        meta: ParsedPacketMetadata,
        isOutbound: Boolean,
        localPort: Int,
        remoteIp: String,
        remotePort: Int
    ): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && connectivityManager != null) {
            try {
                val osProto = when (meta.protocol) {
                    TransportProtocol.TCP -> OsConstants.IPPROTO_TCP
                    TransportProtocol.UDP -> OsConstants.IPPROTO_UDP
                    else -> null
                }
                if (osProto != null && localPort > 0 && remotePort > 0) {
                    val localIp = if (isOutbound) meta.sourceIp else meta.destinationIp
                    val ownerUid = connectivityManager.getConnectionOwnerUid(
                        osProto,
                        InetSocketAddress(localIp, localPort),
                        InetSocketAddress(remoteIp, remotePort)
                    )
                    if (ownerUid != Process.INVALID_UID) {
                        return if (ownerUid == targetUid) {
                            "selected_app" to "connectivity_uid_lookup"
                        } else {
                            "unknown" to "uid_mismatch_$ownerUid"
                        }
                    }
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }

        return if (targetUid != Process.INVALID_UID) {
            "selected_app" to "vpn_per_app_route"
        } else {
            "unknown" to "unattributed"
        }
    }

    private fun deriveConnectionState(meta: ParsedPacketMetadata, currentState: String?): String {
        if (meta.protocol == TransportProtocol.UDP) return "ACTIVE"
        return when {
            meta.isRst || meta.isFin -> "CLOSED"
            meta.isSyn && !meta.isAck -> "SYN_SENT"
            meta.isAck -> "ESTABLISHED"
            else -> currentState ?: "ACTIVE"
        }
    }

    fun stopSession() {
        workerJob?.cancel()
        speedTickerJob?.cancel()
        workerJob = null
        speedTickerJob = null
        currentSessionId = null
        activeFlows.clear()
        seenEndpoints.clear()
    }
}
