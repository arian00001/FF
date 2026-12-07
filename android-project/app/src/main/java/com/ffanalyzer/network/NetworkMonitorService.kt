package com.ffanalyzer.network

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ffanalyzer.FFAnalyzerApp
import com.ffanalyzer.MainActivity
import com.ffanalyzer.R
import com.ffanalyzer.data.MonitoringState
import com.ffanalyzer.database.SessionEntity
import com.ffanalyzer.overlay.FloatingOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Non-root Android VpnService that captures real unencrypted UDP/53 DNS traffic of the
 * user-selected application via addAllowedApplication().
 *
 * Routing model: only the DNS resolver addresses are routed into the TUN interface, because
 * this build ships no userspace TCP/IP forwarder. All other traffic bypasses the VPN, so
 * enabling monitoring can never cut the selected app off the internet.
 *
 * Does NOT bypass TLS/SSL certificate pinning or decrypt HTTPS/game payloads.
 */
class NetworkMonitorService : VpnService() {

    companion object {
        const val ACTION_START = "com.ffanalyzer.action.START_MONITORING"
        const val ACTION_PAUSE = "com.ffanalyzer.action.PAUSE_MONITORING"
        const val ACTION_RESUME = "com.ffanalyzer.action.RESUME_MONITORING"
        const val ACTION_STOP = "com.ffanalyzer.action.STOP_MONITORING"

        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_LAUNCH_OVERLAY = "extra_launch_overlay"

        private const val NOTIFICATION_CHANNEL_ID = "ff_vpn_monitor_channel"
        private const val NOTIFICATION_ID = 1001
        private const val DNS_PRIMARY = "8.8.8.8"
        private const val DNS_SECONDARY = "1.1.1.1"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var captureJob: Job? = null
    private val isPaused = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var activeSessionId: String? = null
    private var targetPackageName: String = ""
    private var targetAppName: String = ""

    private val udpRelaySockets = ConcurrentHashMap<String, DatagramSocket>()

    private val appContainer: FFAnalyzerApp
        get() = application as FFAnalyzerApp

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
                val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
                val launchOverlay = intent.getBooleanExtra(EXTRA_LAUNCH_OVERLAY, false)
                if (pkg.isBlank()) {
                    appContainer.connectionTracker.updateState(
                        MonitoringState.ERROR,
                        "No target package selected."
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                startMonitoring(pkg, appName, launchOverlay)
            }

            ACTION_PAUSE -> {
                isPaused.set(true)
                appContainer.connectionTracker.updateState(MonitoringState.PAUSED)
                updateNotification("Paused · $targetAppName")
            }

            ACTION_RESUME -> {
                isPaused.set(false)
                appContainer.connectionTracker.updateState(MonitoringState.MONITORING)
                updateNotification("Monitoring · $targetAppName")
            }

            ACTION_STOP -> {
                stopMonitoring()
            }
        }
        return START_STICKY
    }

    private fun startMonitoring(packageName: String, appName: String, launchOverlay: Boolean) {
        val tracker = appContainer.connectionTracker
        tracker.updateState(MonitoringState.INITIALIZING)

        if (!appContainer.installedAppProvider.isAppInstalled(packageName)) {
            tracker.updateState(
                MonitoringState.ERROR,
                "Selected app ($packageName) is not installed."
            )
            stopSelf()
            return
        }

        val uid = appContainer.installedAppProvider.getUidForPackage(packageName) ?: Process.INVALID_UID
        targetPackageName = packageName
        targetAppName = appName.ifBlank { packageName }

        isStopping.set(false)
        createNotificationChannel()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification("Monitoring · $targetAppName"), fgsType)

        try {
            // Only the DNS resolvers are routed into the tunnel. This build has no userspace
            // TCP forwarder, so routing 0.0.0.0/0 would silently drop every TCP packet of the
            // selected app and the game would show "Network Unavailable". Routing the DNS
            // servers alone keeps real DNS metadata capture working while every other packet
            // (TCP and UDP) keeps using the normal network path, so the game stays online.
            val builder = Builder()
                .setSession("FF Network Analyzer ($targetAppName)")
                .setMtu(1500)
                .addAddress("10.88.0.2", 32)
                .addDnsServer(DNS_PRIMARY)
                .addDnsServer(DNS_SECONDARY)
                .addRoute(DNS_PRIMARY, 32)
                .addRoute(DNS_SECONDARY, 32)
                .setBlocking(true)

            try {
                builder.addAllowedApplication(packageName)
            } catch (e: PackageManager.NameNotFoundException) {
                tracker.updateState(
                    MonitoringState.ERROR,
                    "Unable to bind VPN route to $packageName."
                )
                stopSelf()
                return
            }

            vpnInterface?.close()
            vpnInterface = builder.establish()

            if (vpnInterface == null) {
                tracker.updateState(
                    MonitoringState.PERMISSION_REQUIRED,
                    "VPN consent was revoked or superseded by another VPN."
                )
                stopSelf()
                return
            }

            val sessionId = "session_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            activeSessionId = sessionId
            isPaused.set(false)

            serviceScope.launch {
                appContainer.sessionRepository.createSession(
                    SessionEntity(
                        sessionId = sessionId,
                        sessionName = "$targetAppName Capture",
                        appName = targetAppName,
                        packageName = targetPackageName,
                        startTime = System.currentTimeMillis(),
                        endTime = null,
                        status = "ACTIVE"
                    )
                )
            }

            tracker.startSession(
                sessionId = sessionId,
                appName = targetAppName,
                packageName = targetPackageName,
                uid = uid
            )

            if (launchOverlay) {
                ContextCompat.startForegroundService(
                    this,
                    Intent(this, FloatingOverlayService::class.java)
                )
            }

            registerNetworkCallback()
            startTunLoop()
        } catch (e: Exception) {
            tracker.recordParsingError(e.localizedMessage ?: "VpnService startup failure")
            tracker.updateState(
                MonitoringState.ERROR,
                e.localizedMessage ?: "Failed to establish local VpnService."
            )
            stopMonitoring()
        }
    }

    private fun startTunLoop() {
        captureJob?.cancel()
        val pfd = vpnInterface ?: return

        captureJob = serviceScope.launch(Dispatchers.IO) {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val packetBuffer = ByteArray(32767)
            val tracker = appContainer.connectionTracker

            while (isActive && vpnInterface != null) {
                val bytesRead = try {
                    input.read(packetBuffer)
                } catch (_: Exception) {
                    break
                }

                if (bytesRead <= 0) continue

                tracker.recordRawPacket()
                val parsed = PacketProcessor.parse(packetBuffer, bytesRead)
                if (parsed == null) {
                    tracker.recordUnsupportedPacket()
                    continue
                }

                if (!isPaused.get()) {
                    tracker.submitPacket(isOutbound = true, metadata = parsed)
                }

                if (parsed.protocol == TransportProtocol.UDP && parsed.payloadLength > 0 && !parsed.isFragmented) {
                    val payload = packetBuffer.copyOfRange(
                        parsed.payloadOffset,
                        parsed.payloadOffset + parsed.payloadLength
                    )
                    forwardUdpDatagram(
                        parsed = parsed,
                        payload = payload,
                        tunOutput = output
                    )
                }
            }
        }
    }

    private fun forwardUdpDatagram(
        parsed: ParsedPacketMetadata,
        payload: ByteArray,
        tunOutput: FileOutputStream
    ) {
        val key = "${parsed.sourcePort}:${parsed.destinationIp}:${parsed.destinationPort}"
        if (!udpRelaySockets.containsKey(key) && udpRelaySockets.size >= 256) {
            val oldestKey = udpRelaySockets.keys.firstOrNull()
            if (oldestKey != null) {
                udpRelaySockets.remove(oldestKey)?.let { runCatching { it.close() } }
            }
        }
        val socket = udpRelaySockets.computeIfAbsent(key) {
            val sock = DatagramSocket()
            protect(sock)
            sock.soTimeout = 5000
            serviceScope.launch(Dispatchers.IO) {
                val recvBuf = ByteArray(16384)
                val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
                try {
                    while (!sock.isClosed) {
                        sock.receive(recvPacket)
                        val responseBytes = recvBuf.copyOfRange(0, recvPacket.length)
                        val responseSource = InetAddress.getByName(parsed.destinationIp)
                        val responseDestination = InetAddress.getByName(parsed.sourceIp)
                        val ipPacket = if (parsed.ipVersion == 6) {
                            PacketProcessor.buildIpv6UdpResponse(
                                srcIp = responseSource,
                                dstIp = responseDestination,
                                srcPort = parsed.destinationPort,
                                dstPort = parsed.sourcePort,
                                payload = responseBytes
                            )
                        } else {
                            PacketProcessor.buildIpv4UdpResponse(
                                srcIp = responseSource,
                                dstIp = responseDestination,
                                srcPort = parsed.destinationPort,
                                dstPort = parsed.sourcePort,
                                payload = responseBytes
                            )
                        }
                        appContainer.connectionTracker.recordRawPacket()
                        PacketProcessor.parse(ipPacket, ipPacket.size)?.let { respMeta ->
                            if (!isPaused.get()) {
                                appContainer.connectionTracker.submitPacket(
                                    isOutbound = false,
                                    metadata = respMeta
                                )
                            }
                        }
                        synchronized(tunOutput) {
                            tunOutput.write(ipPacket)
                        }
                    }
                } catch (_: Exception) {
                    udpRelaySockets.remove(key)
                    sock.close()
                }
            }
            sock
        }

        try {
            val destAddr = InetAddress.getByName(parsed.destinationIp)
            val outboundPacket = DatagramPacket(payload, payload.size, destAddr, parsed.destinationPort)
            socket.send(outboundPacket)
        } catch (_: Exception) {
            udpRelaySockets.remove(key)?.close()
        }
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        unregisterNetworkCallback()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                if (activeSessionId != null && !isStopping.get()) {
                    appContainer.connectionTracker.recordParsingError("Underlying network lost; awaiting reconnect")
                }
            }

            override fun onAvailable(network: Network) {
                if (activeSessionId != null && !isStopping.get() && !isPaused.get()) {
                    updateNotification("Monitoring · $targetAppName")
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun stopMonitoring() {
        if (!isStopping.compareAndSet(false, true)) return

        unregisterNetworkCallback()
        captureJob?.cancel()
        captureJob = null

        udpRelaySockets.values.forEach { runCatching { it.close() } }
        udpRelaySockets.clear()

        runCatching { vpnInterface?.close() }
        vpnInterface = null

        val totals = appContainer.connectionTracker.currentTotals()
        val sid = activeSessionId
        activeSessionId = null

        appContainer.connectionTracker.stopSession()
        appContainer.connectionTracker.updateState(MonitoringState.STOPPED)

        if (sid != null) {
            serviceScope.launch {
                appContainer.sessionRepository.finalizeSession(
                    sessionId = sid,
                    endTime = System.currentTimeMillis(),
                    totalConnections = totals.first,
                    totalUploadBytes = totals.second,
                    totalDownloadBytes = totals.third,
                    status = "COMPLETED"
                )
            }
        }

        stopService(Intent(this, FloatingOverlayService::class.java))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // Stop first: stopMonitoring() publishes STOPPED, so setting the revoked state
        // afterwards is the only way the UI can actually show it.
        stopMonitoring()
        appContainer.connectionTracker.updateState(
            MonitoringState.PERMISSION_REQUIRED,
            "VPN permission revoked by Android system."
        )
        super.onRevoke()
    }

    override fun onDestroy() {
        stopMonitoring()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_channel_description)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NetworkMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification(statusText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }
}
