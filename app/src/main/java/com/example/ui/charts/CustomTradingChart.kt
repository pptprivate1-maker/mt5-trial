package com.example.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Candle
import com.example.model.ChartConfig
import com.example.model.ChartType
import com.example.model.CustomPriceLine
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.SubPanelType
import com.example.model.formatPrice
import com.example.model.symbolSpecFor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTradingColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CustomTradingChart(
    candles: List<Candle>,
    config: ChartConfig,
    positions: List<Position>,
    customLines: List<CustomPriceLine>,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalTradingColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()

    val spec = remember(config.symbol) { symbolSpecFor(config.symbol) }
    val bullColor = Color(config.colorTheme.bullHex)
    val bearColor = Color(config.colorTheme.bearHex)

    val displayCandles = remember(candles, config.chartType) {
        if (config.chartType == ChartType.HEIKIN_ASHI) IndicatorMath.toHeikinAshi(candles) else candles
    }
    val closes = remember(displayCandles) { displayCandles.map { it.close } }
    val ema9 = remember(closes, config.showEma9) {
        if (config.showEma9) IndicatorMath.ema(closes, 9) else emptyList()
    }
    val ema21 = remember(closes, config.showEma21) {
        if (config.showEma21) IndicatorMath.ema(closes, 21) else emptyList()
    }
    val sma50 = remember(closes, config.showSma50) {
        if (config.showSma50) IndicatorMath.sma(closes, 50) else emptyList()
    }
    val bollinger = remember(closes, config.showBollinger) {
        if (config.showBollinger) IndicatorMath.bollinger(closes, 20, 2.0) else null
    }
    val rsiValues = remember(closes, config.subPanel) {
        if (config.subPanel == SubPanelType.RSI) IndicatorMath.rsi(closes, 14) else emptyList()
    }
    val autoLevels = remember(displayCandles, config.showAutoSR) {
        if (config.showAutoSR) IndicatorMath.autoSupportResistance(displayCandles) else AutoLevels(null, null)
    }

    val symbolPositions = remember(positions, config.symbol) {
        positions.filter { it.symbol.equals(config.symbol, ignoreCase = true) }
    }
    val symbolLines = remember(customLines, config.symbol) {
        customLines.filter { it.symbol.equals(config.symbol, ignoreCase = true) }
    }

    var visibleCount by remember { mutableFloatStateOf(46f) }
    var scrollOffset by remember { mutableFloatStateOf(0f) } // candles from the right edge
    var crosshairIndex by remember { mutableStateOf<Int?>(null) }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val priceAxisStyle = remember(onSurfaceMuted) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = onSurfaceMuted,
        )
    }
    val tagTextStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }

    if (displayCandles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(surfaceColor)
                .border(1.dp, semantic.borderSubtle, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Waiting for ${config.symbol} market candles...",
                style = MaterialTheme.typography.bodyMedium,
                color = onSurfaceMuted,
            )
        }
        return
    }

    val count = min(displayCandles.size, visibleCount.roundToInt().coerceIn(18, 120))
    val maxOffset = (displayCandles.size - count).coerceAtLeast(0).toFloat()
    val clampedOffset = scrollOffset.coerceIn(0f, maxOffset)
    val endIdx = (displayCandles.size - clampedOffset.roundToInt()).coerceIn(count, displayCandles.size)
    val startIdx = (endIdx - count).coerceAtLeast(0)
    val selectedCandle = crosshairIndex?.let { idx -> displayCandles.getOrNull(idx) } ?: displayCandles.last()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceColor)
            .border(1.dp, semantic.borderSubtle, RoundedCornerShape(18.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Live OHLC Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "O ${formatPrice(selectedCandle.open, spec.digits)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurfaceMuted,
                )
                Text(
                    text = "H ${formatPrice(selectedCandle.high, spec.digits)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = bullColor,
                )
                Text(
                    text = "L ${formatPrice(selectedCandle.low, spec.digits)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = bearColor,
                )
                Text(
                    text = "C ${formatPrice(selectedCandle.close, spec.digits)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface,
                )
            }
            Text(
                text = timeFmt.format(Date(selectedCandle.timeMs)),
                style = MaterialTheme.typography.labelSmall,
                color = semantic.accentCyan,
            )
        }

        // Indicator Legend Chips + Quick Reset View
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (config.showEma9) LegendDot("EMA 9", semantic.emaFast)
                if (config.showEma21) LegendDot("EMA 21", semantic.emaSlow)
                if (config.showSma50) LegendDot("SMA 50", semantic.smaLine)
                if (config.showBollinger) LegendDot("BB 20,2", semantic.accentCyan.copy(alpha = 0.65f))
            }
            if (scrollOffset > 0.5f || kotlin.math.abs(visibleCount - 46f) > 3f || crosshairIndex != null) {
                Text(
                    text = "Reset View",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.accentCyan,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            visibleCount = 46f
                            scrollOffset = 0f
                            crosshairIndex = null
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        val currentCount by rememberUpdatedState(count)
        val currentMaxOffset by rememberUpdatedState(maxOffset)
        val currentStartIdx by rememberUpdatedState(startIdx)
        val currentLastIdx by rememberUpdatedState(displayCandles.lastIndex)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (config.subPanel == SubPanelType.NONE) 265.dp else 325.dp)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) {
                            visibleCount = (visibleCount / zoom).coerceIn(18f, 110f)
                        }
                        if (pan.x != 0f) {
                            val pxPerCandle = (size.width * 0.82f) / currentCount.coerceAtLeast(1)
                            val deltaCandles = pan.x / pxPerCandle.coerceAtLeast(4f)
                            scrollOffset = (scrollOffset + deltaCandles).coerceIn(0f, currentMaxOffset)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val plotW = size.width * 0.82f
                        if (tap.x in 0f..plotW) {
                            val ratio = (tap.x / plotW).coerceIn(0f, 0.999f)
                            val tappedLocal = floor(ratio * currentCount).toInt()
                            val globalIdx = (currentStartIdx + tappedLocal).coerceIn(0, currentLastIdx)
                            crosshairIndex = if (crosshairIndex == globalIdx) null else globalIdx
                        } else {
                            crosshairIndex = null
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val axisWidth = 68.dp.toPx()
                val plotWidth = (size.width - axisWidth).coerceAtLeast(60f)
                val hasSub = config.subPanel != SubPanelType.NONE
                val subHeight = if (hasSub) size.height * 0.23f else 0f
                val gapHeight = if (hasSub) 16.dp.toPx() else 0f
                val mainHeight = (size.height - subHeight - gapHeight - 4.dp.toPx()).coerceAtLeast(100f)

                val slice = displayCandles.subList(startIdx, endIdx)
                var rawMin = slice.minOf { it.low }
                var rawMax = slice.maxOf { it.high }

                if (config.showBollinger && bollinger != null) {
                    for (i in startIdx until endIdx) {
                        bollinger.lower.getOrNull(i)?.let { rawMin = min(rawMin, it) }
                        bollinger.upper.getOrNull(i)?.let { rawMax = max(rawMax, it) }
                    }
                }
                val candleSpan = (rawMax - rawMin).coerceAtLeast(spec.pipSize * 10)
                if (config.showPositions) {
                    symbolPositions.forEach { p ->
                        if (p.openPrice in (rawMin - candleSpan * 1.5)..(rawMax + candleSpan * 1.5)) {
                            rawMin = min(rawMin, p.openPrice)
                            rawMax = max(rawMax, p.openPrice)
                        }
                        p.sl?.takeIf { it in (rawMin - candleSpan * 1.5)..(rawMax + candleSpan * 1.5) }?.let {
                            rawMin = min(rawMin, it); rawMax = max(rawMax, it)
                        }
                        p.tp?.takeIf { it in (rawMin - candleSpan * 1.5)..(rawMax + candleSpan * 1.5) }?.let {
                            rawMin = min(rawMin, it); rawMax = max(rawMax, it)
                        }
                    }
                }
                symbolLines.forEach { line ->
                    if (line.price in (rawMin - candleSpan * 1.5)..(rawMax + candleSpan * 1.5)) {
                        rawMin = min(rawMin, line.price)
                        rawMax = max(rawMax, line.price)
                    }
                }

                val pad = ((rawMax - rawMin).takeIf { it > 0.0 } ?: spec.pipSize * 10) * 0.12
                val minPrice = rawMin - pad
                val maxPrice = rawMax + pad
                val range = (maxPrice - minPrice).coerceAtLeast(spec.pipSize * 2)

                fun priceToY(price: Double): Float {
                    val ratio = ((price - minPrice) / range).toFloat()
                    return (mainHeight - ratio * mainHeight).coerceIn(0f, mainHeight)
                }

                val stepX = plotWidth / slice.size.coerceAtLeast(1)
                val candleBodyWidth = (stepX * 0.64f).coerceIn(2f, 22f)

                // Grid & Price Axis
                val gridLines = 5
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                for (i in 0..gridLines) {
                    val y = (mainHeight / gridLines) * i
                    val p = maxPrice - (range / gridLines) * i
                    if (config.showGrid) {
                        drawLine(
                            color = semantic.chartGrid,
                            start = Offset(0f, y),
                            end = Offset(plotWidth, y),
                            strokeWidth = 1f,
                            pathEffect = dash,
                        )
                    }
                    val label = formatPrice(p, spec.digits)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = label,
                        topLeft = Offset(plotWidth + 6.dp.toPx(), (y - 7.dp.toPx()).coerceAtLeast(0f)),
                        style = priceAxisStyle,
                    )
                }

                // Auto Support / Resistance
                if (config.showAutoSR) {
                    autoLevels.resistance?.takeIf { it in minPrice..maxPrice }?.let { r ->
                        val y = priceToY(r)
                        drawLine(
                            color = bearColor.copy(alpha = 0.42f),
                            start = Offset(0f, y),
                            end = Offset(plotWidth, y),
                            strokeWidth = 1.4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                        )
                    }
                    autoLevels.support?.takeIf { it in minPrice..maxPrice }?.let { s ->
                        val y = priceToY(s)
                        drawLine(
                            color = bullColor.copy(alpha = 0.42f),
                            start = Offset(0f, y),
                            end = Offset(plotWidth, y),
                            strokeWidth = 1.4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                        )
                    }
                }

                // Bollinger Bands Fill & Stroke
                if (config.showBollinger && bollinger != null) {
                    drawBollingerBands(
                        bollinger = bollinger,
                        startIdx = startIdx,
                        endIdx = endIdx,
                        stepX = stepX,
                        priceToY = ::priceToY,
                        color = semantic.accentCyan,
                    )
                }

                // Main Price Series
                when (config.chartType) {
                    ChartType.CANDLES, ChartType.HEIKIN_ASHI -> {
                        slice.forEachIndexed { localIdx, c ->
                            val cx = localIdx * stepX + stepX / 2f
                            val isBull = c.close >= c.open
                            val color = if (isBull) bullColor else bearColor
                            val highY = priceToY(c.high)
                            val lowY = priceToY(c.low)
                            val openY = priceToY(c.open)
                            val closeY = priceToY(c.close)

                            drawLine(
                                color = color,
                                start = Offset(cx, highY),
                                end = Offset(cx, lowY),
                                strokeWidth = 1.8f,
                                cap = StrokeCap.Round,
                            )

                            val top = min(openY, closeY)
                            val bodyH = max(2f, max(openY, closeY) - top)
                            drawRect(
                                color = color,
                                topLeft = Offset(cx - candleBodyWidth / 2f, top),
                                size = Size(candleBodyWidth, bodyH),
                            )
                        }
                    }

                    ChartType.LINE, ChartType.AREA -> {
                        val linePath = Path()
                        val areaPath = Path()
                        slice.forEachIndexed { localIdx, c ->
                            val x = localIdx * stepX + stepX / 2f
                            val y = priceToY(c.close)
                            if (localIdx == 0) {
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, mainHeight)
                                areaPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                areaPath.lineTo(x, y)
                            }
                        }
                        val lastX = (slice.size - 1) * stepX + stepX / 2f
                        areaPath.lineTo(lastX, mainHeight)
                        areaPath.close()

                        val trendUp = slice.last().close >= slice.first().close
                        val seriesColor = if (trendUp) bullColor else bearColor
                        if (config.chartType == ChartType.AREA) {
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(seriesColor.copy(alpha = 0.35f), Color.Transparent),
                                    startY = 0f,
                                    endY = mainHeight,
                                ),
                            )
                        }
                        drawPath(
                            path = linePath,
                            color = seriesColor,
                            style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }

                // Moving Average Overlays
                if (config.showEma9) {
                    drawOverlayLine(ema9, startIdx, endIdx, stepX, ::priceToY, semantic.emaFast, 2.2f)
                }
                if (config.showEma21) {
                    drawOverlayLine(ema21, startIdx, endIdx, stepX, ::priceToY, semantic.emaSlow, 2.2f)
                }
                if (config.showSma50) {
                    drawOverlayLine(sma50, startIdx, endIdx, stepX, ::priceToY, semantic.smaLine, 2.4f)
                }

                // Custom User Horizontal Price Lines
                symbolLines.forEach { line ->
                    val y = priceToY(line.price)
                    val lineColor = Color(line.colorHex)
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(plotWidth, y),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 6f), 0f),
                    )
                    drawPriceTag(
                        textMeasurer = textMeasurer,
                        label = line.label.ifBlank { formatPrice(line.price, spec.digits) },
                        y = y,
                        plotWidth = plotWidth,
                        axisWidth = axisWidth,
                        bgColor = lineColor,
                        style = tagTextStyle,
                    )
                }

                // Open Positions & SL/TP Lines
                if (config.showPositions) {
                    symbolPositions.forEach { pos ->
                        val entryColor = if (pos.side == OrderSide.BUY) bullColor else bearColor
                        val ey = priceToY(pos.openPrice)
                        drawLine(
                            color = entryColor,
                            start = Offset(0f, ey),
                            end = Offset(plotWidth, ey),
                            strokeWidth = 2.4f,
                        )
                        drawPriceTag(
                            textMeasurer = textMeasurer,
                            label = "${pos.side.label} ${pos.volume}",
                            y = ey,
                            plotWidth = 0f,
                            axisWidth = 74.dp.toPx(),
                            bgColor = entryColor,
                            style = tagTextStyle,
                            leftAligned = true,
                        )
                        pos.sl?.let { sl ->
                            val sly = priceToY(sl)
                            drawLine(
                                color = bearColor.copy(alpha = 0.85f),
                                start = Offset(0f, sly),
                                end = Offset(plotWidth, sly),
                                strokeWidth = 1.6f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                            )
                        }
                        pos.tp?.let { tp ->
                            val tpy = priceToY(tp)
                            drawLine(
                                color = bullColor.copy(alpha = 0.85f),
                                start = Offset(0f, tpy),
                                end = Offset(plotWidth, tpy),
                                strokeWidth = 1.6f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                            )
                        }
                    }
                }

                // Live Current Price Pill
                val livePrice = displayCandles.last().close
                val liveY = priceToY(livePrice)
                val liveColor = if (displayCandles.last().close >= displayCandles.last().open) bullColor else bearColor
                drawLine(
                    color = liveColor.copy(alpha = 0.7f),
                    start = Offset(0f, liveY),
                    end = Offset(plotWidth, liveY),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 5f), 0f),
                )
                drawPriceTag(
                    textMeasurer = textMeasurer,
                    label = formatPrice(livePrice, spec.digits),
                    y = liveY,
                    plotWidth = plotWidth,
                    axisWidth = axisWidth,
                    bgColor = liveColor,
                    style = tagTextStyle,
                )

                // Interactive Crosshair
                crosshairIndex?.takeIf { it in startIdx until endIdx }?.let { idx ->
                    val localIdx = idx - startIdx
                    val cx = localIdx * stepX + stepX / 2f
                    val cy = priceToY(displayCandles[idx].close)
                    drawLine(
                        color = onSurface.copy(alpha = 0.55f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, mainHeight),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                    )
                    drawLine(
                        color = onSurface.copy(alpha = 0.55f),
                        start = Offset(0f, cy),
                        end = Offset(plotWidth, cy),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                    )
                    drawCircle(color = semantic.accentCyan, radius = 5.dp.toPx(), center = Offset(cx, cy))
                }

                // Sub-panel (Volume or RSI)
                if (hasSub) {
                    val subTop = mainHeight + gapHeight
                    drawLine(
                        color = semantic.borderSubtle,
                        start = Offset(0f, subTop - 6.dp.toPx()),
                        end = Offset(size.width, subTop - 6.dp.toPx()),
                        strokeWidth = 1f,
                    )

                    when (config.subPanel) {
                        SubPanelType.VOLUME -> {
                            val maxVol = slice.maxOf { it.volume }.coerceAtLeast(1.0)
                            drawText(
                                textMeasurer = textMeasurer,
                                text = "VOL",
                                topLeft = Offset(plotWidth + 6.dp.toPx(), subTop),
                                style = priceAxisStyle,
                            )
                            slice.forEachIndexed { localIdx, c ->
                                val x = localIdx * stepX + stepX / 2f
                                val h = ((c.volume / maxVol).toFloat() * subHeight).coerceAtLeast(2f)
                                val col = if (c.close >= c.open) bullColor.copy(alpha = 0.55f) else bearColor.copy(alpha = 0.55f)
                                drawRect(
                                    color = col,
                                    topLeft = Offset(x - candleBodyWidth / 2f, subTop + subHeight - h),
                                    size = Size(candleBodyWidth, h),
                                )
                            }
                        }

                        SubPanelType.RSI -> {
                            val y70 = subTop + subHeight * 0.30f
                            val y30 = subTop + subHeight * 0.70f
                            drawRect(
                                color = semantic.accentCyan.copy(alpha = 0.08f),
                                topLeft = Offset(0f, y70),
                                size = Size(plotWidth, y30 - y70),
                            )
                            drawLine(bearColor.copy(alpha = 0.45f), Offset(0f, y70), Offset(plotWidth, y70), 1f, pathEffect = dash)
                            drawLine(bullColor.copy(alpha = 0.45f), Offset(0f, y30), Offset(plotWidth, y30), 1f, pathEffect = dash)
                            val path = Path()
                            var started = false
                            for (localIdx in slice.indices) {
                                val valRsi = rsiValues.getOrNull(startIdx + localIdx) ?: continue
                                val x = localIdx * stepX + stepX / 2f
                                val y = subTop + subHeight - ((valRsi / 100.0).toFloat() * subHeight)
                                if (!started) {
                                    path.moveTo(x, y)
                                    started = true
                                } else {
                                    path.lineTo(x, y)
                                }
                            }
                            if (started) {
                                drawPath(
                                    path = path,
                                    color = semantic.accentCyan,
                                    style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                            val lastRsi = rsiValues.lastOrNull { it != null }
                            val rsiLabel = if (lastRsi != null) "RSI ${String.format(Locale.US, "%.0f", lastRsi)}" else "RSI 14"
                            drawText(
                                textMeasurer = textMeasurer,
                                text = rsiLabel,
                                topLeft = Offset(plotWidth + 6.dp.toPx(), subTop + 2.dp.toPx()),
                                style = priceAxisStyle,
                            )
                        }

                        SubPanelType.NONE -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .height(3.dp)
                .padding(vertical = 0.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
                .padding(horizontal = 5.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun DrawScope.drawOverlayLine(
    values: List<Double?>,
    startIdx: Int,
    endIdx: Int,
    stepX: Float,
    priceToY: (Double) -> Float,
    color: Color,
    strokeWidth: Float,
) {
    val path = Path()
    var started = false
    for (i in startIdx until endIdx) {
        val v = values.getOrNull(i) ?: continue
        val local = i - startIdx
        val x = local * stepX + stepX / 2f
        val y = priceToY(v)
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    if (started) {
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawBollingerBands(
    bollinger: BollingerBands,
    startIdx: Int,
    endIdx: Int,
    stepX: Float,
    priceToY: (Double) -> Float,
    color: Color,
) {
    drawOverlayLine(bollinger.upper, startIdx, endIdx, stepX, priceToY, color.copy(alpha = 0.5f), 1.5f)
    drawOverlayLine(bollinger.middle, startIdx, endIdx, stepX, priceToY, color.copy(alpha = 0.35f), 1.2f)
    drawOverlayLine(bollinger.lower, startIdx, endIdx, stepX, priceToY, color.copy(alpha = 0.5f), 1.5f)
}

private fun DrawScope.drawPriceTag(
    textMeasurer: TextMeasurer,
    label: String,
    y: Float,
    plotWidth: Float,
    axisWidth: Float,
    bgColor: Color,
    style: TextStyle,
    leftAligned: Boolean = false,
) {
    val tagH = 16.dp.toPx()
    val x = if (leftAligned) 4.dp.toPx() else plotWidth + 2.dp.toPx()
    val w = (axisWidth - 4.dp.toPx()).coerceAtLeast(48.dp.toPx())
    val top = (y - tagH / 2f).coerceAtLeast(0f)
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(x, top),
        size = Size(w, tagH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx()),
    )
    val measured = textMeasurer.measure(label.take(10), style)
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            x + ((w - measured.size.width) / 2f).coerceAtLeast(2f),
            top + ((tagH - measured.size.height) / 2f).coerceAtLeast(0f),
        ),
    )
}
