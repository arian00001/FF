package com.ffanalyzer.ui.selector

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.ffanalyzer.data.InstalledAppInfo
import com.ffanalyzer.ui.components.FFCard
import com.ffanalyzer.ui.theme.FFColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSelectorSheet(
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    selectedPackage: String,
    onSelectApp: (InstalledAppInfo) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = FFColors.tokens
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.backgroundSecondary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Select Target Application",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary
                )
                TextButton(onClick = onRefresh) {
                    Text("Refresh", color = tokens.accent)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search Free Fire or package name...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (!isLoading && apps.none { it.isKnownFreeFireVariant }) {
                Text(
                    text = "Free Fire not found. Please install the game first.",
                    fontSize = 12.sp,
                    color = tokens.textSecondary
                )
            }

            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(24.dp),
                    color = tokens.accent
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isSelected = app.packageName == selectedPackage
                        FFCard(
                            onClick = {
                                onSelectApp(app)
                                onDismiss()
                            },
                            contentPadding = 12.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val iconBitmap = remember(app.packageName) {
                                    app.icon?.toBitmap()?.asImageBitmap()
                                }
                                if (iconBitmap != null) {
                                    Image(
                                        bitmap = iconBitmap,
                                        contentDescription = app.appName,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 10.dp)
                                ) {
                                    Text(
                                        text = app.appName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) tokens.accent else tokens.textPrimary
                                    )
                                    Text(
                                        text = "${app.packageName} · v${app.versionName} · UID ${app.uid}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = tokens.textSecondary
                                    )
                                }
                                if (app.isKnownFreeFireVariant) {
                                    Text(
                                        text = "FF Variant",
                                        fontSize = 11.sp,
                                        color = tokens.success,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
