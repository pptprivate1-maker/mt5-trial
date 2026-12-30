package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.ClosedTrade
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.formatMoney
import com.example.model.formatPrice
import com.example.model.symbolSpecFor
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.TabularNumStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PositionsScreen(
    positions: List<Position>,
    closedTrades: List<ClosedTrade>,
    currency: String,
    onClosePosition: (String) -> Unit,
    onCloseAll: () -> Unit,
    onModifySlTp: (String, Double?, Double?) -> Unit,
    onOpenChart: (String) -> Unit,
) {
    val semantic = LocalTradingColors.current
    var section by remember { mutableIntStateOf(0) } // 0 = Open, 1 = History
    var sideFilter by remember { mutableStateOf<OrderSide?>(null) }
    var editingPosition by remember { mutableStateOf<Position?>(null) }
    var showCloseAllConfirm by remember { mutableStateOf(false) }

    val filtered = remember(positions, sideFilter) {
        if (sideFilter == null) positions else positions.filter { it.side == sideFilter }
    }
    val totalFloating = remember(positions) { positions.sumOf { it.profit } }
    val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Positions & History",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Floating P/L: ${formatMoney(totalFloating, currency, showSign = true)}",
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                            color = if (totalFloating >= 0.0) semantic.profit else semantic.loss,
                        )
                    }
                    if (positions.isNotEmpty() && section == 0) {
                        OutlinedButton(
                            onClick = { showCloseAllConfirm = true },
                            modifier = Modifier.testTag("close_all_button"),
                        ) {
                            Text("Close All", color = semantic.loss)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = section == 0,
                        onClick = { section = 0 },
                        label = { Text("Open (${positions.size})") },
                        leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    FilterChip(
                        selected = section == 1,
                        onClick = { section = 1 },
                        label = { Text("History (${closedTrades.size})") },
                        leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }

            if (section == 0) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = sideFilter == null, onClick = { sideFilter = null }, label = { Text("All") })
                        FilterChip(selected = sideFilter == OrderSide.BUY, onClick = { sideFilter = OrderSide.BUY }, label = { Text("BUY") })
                        FilterChip(selected = sideFilter == OrderSide.SELL, onClick = { sideFilter = OrderSide.SELL }, label = { Text("SELL") })
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                                Text("No open positions", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Open a BUY or SELL order from the Trade tab to track live P/L here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { pos ->
                        val spec = symbolSpecFor(pos.symbol)
                        val sideColor = if (pos.side == OrderSide.BUY) semantic.profit else semantic.loss
                        val profitColor = if (pos.profit >= 0.0) semantic.profit else semantic.loss

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp))
                                .testTag("position_card_${pos.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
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
                                        Text(pos.symbol, style = MaterialTheme.typography.titleMedium)
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = sideColor.copy(alpha = 0.18f),
                                        ) {
                                            Text(
                                                text = "${pos.side.label} ${String.format(Locale.US, "%.2f", pos.volume)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sideColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatMoney(pos.profit, currency, showSign = true),
                                        style = MaterialTheme.typography.titleMedium.merge(TabularNumStyle),
                                        color = profitColor,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${formatPrice(pos.openPrice, spec.digits)} → ${formatPrice(pos.currentPrice, spec.digits)}",
                                        style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "SL ${pos.sl?.let { formatPrice(it, spec.digits) } ?: "—"}  TP ${pos.tp?.let { formatPrice(it, spec.digits) } ?: "—"}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(onClick = { onOpenChart(pos.symbol) }) {
                                        Icon(Icons.Default.CandlestickChart, contentDescription = "View chart for ${pos.symbol}")
                                    }
                                    IconButton(onClick = { editingPosition = pos }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit SL and TP")
                                    }
                                    if (pos.profit > 0.0 && pos.sl != pos.openPrice) {
                                        OutlinedButton(
                                            onClick = { onModifySlTp(pos.id, pos.openPrice, pos.tp) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text("BE", style = MaterialTheme.typography.labelSmall, color = semantic.profit)
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Button(
                                        onClick = { onClosePosition(pos.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = semantic.loss),
                                        modifier = Modifier.testTag("close_pos_${pos.id}"),
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Close", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (closedTrades.isEmpty()) {
                    item {
                        Text(
                            text = "No closed trades recorded yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    items(closedTrades, key = { it.id }) { trade ->
                        val spec = symbolSpecFor(trade.symbol)
                        val pnlCol = if (trade.profit >= 0.0) semantic.profit else semantic.loss
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp)),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${trade.symbol} • ${trade.side.label} ${trade.volume}",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "${formatPrice(trade.openPrice, spec.digits)} → ${formatPrice(trade.closePrice, spec.digits)} • ${timeFmt.format(Date(trade.closeTimeMs))}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatMoney(trade.profit, currency, showSign = true),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumStyle),
                                    color = pnlCol,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    editingPosition?.let { pos ->
        val editSpec = symbolSpecFor(pos.symbol)
        var slInput by remember(pos.id) { mutableStateOf(pos.sl?.let { formatPrice(it, editSpec.digits) }.orEmpty()) }
        var tpInput by remember(pos.id) { mutableStateOf(pos.tp?.let { formatPrice(it, editSpec.digits) }.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingPosition = null },
            title = { Text("Modify SL / TP (${pos.symbol})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(onClick = { slInput = formatPrice(pos.openPrice, editSpec.digits) }) {
                            Text("SL = BE", style = MaterialTheme.typography.labelSmall, color = semantic.profit)
                        }
                        listOf(20, 30).forEach { pips ->
                            OutlinedButton(onClick = {
                                val price = if (pos.side == OrderSide.BUY) pos.openPrice - pips * editSpec.pipSize
                                else pos.openPrice + pips * editSpec.pipSize
                                slInput = formatPrice(price, editSpec.digits)
                            }) {
                                Text("SL ${pips}p", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        listOf(40, 80).forEach { pips ->
                            OutlinedButton(onClick = {
                                val price = if (pos.side == OrderSide.BUY) pos.openPrice + pips * editSpec.pipSize
                                else pos.openPrice - pips * editSpec.pipSize
                                tpInput = formatPrice(price, editSpec.digits)
                            }) {
                                Text("TP ${pips}p", style = MaterialTheme.typography.labelSmall, color = semantic.accentCyan)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = slInput,
                        onValueChange = { slInput = it },
                        label = { Text("Stop Loss price") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        value = tpInput,
                        onValueChange = { tpInput = it },
                        label = { Text("Take Profit price") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onModifySlTp(pos.id, slInput.toDoubleOrNull(), tpInput.toDoubleOrNull())
                    editingPosition = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPosition = null }) { Text("Cancel") }
            },
        )
    }

    if (showCloseAllConfirm) {
        AlertDialog(
            onDismissRequest = { showCloseAllConfirm = false },
            title = { Text("Close all open positions?") },
            text = { Text("This will send market close orders for all ${positions.size} open position(s).") },
            confirmButton = {
                Button(
                    onClick = {
                        onCloseAll()
                        showCloseAllConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = semantic.loss),
                ) {
                    Text("Close All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseAllConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
