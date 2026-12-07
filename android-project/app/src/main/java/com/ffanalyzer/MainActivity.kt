package com.ffanalyzer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ffanalyzer.ui.MainViewModel
import com.ffanalyzer.ui.dashboard.DashboardScreen
import com.ffanalyzer.ui.explorer.EndpointExplorerScreen
import com.ffanalyzer.ui.monitor.MonitorScreen
import com.ffanalyzer.ui.selector.AppSelectorSheet
import com.ffanalyzer.ui.sessions.SessionsScreen
import com.ffanalyzer.ui.settings.SettingsScreen
import com.ffanalyzer.ui.theme.FFAnalyzerTheme
import com.ffanalyzer.ui.theme.FFColors
import com.ffanalyzer.export.TermuxExporter
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

enum class NavTab(val label: String) {
    HOME("Home"),
    LIVE("Live"),
    EXPLORE("Explore"),
    HISTORY("History"),
    SETTINGS("Settings")
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val settings by viewModel.settings.collectAsState()

            FFAnalyzerTheme(darkTheme = settings.darkThemeEnabled) {
                val tokens = FFColors.tokens
                val context = LocalContext.current
                val exportScope = rememberCoroutineScope()
                val liveMetrics by viewModel.liveMetrics.collectAsState()
                val diagnostics by viewModel.diagnostics.collectAsState()
                val selectedAppPair by viewModel.selectedAppPair.collectAsState()
                val sessions by viewModel.allSessions.collectAsState()
                val watchlist by viewModel.watchlist.collectAsState()
                val totalConnections by viewModel.totalCapturedConnections.collectAsState()
                val totalBytes by viewModel.totalTransferredBytes.collectAsState()
                val installedApps by viewModel.installedApps.collectAsState()
                val isLoadingApps by viewModel.isLoadingApps.collectAsState()
                val inspectedSession by viewModel.inspectedSession.collectAsState()
                val inspectedConnections by viewModel.inspectedConnections.collectAsState()
                val inspectedDnsRecords by viewModel.inspectedDnsRecords.collectAsState()
                val inspectedHttpMetadata by viewModel.inspectedHttpMetadata.collectAsState()
                val inspectedBookmarks by viewModel.inspectedBookmarks.collectAsState()

                var activeTab by rememberSaveable { mutableStateOf(NavTab.HOME) }
                var showAppSelector by remember { mutableStateOf(false) }

                val vpnConsentLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode == RESULT_OK) {
                        val (pkg, name) = selectedAppPair
                        if (pkg.isNotBlank()) {
                            val canDrawOverlay = settings.overlayEnabled && Settings.canDrawOverlays(context)
                            viewModel.startMonitoring(pkg, name, canDrawOverlay)
                            activeTab = NavTab.LIVE
                        }
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ ->
                    val prepareIntent = VpnService.prepare(context)
                    if (prepareIntent != null) {
                        vpnConsentLauncher.launch(prepareIntent)
                    } else {
                        val (pkg, name) = selectedAppPair
                        if (pkg.isNotBlank()) {
                            val canDrawOverlay = settings.overlayEnabled && Settings.canDrawOverlays(context)
                            viewModel.startMonitoring(pkg, name, canDrawOverlay)
                            activeTab = NavTab.LIVE
                        }
                    }
                }

                fun beginMonitoringFlow() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            return
                        }
                    }
                    val prepareIntent = VpnService.prepare(context)
                    if (prepareIntent != null) {
                        vpnConsentLauncher.launch(prepareIntent)
                    } else {
                        val (pkg, name) = selectedAppPair
                        if (pkg.isNotBlank()) {
                            val canDrawOverlay = settings.overlayEnabled && Settings.canDrawOverlays(context)
                            viewModel.startMonitoring(pkg, name, canDrawOverlay)
                            activeTab = NavTab.LIVE
                        }
                    }
                }

                Scaffold(
                    containerColor = tokens.backgroundPrimary,
                    bottomBar = {
                        NavigationBar(
                            containerColor = tokens.backgroundSecondary,
                            tonalElevation = 0.dp
                        ) {
                            val navItemColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = tokens.accent,
                                selectedTextColor = tokens.accent,
                                indicatorColor = tokens.accent.copy(alpha = 0.12f),
                                unselectedIconColor = tokens.textSecondary,
                                unselectedTextColor = tokens.textSecondary
                            )
                            NavigationBarItem(
                                selected = activeTab == NavTab.HOME,
                                onClick = { activeTab = NavTab.HOME },
                                icon = { Icon(Icons.Outlined.Home, contentDescription = "Home") },
                                label = { Text("Home") },
                                colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = activeTab == NavTab.LIVE,
                                onClick = { activeTab = NavTab.LIVE },
                                icon = { Icon(Icons.Outlined.Radar, contentDescription = "Live") },
                                label = { Text("Live") },
                                colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = activeTab == NavTab.EXPLORE,
                                onClick = { activeTab = NavTab.EXPLORE },
                                icon = { Icon(Icons.Outlined.Explore, contentDescription = "Explore") },
                                label = { Text("Explore") },
                                colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = activeTab == NavTab.HISTORY,
                                onClick = { activeTab = NavTab.HISTORY },
                                icon = { Icon(Icons.Outlined.History, contentDescription = "History") },
                                label = { Text("History") },
                                colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = activeTab == NavTab.SETTINGS,
                                onClick = { activeTab = NavTab.SETTINGS },
                                icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                                label = { Text("Settings") },
                                colors = navItemColors
                            )
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        when (activeTab) {
                            NavTab.HOME -> {
                                DashboardScreen(
                                    liveMetrics = liveMetrics,
                                    selectedPackage = selectedAppPair.first,
                                    selectedAppName = selectedAppPair.second,
                                    sessions = sessions,
                                    totalConnections = totalConnections,
                                    totalBytes = totalBytes,
                                    onOpenAppSelector = { showAppSelector = true },
                                    onStartMonitoring = { beginMonitoringFlow() },
                                    onStopMonitoring = { viewModel.stopMonitoring() },
                                    onLaunchSelectedApp = {
                                        val pkg = selectedAppPair.first
                                        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                                        if (launchIntent != null) {
                                            startActivity(launchIntent)
                                        }
                                    },
                                    onOpenSettings = { activeTab = NavTab.SETTINGS },
                                    onOpenSession = { sid ->
                                        viewModel.inspectSession(sid)
                                        activeTab = NavTab.EXPLORE
                                    }
                                )
                            }

                            NavTab.LIVE -> {
                                MonitorScreen(
                                    liveMetrics = liveMetrics,
                                    connections = inspectedConnections,
                                    bookmarks = inspectedBookmarks,
                                    onPause = { viewModel.pauseMonitoring() },
                                    onResume = { viewModel.resumeMonitoring() },
                                    onStop = { viewModel.stopMonitoring() },
                                    onAddBookmark = { label -> viewModel.addBookmark(label) }
                                )
                            }

                            NavTab.EXPLORE -> {
                                EndpointExplorerScreen(
                                    connections = inspectedConnections,
                                    dnsRecords = inspectedDnsRecords,
                                    httpMetadata = inspectedHttpMetadata,
                                    bookmarks = inspectedBookmarks,
                                    watchlist = watchlist,
                                    onToggleWatchlist = { type, value ->
                                        viewModel.toggleWatchlist(type, value)
                                    }
                                )
                            }

                            NavTab.HISTORY -> {
                                SessionsScreen(
                                    sessions = sessions,
                                    inspectedSession = inspectedSession,
                                    inspectedConnections = inspectedConnections,
                                    onInspectSession = { sid ->
                                        viewModel.inspectSession(sid)
                                        activeTab = NavTab.EXPLORE
                                    },
                                    onRenameSession = { sid, newName -> viewModel.renameSession(sid, newName) },
                                    onDeleteSession = { sid -> viewModel.deleteSession(sid) },
                                    onExportJson = { session -> viewModel.exportSessionJson(session) },
                                    onExportCsv = { session -> viewModel.exportSessionCsv(session) }
                                )
                            }

                            NavTab.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    diagnostics = diagnostics,
                                    hasOverlayPermission = Settings.canDrawOverlays(context),
                                    onToggleDarkTheme = { viewModel.updateDarkThemeEnabled(it) },
                                    onRequestOverlayPermission = {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:$packageName")
                                        )
                                        startActivity(intent)
                                    },
                                    onToggleOverlay = { viewModel.updateOverlayEnabled(it) },
                                    onOpacityChange = { viewModel.updateOverlayOpacity(it) },
                                    onScaleChange = { viewModel.updateOverlayScale(it) },
                                    onToggleAutoSave = { viewModel.updateAutoSave(it) },
                                    onToggleNotifications = { viewModel.updateNotificationsEnabled(it) },
                                    onChangeExportFormat = { viewModel.updateDefaultExportFormat(it) },
                                    onClearHistory = { viewModel.clearAllHistory() },
                                    onExportTermux = {
                                        exportScope.launch {
                                            val database = (context.applicationContext as FFAnalyzerApp).database
                                            val exported = TermuxExporter.export(context, database)
                                            Toast.makeText(
                                                context,
                                                if (exported) "Bundle ready - choose where to save it" else "No captured session yet",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                        }

                        if (showAppSelector) {
                            AppSelectorSheet(
                                apps = installedApps,
                                isLoading = isLoadingApps,
                                selectedPackage = selectedAppPair.first,
                                onSelectApp = { viewModel.selectApplication(it) },
                                onRefresh = { viewModel.refreshInstalledApps() },
                                onDismiss = { showAppSelector = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
