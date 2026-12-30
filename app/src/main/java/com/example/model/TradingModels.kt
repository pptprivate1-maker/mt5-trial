package com.example.model

import java.util.Locale
import kotlin.math.abs

enum class BackendMode(val label: String) {
    DEMO_SANDBOX("Demo Sandbox"),
    DIRECT_METAAPI("Direct MetaApi Cloud"),
    EA_BRIDGE("MT5 EA Bridge (/bridge)"),
    FULL_METAAPI("MetaApi Backend (/mt5)"),
    LOCAL_SERVER("Local server.mjs (/api)"),
}

enum class AppTab(val label: String) {
    HOME("Home"),
    CHARTS("Charts"),
    TRADE("Trade"),
    POSITIONS("Positions"),
    SETUP("Setup"),
}

enum class ChartType(val label: String) {
    CANDLES("Candles"),
    HEIKIN_ASHI("Heikin-Ashi"),
    LINE("Line"),
    AREA("Area"),
}

enum class Timeframe(val label: String, val minutes: Int) {
    M1("M1", 1),
    M5("M5", 5),
    M15("M15", 15),
    H1("H1", 60),
    H4("H4", 240),
    D1("D1", 1440),
}

enum class SubPanelType(val label: String) {
    NONE("None"),
    VOLUME("Volume"),
    RSI("RSI (14)"),
}

enum class ChartColorTheme(val label: String, val bullHex: Long, val bearHex: Long) {
    EMERALD_CRIMSON("Classic Green/Red", 0xFF10B981, 0xFFEF4444),
    CYAN_MAGENTA("Cyber Cyan/Rose", 0xFF06B6D4, 0xFFF43F5E),
    GOLD_SLATE("Gold/Crimson", 0xFFF59E0B, 0xFFDC2626),
    HOLLOW_MONO("Emerald/Amber", 0xFF34D399, 0xFFFB923C),
}

enum class OrderSide(val label: String, val apiValue: String) {
    BUY("BUY", "buy"),
    SELL("SELL", "sell"),
}

data class AccountInfo(
    val login: String,
    val server: String,
    val currency: String = "USD",
    val balance: Double,
    val equity: Double,
    val margin: Double = 0.0,
    val freeMargin: Double = equity,
    val leverage: Int = 100,
    val name: String = "MT5 Trader",
) {
    val floatingPnl: Double get() = equity - balance
    val marginLevel: Double get() = if (margin > 0.0) (equity / margin) * 100.0 else 0.0
}

data class PropRules(
    val initialBalance: Double = 10000.0,
    val maxDrawdownPct: Double = 10.0,
    val dailyDrawdownPct: Double = 5.0,
    val dailyStartEquity: Double = 10000.0,
    val safetyBufferPct: Double = 1.0,
) {
    val maxDrawdownLimit: Double get() = initialBalance * (maxDrawdownPct / 100.0)
    val maxDrawdownFloor: Double get() = initialBalance - maxDrawdownLimit
    val safetyBlockFloor: Double get() = maxDrawdownFloor + (initialBalance * (safetyBufferPct / 100.0))

    val dailyDrawdownLimit: Double get() = dailyStartEquity * (dailyDrawdownPct / 100.0)
    val dailyDrawdownFloor: Double get() = dailyStartEquity - dailyDrawdownLimit

    fun drawdownUsed(equity: Double): Double = (initialBalance - equity).coerceAtLeast(0.0)

    fun drawdownProgress(equity: Double): Float {
        if (maxDrawdownLimit <= 0.0) return 0f
        return (drawdownUsed(equity) / maxDrawdownLimit).toFloat().coerceIn(0f, 1f)
    }

    fun dailyDrawdownUsed(equity: Double): Double = (dailyStartEquity - equity).coerceAtLeast(0.0)

    fun dailyDrawdownProgress(equity: Double): Float {
        if (dailyDrawdownLimit <= 0.0) return 0f
        return (dailyDrawdownUsed(equity) / dailyDrawdownLimit).toFloat().coerceIn(0f, 1f)
    }

    fun isOrderBlocked(equity: Double): Boolean {
        return initialBalance > 0.0 && equity <= safetyBlockFloor
    }
}

data class Position(
    val id: String,
    val symbol: String,
    val side: OrderSide,
    val volume: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val sl: Double? = null,
    val tp: Double? = null,
    val profit: Double,
    val swap: Double = 0.0,
    val openTimeMs: Long = System.currentTimeMillis(),
    val comment: String = "tradepulse",
)

data class ClosedTrade(
    val id: String,
    val symbol: String,
    val side: OrderSide,
    val volume: Double,
    val openPrice: Double,
    val closePrice: Double,
    val profit: Double,
    val closeTimeMs: Long = System.currentTimeMillis(),
)

data class Candle(
    val timeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
)

data class SymbolSpec(
    val symbol: String,
    val displayName: String,
    val category: String,
    val digits: Int,
    val basePrice: Double,
    val pipSize: Double,
    val typicalSpreadPips: Double,
    val contractSize: Double,
    val defaultLot: Double = 0.10,
) {
    val spreadPrice: Double get() = typicalSpreadPips * pipSize
}

val DefaultSymbols = listOf(
    SymbolSpec("EURUSD", "Euro / US Dollar", "Forex", 5, 1.08420, 0.0001, 0.9, 100000.0, 0.10),
    SymbolSpec("GBPUSD", "British Pound / USD", "Forex", 5, 1.26840, 0.0001, 1.2, 100000.0, 0.10),
    SymbolSpec("XAUUSD", "Gold / US Dollar", "Metals", 2, 2648.50, 0.10, 1.8, 100.0, 0.05),
    SymbolSpec("USDJPY", "US Dollar / Yen", "Forex", 3, 154.320, 0.01, 1.1, 100000.0, 0.10),
    SymbolSpec("US30", "Wall Street 30", "Indices", 1, 43240.0, 1.0, 2.5, 1.0, 0.50),
    SymbolSpec("BTCUSD", "Bitcoin / USD", "Crypto", 2, 96840.0, 1.0, 18.0, 1.0, 0.02),
)

fun symbolSpecFor(symbol: String): SymbolSpec {
    val upper = symbol.trim().uppercase(Locale.US)
    DefaultSymbols.firstOrNull { upper.startsWith(it.symbol) }?.let {
        return it.copy(symbol = upper)
    }
    val digits = when {
        upper.contains("JPY") -> 3
        upper.contains("XAU") || upper.contains("BTC") -> 2
        upper.contains("US30") || upper.contains("NAS") || upper.contains("SPX") -> 1
        else -> 5
    }
    val pip = when (digits) {
        5 -> 0.0001
        3 -> 0.01
        2 -> 0.10
        else -> 1.0
    }
    return SymbolSpec(upper, upper, "Custom", digits, 1.1000, pip, 1.5, 100000.0, 0.10)
}

data class CustomPriceLine(
    val id: String,
    val symbol: String,
    val price: Double,
    val label: String,
    val colorHex: Long = 0xFF38BDF8,
)

data class ChartConfig(
    val symbol: String = "EURUSD",
    val timeframe: Timeframe = Timeframe.M15,
    val chartType: ChartType = ChartType.CANDLES,
    val showEma9: Boolean = true,
    val showEma21: Boolean = true,
    val showSma50: Boolean = false,
    val showBollinger: Boolean = false,
    val showPositions: Boolean = true,
    val showGrid: Boolean = true,
    val subPanel: SubPanelType = SubPanelType.RSI,
    val colorTheme: ChartColorTheme = ChartColorTheme.EMERALD_CRIMSON,
    val showAutoSR: Boolean = true,
)

data class ChartPreset(
    val id: String,
    val name: String,
    val config: ChartConfig,
)

data class MarketQuote(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val changePct: Double,
    val high24h: Double,
    val low24h: Double,
)

data class ChecklistItem(
    val id: String,
    val title: String,
    val detail: String,
    val checked: Boolean = false,
)

data class ConnectionSettings(
    val mode: BackendMode = BackendMode.DEMO_SANDBOX,
    val backendUrl: String = "",
    val userId: String = "trader-01",
    val lastLogin: String = "1234567",
    val lastServer: String = "PropFirm-Demo",
    val pollIntervalMs: Long = 2500L,
    val darkTheme: Boolean = true,
    val rules: PropRules = PropRules(),
)

data class BridgeAccountSummary(
    val accountKey: String,
    val tag: String,
    val login: String,
    val server: String,
    val currency: String,
    val balance: Double,
    val equity: Double,
    val openCount: Int,
    val online: Boolean,
)

data class ExecutionNotice(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val isError: Boolean = false,
)

fun formatPrice(price: Double, digits: Int): String =
    String.format(Locale.US, "%.${digits.coerceIn(0, 6)}f", price)

fun formatMoney(amount: Double, currency: String = "USD", showSign: Boolean = false): String {
    val absVal = abs(amount)
    val formatted = String.format(Locale.US, "%,.2f", absVal)
    val sign = when {
        amount < -0.004 -> "-"
        showSign && amount > 0.004 -> "+"
        else -> ""
    }
    return when (currency.uppercase(Locale.US)) {
        "USD" -> "$sign$$formatted"
        "EUR" -> "${sign}€$formatted"
        "GBP" -> "${sign}£$formatted"
        "INR" -> "${sign}₹$formatted"
        else -> "$sign$formatted $currency"
    }
}
