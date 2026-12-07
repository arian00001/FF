package com.ffanalyzer.ui.monitor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ffanalyzer.data.LiveTrafficMetrics
import com.ffanalyzer.data.MonitoringState
import com.ffanalyzer.database.BookmarkEntity
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.ui.ConnectionFilter
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.components.FFDangerButton
import com.ffanalyzer.ui.components.FFGlassCard
import com.ffanalyzer.ui.components.FFPrimaryButton
import com.ffanalyzer.ui.components.FFSecondaryButton
import com.ffanalyzer.ui.explorer.ConnectionDetailSheet
import com.ffanalyzer.ui.theme.FFColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BOOKMARK_PRESETS = listOf(
    "App opened",
    "Profile opened",
    "Bio edited",
    "Match started",
    "Settings opened"
)

@Composable
fun MonitorScreen(
    liveMetrics: LiveTrafficMetrics,
    connections: List<ConnectionEntity>,
    bookmarks: List<BookmarkEntity>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onAddBookmark: (String) -> Unit
) {
    val tokens = FFColors.tokens
    var selectedFilter by remember { mutableStateOf(ConnectionFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var bookmarkInput by remember { mutableStateOf("") }
    var selectedDetail by remember { mutableStateOf<ConnectionEntity?>(null) }

    // Rolling throughput history (up to 30 seconds)
    val throughputHistory = remember { mutableStateListOf<Float>() }
    LaunchedEffect(liveMetrics.downloadSpeedBytesPerSec, liveMetrics.uploadSpeedBytesPerSec) {
        val totalRate = (liveMetrics.downloadSpeedBytesPerSec + liveMetrics.uploadSpeedBytesPerSec).toFloat()
        throughputHistory.add(totalRate)
        if (throughputHistory.size > 30) {
            throughputHistory.removeAt(0)
        }
    }

    val filteredConnections = remember(connections, selectedFilter, searchQuery) {
        connections.filter { conn ->
            val matchesFilter = when (selectedFilter) {
                ConnectionFilter.ALL -> true
                ConnectionFilter.TCP -> conn.protocol == "TCP"
                ConnectionFilter.UDP -> conn.protocol == "UDP"
                ConnectionFilter.DNS -> conn.protocol == "DNS"
                ConnectionFilter.NEW -> !conn.isRepeated
                ConnectionFilter.REPEATED -> conn.isRepeated
                ConnectionFilter.WATCHLIST -> false
                ConnectionFilter.UNKNOWN_ATTRIBUTION -> conn.attribution != "selected_app"
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                conn.destinationIp.contains(q, ignoreCase = true) ||
                (conn.domain?.contains(q, ignoreCase = true) == true) ||
                conn.destinationPort.toString().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FFGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = liveMetrics.selectedAppName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${liveMetrics.state.label} · ↑${formatCompact(liveMetrics.uploadSpeedBytesPerSec)}/s · ↓${formatCompact(liveMetrics.downloadSpeedBytesPerSec)}/s",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = tokens.textSecondary
                        )
                    }
                    Text(
                        text = "${liveMetrics.activeConnectionsCount} active",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.accent
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TCP: ${liveMetrics.tcpCount}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.accent)
                    Text("UDP: ${liveMetrics.udpCount}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.success)
                    Text("DNS: ${liveMetrics.dnsCount}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.warning)
                }

                // Live activity sparkline
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    if (throughputHistory.size >= 2) {
                        val maxVal = (throughputHistory.maxOrNull() ?: 1f).coerceAtLeast(1024f)
                        val stepX = size.width / (throughputHistory.size - 1).coerceAtLeast(1)
                        val path = Path()
                        throughputHistory.forEachIndexed { idx, value ->
                            val x = idx * stepX
                            val y = size.height - ((value / maxVal) * (size.height - 6f)) - 3f
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = tokens.accent,
                            style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                        )
                    } else {
                        drawLine(
                            color = tokens.border,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2f
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FFSecondaryButton(
                        text = if (liveMetrics.state == MonitoringState.PAUSED) "Resume" else "Pause",
                        onClick = if (liveMetrics.state == MonitoringState.PAUSED) onResume else onPause,
                        enabled = liveMetrics.state == MonitoringState.MONITORING || liveMetrics.state == MonitoringState.PAUSED,
                        modifier = Modifier.weight(1f)
                    )
                    FFDangerButton(
                        text = "Stop",
                        onClick = onStop,
                        enabled = liveMetrics.state == MonitoringState.MONITORING || liveMetrics.state == MonitoringState.PAUSED,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Smart Event Correlation Quick-Presets & Custom Bookmark
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BOOKMARK_PRESETS.forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onAddBookmark(preset) },
                    label = { Text("+ $preset", fontSize = 11.sp) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = bookmarkInput,
                onValueChange = { bookmarkInput = it },
                placeholder = { Text("Custom action bookmark...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FFPrimaryButton(
                text = "Mark",
                onClick = {
                    if (bookmarkInput.isNotBlank()) {
                        onAddBookmark(bookmarkInput)
                        bookmarkInput = ""
                    }
                }
            )
        }

        // Search & Protocol Filter
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Filter IP, domain, or port...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                ConnectionFilter.ALL,
                ConnectionFilter.TCP,
                ConnectionFilter.UDP,
                ConnectionFilter.DNS,
                ConnectionFilter.NEW,
                ConnectionFilter.REPEATED
            ).forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label, fontSize = 12.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredConnections, key = { it.id }) { conn ->
                FFCard(
                    onClick = { selectedDetail = conn },
                    contentPadding = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${conn.destinationIp}:${conn.destinationPort}",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "${conn.protocol} · ${conn.connectionState}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = tokens.accent
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = conn.domain ?: "IP-only connection (TLS encrypted)",
                        fontSize = 12.sp,
                        color = if (conn.domain != null) tokens.textPrimary else tokens.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTime(conn.timestamp),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = tokens.textMuted
                        )
                        Text(
                            text = "↑${formatCompact(conn.uploadBytes)} ↓${formatCompact(conn.downloadBytes)}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = tokens.textSecondary
                        )
                    }
                }
            }
        }
    }

    selectedDetail?.let { detail ->
        ConnectionDetailSheet(
            connection = detail,
            isWatchedDomain = false,
            isFavoriteIp = false,
            onToggleWatchDomain = {},
            onToggleFavoriteIp = {},
            onDismiss = { selectedDetail = null }
        )
    }
}

private fun formatTime(ms: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
}

private fun formatCompact(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1fKB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2fMB", mb)
}
