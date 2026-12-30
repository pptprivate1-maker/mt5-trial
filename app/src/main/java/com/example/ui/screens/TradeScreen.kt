package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AccountInfo
import com.example.model.BridgeAccountSummary
import com.example.model.DefaultSymbols
import com.example.model.MarketQuote
import com.example.model.OrderSide
import com.example.model.PropRules
import com.example.model.formatMoney
import com.example.model.formatPrice
import com.example.model.symbolSpecFor
import com.example.ui.components.PropAccountSwitcher
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.TabularNumStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun TradeScreen(
    initialSymbol: String,
    quotes: List<MarketQuote>,
    account: AccountInfo?,
    rules: PropRules,
    isSubmitting: Boolean,
    onPlaceOrder: (symbol: String, side: OrderSide, volume: Double, sl: Double?, tp: Double?) -> Unit,
    onOpenChart: (String) -> Unit,
    bridgeAccounts: List<BridgeAccountSummary> = emptyList(),
    bridgeTotalCount: Int = bridgeAccounts.size,
    bridgeOnlineCount: Int = bridgeAccounts.count { it.online },
    bridgeSearchResults: List<BridgeAccountSummary>? = null,
    selectedBridgeKey: String = "",
    onSelectBridgeAccount: (String) -> Unit = {},
    onSearchBridgeAccounts: ((String) -> Unit)? = null,
    onPlaceOrderAllOnline: ((symbol: String, side: OrderSide, volume: Double, sl: Double?, tp: Double?) -> Unit)? = null,
) {
    val semantic = LocalTradingColors.current
    var symbol by remember(initialSymbol) { mutableStateOf(initialSymbol) }
    var volumeText by remember { mutableStateOf("0.10") }
    var slText by remember { mutableStateOf("") }
    var tpText by remember { mutableStateOf("") }
    var autoSlPips by remember { mutableStateOf<Int?>(null) }
    var autoTpPips by remember { mutableStateOf<Int?>(null) }
    var applyToAllOnline by remember { mutableStateOf(false) }

    val spec = remember(symbol) { symbolSpecFor(symbol) }
    val quote = quotes.firstOrNull { symbol.uppercase().startsWith(it.symbol) }
    val bid = quote?.bid ?: spec.basePrice
    val ask = quote?.ask ?: (spec.basePrice + spec.spreadPrice)
    val eq = account?.equity ?: rules.initialBalance
    val isBlocked = rules.isOrderBlocked(eq)

    val slVal = slText.toDoubleOrNull()
    val tpVal = tpText.toDoubleOrNull()
    val rrText = remember(bid, slVal, tpVal, autoSlPips, autoTpPips) {
        if (autoSlPips != null && autoTpPips != null && autoSlPips!! > 0) {
            String.format(Locale.US, "1 : %.2f", autoTpPips!!.toDouble() / autoSlPips!!)
        } else if (slVal != null && tpVal != null && abs(bid - slVal) > 0.0) {
            val r = abs(tpVal - bid) / abs(bid - slVal)
            String.format(Locale.US, "1 : %.2f", r)
        } else "—"
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Order Ticket",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                OutlinedButton(onClick = { onOpenChart(symbol) }) {
                    Text("View Chart")
                }
            }

            if (bridgeAccounts.isNotEmpty()) {
                PropAccountSwitcher(
                    accounts = bridgeAccounts,
                    selectedKey = selectedBridgeKey,
                    onSelect = onSelectBridgeAccount,
                    totalCount = bridgeTotalCount,
                    onlineCount = bridgeOnlineCount,
                    searchResults = bridgeSearchResults,
                    onSearchQueryChange = onSearchBridgeAccounts,
                )
                if (bridgeOnlineCount >= 2 && onPlaceOrderAllOnline != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = !applyToAllOnline,
                            onClick = { applyToAllOnline = false },
                            label = { Text("Selected Account", style = MaterialTheme.typography.labelSmall) },
                        )
                        FilterChip(
                            selected = applyToAllOnline,
                            onClick = { applyToAllOnline = true },
                            label = { Text("All Online ($bridgeOnlineCount)", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            if (isBlocked) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = semantic.lossContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.loss, RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = "Drawdown limit warning", tint = semantic.loss)
                        Text(
                            text = "Equity (${formatMoney(eq)}) is near your max drawdown floor (${formatMoney(rules.maxDrawdownFloor)}). Orders are blocked by your safety guard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Symbol Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DefaultSymbols.forEach { s ->
                    FilterChip(
                        selected = symbol.equals(s.symbol, ignoreCase = true),
                        onClick = {
                            symbol = s.symbol
                            slText = ""
                            tpText = ""
                        },
                        label = { Text(s.symbol) },
                    )
                }
            }

            // Live Quote & Custom Broker Symbol
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = symbol,
                        onValueChange = { symbol = it.uppercase() },
                        label = { Text("Symbol (match firm suffix e.g. EURUSDm)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_symbol_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuoteTile(
                            label = "SELL / BID",
                            price = formatPrice(bid, spec.digits),
                            color = semantic.loss,
                            bg = semantic.lossContainer.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f),
                        )
                        QuoteTile(
                            label = "BUY / ASK",
                            price = formatPrice(ask, spec.digits),
                            color = semantic.profit,
                            bg = semantic.profitContainer.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Lot Size Stepper
                    Text(
                        text = "Volume (Lots)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                val next = ((volumeText.toDoubleOrNull() ?: 0.10) - 0.01).coerceAtLeast(0.01)
                                volumeText = String.format(Locale.US, "%.2f", next)
                            },
                            modifier = Modifier.border(1.dp, semantic.borderSubtle, RoundedCornerShape(12.dp)),
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease lot")
                        }
                        OutlinedTextField(
                            value = volumeText,
                            onValueChange = { volumeText = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.titleMedium.merge(TabularNumStyle),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_volume_input"),
                        )
                        IconButton(
                            onClick = {
                                val next = ((volumeText.toDoubleOrNull() ?: 0.10) + 0.01).coerceAtMost(50.0)
                                volumeText = String.format(Locale.US, "%.2f", next)
                            },
                            modifier = Modifier.border(1.dp, semantic.borderSubtle, RoundedCornerShape(12.dp)),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase lot")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("0.01", "0.05", "0.10", "0.25", "0.50", "1.00").forEach { lot ->
                            FilterChip(
                                selected = volumeText == lot,
                                onClick = { volumeText = lot },
                                label = { Text(lot, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    // 1-Tap Risk % Auto-Lot Sizing
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Auto-Lot Risk:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        listOf(0.5, 1.0, 2.0).forEach { riskPct ->
                            OutlinedButton(
                                onClick = {
                                    val slDist = slVal?.let { abs(ask - it) }?.takeIf { it > spec.pipSize }
                                        ?: (25.0 * spec.pipSize)
                                    val rawRiskPerLot = slDist * spec.contractSize
                                    val riskPerLot = if (spec.symbol.startsWith("USD")) {
                                        (rawRiskPerLot / ask.coerceAtLeast(1.0)).coerceAtLeast(1.0)
                                    } else {
                                        rawRiskPerLot.coerceAtLeast(1.0)
                                    }
                                    val riskDollars = eq * (riskPct / 100.0)
                                    val computedLot = (riskDollars / riskPerLot).coerceIn(0.01, 50.0)
                                    volumeText = String.format(Locale.US, "%.2f", computedLot)
                                },
                            ) {
                                Text("${riskPct.toString().removeSuffix(".0")}% Risk", style = MaterialTheme.typography.labelSmall, color = semantic.accentCyan)
                            }
                        }
                    }

                    // SL / TP Inputs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = slText,
                            onValueChange = {
                                slText = it
                                autoSlPips = null
                                autoTpPips = null
                            },
                            label = { Text(if (autoSlPips != null) "Auto SL (${autoSlPips}p)" else "Stop Loss (opt)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_sl_input"),
                        )
                        OutlinedTextField(
                            value = tpText,
                            onValueChange = {
                                tpText = it
                                autoSlPips = null
                                autoTpPips = null
                            },
                            label = { Text(if (autoTpPips != null) "Auto TP (${autoTpPips}p)" else "Take Profit (opt)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_tp_input"),
                        )
                    }

                    // Smart Directional Pip Presets (auto-adapts cleanly for BOTH BUY & SELL)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(20 to 40, 30 to 60, 50 to 100).forEach { (slPips, tpPips) ->
                            val isSelected = autoSlPips == slPips && autoTpPips == tpPips
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    autoSlPips = slPips
                                    autoTpPips = tpPips
                                    slText = ""
                                    tpText = ""
                                },
                                label = { Text("Auto $slPips/${tpPips}p", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        OutlinedButton(onClick = {
                            slText = ""
                            tpText = ""
                            autoSlPips = null
                            autoTpPips = null
                        }) {
                            Text("Clear", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val volNum = volumeText.toDoubleOrNull() ?: 0.10
                        val slDistEst = autoSlPips?.let { it * spec.pipSize }
                            ?: slVal?.let { abs(ask - it) }
                        val riskEstText = if (slDistEst != null && slDistEst > 0.0) {
                            val raw = slDistEst * spec.contractSize * volNum
                            val usd = if (spec.symbol.startsWith("USD")) raw / ask.coerceAtLeast(1.0) else raw
                            " • Risk ~${formatMoney(usd)}"
                        } else ""
                        Text(
                            text = "R:R $rrText$riskEstText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Spread: ${String.format(Locale.US, "%.1f", spec.typicalSpreadPips)} pips",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.accentCyan,
                        )
                    }

                    // Execute Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val dispatchOrder = { side: OrderSide ->
                            val vol = (volumeText.toDoubleOrNull() ?: 0.01).coerceAtLeast(0.01)
                            val entryRef = if (side == OrderSide.BUY) ask else bid
                            val finalSl = autoSlPips?.let { pips ->
                                if (side == OrderSide.BUY) entryRef - pips * spec.pipSize else entryRef + pips * spec.pipSize
                            } ?: slVal
                            val finalTp = autoTpPips?.let { pips ->
                                if (side == OrderSide.BUY) entryRef + pips * spec.pipSize else entryRef - pips * spec.pipSize
                            } ?: tpVal

                            if (applyToAllOnline && bridgeOnlineCount >= 2 && onPlaceOrderAllOnline != null) {
                                onPlaceOrderAllOnline(symbol, side, vol, finalSl, finalTp)
                            } else {
                                onPlaceOrder(symbol, side, vol, finalSl, finalTp)
                            }
                        }
                        Button(
                            onClick = { dispatchOrder(OrderSide.SELL) },
                            enabled = !isSubmitting && !isBlocked,
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.loss),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("sell_market_button"),
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onError)
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (applyToAllOnline) "SELL ALL" else "SELL", fontWeight = FontWeight.Bold)
                                    Text(formatPrice(bid, spec.digits), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        Button(
                            onClick = { dispatchOrder(OrderSide.BUY) },
                            enabled = !isSubmitting && !isBlocked,
                            colors = ButtonDefaults.buttonColors(containerColor = semantic.profit),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("buy_market_button"),
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (applyToAllOnline) "BUY ALL" else "BUY", fontWeight = FontWeight.Bold)
                                    Text(formatPrice(ask, spec.digits), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuoteTile(
    label: String,
    price: String,
    color: androidx.compose.ui.graphics.Color,
    bg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(bg, RoundedCornerShape(14.dp))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        Text(
            text = price,
            style = MaterialTheme.typography.titleLarge.merge(TabularNumStyle),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
