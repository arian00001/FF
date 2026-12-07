package com.ffanalyzer.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ffanalyzer.FFAnalyzerApp
import com.ffanalyzer.data.AnalyzerSettings
import com.ffanalyzer.data.CaptureDiagnostics
import com.ffanalyzer.data.InstalledAppInfo
import com.ffanalyzer.data.LiveTrafficMetrics
import com.ffanalyzer.database.BookmarkEntity
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.DnsEntity
import com.ffanalyzer.database.HttpMetadataEntity
import com.ffanalyzer.database.SessionEntity
import com.ffanalyzer.database.WatchlistEntity
import com.ffanalyzer.export.CsvExporter
import com.ffanalyzer.export.JsonExporter
import com.ffanalyzer.network.NetworkMonitorService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ConnectionFilter(val label: String) {
    ALL("All"),
    TCP("TCP"),
    UDP("UDP"),
    DNS("DNS"),
    NEW("New"),
    REPEATED("Repeated"),
    WATCHLIST("Watchlist"),
    UNKNOWN_ATTRIBUTION("Unknown Attribution")
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FFAnalyzerApp

    val liveMetrics: StateFlow<LiveTrafficMetrics> = app.connectionTracker.liveMetrics

    val diagnostics: StateFlow<CaptureDiagnostics> = app.connectionTracker.diagnostics

    val settings: StateFlow<AnalyzerSettings> = app.settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnalyzerSettings())

    val selectedAppPair: StateFlow<Pair<String, String>> = app.settingsDataStore.selectedPackageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "" to "")

    val allSessions: StateFlow<List<SessionEntity>> = app.sessionRepository.observeAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchlist: StateFlow<List<WatchlistEntity>> = app.connectionRepository.observeWatchlist()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCapturedConnections: StateFlow<Int> = app.connectionRepository.observeTotalConnectionCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalTransferredBytes: StateFlow<Long> = app.connectionRepository.observeTotalTransferredBytes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _inspectedSessionId = MutableStateFlow<String?>(null)
    val inspectedSessionId: StateFlow<String?> = _inspectedSessionId.asStateFlow()

    private val effectiveSessionIdFlow = combine(liveMetrics, _inspectedSessionId) { metrics, inspected ->
        inspected ?: metrics.activeSessionId
    }

    val inspectedSession: StateFlow<SessionEntity?> = effectiveSessionIdFlow
        .flatMapLatest { sid ->
            if (sid == null) flowOf(null) else app.sessionRepository.observeSession(sid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val inspectedConnections: StateFlow<List<ConnectionEntity>> = effectiveSessionIdFlow
        .flatMapLatest { sid ->
            if (sid == null) flowOf(emptyList()) else app.connectionRepository.observeConnections(sid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedDnsRecords: StateFlow<List<DnsEntity>> = effectiveSessionIdFlow
        .flatMapLatest { sid ->
            if (sid == null) flowOf(emptyList()) else app.connectionRepository.observeDnsRecords(sid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedHttpMetadata: StateFlow<List<HttpMetadataEntity>> = effectiveSessionIdFlow
        .flatMapLatest { sid ->
            if (sid == null) flowOf(emptyList()) else app.connectionRepository.observeHttpMetadata(sid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inspectedBookmarks: StateFlow<List<BookmarkEntity>> = effectiveSessionIdFlow
        .flatMapLatest { sid ->
            if (sid == null) flowOf(emptyList()) else app.sessionRepository.observeBookmarks(sid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshInstalledApps()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = app.installedAppProvider.getInstalledLaunchableApps()
            _isLoadingApps.value = false
        }
    }

    fun selectApplication(appInfo: InstalledAppInfo) {
        viewModelScope.launch {
            app.settingsDataStore.setSelectedApp(appInfo.packageName, appInfo.appName)
        }
    }

    fun inspectSession(sessionId: String?) {
        _inspectedSessionId.value = sessionId
    }

    fun startMonitoring(packageName: String, appName: String, launchOverlay: Boolean) {
        val intent = Intent(app, NetworkMonitorService::class.java).apply {
            action = NetworkMonitorService.ACTION_START
            putExtra(NetworkMonitorService.EXTRA_PACKAGE_NAME, packageName)
            putExtra(NetworkMonitorService.EXTRA_APP_NAME, appName)
            putExtra(NetworkMonitorService.EXTRA_LAUNCH_OVERLAY, launchOverlay)
        }
        app.startForegroundService(intent)
        _inspectedSessionId.value = null
    }

    fun pauseMonitoring() {
        app.startService(
            Intent(app, NetworkMonitorService::class.java).apply {
                action = NetworkMonitorService.ACTION_PAUSE
            }
        )
    }

    fun resumeMonitoring() {
        app.startService(
            Intent(app, NetworkMonitorService::class.java).apply {
                action = NetworkMonitorService.ACTION_RESUME
            }
        )
    }

    fun stopMonitoring() {
        app.startService(
            Intent(app, NetworkMonitorService::class.java).apply {
                action = NetworkMonitorService.ACTION_STOP
            }
        )
    }

    fun addBookmark(label: String, note: String = "") {
        val sid = liveMetrics.value.activeSessionId ?: _inspectedSessionId.value ?: return
        if (label.isBlank()) return
        viewModelScope.launch {
            app.sessionRepository.addBookmark(sid, label, note)
        }
    }

    fun toggleWatchlist(itemType: String, value: String) {
        val currentlyWatched = watchlist.value.any { it.itemType == itemType && it.value == value }
        viewModelScope.launch {
            app.connectionRepository.toggleWatchlist(itemType, value, currentlyWatched)
        }
    }

    fun renameSession(sessionId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            app.sessionRepository.renameSession(sessionId, newName)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            app.sessionRepository.deleteSession(sessionId)
            if (_inspectedSessionId.value == sessionId) {
                _inspectedSessionId.value = null
            }
        }
    }

    fun exportSessionJson(session: SessionEntity) {
        viewModelScope.launch {
            val conns = app.connectionRepository.getConnectionsSync(session.sessionId)
            val dns = app.connectionRepository.getDnsSync(session.sessionId)
            val bookmarkList = inspectedBookmarks.value.filter { it.sessionId == session.sessionId }
            JsonExporter.writeAndShareJson(app, session, conns, dns, bookmarkList)
        }
    }

    fun exportSessionCsv(session: SessionEntity) {
        viewModelScope.launch {
            val conns = app.connectionRepository.getConnectionsSync(session.sessionId)
            CsvExporter.writeAndShareCsv(app, session, conns)
        }
    }

    fun updateDarkThemeEnabled(enabled: Boolean) {
        viewModelScope.launch { app.settingsDataStore.updateDarkThemeEnabled(enabled) }
    }

    fun updateOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch { app.settingsDataStore.updateOverlayEnabled(enabled) }
    }

    fun updateOverlayOpacity(opacity: Float) {
        viewModelScope.launch {
            app.settingsDataStore.updateOverlayOpacity(opacity)
            app.overlayController.updateAppearance(opacity, settings.value.overlayScale)
        }
    }

    fun updateOverlayScale(scale: Float) {
        viewModelScope.launch {
            app.settingsDataStore.updateOverlayScale(scale)
            app.overlayController.updateAppearance(settings.value.overlayOpacity, scale)
        }
    }

    fun updateAutoSave(autoSave: Boolean) {
        viewModelScope.launch { app.settingsDataStore.updateAutoSave(autoSave) }
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { app.settingsDataStore.updateNotificationsEnabled(enabled) }
    }

    fun updateDefaultExportFormat(format: String) {
        viewModelScope.launch { app.settingsDataStore.updateDefaultExportFormat(format) }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            app.sessionRepository.clearAllHistory()
            _inspectedSessionId.value = null
        }
    }
}
