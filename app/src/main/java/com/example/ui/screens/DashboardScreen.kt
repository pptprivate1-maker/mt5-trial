package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AccountInfo
import com.example.model.BackendMode
import com.example.model.BridgeAccountSummary
import com.example.model.MarketQuote
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.PropRules
import com.example.model.formatMoney
import com.example.model.formatPrice
import com.example.model.symbolSpecFor
import com.example.ui.components.PropAccountSwitcher
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.TabularNumStyle
import java.util.Locale

@Composable
fun DashboardScreen(
    account: AccountInfo?,
    mode: BackendMode,
    rules: PropRules,
    positions: List<Position>,
    quotes: List<MarketQuote>,
    equityCurve: List<Double>,
    isPollingPaused: Boolean,
    darkTheme: Boolean,
    onTogglePause: () -> Unit,
    onToggleTheme: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenChart: (String) -> Unit,
    onOpenTrade: (String) -> Unit,
    onClosePosition: (String) -> Unit,
    onViewPositions: () -> Unit,
    bridgeAccounts: List<BridgeAccountSummary> = emptyList(),
    bridgeTotalCount: Int = bridgeAccounts.size,
    bridgeOnlineCount: Int = bridgeAccounts.count { it.online },
    bridgeSearchResults: List<BridgeAccountSummary>? = null,
    selectedBridgeKey: String = "",
    onSelectBridgeAccount: (String) -> Unit = {},
    onSearchBridgeAccounts: ((String) -> Unit)? = null,
) {
    val semantic = LocalTradingColors.current
    val bal = account?.balance ?: rules.initialBalance
    val eq = account?.equity ?: rules.initialBalance
    val floating = account?.floatingPnl ?: 0.0
    val currency = account?.currency ?: "USD"
    val pnlColor by animateColorAsState(
        targetValue = if (floating >= 0.0) semantic.profit else semantic.loss,
        label = "pnlColor",
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isPollingPaused) semantic.warning else semantic.profit)
                            )
                            Text(
                                text = when (mode) {
                                    BackendMode.DEMO_SANDBOX -> "DEMO SANDBOX"
                                    BackendMode.EA_BRIDGE -> "EA BRIDGE"
                                    else -> "LIVE MT5"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (mode == BackendMode.DEMO_SANDBOX) semantic.warning else semantic.profit,
                            )
                            Text(
                                text = "• ${account?.login ?: "---"} @ ${account?.server ?: "Syncing"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "TradePulse",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onTogglePause,
                            modifier = Modifier.testTag("pause_sync_button"),
                        ) {
                            Icon(
                                imageVector = if (isPollingPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPollingPaused) "Resume live sync" else "Pause live sync",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle theme",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = onDisconnect,
                            modifier = Modifier.testTag("disconnect_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Logout,
                                contentDescription = "Disconnect account",
                                tint = semantic.loss,
                            )
                        }
                    }
                }
            }

            if (bridgeAccounts.isNotEmpty()) {
                item {
                    PropAccountSwitcher(
                        accounts = bridgeAccounts,
                        selectedKey = selectedBridgeKey,
                        onSelect = onSelectBridgeAccount,
                        totalCount = bridgeTotalCount,
                        onlineCount = bridgeOnlineCount,
                        searchResults = bridgeSearchResults,
                        onSearchQueryChange = onSearchBridgeAccounts,
                    )
                }
            }

            // Live Equity & Floating P/L Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.borderSubtle, RoundedCornerShape(22.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "LIVE EQUITY",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formatMoney(eq, currency),
                                    style = MaterialTheme.typography.displayMedium.merge(TabularNumStyle),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (floating >= 0.0) semantic.profitContainer else semantic.lossContainer,
                            ) {
                                Text(
                                    text = formatMoney(floating, currency, showSign = true),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumStyle),
                                    color = pnlColor,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (equityCurve.size >= 2) {
                            EquitySparkline(
                                points = equityCurve,
                                lineColor = pnlColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MetricMini("Balance", formatMoney(bal, currency))
                            MetricMini("Free Margin", formatMoney(account?.freeMargin ?: eq, currency))
                            MetricMini(
                                "Margin Lvl",
                                if ((account?.margin ?: 0.0) > 0.0) {
                                    String.format(Locale.US, "%.0f%%", account?.marginLevel ?: 0.0)
                                } else "—",
                            )
                            MetricMini("Open", "${positions.size}")
                        }
                    }
                }
            }

            // Quick Actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onOpenTrade("EURUSD") },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("home_new_trade_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = semantic.profit),
                    ) {
                        Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Place Trade", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onOpenChart("EURUSD") },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("home_open_charts_button"),
                    ) {
                        Icon(Icons.Default.CandlestickChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Custom Charts", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Prop Firm Drawdown Guard Card
            item {
                val maxUsed = rules.drawdownUsed(eq)
                val maxProgress = rules.drawdownProgress(eq)
                val dailyUsed = rules.dailyDrawdownUsed(eq)
                val dailyProgress = rules.dailyDrawdownProgress(eq)
                val blocked = rules.isOrderBlocked(eq)
                val barColor = when {
                    maxProgress > 0.8f -> semantic.loss
                    maxProgress > 0.55f -> semantic.warning
                    else -> semantic.profit
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (blocked) semantic.loss else semantic.borderSubtle,
                            shape = RoundedCornerShape(18.dp),
                        ),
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
                                Icon(
                                    imageVector = if (blocked) Icons.Default.WarningAmber else Icons.Default.Shield,
                                    contentDescription = "Drawdown guard status",
                                    tint = barColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Prop Firm Drawdown Guard",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = if (blocked) "ORDERS BLOCKED" else "ACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = barColor,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Max DD (${rules.maxDrawdownPct}%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${formatMoney(maxUsed, currency)} / ${formatMoney(rules.maxDrawdownLimit, currency)}",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { maxProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = barColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Daily DD (${rules.dailyDrawdownPct}%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${formatMoney(dailyUsed, currency)} / ${formatMoney(rules.dailyDrawdownLimit, currency)}",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { dailyProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (dailyProgress > 0.75f) semantic.loss else semantic.accentCyan,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }
                    }
                }
            }

            // Open Trades Live P/L Preview
            if (positions.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Open Trades (${positions.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        OutlinedButton(
                            onClick = onViewPositions,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text("Manage All", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                items(positions.take(3), key = { "dash_${it.id}" }) { pos ->
                    val sideCol = if (pos.side == OrderSide.BUY) semantic.profit else semantic.loss
                    val pnlCol = if (pos.profit >= 0.0) semantic.profit else semantic.loss
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(pos.symbol, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${pos.side.label} ${pos.volume}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sideCol,
                                    )
                                }
                                Text(
                                    text = formatMoney(pos.profit, currency, showSign = true),
                                    style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                                    color = pnlCol,
                                )
                            }
                            OutlinedButton(
                                onClick = { onClosePosition(pos.id) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Close", color = semantic.loss, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Market Watchlist Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Live Markets",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Tap for custom chart",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(quotes, key = { it.symbol }) { quote ->
                val spec = symbolSpecFor(quote.symbol)
                val up = quote.changePct >= 0.0
                val col = if (up) semantic.profit else semantic.loss
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp))
                        .clickable { onOpenChart(quote.symbol) }
                        .testTag("market_row_${quote.symbol}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = quote.symbol,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = spec.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = spec.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatPrice(quote.bid, spec.digits),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumStyle),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = String.format(Locale.US, "%+.2f%%", quote.changePct),
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                    color = col,
                                )
                            }
                            OutlinedButton(
                                onClick = { onOpenTrade(quote.symbol) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text("Trade", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun MetricMini(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EquitySparkline(
    points: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minVal = points.minOrNull() ?: return@Canvas
        val maxVal = points.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).coerceAtLeast(1.0)
        val stepX = size.width / (points.size - 1)

        val linePath = Path()
        val fillPath = Path()
        points.forEachIndexed { idx, value ->
            val x = idx * stepX
            val ratio = ((value - minVal) / range).toFloat()
            val y = size.height - (ratio * (size.height - 8.dp.toPx())) - 4.dp.toPx()
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = size.height,
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastY = size.height - (((points.last() - minVal) / range).toFloat() * (size.height - 8.dp.toPx())) - 4.dp.toPx()
        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(size.width - 2.dp.toPx(), lastY))
    }
}
