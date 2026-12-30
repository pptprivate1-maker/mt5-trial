package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.ChecklistItem
import com.example.model.ConnectionSettings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTradingColors

@Composable
fun SetupScreen(
    settings: ConnectionSettings,
    checklist: List<ChecklistItem>,
    onToggleChecklist: (String) -> Unit,
    onUpdateSettings: (ConnectionSettings) -> Unit,
    onDisconnect: () -> Unit,
) {
    val semantic = LocalTradingColors.current
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    var startBal by remember(settings.rules.initialBalance) {
        mutableStateOf(settings.rules.initialBalance.toInt().toString())
    }
    var maxDd by remember(settings.rules.maxDrawdownPct) {
        mutableStateOf(settings.rules.maxDrawdownPct.toString().removeSuffix(".0"))
    }
    var dailyDd by remember(settings.rules.dailyDrawdownPct) {
        mutableStateOf(settings.rules.dailyDrawdownPct.toString().removeSuffix(".0"))
    }
    var dailyStart by remember(settings.rules.dailyStartEquity) {
        mutableStateOf(settings.rules.dailyStartEquity.toInt().toString())
    }

    val doneCount = checklist.count { it.checked }
    val progress = if (checklist.isNotEmpty()) doneCount.toFloat() / checklist.size else 0f
    val setupCmd = "cd mt5-backend && npm install && npm start"

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Setup & Risk Rules",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            // Prop Firm Rules Live Editor
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Prop Firm Drawdown Settings", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(10000, 25000, 50000, 100000, 200000).forEach { sz ->
                            FilterChip(
                                selected = startBal == sz.toString(),
                                onClick = {
                                    startBal = sz.toString()
                                    dailyStart = sz.toString()
                                },
                                label = { Text("$${sz / 1000}K", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            Triple("Standard 10/5", "10", "5"),
                            Triple("Strict 6/3", "6", "3"),
                            Triple("Aggressive 12/5", "12", "5"),
                        ).forEach { (title, m, d) ->
                            FilterChip(
                                selected = maxDd == m && dailyDd == d,
                                onClick = {
                                    maxDd = m
                                    dailyDd = d
                                },
                                label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startBal,
                            onValueChange = { startBal = it },
                            label = { Text("Initial Balance") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = dailyStart,
                            onValueChange = { dailyStart = it },
                            label = { Text("Daily Start Eq.") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxDd,
                            onValueChange = { maxDd = it },
                            label = { Text("Max DD %") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = dailyDd,
                            onValueChange = { dailyDd = it },
                            label = { Text("Daily DD %") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Text("Live Sync Interval", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1500L to "1.5s", 2500L to "2.5s", 4000L to "4s").forEach { (ms, label) ->
                            FilterChip(
                                selected = settings.pollIntervalMs == ms,
                                onClick = { onUpdateSettings(settings.copy(pollIntervalMs = ms)) },
                                label = { Text(label) },
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val init = startBal.toDoubleOrNull()?.coerceAtLeast(100.0) ?: settings.rules.initialBalance
                            val ds = dailyStart.toDoubleOrNull()?.coerceAtLeast(100.0) ?: init
                            onUpdateSettings(
                                settings.copy(
                                    rules = settings.rules.copy(
                                        initialBalance = init,
                                        dailyStartEquity = ds,
                                        maxDrawdownPct = maxDd.toDoubleOrNull()?.coerceIn(1.0, 50.0) ?: 10.0,
                                        dailyDrawdownPct = dailyDd.toDoubleOrNull()?.coerceIn(1.0, 25.0) ?: 5.0,
                                    )
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_rules_button"),
                    ) {
                        Text("Save Risk Rules")
                    }
                }
            }

            // Multi-Account EA Bridge & Backend Quick-Start Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Terminal, contentDescription = null, tint = semantic.accentCyan)
                            Text("Multi-Account MT5 EA Bridge", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(setupCmd))
                            copiedNotice = true
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy backend commands")
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .border(1.dp, semantic.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "cd mt5-backend && npm install && npm start",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.profit,
                        )
                    }
                    Text(
                        text = if (copiedNotice) "Commands copied to clipboard!"
                        else "For Prop Firms (Zero MetaApi fee): Start mt5-backend without METAAPI_TOKEN, drop mt5-ea/TradePulseBridge.mq5 into each MT5 terminal's MQL5/Experts folder, allow WebRequest URL in MT5 Options, and connect using EA Bridge mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (copiedNotice) semantic.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Distributed Scale & IP Isolation Reality Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Scaling & IP Isolation Guide", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "• 1 free VPS (~1–2 GB RAM) only runs ~4–8 MT5 terminals. For 100–1,000+ accounts, run MT5 terminals distributed on each client's own PC/VPS (each keeps its own unique home/VPS IP) and point all EAs to this single relay server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "• If hosting multiple terminals on one VPS, set a dedicated static SOCKS5 proxy inside each MT5 terminal (Tools -> Options -> Server -> Enable proxy server). Never use free/public proxies on prop firm accounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Go-Live Checklist
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("MT5 Go-Live Checklist", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "$doneCount / ${checklist.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.accentCyan,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = semantic.profit,
                    )

                    checklist.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleChecklist(item.id) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = if (item.checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (item.checked) "Completed" else "Incomplete",
                                tint = if (item.checked) semantic.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Security Reminder + Disconnect
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = semantic.accentCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Never store trading passwords or embed METAAPI_TOKEN in the mobile app. Use investor password only if you want read-only monitoring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedButton(
                onClick = onDisconnect,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text("Switch Account / Disconnect", color = semantic.loss)
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}
