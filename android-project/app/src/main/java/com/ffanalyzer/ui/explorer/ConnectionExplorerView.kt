package com.ffanalyzer.ui.explorer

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.ffanalyzer.database.BookmarkEntity
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.DnsEntity
import com.ffanalyzer.database.HttpMetadataEntity
import com.ffanalyzer.database.WatchlistEntity
import com.ffanalyzer.ui.ConnectionFilter
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.components.FFSecondaryButton
import com.ffanalyzer.ui.theme.FFColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExplorerCategory(val label: String) {
    CONNECTIONS("Connections"),
    DNS("DNS Records"),
    HTTP("HTTP Metadata")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EndpointExplorerScreen(
    connections: List<ConnectionEntity>,
    dnsRecords: List<DnsEntity>,
    httpMetadata: List<HttpMetadataEntity>,
    bookmarks: List<BookmarkEntity>,
    watchlist: List<WatchlistEntity>,
    onToggleWatchlist: (String, String) -> Unit
) {
    val tokens = FFColors.tokens
    var category by remember { mutableStateOf(ExplorerCategory.CONNECTIONS) }
    var selectedFilter by remember { mutableStateOf(ConnectionFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedConnection by remember { mutableStateOf<ConnectionEntity?>(null) }
    var selectedBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }

    val watchedDomains = remember(watchlist) {
        watchlist.filter { it.itemType == "DOMAIN" }.map { it.value }.toSet()
    }
    val favoriteIps = remember(watchlist) {
        watchlist.filter { it.itemType == "IP" }.map { it.value }.toSet()
    }

    val filteredConnections = remember(connections, selectedFilter, searchQuery, watchedDomains, favoriteIps) {
        connections.filter { conn ->
            val matchesFilter = when (selectedFilter) {
                ConnectionFilter.ALL -> true
                ConnectionFilter.TCP -> conn.protocol == "TCP"
                ConnectionFilter.UDP -> conn.protocol == "UDP"
                ConnectionFilter.DNS -> conn.protocol == "DNS"
                ConnectionFilter.NEW -> !conn.isRepeated
                ConnectionFilter.REPEATED -> conn.isRepeated
                ConnectionFilter.WATCHLIST ->
                    favoriteIps.contains(conn.destinationIp) ||
                        (conn.domain != null && watchedDomains.contains(conn.domain))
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
        Text(
            text = "Endpoint Intelligence",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ExplorerCategory.entries.forEachIndexed { idx, item ->
                SegmentedButton(
                    selected = category == item,
                    onClick = { category = item },
                    shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(
                        index = idx,
                        count = ExplorerCategory.entries.size
                    ),
                    label = { Text(item.label, fontSize = 12.sp) }
                )
            }
        }

        // Smart Event Correlation Strip
        if (bookmarks.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bookmarks.forEach { bm ->
                    FilterChip(
                        selected = selectedBookmark?.id == bm.id,
                        onClick = {
                            selectedBookmark = if (selectedBookmark?.id == bm.id) null else bm
                        },
                        label = { Text("${formatTime(bm.timestamp)} · ${bm.label}", fontSize = 11.sp) }
                    )
                }
            }
        }

        selectedBookmark?.let { bm ->
            val before = connections.filter { it.timestamp in (bm.timestamp - 15_000L)..<bm.timestamp }
            val after = connections.filter { it.timestamp in bm.timestamp..(bm.timestamp + 15_000L) }
            val newDomains = after.mapNotNull { it.domain }.toSet() - before.mapNotNull { it.domain }.toSet()
            val newIps = after.map { it.destinationIp }.toSet() - before.map { it.destinationIp }.toSet()

            FFCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                Text(
                    text = "Time-Correlated Window (±15s around ${bm.label})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent
                )
                Text(
                    text = "Correlational observation only — not a confirmed API trigger.",
                    fontSize = 11.sp,
                    color = tokens.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Before: ${before.size} flows · After: ${after.size} flows · New domains: ${newDomains.size} · New IPs: ${newIps.size}",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = tokens.textPrimary
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Smart search IP, domain, port, or path...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        when (category) {
            ExplorerCategory.CONNECTIONS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConnectionFilter.entries.forEach { filter ->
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
                        val isStarredIp = favoriteIps.contains(conn.destinationIp)
                        FFCard(
                            onClick = { selectedConnection = conn },
                            contentPadding = 12.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${conn.destinationIp}:${conn.destinationPort}${if (isStarredIp) " ★" else ""}",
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
                            Text(
                                text = conn.domain ?: "No DNS name (TLS encrypted payload)",
                                fontSize = 12.sp,
                                color = if (conn.domain != null) tokens.textPrimary else tokens.textSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${formatTime(conn.timestamp)} · ${conn.attribution}",
                                    fontSize = 11.sp,
                                    color = tokens.textSecondary
                                )
                                Text(
                                    text = "↑${conn.uploadBytes}B ↓${conn.downloadBytes}B",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            ExplorerCategory.DNS -> {
                val filteredDns = dnsRecords.filter {
                    searchQuery.isBlank() ||
                        it.queryDomain.contains(searchQuery, ignoreCase = true) ||
                        it.resolvedIp.contains(searchQuery, ignoreCase = true)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredDns, key = { it.id }) { dns ->
                        val watched = watchedDomains.contains(dns.queryDomain)
                        FFCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dns.queryDomain,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onToggleWatchlist("DOMAIN", dns.queryDomain) }) {
                                    Text(if (watched) "Watching" else "Watch", fontSize = 11.sp)
                                }
                            }
                            Text(
                                text = "${dns.recordType} → ${dns.resolvedIp.ifBlank { "No answer" }} · ${dns.responseStatus} · TTL ${dns.ttlSeconds}s",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }

            ExplorerCategory.HTTP -> {
                if (httpMetadata.isEmpty()) {
                    FFCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No cleartext HTTP metadata observed",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "HTTPS/TLS traffic stays encrypted and is never fabricated into fake HTTP endpoints. HTTP method, path, and status appear here only when cleartext HTTP traffic is observed in a user-controlled test environment.",
                            fontSize = 12.sp,
                            color = tokens.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(httpMetadata, key = { it.id }) { item ->
                            FFCard(contentPadding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "${item.method} ${item.path}",
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.accent
                                )
                                Text(
                                    text = item.url,
                                    fontSize = 12.sp,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Status: ${item.statusCode ?: "Pending"} · ${item.contentType ?: "Unknown type"}",
                                    fontSize = 11.sp,
                                    color = tokens.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedConnection?.let { detail ->
        ConnectionDetailSheet(
            connection = detail,
            isWatchedDomain = detail.domain != null && watchedDomains.contains(detail.domain),
            isFavoriteIp = favoriteIps.contains(detail.destinationIp),
            onToggleWatchDomain = {
                detail.domain?.let { onToggleWatchlist("DOMAIN", it) }
            },
            onToggleFavoriteIp = {
                onToggleWatchlist("IP", detail.destinationIp)
            },
            onDismiss = { selectedConnection = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionDetailSheet(
    connection: ConnectionEntity,
    isWatchedDomain: Boolean,
    isFavoriteIp: Boolean,
    onToggleWatchDomain: () -> Unit,
    onToggleFavoriteIp: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = FFColors.tokens
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.backgroundSecondary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${connection.destinationIp}:${connection.destinationPort}",
                fontSize = 18.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )

            DetailSectionTitle("Overview")
            DetailRow("Destination IP", connection.destinationIp)
            DetailRow("Port / Protocol", "${connection.destinationPort} / ${connection.protocol}")
            DetailRow("Attribution", "${connection.attribution} (${connection.attributionSource})")

            HorizontalDivider(color = tokens.border)
            DetailSectionTitle("Timing")
            DetailRow("First Observed", formatTimeMs(connection.timestamp))
            DetailRow("Last Observed", formatTimeMs(connection.lastSeenTimestamp))
            DetailRow("Duration", "${(connection.lastSeenTimestamp - connection.timestamp).coerceAtLeast(0L)} ms")

            HorizontalDivider(color = tokens.border)
            DetailSectionTitle("Traffic")
            DetailRow("Upload / Download", "${connection.uploadBytes} B / ${connection.downloadBytes} B")
            DetailRow("Packets", connection.packetCount.toString())

            HorizontalDivider(color = tokens.border)
            DetailSectionTitle("DNS & Classification")
            DetailRow("Confirmed Metadata", "L3/L4 header (${connection.captureEventId})")
            DetailRow(
                "Inferred Association",
                if (connection.domain != null) "${connection.domain} (${connection.dnsConfidence})" else "None"
            )
            DetailRow(
                "DNS Timestamp",
                connection.dnsTimestamp?.let { formatTimeMs(it) } ?: "Unavailable"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FFSecondaryButton(
                    text = if (isFavoriteIp) "Unfavorite IP" else "Favorite IP",
                    onClick = onToggleFavoriteIp,
                    modifier = Modifier.weight(1f)
                )
                if (connection.domain != null) {
                    FFSecondaryButton(
                        text = if (isWatchedDomain) "Unwatch Domain" else "Watch Domain",
                        onClick = onToggleWatchDomain,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DetailSectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = FFColors.tokens.accent
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    val tokens = FFColors.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = tokens.textSecondary)
        Text(
            text = value,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = tokens.textPrimary
        )
    }
}

private fun formatTime(ms: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))
}

private fun formatTimeMs(ms: Long): String {
    return SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(ms))
}
