package com.ffanalyzer.data

import android.graphics.drawable.Drawable

enum class MonitoringState(val label: String) {
    IDLE("Idle"),
    PERMISSION_REQUIRED("Permission Required"),
    INITIALIZING("Initializing"),
    MONITORING("Monitoring"),
    PAUSED("Paused"),
    STOPPED("Stopped"),
    ERROR("Error")
}

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val uid: Int,
    val versionName: String,
    val icon: Drawable?,
    val isKnownFreeFireVariant: Boolean
)

data class LiveTrafficMetrics(
    val state: MonitoringState = MonitoringState.IDLE,
    val activeSessionId: String? = null,
    val selectedAppName: String = "No app selected",
    val selectedPackageName: String = "",
    val activeConnectionsCount: Int = 0,
    val totalConnectionsCount: Int = 0,
    val tcpCount: Int = 0,
    val udpCount: Int = 0,
    val dnsCount: Int = 0,
    val uploadSpeedBytesPerSec: Long = 0L,
    val downloadSpeedBytesPerSec: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val latestObservedDomain: String? = null,
    val latestEventSummary: String? = null,
    val errorMessage: String? = null
)

data class CaptureDiagnostics(
    val vpnStatus: MonitoringState = MonitoringState.IDLE,
    val packetCount: Long = 0L,
    val parsedPacketCount: Long = 0L,
    val unsupportedPacketCount: Long = 0L,
    val fragmentedPacketCount: Long = 0L,
    val dnsEventCount: Long = 0L,
    val droppedPacketCount: Long = 0L,
    val duplicateEventsPrevented: Long = 0L,
    val lastSuccessTimestampMs: Long? = null,
    val recentParsingErrors: List<String> = emptyList()
)

data class AnalyzerSettings(
    val darkThemeEnabled: Boolean = false, // White Minimalism default
    val overlayEnabled: Boolean = true,
    val overlayOpacity: Float = 0.88f,
    val overlayScale: Float = 1.0f,
    val autoSaveSessions: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val defaultExportFormat: String = "JSON"
)
