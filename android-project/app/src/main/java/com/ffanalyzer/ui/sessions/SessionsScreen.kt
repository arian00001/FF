package com.ffanalyzer.ui.sessions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.SessionEntity
import com.ffanalyzer.ui.analytics.AnalyticsScreen
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.components.FFGlassCard
import com.ffanalyzer.ui.components.FFPrimaryButton
import com.ffanalyzer.ui.theme.FFColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class HistoryDateFilter(val label: String) {
    ALL("All Dates"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("Previous 7 Days"),
    OLDER("Older")
}

@Composable
fun SessionsScreen(
    sessions: List<SessionEntity>,
    inspectedSession: SessionEntity?,
    inspectedConnections: List<ConnectionEntity>,
    onInspectSession: (String) -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onExportJson: (SessionEntity) -> Unit,
    onExportCsv: (SessionEntity) -> Unit
) {
    val tokens = FFColors.tokens
    var showAnalytics by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(HistoryDateFilter.ALL) }
    var selectedAppFilter by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<SessionEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var compareIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val distinctApps = remember(sessions) {
        sessions.map { it.appName }.distinct()
    }

    val groupedSessions = remember(sessions, searchQuery, dateFilter, selectedAppFilter) {
        val q = searchQuery.trim()
        val filtered = sessions.filter { s ->
            val matchesQuery = q.isEmpty() ||
                s.sessionName.contains(q, ignoreCase = true) ||
                s.appName.contains(q, ignoreCase = true) ||
                s.packageName.contains(q, ignoreCase = true)
            val matchesApp = selectedAppFilter == null || s.appName == selectedAppFilter
            val bucket = resolveDateBucket(s.startTime)
            val matchesDate = dateFilter == HistoryDateFilter.ALL || bucket == dateFilter
            matchesQuery && matchesApp && matchesDate
        }.sortedByDescending { it.startTime }

        filtered.groupBy { resolveDateBucket(it.startTime) }
    }

    if (showAnalytics) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Analytics Overview", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                TextButton(onClick = { showAnalytics = false }) {
                    Text("Back to History", color = tokens.accent)
                }
            }
            AnalyticsScreen(
                session = inspectedSession ?: sessions.firstOrNull(),
                connections = inspectedConnections
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Session History (${sessions.size})",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            TextButton(onClick = { showAnalytics = true }) {
                Text("Analytics", color = tokens.accent, fontWeight = FontWeight.SemiBold)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search sessions or package name...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HistoryDateFilter.entries.forEach { df ->
                FilterChip(
                    selected = dateFilter == df,
                    onClick = { dateFilter = df },
                    label = { Text(df.label, fontSize = 11.sp) }
                )
            }
            distinctApps.forEach { appName ->
                FilterChip(
                    selected = selectedAppFilter == appName,
                    onClick = {
                        selectedAppFilter = if (selectedAppFilter == appName) null else appName
                    },
                    label = { Text(appName, fontSize = 11.sp) }
                )
            }
        }

        if (compareIds.size == 2) {
            val s1 = sessions.find { it.sessionId == compareIds[0] }
            val s2 = sessions.find { it.sessionId == compareIds[1] }
            if (s1 != null && s2 != null) {
                FFGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Session Comparison", fontWeight = FontWeight.SemiBold, color = tokens.accent)
                        TextButton(onClick = { compareIds = emptyList() }) {
                            Text("Clear", color = tokens.textSecondary)
                        }
                    }
                    Text(
                        text = "${s1.sessionName}: ${s1.totalConnections} conns · ${s1.totalUploadBytes + s1.totalDownloadBytes} B",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "${s2.sessionName}: ${s2.totalConnections} conns · ${s2.totalUploadBytes + s2.totalDownloadBytes} B",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = tokens.textPrimary
                    )
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                HistoryDateFilter.TODAY,
                HistoryDateFilter.YESTERDAY,
                HistoryDateFilter.LAST_7_DAYS,
                HistoryDateFilter.OLDER
            ).forEach { bucket ->
                val bucketSessions = groupedSessions[bucket].orEmpty()
                if (bucketSessions.isNotEmpty()) {
                    item(key = "header_${bucket.name}") {
                        Text(
                            text = bucket.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(bucketSessions, key = { it.sessionId }) { session ->
                        val isMarkedForCompare = compareIds.contains(session.sessionId)
                        FFCard(
                            onClick = { onInspectSession(session.sessionId) },
                            contentPadding = 14.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.sessionName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "${session.appName} · ${formatDuration(session.startTime, session.endTime)}",
                                        fontSize = 12.sp,
                                        color = tokens.textSecondary
                                    )
                                    Text(
                                        text = formatDateTime(session.startTime),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = tokens.textMuted
                                    )
                                }
                                Text(
                                    text = "${session.totalConnections} conns",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = tokens.accent
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(onClick = { onExportJson(session) }) {
                                    Text("JSON", fontSize = 12.sp, color = tokens.accent)
                                }
                                TextButton(onClick = { onExportCsv(session) }) {
                                    Text("CSV", fontSize = 12.sp, color = tokens.accent)
                                }
                                TextButton(onClick = {
                                    renameTarget = session
                                    renameText = session.sessionName
                                }) {
                                    Text("Rename", fontSize = 12.sp, color = tokens.textPrimary)
                                }
                                TextButton(onClick = {
                                    compareIds = if (isMarkedForCompare) {
                                        compareIds - session.sessionId
                                    } else {
                                        (compareIds + session.sessionId).takeLast(2)
                                    }
                                }) {
                                    Text(
                                        text = if (isMarkedForCompare) "Comparing" else "Compare",
                                        fontSize = 12.sp,
                                        color = tokens.success
                                    )
                                }
                                TextButton(onClick = { onDeleteSession(session.sessionId) }) {
                                    Text("Delete", fontSize = 12.sp, color = tokens.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = tokens.backgroundSecondary,
            title = { Text("Rename Session") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                FFPrimaryButton(
                    text = "Save",
                    onClick = {
                        onRenameSession(target.sessionId, renameText)
                        renameTarget = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun resolveDateBucket(epochMs: Long): HistoryDateFilter {
    val startOfToday = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val dayMs = 86_400_000L
    return when {
        epochMs >= startOfToday -> HistoryDateFilter.TODAY
        epochMs >= startOfToday - dayMs -> HistoryDateFilter.YESTERDAY
        epochMs >= startOfToday - (7 * dayMs) -> HistoryDateFilter.LAST_7_DAYS
        else -> HistoryDateFilter.OLDER
    }
}

private fun formatDuration(startMs: Long, endMs: Long?): String {
    if (endMs == null || endMs < startMs) return "Active"
    val sec = (endMs - startMs) / 1000
    val min = sec / 60
    return if (min > 0) "${min}m ${sec % 60}s" else "${sec}s"
}

private fun formatDateTime(ms: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
}
