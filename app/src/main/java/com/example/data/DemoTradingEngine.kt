package com.example.data

import com.example.model.AccountInfo
import com.example.model.BridgeAccountSummary
import com.example.model.Candle
import com.example.model.ClosedTrade
import com.example.model.DefaultSymbols
import com.example.model.MarketQuote
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.PropRules
import com.example.model.Timeframe
import com.example.model.symbolSpecFor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Free local Demo MT5 sandbox engine clearly surfaced as DEMO SANDBOX in the UI.
 * Hosts a simulated 3-account Prop Firm fleet (FTMO-100K, FundedNext-50K, The5ers-25K)
 * so users can test multi-account switching, live P/L, order placement, SL/TP triggers,
 * drawdown guard blocks, and multi-timeframe charts completely out of the box.
 */
class DemoTradingEngine {

    private data class DemoAccountState(
        val accountKey: String,
        val tag: String,
        val login: String,
        val server: String,
        val currency: String = "USD",
        var balance: Double,
        var rules: PropRules,
        val openPositions: MutableList<Position> = mutableListOf(),
        val closedHistory: MutableList<ClosedTrade> = mutableListOf(),
        val equityCurve: MutableList<Double> = mutableListOf(),
    )

    private val random = Random(System.currentTimeMillis())
    private var nextPosId = 100401L

    private val prices = mutableMapOf<String, Double>()
    private val openChangeBase = mutableMapOf<String, Double>()
    private val dayHigh = mutableMapOf<String, Double>()
    private val dayLow = mutableMapOf<String, Double>()
    private val candlesMap = mutableMapOf<Pair<String, Timeframe>, MutableList<Candle>>()

    private val accounts = linkedMapOf<String, DemoAccountState>()
    private var activeKey: String = "demo-ftmo-100k"

    init {
        resetMarketState()
        seedFleetAccounts(login = "1234567", server = "FTMO-Demo", baseRules = PropRules())
    }

    private fun activeAccount(): DemoAccountState =
        accounts[activeKey] ?: accounts.values.first()

    private fun resetMarketState() {
        prices.clear()
        openChangeBase.clear()
        dayHigh.clear()
        dayLow.clear()
        candlesMap.clear()
        DefaultSymbols.forEach { spec ->
            prices[spec.symbol] = spec.basePrice
            openChangeBase[spec.symbol] = spec.basePrice * (1.0 - random.nextDouble(-0.004, 0.004))
            dayHigh[spec.symbol] = spec.basePrice * 1.003
            dayLow[spec.symbol] = spec.basePrice * 0.997
            Timeframe.entries.forEach { tf ->
                candlesMap[spec.symbol to tf] = generateHistory(spec.symbol, tf, 120)
            }
        }
    }

    private fun seedFleetAccounts(login: String, server: String, baseRules: PropRules) {
        accounts.clear()
        val eurPrice = prices["EURUSD"] ?: 1.08420
        val xauPrice = prices["XAUUSD"] ?: 2648.50
        val gbpPrice = prices["GBPUSD"] ?: 1.26840

        val primaryKey = "demo-primary"
        val primary = DemoAccountState(
            accountKey = primaryKey,
            tag = "FTMO-${(baseRules.initialBalance / 1000).toInt()}K",
            login = login.ifBlank { "1234567" },
            server = server.ifBlank { "PropFirm-Demo" },
            balance = baseRules.initialBalance.coerceAtLeast(100.0),
            rules = baseRules,
        )
        primary.openPositions.add(
            Position(
                id = "${nextPosId++}",
                symbol = "EURUSD",
                side = OrderSide.BUY,
                volume = 0.25,
                openPrice = eurPrice - 0.00145,
                currentPrice = eurPrice,
                sl = eurPrice - 0.00380,
                tp = eurPrice + 0.00420,
                profit = 36.25,
                comment = "London Breakout",
            )
        )
        primary.openPositions.add(
            Position(
                id = "${nextPosId++}",
                symbol = "XAUUSD",
                side = OrderSide.SELL,
                volume = 0.05,
                openPrice = xauPrice - 1.90,
                currentPrice = xauPrice,
                sl = xauPrice + 12.0,
                tp = xauPrice - 22.0,
                profit = -9.50,
                comment = "Range Fade",
            )
        )
        primary.closedHistory.add(
            ClosedTrade(
                id = "CL-9801",
                symbol = "GBPUSD",
                side = OrderSide.BUY,
                volume = 0.20,
                openPrice = 1.26420,
                closePrice = 1.26710,
                profit = 58.00,
                closeTimeMs = System.currentTimeMillis() - 7200_000L,
            )
        )
        primary.closedHistory.add(
            ClosedTrade(
                id = "CL-9802",
                symbol = "USDJPY",
                side = OrderSide.SELL,
                volume = 0.15,
                openPrice = 154.680,
                closePrice = 154.820,
                profit = -13.60,
                closeTimeMs = System.currentTimeMillis() - 3600_000L,
            )
        )
        seedEquityCurve(primary)
        accounts[primaryKey] = primary

        val secondKey = "demo-fundednext-50k"
        val second = DemoAccountState(
            accountKey = secondKey,
            tag = "FundedNext-50K",
            login = "5084219",
            server = "FundedNext-Server",
            balance = 50000.0,
            rules = PropRules(initialBalance = 50000.0, maxDrawdownPct = 10.0, dailyDrawdownPct = 5.0, dailyStartEquity = 50000.0),
        )
        second.openPositions.add(
            Position(
                id = "${nextPosId++}",
                symbol = "GBPUSD",
                side = OrderSide.BUY,
                volume = 0.50,
                openPrice = gbpPrice - 0.00180,
                currentPrice = gbpPrice,
                sl = gbpPrice - 0.00350,
                tp = gbpPrice + 0.00550,
                profit = 90.00,
                comment = "London Sweep",
            )
        )
        seedEquityCurve(second)
        accounts[secondKey] = second

        val thirdKey = "demo-the5ers-25k"
        val third = DemoAccountState(
            accountKey = thirdKey,
            tag = "The5ers-25K",
            login = "2591034",
            server = "The5ers-Demo",
            balance = 25000.0,
            rules = PropRules(initialBalance = 25000.0, maxDrawdownPct = 6.0, dailyDrawdownPct = 3.0, dailyStartEquity = 25000.0),
        )
        seedEquityCurve(third)
        accounts[thirdKey] = third

        activeKey = primaryKey
        recalculateAllAccounts()
    }

    private fun seedEquityCurve(acc: DemoAccountState) {
        acc.equityCurve.clear()
        repeat(24) { idx ->
            val drift = (idx - 12) * (acc.balance * 0.0003) + random.nextDouble(-acc.balance * 0.001, acc.balance * 0.0015)
            acc.equityCurve.add((acc.balance + drift).coerceAtLeast(acc.balance * 0.94))
        }
    }

    fun connectDemo(
        login: String,
        server: String,
        password: String,
        propRules: PropRules,
    ): ConnectResult {
        if (password.equals("wrong", ignoreCase = true)) {
            return ConnectResult(
                false,
                "E_AUTH",
                "E_AUTH: Demo test triggered — login, password, or server is incorrect.",
            )
        }
        if (server.contains("missing", ignoreCase = true)) {
            return ConnectResult(
                false,
                "E_SRV_NOT_FOUND",
                "E_SRV_NOT_FOUND: Server not found. In live mode, upload servers.dat to your MetaApi provisioning profile.",
            )
        }
        val safeLogin = login.trim().ifBlank { "1234567" }
        val safeServer = server.trim().ifBlank { "PropFirm-Demo" }
        seedFleetAccounts(safeLogin, safeServer, propRules)
        return ConnectResult(ok = true)
    }

    fun updateRules(propRules: PropRules) {
        activeAccount().rules = propRules
    }

    fun selectAccount(accountKey: String) {
        if (accounts.containsKey(accountKey)) {
            activeKey = accountKey
        }
    }

    fun selectedAccountKey(): String = activeKey

    fun getAccountSummaries(query: String = ""): List<BridgeAccountSummary> {
        val q = query.trim().lowercase()
        return accounts.values.filter { acc ->
            q.isEmpty() ||
                acc.tag.lowercase().contains(q) ||
                acc.login.lowercase().contains(q) ||
                acc.server.lowercase().contains(q)
        }.map { acc ->
            val equity = acc.balance + acc.openPositions.sumOf { it.profit }
            BridgeAccountSummary(
                accountKey = acc.accountKey,
                tag = acc.tag,
                login = acc.login,
                server = acc.server,
                currency = acc.currency,
                balance = acc.balance,
                equity = equity,
                openCount = acc.openPositions.size,
                online = true,
            )
        }
    }

    fun tick(): List<ClosedTrade> {
        val autoClosedForActive = mutableListOf<ClosedTrade>()
        val now = System.currentTimeMillis()

        DefaultSymbols.forEach { spec ->
            val current = prices[spec.symbol] ?: spec.basePrice
            val stepScale = when (spec.symbol) {
                "EURUSD", "GBPUSD" -> spec.pipSize * 1.8
                "USDJPY" -> spec.pipSize * 2.2
                "XAUUSD" -> spec.pipSize * 3.5
                "US30" -> spec.pipSize * 6.0
                "BTCUSD" -> spec.pipSize * 28.0
                else -> spec.pipSize * 2.0
            }
            val delta = (random.nextDouble() - 0.495) * stepScale * 2.0
            val next = (current + delta).coerceAtLeast(spec.pipSize * 10)
            prices[spec.symbol] = next
            dayHigh[spec.symbol] = max(dayHigh[spec.symbol] ?: next, next)
            dayLow[spec.symbol] = min(dayLow[spec.symbol] ?: next, next)

            Timeframe.entries.forEach { tf ->
                val list = candlesMap.getOrPut(spec.symbol to tf) {
                    generateHistory(spec.symbol, tf, 120)
                }
                val tfMs = tf.minutes * 60_000L
                val last = list.last()
                if (now - last.timeMs >= tfMs) {
                    list.add(
                        Candle(
                            timeMs = now,
                            open = last.close,
                            high = max(last.close, next),
                            low = min(last.close, next),
                            close = next,
                            volume = random.nextDouble(40.0, 260.0),
                        )
                    )
                    if (list.size > 200) list.removeAt(0)
                } else {
                    list[list.lastIndex] = last.copy(
                        high = max(last.high, next),
                        low = min(last.low, next),
                        close = next,
                        volume = last.volume + random.nextDouble(1.0, 12.0),
                    )
                }
            }
        }

        accounts.values.forEach { acc ->
            val iter = acc.openPositions.listIterator()
            while (iter.hasNext()) {
                val pos = iter.next()
                val updated = recalculateSingle(pos)
                val hitSl = updated.sl != null && (
                    (updated.side == OrderSide.BUY && updated.currentPrice <= updated.sl) ||
                        (updated.side == OrderSide.SELL && updated.currentPrice >= updated.sl)
                    )
                val hitTp = updated.tp != null && (
                    (updated.side == OrderSide.BUY && updated.currentPrice >= updated.tp) ||
                        (updated.side == OrderSide.SELL && updated.currentPrice <= updated.tp)
                    )
                if (hitSl || hitTp) {
                    val closePrice = if (hitSl) updated.sl!! else updated.tp!!
                    val realized = computeProfit(updated.symbol, updated.side, updated.volume, updated.openPrice, closePrice)
                    acc.balance += realized
                    val closed = ClosedTrade(
                        id = "CL-${updated.id}",
                        symbol = updated.symbol,
                        side = updated.side,
                        volume = updated.volume,
                        openPrice = updated.openPrice,
                        closePrice = closePrice,
                        profit = realized,
                        closeTimeMs = now,
                    )
                    acc.closedHistory.add(0, closed)
                    if (acc.accountKey == activeKey) {
                        autoClosedForActive.add(closed)
                    }
                    iter.remove()
                } else {
                    iter.set(updated)
                }
            }
            val eq = acc.balance + acc.openPositions.sumOf { it.profit }
            acc.equityCurve.add(eq)
            if (acc.equityCurve.size > 48) acc.equityCurve.removeAt(0)
        }

        return autoClosedForActive
    }

    fun getAccountInfo(): AccountInfo = buildAccountInfo(activeAccount())

    private fun buildAccountInfo(acc: DemoAccountState): AccountInfo {
        val floating = acc.openPositions.sumOf { it.profit }
        val equity = acc.balance + floating
        val marginUsed = acc.openPositions.sumOf { pos ->
            val spec = symbolSpecFor(pos.symbol)
            val notional = pos.volume * spec.contractSize * pos.openPrice
            val fxNotional = if (pos.symbol.contains("JPY")) notional / 154.0 else notional
            fxNotional / 100.0
        }
        return AccountInfo(
            login = acc.login,
            server = acc.server,
            currency = acc.currency,
            balance = acc.balance,
            equity = equity,
            margin = marginUsed,
            freeMargin = (equity - marginUsed).coerceAtLeast(0.0),
            leverage = 100,
            name = "${acc.tag} (Demo)",
        )
    }

    fun getActiveRules(): PropRules = activeAccount().rules

    fun getPositions(): List<Position> = activeAccount().openPositions.toList()

    fun getClosedTrades(): List<ClosedTrade> = activeAccount().closedHistory.toList()

    fun getEquityCurve(): List<Double> = activeAccount().equityCurve.toList()

    fun getQuotes(): List<MarketQuote> = DefaultSymbols.map { spec ->
        val bid = prices[spec.symbol] ?: spec.basePrice
        val base = openChangeBase[spec.symbol] ?: spec.basePrice
        val pct = if (base > 0.0) ((bid - base) / base) * 100.0 else 0.0
        MarketQuote(
            symbol = spec.symbol,
            bid = bid,
            ask = bid + spec.spreadPrice,
            changePct = pct,
            high24h = dayHigh[spec.symbol] ?: (bid + spec.spreadPrice * 4),
            low24h = dayLow[spec.symbol] ?: (bid - spec.spreadPrice * 4),
        )
    }

    fun getCandles(symbol: String, timeframe: Timeframe): List<Candle> {
        val normalized = normalizeSymbol(symbol)
        return candlesMap.getOrPut(normalized to timeframe) {
            generateHistory(normalized, timeframe, 120)
        }.toList()
    }

    fun currentQuote(symbol: String): MarketQuote {
        val normalized = normalizeSymbol(symbol)
        val spec = symbolSpecFor(normalized)
        val bid = prices.getOrPut(normalized) { spec.basePrice }
        val base = openChangeBase.getOrPut(normalized) { spec.basePrice }
        val pct = if (base > 0.0) ((bid - base) / base) * 100.0 else 0.0
        return MarketQuote(
            symbol = symbol.trim().uppercase(),
            bid = bid,
            ask = bid + spec.spreadPrice,
            changePct = pct,
            high24h = dayHigh[normalized] ?: bid,
            low24h = dayLow[normalized] ?: bid,
        )
    }

    fun placeOrder(
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
    ): OrderResult = placeOrderOnAccount(activeAccount(), symbol, side, volume, sl, tp)

    fun placeOrderAllAccounts(
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
    ): OrderResult {
        var okCount = 0
        var blockedCount = 0
        accounts.values.forEach { acc ->
            val res = placeOrderOnAccount(acc, symbol, side, volume, sl, tp)
            if (res.ok) okCount++ else if (res.code == "DRAWDOWN_BLOCKED") blockedCount++
        }
        return OrderResult(
            ok = okCount > 0,
            code = if (okCount > 0) "TRADE_RETCODE_DONE" else "DRAWDOWN_BLOCKED",
            message = "Executed ${side.label} $volume ${symbol.trim().uppercase()} on $okCount/${accounts.size} demo terminals" +
                if (blockedCount > 0) " ($blockedCount blocked near drawdown)" else "",
        )
    }

    private fun placeOrderOnAccount(
        acc: DemoAccountState,
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
    ): OrderResult {
        val info = buildAccountInfo(acc)
        if (acc.rules.isOrderBlocked(info.equity)) {
            return OrderResult(
                ok = false,
                code = "DRAWDOWN_BLOCKED",
                message = "Drawdown limit guard: equity is near your ${acc.rules.maxDrawdownPct}% max drawdown floor.",
            )
        }
        if (volume <= 0.0) {
            return OrderResult(false, "INVALID_VOLUME", "Volume must be greater than 0.00.")
        }
        val cleanSymbol = symbol.trim().uppercase()
        val spec = symbolSpecFor(cleanSymbol)
        val quote = currentQuote(cleanSymbol)
        val entry = if (side == OrderSide.BUY) quote.ask else quote.bid
        val pos = Position(
            id = "${nextPosId++}",
            symbol = cleanSymbol,
            side = side,
            volume = volume,
            openPrice = entry,
            currentPrice = if (side == OrderSide.BUY) quote.bid else quote.ask,
            sl = sl?.takeIf { it > 0.0 },
            tp = tp?.takeIf { it > 0.0 },
            profit = computeProfit(
                cleanSymbol,
                side,
                volume,
                entry,
                if (side == OrderSide.BUY) quote.bid else quote.ask,
            ),
            comment = "tradepulse-demo",
        )
        acc.openPositions.add(0, pos)
        return OrderResult(
            ok = true,
            code = "TRADE_RETCODE_DONE",
            message = "${side.label} $volume $cleanSymbol @ ${String.format("%.${spec.digits}f", entry)}",
        )
    }

    fun closePosition(positionId: String): OrderResult {
        val acc = activeAccount()
        val index = acc.openPositions.indexOfFirst { it.id == positionId }
        if (index < 0) return OrderResult(false, "NOT_FOUND", "Position already closed.")
        val pos = acc.openPositions.removeAt(index)
        acc.balance += pos.profit
        acc.closedHistory.add(
            0,
            ClosedTrade(
                id = "CL-${pos.id}",
                symbol = pos.symbol,
                side = pos.side,
                volume = pos.volume,
                openPrice = pos.openPrice,
                closePrice = pos.currentPrice,
                profit = pos.profit,
            )
        )
        return OrderResult(
            ok = true,
            code = "TRADE_RETCODE_DONE",
            message = "Closed ${pos.symbol} (${String.format("%+.2f", pos.profit)})",
        )
    }

    fun closeAllPositions(): OrderResult {
        val acc = activeAccount()
        if (acc.openPositions.isEmpty()) return OrderResult(false, "EMPTY", "No open positions to close.")
        var total = 0.0
        val count = acc.openPositions.size
        acc.openPositions.toList().forEach { pos ->
            total += pos.profit
            acc.balance += pos.profit
            acc.closedHistory.add(
                0,
                ClosedTrade(
                    id = "CL-${pos.id}",
                    symbol = pos.symbol,
                    side = pos.side,
                    volume = pos.volume,
                    openPrice = pos.openPrice,
                    closePrice = pos.currentPrice,
                    profit = pos.profit,
                )
            )
        }
        acc.openPositions.clear()
        return OrderResult(
            ok = true,
            code = "TRADE_RETCODE_DONE",
            message = "Closed $count position(s), net ${String.format("%+.2f", total)}",
        )
    }

    fun modifySlTp(positionId: String, sl: Double?, tp: Double?): OrderResult {
        val acc = activeAccount()
        val index = acc.openPositions.indexOfFirst { it.id == positionId }
        if (index < 0) return OrderResult(false, "NOT_FOUND", "Position not found.")
        acc.openPositions[index] = acc.openPositions[index].copy(
            sl = sl?.takeIf { it > 0.0 },
            tp = tp?.takeIf { it > 0.0 },
        )
        return OrderResult(true, "TRADE_RETCODE_DONE", "Updated SL/TP for ${acc.openPositions[index].symbol}")
    }

    private fun recalculateAllAccounts() {
        accounts.values.forEach { acc ->
            for (i in acc.openPositions.indices) {
                acc.openPositions[i] = recalculateSingle(acc.openPositions[i])
            }
        }
    }

    private fun recalculateSingle(pos: Position): Position {
        val normalized = normalizeSymbol(pos.symbol)
        val spec = symbolSpecFor(normalized)
        val bid = prices[normalized] ?: pos.currentPrice
        val closeQuote = if (pos.side == OrderSide.BUY) bid else bid + spec.spreadPrice
        val profit = computeProfit(pos.symbol, pos.side, pos.volume, pos.openPrice, closeQuote)
        return pos.copy(currentPrice = closeQuote, profit = profit)
    }

    private fun computeProfit(
        symbol: String,
        side: OrderSide,
        volume: Double,
        openPrice: Double,
        closePrice: Double,
    ): Double {
        val spec = symbolSpecFor(symbol)
        val diff = if (side == OrderSide.BUY) (closePrice - openPrice) else (openPrice - closePrice)
        val raw = diff * volume * spec.contractSize
        return if (symbol.uppercase().contains("JPY")) raw / max(1.0, closePrice) else raw
    }

    private fun normalizeSymbol(symbol: String): String {
        val upper = symbol.trim().uppercase()
        return DefaultSymbols.firstOrNull { upper.startsWith(it.symbol) }?.symbol ?: upper
    }

    private fun generateHistory(symbol: String, timeframe: Timeframe, count: Int): MutableList<Candle> {
        val spec = symbolSpecFor(symbol)
        val endPrice = prices[symbol] ?: spec.basePrice
        val stepVol = when (symbol) {
            "EURUSD", "GBPUSD" -> spec.pipSize * 4.5
            "USDJPY" -> spec.pipSize * 6.5
            "XAUUSD" -> spec.pipSize * 14.0
            "US30" -> spec.pipSize * 28.0
            "BTCUSD" -> spec.pipSize * 140.0
            else -> spec.pipSize * 5.0
        } * when (timeframe) {
            Timeframe.M1 -> 0.55
            Timeframe.M5 -> 0.85
            Timeframe.M15 -> 1.15
            Timeframe.H1 -> 1.75
            Timeframe.H4 -> 2.4
            Timeframe.D1 -> 3.4
        }

        val now = System.currentTimeMillis()
        val tfMs = timeframe.minutes * 60_000L
        val reversed = ArrayList<Candle>(count)
        var close = endPrice
        var trend = (random.nextDouble() - 0.5) * stepVol * 0.4

        for (i in 0 until count) {
            if (i % 14 == 0) trend = (random.nextDouble() - 0.5) * stepVol * 0.5
            val body = (random.nextDouble() - 0.5) * stepVol * 1.4 + trend
            val open = (close - body).coerceAtLeast(spec.pipSize * 10)
            val wickUp = abs(random.nextDouble()) * stepVol * 0.9
            val wickDown = abs(random.nextDouble()) * stepVol * 0.9
            val high = max(open, close) + wickUp
            val low = (min(open, close) - wickDown).coerceAtLeast(spec.pipSize * 5)
            val volume = random.nextDouble(80.0, 620.0)
            reversed.add(
                Candle(
                    timeMs = now - (i * tfMs),
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = volume,
                )
            )
            close = open
        }
        return reversed.asReversed().toMutableList()
    }
}
