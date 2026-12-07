package com.ffanalyzer.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ffanalyzer.FFAnalyzerApp
import com.ffanalyzer.MainActivity
import com.ffanalyzer.R
import com.ffanalyzer.data.AnalyzerSettings
import com.ffanalyzer.data.LiveTrafficMetrics
import com.ffanalyzer.data.MonitoringState
import com.ffanalyzer.network.NetworkMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact White Minimalism glassmorphism floating HUD overlay powered by Jetpack Compose
 * and WindowManager. Supports compact and expanded modes, drag positioning, pause/stop,
 * and deep-linking back into the full Live Monitor.
 */
class FloatingOverlayService : android.app.Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    companion object {
        private const val CHANNEL_ID = "ff_overlay_channel"
        private const val NOTIFICATION_ID = 1002
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

    private val appContainer: FFAnalyzerApp
        get() = application as FFAnalyzerApp

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        createNotificationChannel()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 140
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingOverlayService)
            setViewTreeViewModelStoreOwner(this@FloatingOverlayService)
            setViewTreeSavedStateRegistryOwner(this@FloatingOverlayService)
            setContent {
                val metrics by appContainer.connectionTracker.liveMetrics.collectAsState()
                val overlayUi by appContainer.overlayController.state.collectAsState()
                val appSettings by appContainer.settingsDataStore.settingsFlow.collectAsState(
                    initial = AnalyzerSettings()
                )

                OverlayHudContent(
                    metrics = metrics,
                    overlayState = overlayUi,
                    darkMode = appSettings.darkThemeEnabled,
                    onDrag = { dx, dy ->
                        val winParams = this@FloatingOverlayService.layoutParams
                        winParams.x += dx.roundToInt()
                        winParams.y += dy.roundToInt()
                        runCatching { windowManager.updateViewLayout(this@apply, winParams) }
                    },
                    onToggleMinimize = {
                        appContainer.overlayController.toggleMinimized()
                    },
                    onToggleScale = {
                        val nextScale = if (overlayUi.scale >= 1.15f) 0.85f else overlayUi.scale + 0.15f
                        appContainer.overlayController.updateAppearance(overlayUi.opacity, nextScale)
                    },
                    onPauseResume = {
                        val action = if (metrics.state == MonitoringState.PAUSED) {
                            NetworkMonitorService.ACTION_RESUME
                        } else {
                            NetworkMonitorService.ACTION_PAUSE
                        }
                        startService(Intent(this@FloatingOverlayService, NetworkMonitorService::class.java).apply {
                            this.action = action
                        })
                    },
                    onStop = {
                        startService(Intent(this@FloatingOverlayService, NetworkMonitorService::class.java).apply {
                            action = NetworkMonitorService.ACTION_STOP
                        })
                        stopSelf()
                    },
                    onBookmark = {
                        val sid = metrics.activeSessionId
                        if (sid != null) {
                            serviceScope.launch {
                                appContainer.sessionRepository.addBookmark(sid, "In-Game Action")
                            }
                        }
                    },
                    onOpenMonitor = {
                        startActivity(
                            Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            }
                        )
                    },
                    onCloseOverlay = {
                        stopSelf()
                    }
                )
            }
        }

        overlayView = view
        windowManager.addView(view, layoutParams)
        appContainer.overlayController.setVisible(true)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        overlayView = null
        appContainer.overlayController.setVisible(false)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_MIN
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("FF Network HUD Active")
            .setContentText("Tap overlay controls to pause, bookmark, or stop.")
            .setOngoing(true)
            .build()
    }
}

@Composable
private fun OverlayHudContent(
    metrics: LiveTrafficMetrics,
    overlayState: OverlayUiState,
    darkMode: Boolean,
    onDrag: (Float, Float) -> Unit,
    onToggleMinimize: () -> Unit,
    onToggleScale: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onBookmark: () -> Unit,
    onOpenMonitor: () -> Unit,
    onCloseOverlay: () -> Unit
) {
    val surfaceColor = if (darkMode) Color(0xD9151922) else Color(0xEBFFFFFF)
    val borderColor = if (darkMode) Color(0x28FFFFFF) else Color(0x14141E32)
    val primaryText = if (darkMode) Color(0xFFF1F5F9) else Color(0xFF17191D)
    val secondaryText = if (darkMode) Color(0xFF94A3B8) else Color(0xFF777E89)
    val accentBlue = Color(0xFF2563EB)
    val successGreen = Color(0xFF16A36A)
    val warnAmber = Color(0xFFD99A32)
    val dangerRed = Color(0xFFDC5252)

    val statusDotColor = when (metrics.state) {
        MonitoringState.MONITORING -> successGreen
        MonitoringState.PAUSED -> warnAmber
        MonitoringState.ERROR -> dangerRed
        else -> secondaryText
    }

    val shape = RoundedCornerShape(14.dp)
    val cardWidth = if (overlayState.isMinimized) (196 * overlayState.scale).dp else (268 * overlayState.scale).dp

    Box(
        modifier = Modifier
            .alpha(overlayState.opacity)
            .width(cardWidth)
            .shadow(10.dp, shape, ambientColor = Color(0x1A141E32))
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, borderColor, shape)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .padding(10.dp)
    ) {
        if (overlayState.isMinimized) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Column {
                        Text(
                            text = "${metrics.activeConnectionsCount} active · ${formatCompactBytes(metrics.downloadSpeedBytesPerSec)}/s",
                            color = primaryText,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
                TextButton(onClick = onToggleMinimize) {
                    Text("Expand", color = accentBlue, fontSize = 11.sp)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Column {
                            Text(
                                text = metrics.selectedAppName,
                                color = primaryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = metrics.state.label,
                                color = secondaryText,
                                fontSize = 10.sp
                            )
                        }
                    }
                    Row {
                        TextButton(onClick = onToggleScale) {
                            Text("Size", color = secondaryText, fontSize = 10.sp)
                        }
                        TextButton(onClick = onToggleMinimize) {
                            Text("Min", color = secondaryText, fontSize = 10.sp)
                        }
                        TextButton(onClick = onCloseOverlay) {
                            Text("×", color = secondaryText, fontSize = 13.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HudMetric("Active", metrics.activeConnectionsCount.toString(), primaryText, secondaryText)
                    HudMetric("Up", "${formatCompactBytes(metrics.uploadSpeedBytesPerSec)}/s", primaryText, secondaryText)
                    HudMetric("Down", "${formatCompactBytes(metrics.downloadSpeedBytesPerSec)}/s", primaryText, secondaryText)
                }

                Text(
                    text = metrics.latestEventSummary ?: metrics.latestObservedDomain ?: "Awaiting network event",
                    color = secondaryText,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onPauseResume,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (darkMode) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                            contentColor = primaryText
                        )
                    ) {
                        Text(
                            text = if (metrics.state == MonitoringState.PAUSED) "Resume" else "Pause",
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = onBookmark,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (darkMode) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                            contentColor = primaryText
                        )
                    ) {
                        Text("Mark", fontSize = 11.sp)
                    }
                    Button(
                        onClick = onStop,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0x20DC5252),
                            contentColor = dangerRed
                        )
                    ) {
                        Text("Stop", fontSize = 11.sp)
                    }
                }

                TextButton(
                    onClick = onOpenMonitor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Full Monitor", color = accentBlue, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun HudMetric(label: String, value: String, primary: Color, secondary: Color) {
    Column {
        Text(text = label, color = secondary, fontSize = 10.sp)
        Text(
            text = value,
            color = primary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatCompactBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1fKB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2fMB", mb)
}
