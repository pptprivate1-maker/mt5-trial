package com.example.ui.charts

import com.example.model.Candle
import kotlin.math.sqrt

data class BollingerBands(
    val middle: List<Double?>,
    val upper: List<Double?>,
    val lower: List<Double?>,
)

data class AutoLevels(
    val support: Double?,
    val resistance: Double?,
)

object IndicatorMath {

    fun toHeikinAshi(candles: List<Candle>): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val result = ArrayList<Candle>(candles.size)
        for (i in candles.indices) {
            val c = candles[i]
            val haClose = (c.open + c.high + c.low + c.close) / 4.0
            val haOpen = if (i == 0) {
                (c.open + c.close) / 2.0
            } else {
                val prev = result[i - 1]
                (prev.open + prev.close) / 2.0
            }
            val haHigh = maxOf(c.high, haOpen, haClose)
            val haLow = minOf(c.low, haOpen, haClose)
            result.add(c.copy(open = haOpen, high = haHigh, low = haLow, close = haClose))
        }
        return result
    }

    fun ema(values: List<Double>, period: Int): List<Double?> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val out = MutableList<Double?>(values.size) { null }
        if (values.size < period) return out
        val k = 2.0 / (period + 1.0)
        var sum = 0.0
        for (i in 0 until period) sum += values[i]
        var prev = sum / period
        out[period - 1] = prev
        for (i in period until values.size) {
            val cur = (values[i] - prev) * k + prev
            out[i] = cur
            prev = cur
        }
        return out
    }

    fun sma(values: List<Double>, period: Int): List<Double?> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val out = MutableList<Double?>(values.size) { null }
        if (values.size < period) return out
        var rolling = 0.0
        for (i in values.indices) {
            rolling += values[i]
            if (i >= period) rolling -= values[i - period]
            if (i >= period - 1) out[i] = rolling / period
        }
        return out
    }

    fun bollinger(values: List<Double>, period: Int = 20, multiplier: Double = 2.0): BollingerBands {
        val mid = sma(values, period)
        val upper = MutableList<Double?>(values.size) { null }
        val lower = MutableList<Double?>(values.size) { null }
        for (i in (period - 1) until values.size) {
            val m = mid[i] ?: continue
            var variance = 0.0
            for (j in (i - period + 1)..i) {
                val d = values[j] - m
                variance += d * d
            }
            val std = sqrt(variance / period)
            upper[i] = m + multiplier * std
            lower[i] = m - multiplier * std
        }
        return BollingerBands(mid, upper, lower)
    }

    fun rsi(values: List<Double>, period: Int = 14): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (values.size <= period) return out
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = values[i] - values[i - 1]
            if (diff >= 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until values.size) {
            val diff = values[i] - values[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    fun autoSupportResistance(candles: List<Candle>): AutoLevels {
        if (candles.size < 10) return AutoLevels(null, null)
        val lookback = candles.takeLast(minOf(candles.size, 60))
        val minLow = lookback.minOf { it.low }
        val maxHigh = lookback.maxOf { it.high }
        return AutoLevels(support = minLow, resistance = maxHigh)
    }
}
