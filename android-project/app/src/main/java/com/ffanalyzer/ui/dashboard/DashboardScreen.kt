package com.ffanalyzer.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ffanalyzer.data.LiveTrafficMetrics
import com.ffanalyzer.data.MonitoringState
import com.ffanalyzer.database.SessionEntity
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.components.FFDangerButton
import com.ffanalyzer.ui.components.FFGlassCard
import com.ffanalyzer.ui.components.FFPrimaryButton
import com.ffanalyzer.ui.components.FFSecondaryButton
import com.ffanalyzer.ui.components.FFSectionHeader
import com.ffanalyzer.ui.theme.FFColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    liveMetrics: LiveTrafficMetrics,
    selectedPackage: String,
    selectedAppName: String,
    sessions: List<SessionEntity>,
    totalConnections: Int,
    totalBytes: Long,
    onOpenAppSelector: () -> Unit,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onLaunchSelectedApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSession: (String) -> Unit
) {
    val tokens = FFColors.tokens
    val isActive = liveMetrics.state == MonitoringState.MONITORING ||
        liveMetrics.state == MonitoringState.PAUSED ||
        liveMetrics.state == MonitoringState.INITIALIZING

    val statusColor = when (liveMetrics.state) {
        MonitoringState.MONITORING -> tokens.success
        MonitoringState.PAUSED, MonitoringState.PERMISSION_REQUIRED -> tokens.warning
        MonitoringState.ERROR -> tokens.error
        else -> tokens.textSecondary
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header Section
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.accent.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "FF Network Analyzer",
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "FF Network Analyzer",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = liveMetrics.state.label,
                                fontSize = 12.sp,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Open Settings",
                        tint = tokens.textSecondary
                    )
                }
            }
        }

        // Hero Glassmorphism Card
        item {
            FFGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = liveMetrics.state.label,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = selectedAppName.ifBlank { "No application selected" },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary
                            )
                            if (selectedPackage.isNotBlank()) {
                                Text(
                                    text = selectedPackage,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = tokens.textSecondary
                                )
                            }
                        }

                        FFSecondaryButton(
                            text = if (selectedPackage.isBlank()) "Select App" else "Change",
                            onClick = onOpenAppSelector
                        )
                    }

                    if (liveMetrics.errorMessage != null) {
                        Text(
                            text = liveMetrics.errorMessage,
                            fontSize = 12.sp,
                            color = tokens.error
                        )
                    }

                    HorizontalDivider(color = tokens.border)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!isActive) {
                            FFPrimaryButton(
                                text = "Start Monitoring",
                                onClick = onStartMonitoring,
                                enabled = selectedPackage.isNotBlank(),
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            FFSecondaryButton(
                                text = "Launch App",
                                onClick = onLaunchSelectedApp,
                                modifier = Modifier.weight(1f)
                            )
                            FFDangerButton(
                                text = "Stop Monitoring",
                                onClick = onStopMonitoring,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Statistics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatGridCard(
                        label = "Total Connections",
                        value = totalConnections.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatGridCard(
                        label = "Active Connections",
                        value = liveMetrics.activeConnectionsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatGridCard(
                        label = "Upload",
                        value = formatBytes(liveMetrics.totalUploadBytes),
                        modifier = Modifier.weight(1f)
                    )
                    StatGridCard(
                        label = "Download",
                        value = formatBytes(liveMetrics.totalDownloadBytes.takeIf { it > 0 } ?: totalBytes),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Activity Section
        item {
            FFSectionHeader(
                title = "Activity",
                subtitle = "Latest observed session metadata"
            )
        }

        item {
            val latestSession = sessions.firstOrNull()
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActivityRow(
                        label = "Latest Observed Domain",
                        value = liveMetrics.latestObservedDomain ?: "Awaiting DNS response"
                    )
                    HorizontalDivider(color = tokens.border)
                    ActivityRow(
                        label = "Recent Event",
                        value = liveMetrics.latestEventSummary ?: "No live packets captured"
                    )
                    HorizontalDivider(color = tokens.border)
                    ActivityRow(
                        label = "Last Session",
                        value = if (latestSession != null) {
                            "${latestSession.sessionName} · ${formatTimestamp(latestSession.startTime)}"
                        } else {
                            "No saved sessions yet"
                        }
                    )
                    if (latestSession != null) {
                        TextButton(onClick = { onOpenSession(latestSession.sessionId) }) {
                            Text("Open Recent Session", color = tokens.accent, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatGridCard(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = FFColors.tokens
    FFCard(modifier = modifier, contentPadding = 14.dp) {
        Text(text = label, fontSize = 12.sp, color = tokens.textSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = tokens.textPrimary
        )
    }
}

@Composable
private fun ActivityRow(label: String, value: String) {
    val tokens = FFColors.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = tokens.textSecondary)
        Text(
            text = value,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            color = tokens.textPrimary
        )
    }
}

private fun formatTimestamp(ms: Long): String {
    val sdf = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
    return sdf.format(Date(ms))
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
