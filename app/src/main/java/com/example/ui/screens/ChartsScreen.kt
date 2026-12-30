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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Candle
import com.example.model.ChartColorTheme
import com.example.model.ChartConfig
import com.example.model.ChartPreset
import com.example.model.ChartType
import com.example.model.CustomPriceLine
import com.example.model.DefaultSymbols
import com.example.model.MarketQuote
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.SubPanelType
import com.example.model.Timeframe
import com.example.model.formatPrice
import com.example.model.symbolSpecFor
import com.example.ui.charts.CustomTradingChart
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.TabularNumStyle

@Composable
fun ChartsScreen(
    config: ChartConfig,
    candles: List<Candle>,
    isLiveChartFeed: Boolean,
    quotes: List<MarketQuote>,
    positions: List<Position>,
    presets: List<ChartPreset>,
    priceLines: List<CustomPriceLine>,
    isSubmittingOrder: Boolean,
    onUpdateConfig: ((ChartConfig) -> ChartConfig) -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (ChartPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onAddPriceLine: (symbol: String, price: Double, label: String, colorHex: Long) -> Unit,
    onRemovePriceLine: (String) -> Unit,
    onQuickTrade: (symbol: String, side: OrderSide, volume: Double) -> Unit,
) {
    val semantic = LocalTradingColors.current
    val spec = remember(config.symbol) { symbolSpecFor(config.symbol) }
    val quote = quotes.firstOrNull { config.symbol.uppercase().startsWith(it.symbol) }
    val bid = quote?.bid ?: candles.lastOrNull()?.close ?: spec.basePrice
    val ask = quote?.ask ?: (bid + spec.spreadPrice)

    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showAddLineDialog by remember { mutableStateOf(false) }
    var showCustomize by remember { mutableStateOf(true) }
    var quickLotText by remember { mutableStateOf("0.10") }

    val symbolLines = remember(priceLines, config.symbol) {
        priceLines.filter { it.symbol.equals(config.symbol, ignoreCase = true) }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Custom Charts",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLiveChartFeed) semantic.profitContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = if (isLiveChartFeed) "LIVE FEED" else "SIMULATED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLiveChartFeed) semantic.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "${config.symbol} • ${config.timeframe.label} • Pinch to zoom, drag to pan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(
                        onClick = { showSavePresetDialog = true },
                        modifier = Modifier.testTag("save_preset_button"),
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = "Save chart preset")
                    }
                    IconButton(
                        onClick = { showAddLineDialog = true },
                        modifier = Modifier.testTag("add_price_line_button"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add horizontal price line")
                    }
                    IconButton(onClick = { showCustomize = !showCustomize }) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "Toggle customization panel",
                            tint = if (showCustomize) semantic.accentCyan else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Symbol Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DefaultSymbols.forEach { s ->
                    FilterChip(
                        selected = config.symbol.equals(s.symbol, ignoreCase = true),
                        onClick = { onUpdateConfig { it.copy(symbol = s.symbol) } },
                        label = { Text(s.symbol) },
                    )
                }
            }

            // Timeframe Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Timeframe.entries.forEach { tf ->
                    FilterChip(
                        selected = config.timeframe == tf,
                        onClick = { onUpdateConfig { it.copy(timeframe = tf) } },
                        label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            // Main Custom Canvas Chart
            CustomTradingChart(
                candles = candles,
                config = config,
                positions = positions,
                customLines = priceLines,
            )

            // Quick 1-Tap Chart Trade Execution Bar
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            onQuickTrade(config.symbol, OrderSide.SELL, quickLotText.toDoubleOrNull() ?: 0.10)
                        },
                        enabled = !isSubmittingOrder,
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.loss),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("chart_quick_sell"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("SELL", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(formatPrice(bid, spec.digits), style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle))
                        }
                    }

                    OutlinedTextField(
                        value = quickLotText,
                        onValueChange = { quickLotText = it },
                        label = { Text("Lot") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.65f),
                    )

                    Button(
                        onClick = {
                            onQuickTrade(config.symbol, OrderSide.BUY, quickLotText.toDoubleOrNull() ?: 0.10)
                        },
                        enabled = !isSubmittingOrder,
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.profit),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("chart_quick_buy"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("BUY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(formatPrice(ask, spec.digits), style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle))
                        }
                    }
                }
            }

            // Custom Chart Presets Strip
            if (presets.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Saved Chart Presets", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { showSavePresetDialog = true }) {
                                Text("+ Save Current")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            presets.forEach { preset ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clickable { onApplyPreset(preset) }
                                        .testTag("preset_${preset.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(preset.name, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                "${preset.config.chartType.label} • ${preset.config.timeframe.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onDeletePreset(preset.id) }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Delete preset ${preset.name}",
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Customization Controls
            if (showCustomize) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Chart Type", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ChartType.entries.forEach { type ->
                                FilterChip(
                                    selected = config.chartType == type,
                                    onClick = { onUpdateConfig { it.copy(chartType = type) } },
                                    label = { Text(type.label) },
                                )
                            }
                        }

                        Text("Indicators & Overlays", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = config.showEma9,
                                onClick = { onUpdateConfig { it.copy(showEma9 = !it.showEma9) } },
                                label = { Text("EMA 9") },
                            )
                            FilterChip(
                                selected = config.showEma21,
                                onClick = { onUpdateConfig { it.copy(showEma21 = !it.showEma21) } },
                                label = { Text("EMA 21") },
                            )
                            FilterChip(
                                selected = config.showSma50,
                                onClick = { onUpdateConfig { it.copy(showSma50 = !it.showSma50) } },
                                label = { Text("SMA 50") },
                            )
                            FilterChip(
                                selected = config.showBollinger,
                                onClick = { onUpdateConfig { it.copy(showBollinger = !it.showBollinger) } },
                                label = { Text("Bollinger") },
                            )
                            FilterChip(
                                selected = config.showAutoSR,
                                onClick = { onUpdateConfig { it.copy(showAutoSR = !it.showAutoSR) } },
                                label = { Text("Auto S/R") },
                            )
                            FilterChip(
                                selected = config.showPositions,
                                onClick = { onUpdateConfig { it.copy(showPositions = !it.showPositions) } },
                                label = { Text("Trade Lines") },
                            )
                            FilterChip(
                                selected = config.showGrid,
                                onClick = { onUpdateConfig { it.copy(showGrid = !it.showGrid) } },
                                label = { Text("Grid") },
                            )
                        }

                        Text("Sub-Panel", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SubPanelType.entries.forEach { sp ->
                                FilterChip(
                                    selected = config.subPanel == sp,
                                    onClick = { onUpdateConfig { it.copy(subPanel = sp) } },
                                    label = { Text(sp.label) },
                                )
                            }
                        }

                        Text("Candle Color Palette", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ChartColorTheme.entries.forEach { theme ->
                                FilterChip(
                                    selected = config.colorTheme == theme,
                                    onClick = { onUpdateConfig { it.copy(colorTheme = theme) } },
                                    leadingIcon = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Box(
                                                Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(theme.bullHex))
                                            )
                                            Box(
                                                Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(theme.bearHex))
                                            )
                                        }
                                    },
                                    label = { Text(theme.label, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }
                }
            }

            // Custom Price Alert / Support-Resistance Lines
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Custom Levels (${config.symbol})", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = { showAddLineDialog = true }) {
                            Icon(Icons.Default.HorizontalRule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Add Level")
                        }
                    }
                    if (symbolLines.isEmpty()) {
                        Text(
                            text = "No custom S/R or alert lines on ${config.symbol} yet. Tap Add Level to draw one on your chart.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        symbolLines.forEach { line ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(line.colorHex))
                                    )
                                    Text(line.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        formatPrice(line.price, spec.digits),
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onRemovePriceLine(line.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove level", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }

    if (showSavePresetDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Custom Chart Preset") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset name (e.g. London Breakout)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSavePreset(name)
                    showSavePresetDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showAddLineDialog) {
        var priceText by remember { mutableStateOf(formatPrice(bid, spec.digits)) }
        var labelText by remember { mutableStateOf("Key Level") }
        var pickedColor by remember { mutableLongStateOf(0xFF38BDF8L) }
        val swatches = listOf(0xFF38BDF8L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFFA78BFAL)

        AlertDialog(
            onDismissRequest = { showAddLineDialog = false },
            title = { Text("Add Chart Level (${config.symbol})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Price") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        value = labelText,
                        onValueChange = { labelText = it },
                        label = { Text("Label (e.g. Support, Entry)") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        swatches.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (pickedColor == hex) 3.dp else 1.dp,
                                        color = if (pickedColor == hex) Color.White else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { pickedColor = hex },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    priceText.toDoubleOrNull()?.let { p ->
                        onAddPriceLine(config.symbol, p, labelText, pickedColor)
                    }
                    showAddLineDialog = false
                }) { Text("Draw Line") }
            },
            dismissButton = {
                TextButton(onClick = { showAddLineDialog = false }) { Text("Cancel") }
            },
        )
    }
}
