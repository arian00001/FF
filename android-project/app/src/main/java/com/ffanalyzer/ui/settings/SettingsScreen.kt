package com.ffanalyzer.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import com.ffanalyzer.BuildConfig
import com.ffanalyzer.data.AnalyzerSettings
import com.ffanalyzer.data.CaptureDiagnostics
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.components.FFDangerButton
import com.ffanalyzer.ui.components.FFSecondaryButton
import com.ffanalyzer.ui.theme.FFColors
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AnalyzerSettings,
    diagnostics: CaptureDiagnostics,
    hasOverlayPermission: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onScaleChange: (Float) -> Unit,
    onToggleAutoSave: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onChangeExportFormat: (String) -> Unit,
    onClearHistory: () -> Unit,
    onExportTermux: () -> Unit
) {
    val tokens = FFColors.tokens
    var showDiagnostics by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Settings",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Dark Mode (Optional)", fontSize = 14.sp, color = tokens.textPrimary)
                            Text("White Minimalism is enabled by default", fontSize = 12.sp, color = tokens.textSecondary)
                        }
                        Switch(
                            checked = settings.darkThemeEnabled,
                            onCheckedChange = onToggleDarkTheme
                        )
                    }
                }
            }
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Floating Overlay HUD", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Overlay During Capture", fontSize = 14.sp, color = tokens.textPrimary)
                        Switch(
                            checked = settings.overlayEnabled,
                            onCheckedChange = onToggleOverlay
                        )
                    }

                    if (!hasOverlayPermission) {
                        FFSecondaryButton(
                            text = "Grant Overlay Permission",
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Column {
                        Text(
                            text = "Overlay Opacity (${(settings.overlayOpacity * 100).toInt()}%)",
                            fontSize = 12.sp,
                            color = tokens.textSecondary
                        )
                        Slider(
                            value = settings.overlayOpacity,
                            onValueChange = onOpacityChange,
                            valueRange = 0.35f..1.0f
                        )
                    }

                    Column {
                        Text(
                            text = "Overlay Scale (${String.format(Locale.US, "%.2fx", settings.overlayScale)})",
                            fontSize = 12.sp,
                            color = tokens.textSecondary
                        )
                        Slider(
                            value = settings.overlayScale,
                            onValueChange = onScaleChange,
                            valueRange = 0.75f..1.35f
                        )
                    }
                }
            }
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Engine Diagnostics & Storage", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)

                    FFSecondaryButton(
                        text = "View Capture Diagnostics",
                        onClick = { showDiagnostics = true },
                        modifier = Modifier.fillMaxWidth()
                    )

                    FFSecondaryButton(
                        text = "Export Termux Bundle (JSON + HAR)",
                        onClick = onExportTermux,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-save Sessions Locally", fontSize = 14.sp, color = tokens.textPrimary)
                        Switch(
                            checked = settings.autoSaveSessions,
                            onCheckedChange = onToggleAutoSave
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Monitoring Notifications", fontSize = 14.sp, color = tokens.textPrimary)
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = onToggleNotifications
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Default Export Format", fontSize = 14.sp, color = tokens.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onChangeExportFormat("JSON") }) {
                                Text(
                                    "JSON",
                                    color = if (settings.defaultExportFormat == "JSON") tokens.accent else tokens.textSecondary
                                )
                            }
                            TextButton(onClick = { onChangeExportFormat("CSV") }) {
                                Text(
                                    "CSV",
                                    color = if (settings.defaultExportFormat == "CSV") tokens.accent else tokens.textSecondary
                                )
                            }
                        }
                    }

                    FFDangerButton(
                        text = "Clear Local Session History",
                        onClick = onClearHistory,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            FFCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Privacy & Technical Boundary", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.textPrimary)
                    Text(
                        text = "All captured metadata remains strictly local in Room SQLite. HTTPS/TLS payloads stay encrypted; no certificate pinning bypass or credential collection is performed.",
                        fontSize = 12.sp,
                        color = tokens.textSecondary
                    )
                    Text(
                        text = "FF Network Analyzer v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = tokens.textMuted
                    )
                }
            }
        }
    }

    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            containerColor = tokens.backgroundSecondary,
            title = { Text("Capture Health & Diagnostics") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DiagRow("VPN Status", diagnostics.vpnStatus.label)
                    DiagRow("Total Packets", diagnostics.packetCount.toString())
                    DiagRow("Parsed Packets", diagnostics.parsedPacketCount.toString())
                    DiagRow("Unsupported", diagnostics.unsupportedPacketCount.toString())
                    DiagRow("Fragmented", diagnostics.fragmentedPacketCount.toString())
                    DiagRow("DNS Events", diagnostics.dnsEventCount.toString())
                    DiagRow("Dropped Packets", diagnostics.droppedPacketCount.toString())
                    DiagRow("Duplicates Prevented", diagnostics.duplicateEventsPrevented.toString())
                    HorizontalDivider(color = tokens.border)
                    Text(
                        text = if (diagnostics.recentParsingErrors.isEmpty()) {
                            "No parsing errors logged."
                        } else {
                            "Recent error: ${diagnostics.recentParsingErrors.first()}"
                        },
                        fontSize = 12.sp,
                        color = tokens.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnostics = false }) {
                    Text("Close", color = tokens.accent)
                }
            }
        )
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    val tokens = FFColors.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = tokens.textSecondary)
        Text(text = value, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = tokens.textPrimary)
    }
}
