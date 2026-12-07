package com.ffanalyzer.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ffanalyzer.database.ConnectionEntity
import com.ffanalyzer.database.SessionEntity
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.theme.FFColors

@Composable
fun AnalyticsScreen(
    session: SessionEntity?,
    connections: List<ConnectionEntity>
) {
    val tokens = FFColors.tokens
    val tcpCount = connections.count { it.protocol == "TCP" }
    val udpCount = connections.count { it.protocol == "UDP" || it.protocol == "DNS" }
    val totalUp = connections.sumOf { it.uploadBytes }
    val totalDown = connections.sumOf { it.downloadBytes }

    val topDomains = connections
        .mapNotNull { it.domain }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(6)

    val topIps = connections
        .groupingBy { it.destinationIp }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(6)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = session?.sessionName ?: "No session selected",
                fontSize = 14.sp,
                color = tokens.textSecondary
            )
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Text("TCP vs UDP Distribution", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)
                Spacer(modifier = Modifier.height(10.dp))
                val total = (tcpCount + udpCount).coerceAtLeast(1)
                val tcpRatio = tcpCount.toFloat() / total.toFloat()

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                ) {
                    drawRect(
                        color = tokens.accent,
                        topLeft = Offset.Zero,
                        size = Size(size.width * tcpRatio, size.height)
                    )
                    drawRect(
                        color = tokens.success,
                        topLeft = Offset(size.width * tcpRatio, 0f),
                        size = Size(size.width * (1f - tcpRatio), size.height)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TCP: $tcpCount", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.accent)
                    Text("UDP/DNS: $udpCount", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.success)
                }
            }
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Text("Traffic Volume", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Upload: $totalUp B", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = tokens.warning)
                    Text("Download: $totalDown B", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = tokens.success)
                }
            }
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Text("Observed Domain Frequency", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                if (topDomains.isEmpty()) {
                    Text("No DNS domains observed in this session.", fontSize = 12.sp, color = tokens.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        topDomains.forEach { (domain, count) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(domain, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.textPrimary)
                                Text("$count", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.success)
                            }
                        }
                    }
                }
            }
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Text("Top Destination IPs", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                if (topIps.isEmpty()) {
                    Text("No destination IPs recorded.", fontSize = 12.sp, color = tokens.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        topIps.forEach { (ip, count) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ip, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.textPrimary)
                                Text("$count", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.accent)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
