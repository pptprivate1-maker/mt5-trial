package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DemoTradingEngine
import com.example.data.DirectMetaApiClient
import com.example.data.MetaApiBackendClient
import com.example.data.PreferencesRepository
import com.example.data.SecretsConfig
import com.example.model.AccountInfo
import com.example.model.AppTab
import com.example.model.BackendMode
import com.example.model.BridgeAccountSummary
import com.example.model.Candle
import com.example.model.ChartConfig
import com.example.model.ChartPreset
import com.example.model.ChecklistItem
import com.example.model.ClosedTrade
import com.example.model.ConnectionSettings
import com.example.model.CustomPriceLine
import com.example.model.ExecutionNotice
import com.example.model.MarketQuote
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.PropRules
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class MainUiState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isPollingPaused: Boolean = false,
    val currentTab: AppTab = AppTab.HOME,
    val settings: ConnectionSettings = ConnectionSettings(),
    val account: AccountInfo? = null,
    val positions: List<Position> = emptyList(),
    val closedTrades: List<ClosedTrade> = emptyList(),
    val quotes: List<MarketQuote> = emptyList(),
    val equityCurve: List<Double> = emptyList(),
    val chartConfig: ChartConfig = ChartConfig(),
    val candles: List<Candle> = emptyList(),
    val isLiveChartFeed: Boolean = false,
    val presets: List<ChartPreset> = emptyList(),
    val priceLines: List<CustomPriceLine> = emptyList(),
    val checklist: List<ChecklistItem> = emptyList(),
    val connectError: String? = null,
    val lastSyncTimeMs: Long = 0L,
    val notice: ExecutionNotice? = null,
    val isSubmittingOrder: Boolean = false,
    val bridgeAccounts: List<BridgeAccountSummary> = emptyList(),
    val bridgeTotalCount: Int = 0,
    val bridgeOnlineCount: Int = 0,
    val bridgeSearchResults: List<BridgeAccountSummary>? = null,
    val selectedBridgeAccountKey: String = "",
    val hasConfiguredSecrets: Boolean = false,
    val secretsLoadedSummary: String = "",
    val secretsHasToken: Boolean = false,
    val secretsHasPassword: Boolean = false,
    val secretsCanAutoLogin: Boolean = false,
)

class TradingViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesRepository(application)
    private val backend = MetaApiBackendClient()
    private val directMetaApi = DirectMetaApiClient()
    private val demoEngine = DemoTradingEngine()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var activeBearerToken: String? = null // Held ONLY in memory, never saved to disk
    private var lastRemoteError: String? = null
    private val liveEquityCurve = mutableListOf<Double>()

    init {
        viewModelScope.launch {
            val savedSettings = prefs.settingsFlow.first()
            val savedPresets = prefs.loadPresets()
            val savedLines = prefs.loadPriceLines()
            val savedChecklist = prefs.loadChecklist()
            val secrets = SecretsConfig.load()
            val secretMode = secrets.preferredMode
            val inferredMode = when {
                secretMode != null -> secretMode
                secrets.hasMt5Credentials || secrets.login.isNotBlank() || secrets.server.isNotBlank() ->
                    BackendMode.DIRECT_METAAPI
                else -> savedSettings.mode
            }
            val mergedSettings = if (secrets.hasAnyCreds) {
                savedSettings.copy(
                    mode = inferredMode,
                    backendUrl = secrets.backendUrl.ifBlank { savedSettings.backendUrl },
                    lastLogin = secrets.login.ifBlank { savedSettings.lastLogin },
                    lastServer = secrets.server.ifBlank { savedSettings.lastServer },
                )
            } else savedSettings
            demoEngine.updateRules(mergedSettings.rules)

            _uiState.update {
                it.copy(
                    settings = mergedSettings,
                    presets = savedPresets,
                    priceLines = savedLines,
                    checklist = savedChecklist,
                    quotes = demoEngine.getQuotes(),
                    candles = demoEngine.getCandles(it.chartConfig.symbol, it.chartConfig.timeframe),
                    hasConfiguredSecrets = secrets.hasAnyCreds,
                    secretsLoadedSummary = secrets.loadedItemsLabel(),
                    secretsHasToken = secrets.hasMetaApiToken,
                    secretsHasPassword = secrets.hasPassword,
                    secretsCanAutoLogin = secretMode != null,
                    connectError = if (secretMode == null) secrets.missingAutoLoginReason() else null,
                )
            }

            if (secretMode != null) {
                connectFromSecrets()
            }
        }
    }

    fun connectFromSecrets() {
        val secrets = SecretsConfig.load()
        val mode = secrets.preferredMode
        if (mode == null) {
            _uiState.update {
                it.copy(
                    connectError = secrets.missingAutoLoginReason()
                        ?: "Add METAAPI_TOKEN, MT5_LOGIN, MT5_SERVER, and MT5_PASSWORD in AI Studio Secrets, or tap Start for Demo Sandbox."
                )
            }
            return
        }
        val current = _uiState.value.settings
        val tokenToUse = if (mode == BackendMode.DIRECT_METAAPI) {
            secrets.effectiveMetaApiToken
        } else {
            secrets.bridgeToken
        }
        connect(
            mode = mode,
            backendUrl = secrets.backendUrl,
            userId = current.userId,
            bearerToken = tokenToUse,
            login = secrets.login.ifBlank { current.lastLogin },
            server = secrets.server.ifBlank { current.lastServer },
            password = secrets.password,
            rules = current.rules,
        )
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.settings.darkTheme
        _uiState.update { it.copy(settings = it.settings.copy(darkTheme = next)) }
        viewModelScope.launch { prefs.saveDarkTheme(next) }
    }

    fun togglePollingPaused() {
        _uiState.update { it.copy(isPollingPaused = !it.isPollingPaused) }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun clearConnectError() {
        _uiState.update { it.copy(connectError = null) }
    }

    fun updateSettingsDraft(settings: ConnectionSettings) {
        demoEngine.updateRules(settings.rules)
        _uiState.update { it.copy(settings = settings) }
        viewModelScope.launch { prefs.saveSettings(settings) }
    }

    fun connect(
        mode: BackendMode,
        backendUrl: String,
        userId: String,
        bearerToken: String,
        login: String,
        server: String,
        password: String,
        rules: PropRules,
    ) {
        if (_uiState.value.isConnecting) return
        val secrets = SecretsConfig.load()
        val resolvedToken = bearerToken.trim().ifBlank {
            if (mode == BackendMode.DIRECT_METAAPI) secrets.effectiveMetaApiToken else secrets.bridgeToken
        }
        val resolvedPassword = password.ifBlank {
            if (mode != BackendMode.DEMO_SANDBOX) secrets.password else ""
        }
        val newSettings = _uiState.value.settings.copy(
            mode = mode,
            backendUrl = backendUrl.trim(),
            userId = userId.trim(),
            lastLogin = login.trim(),
            lastServer = server.trim(),
            rules = rules.copy(
                dailyStartEquity = if (rules.dailyStartEquity <= 0.0) rules.initialBalance else rules.dailyStartEquity
            ),
        )
        activeBearerToken = resolvedToken.takeIf { it.isNotBlank() }

        _uiState.update {
            it.copy(
                isConnecting = true,
                connectError = null,
                settings = newSettings,
            )
        }

        viewModelScope.launch {
            prefs.saveSettings(newSettings)
            var activeMode = mode
            var result = when (mode) {
                BackendMode.DEMO_SANDBOX -> {
                    delay(450L)
                    demoEngine.connectDemo(login, server, password, newSettings.rules)
                }
                BackendMode.DIRECT_METAAPI -> {
                    directMetaApi.connect(
                        metaApiToken = resolvedToken,
                        login = login,
                        server = server,
                        password = resolvedPassword,
                    )
                }
                else -> {
                    backend.connect(
                        mode = mode,
                        baseUrl = newSettings.backendUrl,
                        userId = newSettings.userId,
                        bearerToken = activeBearerToken,
                        login = login,
                        server = server,
                        password = resolvedPassword,
                        rules = newSettings.rules,
                    )
                }
            }

            // If server doesn't have METAAPI_TOKEN configured, seamlessly try EA Bridge (/bridge)
            if (!result.ok &&
                mode == BackendMode.FULL_METAAPI &&
                (result.errorMessage?.contains("METAAPI_TOKEN", ignoreCase = true) == true)
            ) {
                val bridgeAttempt = backend.connect(
                    mode = BackendMode.EA_BRIDGE,
                    baseUrl = newSettings.backendUrl,
                    userId = newSettings.userId,
                    bearerToken = activeBearerToken,
                    login = login,
                    server = server,
                    password = resolvedPassword,
                    rules = newSettings.rules,
                )
                if (bridgeAttempt.ok) {
                    activeMode = BackendMode.EA_BRIDGE
                    result = bridgeAttempt
                    val bridgeSettings = newSettings.copy(mode = BackendMode.EA_BRIDGE)
                    prefs.saveSettings(bridgeSettings)
                    _uiState.update { it.copy(settings = bridgeSettings) }
                }
            }

            if (result.ok) {
                liveEquityCurve.clear()
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = true,
                        connectError = null,
                        currentTab = AppTab.HOME,
                        notice = ExecutionNotice(
                            message = when (activeMode) {
                                BackendMode.DEMO_SANDBOX -> "Connected to Demo Sandbox (${server.trim()})"
                                BackendMode.DIRECT_METAAPI -> "Connected to MT5 via MetaApi Cloud (${server.trim()})"
                                BackendMode.EA_BRIDGE -> "Connected to MT5 EA Bridge"
                                else -> "Connected to live MT5 backend (${server.trim()})"
                            },
                            isError = false,
                        ),
                    )
                }
                startPolling()
            } else {
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = false,
                        connectError = result.errorMessage ?: "Connection failed.",
                    )
                }
            }
        }
    }

    fun quickStartDemo() {
        val current = _uiState.value.settings
        connect(
            mode = BackendMode.DEMO_SANDBOX,
            backendUrl = current.backendUrl,
            userId = current.userId,
            bearerToken = "",
            login = current.lastLogin.ifBlank { "1234567" },
            server = current.lastServer.ifBlank { "PropFirm-Demo" },
            password = "demo",
            rules = current.rules,
        )
    }

    fun disconnect() {
        pollingJob?.cancel()
        val settings = _uiState.value.settings
        val token = activeBearerToken
        activeBearerToken = null
        viewModelScope.launch {
            when (settings.mode) {
                BackendMode.DEMO_SANDBOX -> Unit
                BackendMode.DIRECT_METAAPI -> directMetaApi.disconnect()
                else -> backend.disconnect(settings.mode, settings.backendUrl, settings.userId, token)
            }
            _uiState.update {
                it.copy(
                    isConnected = false,
                    account = null,
                    positions = emptyList(),
                    bridgeAccounts = emptyList(),
                    bridgeTotalCount = 0,
                    bridgeOnlineCount = 0,
                    bridgeSearchResults = null,
                    selectedBridgeAccountKey = "",
                    connectError = null,
                    notice = ExecutionNotice(message = "Disconnected cleanly. Credentials cleared."),
                )
            }
        }
    }

    fun selectBridgeAccount(accountKey: String) {
        if (accountKey == _uiState.value.selectedBridgeAccountKey) return
        liveEquityCurve.clear()
        if (_uiState.value.settings.mode == BackendMode.DEMO_SANDBOX) {
            demoEngine.selectAccount(accountKey)
            refreshDemoSnapshot()
            return
        }
        _uiState.update { it.copy(selectedBridgeAccountKey = accountKey) }
        viewModelScope.launch { refreshOnce() }
    }

    fun searchBridgeAccounts(query: String) {
        val state = _uiState.value
        if (state.settings.mode == BackendMode.DEMO_SANDBOX) {
            _uiState.update { it.copy(bridgeSearchResults = demoEngine.getAccountSummaries(query)) }
            return
        }
        if (state.settings.mode != BackendMode.EA_BRIDGE) return
        viewModelScope.launch {
            val res = backend.fetchBridgeAccounts(
                baseUrl = state.settings.backendUrl,
                userId = state.settings.userId,
                bearerToken = activeBearerToken,
                query = query,
                limit = 1000,
            )
            if (res != null) {
                _uiState.update { it.copy(bridgeSearchResults = res) }
            }
        }
    }

    fun updateChartConfig(transform: (ChartConfig) -> ChartConfig) {
        val next = transform(_uiState.value.chartConfig)
        _uiState.update {
            it.copy(
                chartConfig = next,
                candles = demoEngine.getCandles(next.symbol, next.timeframe),
            )
        }
        val state = _uiState.value
        if (state.isConnected && state.settings.mode != BackendMode.DEMO_SANDBOX) {
            viewModelScope.launch {
                val liveCandles = if (state.settings.mode == BackendMode.DIRECT_METAAPI) {
                    directMetaApi.fetchCandles(next.symbol, next.timeframe)
                } else {
                    backend.fetchCandles(
                        mode = state.settings.mode,
                        baseUrl = state.settings.backendUrl,
                        userId = state.settings.userId,
                        bearerToken = activeBearerToken,
                        symbol = next.symbol,
                        timeframe = next.timeframe,
                        bridgeAccountKey = state.selectedBridgeAccountKey,
                    )
                }
                val liveQuote = if (state.settings.mode == BackendMode.DIRECT_METAAPI) {
                    directMetaApi.fetchQuote(next.symbol)
                } else {
                    backend.fetchQuote(
                        mode = state.settings.mode,
                        baseUrl = state.settings.backendUrl,
                        userId = state.settings.userId,
                        bearerToken = activeBearerToken,
                        symbol = next.symbol,
                        bridgeAccountKey = state.selectedBridgeAccountKey,
                    )
                }
                if (liveCandles != null || liveQuote != null) {
                    _uiState.update { cur ->
                        val updatedQuotes = if (liveQuote != null) {
                            cur.quotes.map { q ->
                                if (next.symbol.uppercase().startsWith(q.symbol)) {
                                    q.copy(bid = liveQuote.first, ask = liveQuote.second)
                                } else q
                            }
                        } else cur.quotes
                        cur.copy(
                            quotes = updatedQuotes,
                            candles = liveCandles ?: cur.candles,
                            isLiveChartFeed = liveCandles != null,
                        )
                    }
                }
            }
        }
    }

    fun openChartForSymbol(symbol: String) {
        updateChartConfig { it.copy(symbol = symbol) }
        _uiState.update { it.copy(currentTab = AppTab.CHARTS) }
    }

    fun openTradeForSymbol(symbol: String) {
        updateChartConfig { it.copy(symbol = symbol) }
        _uiState.update { it.copy(currentTab = AppTab.TRADE) }
    }

    fun saveChartPreset(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val newPreset = ChartPreset(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            config = _uiState.value.chartConfig,
        )
        val updated = listOf(newPreset) + _uiState.value.presets.filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        }
        _uiState.update {
            it.copy(
                presets = updated,
                notice = ExecutionNotice(message = "Saved chart preset \"$cleanName\""),
            )
        }
        viewModelScope.launch { prefs.savePresets(updated) }
    }

    fun applyChartPreset(preset: ChartPreset) {
        _uiState.update {
            it.copy(
                chartConfig = preset.config,
                candles = demoEngine.getCandles(preset.config.symbol, preset.config.timeframe),
                notice = ExecutionNotice(message = "Applied \"${preset.name}\""),
            )
        }
    }

    fun deleteChartPreset(id: String) {
        val updated = _uiState.value.presets.filterNot { it.id == id }
        _uiState.update { it.copy(presets = updated) }
        viewModelScope.launch { prefs.savePresets(updated) }
    }

    fun addPriceLine(symbol: String, price: Double, label: String, colorHex: Long) {
        if (price <= 0.0) return
        val line = CustomPriceLine(
            id = UUID.randomUUID().toString(),
            symbol = symbol.trim().uppercase(),
            price = price,
            label = label.trim().ifBlank { "S/R" },
            colorHex = colorHex,
        )
        val updated = _uiState.value.priceLines + line
        _uiState.update {
            it.copy(
                priceLines = updated,
                notice = ExecutionNotice(message = "Added level \"${line.label}\" on ${line.symbol}"),
            )
        }
        viewModelScope.launch { prefs.savePriceLines(updated) }
    }

    fun removePriceLine(id: String) {
        val updated = _uiState.value.priceLines.filterNot { it.id == id }
        _uiState.update { it.copy(priceLines = updated) }
        viewModelScope.launch { prefs.savePriceLines(updated) }
    }

    fun toggleChecklist(id: String) {
        val updated = _uiState.value.checklist.map {
            if (it.id == id) it.copy(checked = !it.checked) else it
        }
        _uiState.update { it.copy(checklist = updated) }
        viewModelScope.launch { prefs.saveChecklist(updated) }
    }

    fun placeOrder(
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
    ) {
        val state = _uiState.value
        if (state.isSubmittingOrder) return

        // Client-side pre-check matching prop firm drawdown guard
        val acc = state.account
        if (acc != null && state.settings.rules.isOrderBlocked(acc.equity)) {
            _uiState.update {
                it.copy(
                    notice = ExecutionNotice(
                        message = "Order blocked: Equity is near your ${state.settings.rules.maxDrawdownPct}% max drawdown floor.",
                        isError = true,
                    )
                )
            }
            return
        }

        _uiState.update { it.copy(isSubmittingOrder = true) }
        viewModelScope.launch {
            val res = when (state.settings.mode) {
                BackendMode.DEMO_SANDBOX -> {
                    delay(180L)
                    demoEngine.placeOrder(symbol, side, volume, sl, tp)
                }
                BackendMode.DIRECT_METAAPI -> {
                    directMetaApi.placeOrder(symbol, side, volume, sl, tp, state.settings.rules)
                }
                else -> {
                    backend.placeOrder(
                        mode = state.settings.mode,
                        baseUrl = state.settings.backendUrl,
                        userId = state.settings.userId,
                        bearerToken = activeBearerToken,
                        symbol = symbol,
                        side = side,
                        volume = volume,
                        sl = sl,
                        tp = tp,
                        bridgeAccountKey = state.selectedBridgeAccountKey,
                        rules = state.settings.rules,
                    )
                }
            }
            refreshOnce()
            _uiState.update {
                it.copy(
                    isSubmittingOrder = false,
                    notice = ExecutionNotice(
                        message = "${res.code}: ${res.message}",
                        isError = !res.ok,
                    ),
                )
            }
        }
    }

    fun placeOrderAllOnlineBridge(
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
    ) {
        val state = _uiState.value
        if (state.isSubmittingOrder) return
        if (state.settings.mode == BackendMode.DEMO_SANDBOX) {
            _uiState.update { it.copy(isSubmittingOrder = true) }
            viewModelScope.launch {
                delay(180L)
                val res = demoEngine.placeOrderAllAccounts(symbol, side, volume, sl, tp)
                refreshDemoSnapshot()
                _uiState.update {
                    it.copy(
                        isSubmittingOrder = false,
                        notice = ExecutionNotice(message = res.message, isError = !res.ok),
                    )
                }
            }
            return
        }
        if (state.settings.mode != BackendMode.EA_BRIDGE) return
        _uiState.update { it.copy(isSubmittingOrder = true) }
        viewModelScope.launch {
            val fastRes = backend.placeOrderAllBridge(
                baseUrl = state.settings.backendUrl,
                userId = state.settings.userId,
                bearerToken = activeBearerToken,
                symbol = symbol,
                side = side,
                volume = volume,
                sl = sl,
                tp = tp,
                rules = state.settings.rules,
            )
            if (fastRes.code != "ENDPOINT_MISSING") {
                refreshOnce()
                _uiState.update {
                    it.copy(
                        isSubmittingOrder = false,
                        notice = ExecutionNotice(message = fastRes.message, isError = !fastRes.ok),
                    )
                }
                return@launch
            }

            // Fallback for older mt5-backend deployments without /bridge/order-all
            val allOnline = (backend.fetchBridgeAccounts(
                baseUrl = state.settings.backendUrl,
                userId = state.settings.userId,
                bearerToken = activeBearerToken,
                query = "",
                limit = 1000,
            ) ?: state.bridgeAccounts).filter { it.online }

            if (allOnline.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isSubmittingOrder = false,
                        notice = ExecutionNotice(message = "No online MT5 terminals connected.", isError = true),
                    )
                }
                return@launch
            }

            var okCount = 0
            var blockedCount = 0
            allOnline.forEach { acc ->
                val accRules = state.settings.rules.copy(
                    initialBalance = acc.balance.takeIf { it > 0.0 } ?: state.settings.rules.initialBalance
                )
                if (accRules.isOrderBlocked(acc.equity)) {
                    blockedCount++
                } else {
                    val res = backend.placeOrder(
                        mode = BackendMode.EA_BRIDGE,
                        baseUrl = state.settings.backendUrl,
                        userId = state.settings.userId,
                        bearerToken = activeBearerToken,
                        symbol = symbol,
                        side = side,
                        volume = volume,
                        sl = sl,
                        tp = tp,
                        bridgeAccountKey = acc.accountKey,
                        rules = accRules,
                    )
                    if (res.ok) okCount++
                }
            }
            refreshOnce()
            _uiState.update {
                it.copy(
                    isSubmittingOrder = false,
                    notice = ExecutionNotice(
                        message = "Sent to $okCount/${allOnline.size} online terminals" +
                            if (blockedCount > 0) " ($blockedCount skipped near drawdown)" else "",
                        isError = okCount == 0,
                    ),
                )
            }
        }
    }

    fun closePosition(positionId: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val res = when (state.settings.mode) {
                BackendMode.DEMO_SANDBOX -> demoEngine.closePosition(positionId)
                BackendMode.DIRECT_METAAPI -> directMetaApi.closePosition(positionId)
                else -> backend.closePosition(
                    mode = state.settings.mode,
                    baseUrl = state.settings.backendUrl,
                    userId = state.settings.userId,
                    bearerToken = activeBearerToken,
                    positionId = positionId,
                    bridgeAccountKey = state.selectedBridgeAccountKey,
                )
            }
            refreshOnce()
            _uiState.update {
                it.copy(
                    notice = ExecutionNotice(
                        message = res.message,
                        isError = !res.ok,
                    )
                )
            }
        }
    }

    fun closeAllPositions() {
        val state = _uiState.value
        viewModelScope.launch {
            if (state.settings.mode == BackendMode.DEMO_SANDBOX) {
                val res = demoEngine.closeAllPositions()
                refreshOnce()
                _uiState.update { it.copy(notice = ExecutionNotice(message = res.message, isError = !res.ok)) }
            } else {
                var closed = 0
                state.positions.forEach { p ->
                    val res = if (state.settings.mode == BackendMode.DIRECT_METAAPI) {
                        directMetaApi.closePosition(p.id)
                    } else {
                        backend.closePosition(
                            state.settings.mode,
                            state.settings.backendUrl,
                            state.settings.userId,
                            activeBearerToken,
                            p.id,
                            state.selectedBridgeAccountKey,
                        )
                    }
                    if (res.ok) closed++
                }
                refreshOnce()
                _uiState.update {
                    it.copy(notice = ExecutionNotice(message = "Closed $closed position(s)."))
                }
            }
        }
    }

    fun modifySlTp(positionId: String, sl: Double?, tp: Double?) {
        val state = _uiState.value
        if (state.settings.mode == BackendMode.DEMO_SANDBOX) {
            val res = demoEngine.modifySlTp(positionId, sl, tp)
            refreshDemoSnapshot()
            _uiState.update { it.copy(notice = ExecutionNotice(message = res.message, isError = !res.ok)) }
            return
        }
        viewModelScope.launch {
            val res = if (state.settings.mode == BackendMode.DIRECT_METAAPI) {
                directMetaApi.modifyPosition(positionId, sl, tp)
            } else {
                backend.modifyPosition(
                    mode = state.settings.mode,
                    baseUrl = state.settings.backendUrl,
                    userId = state.settings.userId,
                    bearerToken = activeBearerToken,
                    positionId = positionId,
                    sl = sl,
                    tp = tp,
                    bridgeAccountKey = state.selectedBridgeAccountKey,
                )
            }
            refreshOnce()
            _uiState.update { it.copy(notice = ExecutionNotice(message = res.message, isError = !res.ok)) }
        }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            refreshOnce()
            while (isActive) {
                val interval = _uiState.value.settings.pollIntervalMs.coerceIn(1000L, 10_000L)
                delay(interval)
                if (!_uiState.value.isPollingPaused && _uiState.value.isConnected) {
                    refreshOnce()
                }
            }
        }
    }

    private suspend fun refreshOnce() {
        val state = _uiState.value
        if (state.settings.mode == BackendMode.DEMO_SANDBOX) {
            val autoClosed = demoEngine.tick()
            refreshDemoSnapshot()
            if (autoClosed.isNotEmpty()) {
                val c = autoClosed.first()
                _uiState.update {
                    it.copy(
                        notice = ExecutionNotice(
                            message = "SL/TP hit on ${c.symbol}: ${String.format("%+.2f", c.profit)}",
                            isError = c.profit < 0,
                        )
                    )
                }
            }
        } else {
            val isDirect = state.settings.mode == BackendMode.DIRECT_METAAPI
            val remote = if (isDirect) {
                directMetaApi.fetchState(state.settings.rules)
            } else {
                backend.fetchState(
                    mode = state.settings.mode,
                    baseUrl = state.settings.backendUrl,
                    userId = state.settings.userId,
                    bearerToken = activeBearerToken,
                    fallbackRules = state.settings.rules,
                    bridgeAccountKey = state.selectedBridgeAccountKey,
                )
            }
            val effectiveBridgeKey = remote.activeBridgeKey ?: state.selectedBridgeAccountKey
            val liveQuote = if (isDirect) {
                directMetaApi.fetchQuote(state.chartConfig.symbol)
            } else {
                backend.fetchQuote(
                    mode = state.settings.mode,
                    baseUrl = state.settings.backendUrl,
                    userId = state.settings.userId,
                    bearerToken = activeBearerToken,
                    symbol = state.chartConfig.symbol,
                    bridgeAccountKey = effectiveBridgeKey,
                )
            }
            val liveCandles = if (isDirect) {
                directMetaApi.fetchCandles(state.chartConfig.symbol, state.chartConfig.timeframe)
            } else {
                backend.fetchCandles(
                    mode = state.settings.mode,
                    baseUrl = state.settings.backendUrl,
                    userId = state.settings.userId,
                    bearerToken = activeBearerToken,
                    symbol = state.chartConfig.symbol,
                    timeframe = state.chartConfig.timeframe,
                    bridgeAccountKey = effectiveBridgeKey,
                )
            }

            remote.account?.let { acc ->
                liveEquityCurve.add(acc.equity)
                if (liveEquityCurve.size > 48) liveEquityCurve.removeAt(0)
            }

            demoEngine.tick()
            val mergedQuotes = demoEngine.getQuotes().map { q ->
                val symUpper = q.symbol.uppercase()
                val bulk = remote.bridgeQuotes.entries.firstOrNull {
                    it.key.startsWith(symUpper) || symUpper.startsWith(it.key)
                }?.value
                when {
                    bulk != null -> q.copy(bid = bulk.first, ask = bulk.second)
                    liveQuote != null && state.chartConfig.symbol.uppercase().startsWith(symUpper) ->
                        q.copy(bid = liveQuote.first, ask = liveQuote.second)
                    else -> q
                }
            }
            val nextNotice = if (remote.errorMessage != null) {
                if (remote.errorMessage != lastRemoteError) {
                    lastRemoteError = remote.errorMessage
                    ExecutionNotice(message = remote.errorMessage, isError = true)
                } else null
            } else {
                lastRemoteError = null
                null
            }

            _uiState.update {
                it.copy(
                    account = remote.account ?: it.account,
                    positions = if (remote.connected) remote.positions else it.positions,
                    settings = if (remote.rules != null) it.settings.copy(rules = remote.rules) else it.settings,
                    bridgeAccounts = remote.bridgeAccounts,
                    bridgeTotalCount = remote.bridgeTotalCount,
                    bridgeOnlineCount = remote.bridgeOnlineCount,
                    selectedBridgeAccountKey = effectiveBridgeKey,
                    quotes = mergedQuotes,
                    equityCurve = if (liveEquityCurve.size >= 2) liveEquityCurve.toList() else it.equityCurve,
                    candles = liveCandles ?: demoEngine.getCandles(it.chartConfig.symbol, it.chartConfig.timeframe),
                    isLiveChartFeed = liveCandles != null,
                    lastSyncTimeMs = System.currentTimeMillis(),
                    notice = nextNotice ?: it.notice,
                )
            }
        }
    }

    private fun refreshDemoSnapshot() {
        val cfg = _uiState.value.chartConfig
        val fleet = demoEngine.getAccountSummaries()
        _uiState.update {
            it.copy(
                account = demoEngine.getAccountInfo(),
                positions = demoEngine.getPositions(),
                closedTrades = demoEngine.getClosedTrades(),
                quotes = demoEngine.getQuotes(),
                equityCurve = demoEngine.getEquityCurve(),
                candles = demoEngine.getCandles(cfg.symbol, cfg.timeframe),
                bridgeAccounts = fleet,
                bridgeTotalCount = fleet.size,
                bridgeOnlineCount = fleet.count { acc -> acc.online },
                selectedBridgeAccountKey = demoEngine.selectedAccountKey(),
                settings = it.settings.copy(rules = demoEngine.getActiveRules()),
                isLiveChartFeed = false,
                lastSyncTimeMs = System.currentTimeMillis(),
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
        activeBearerToken = null
    }
}
