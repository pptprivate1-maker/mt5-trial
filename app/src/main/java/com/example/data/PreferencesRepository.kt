package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BackendMode
import com.example.model.ChartColorTheme
import com.example.model.ChartConfig
import com.example.model.ChartPreset
import com.example.model.ChartType
import com.example.model.ChecklistItem
import com.example.model.ConnectionSettings
import com.example.model.CustomPriceLine
import com.example.model.PropRules
import com.example.model.SubPanelType
import com.example.model.Timeframe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.tradePulseStore: DataStore<Preferences> by preferencesDataStore(name = "tradepulse_prefs")

/**
 * Persists only non-sensitive UI preferences, prop-firm rules, custom chart presets,
 * drawing lines, and setup checklist progress. Trading passwords and MetaApi tokens
 * are NEVER stored here.
 */
class PreferencesRepository(private val context: Context) {

    private object Keys {
        val MODE = stringPreferencesKey("backend_mode")
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val USER_ID = stringPreferencesKey("user_id")
        val LAST_LOGIN = stringPreferencesKey("last_login")
        val LAST_SERVER = stringPreferencesKey("last_server")
        val POLL_MS = longPreferencesKey("poll_ms")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val INITIAL_BALANCE = doublePreferencesKey("initial_balance")
        val MAX_DD_PCT = doublePreferencesKey("max_dd_pct")
        val DAILY_DD_PCT = doublePreferencesKey("daily_dd_pct")
        val DAILY_START_EQUITY = doublePreferencesKey("daily_start_equity")
        val CHART_PRESETS_JSON = stringPreferencesKey("chart_presets_json")
        val PRICE_LINES_JSON = stringPreferencesKey("price_lines_json")
        val CHECKLIST_JSON = stringPreferencesKey("checklist_json")
    }

    val settingsFlow: Flow<ConnectionSettings> = context.tradePulseStore.data.map { prefs ->
        val mode = runCatching {
            BackendMode.valueOf(prefs[Keys.MODE] ?: BackendMode.DEMO_SANDBOX.name)
        }.getOrDefault(BackendMode.DEMO_SANDBOX)
        val initBal = prefs[Keys.INITIAL_BALANCE] ?: 10000.0
        ConnectionSettings(
            mode = mode,
            backendUrl = prefs[Keys.BACKEND_URL] ?: "",
            userId = prefs[Keys.USER_ID] ?: "trader-01",
            lastLogin = prefs[Keys.LAST_LOGIN] ?: "1234567",
            lastServer = prefs[Keys.LAST_SERVER] ?: "PropFirm-Demo",
            pollIntervalMs = prefs[Keys.POLL_MS] ?: 2500L,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            rules = PropRules(
                initialBalance = initBal,
                maxDrawdownPct = prefs[Keys.MAX_DD_PCT] ?: 10.0,
                dailyDrawdownPct = prefs[Keys.DAILY_DD_PCT] ?: 5.0,
                dailyStartEquity = prefs[Keys.DAILY_START_EQUITY] ?: initBal,
            ),
        )
    }

    suspend fun saveSettings(settings: ConnectionSettings) {
        context.tradePulseStore.edit { prefs ->
            prefs[Keys.MODE] = settings.mode.name
            prefs[Keys.BACKEND_URL] = settings.backendUrl.trim()
            prefs[Keys.USER_ID] = settings.userId.trim()
            prefs[Keys.LAST_LOGIN] = settings.lastLogin.trim()
            prefs[Keys.LAST_SERVER] = settings.lastServer.trim()
            prefs[Keys.POLL_MS] = settings.pollIntervalMs
            prefs[Keys.DARK_THEME] = settings.darkTheme
            prefs[Keys.INITIAL_BALANCE] = settings.rules.initialBalance
            prefs[Keys.MAX_DD_PCT] = settings.rules.maxDrawdownPct
            prefs[Keys.DAILY_DD_PCT] = settings.rules.dailyDrawdownPct
            prefs[Keys.DAILY_START_EQUITY] = settings.rules.dailyStartEquity
        }
    }

    suspend fun saveDarkTheme(darkTheme: Boolean) {
        context.tradePulseStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = darkTheme
        }
    }

    suspend fun loadPresets(): List<ChartPreset> {
        val raw = context.tradePulseStore.data.first()[Keys.CHART_PRESETS_JSON] ?: return defaultPresets()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cfg = o.getJSONObject("config")
                    add(
                        ChartPreset(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            config = ChartConfig(
                                symbol = cfg.optString("symbol", "EURUSD"),
                                timeframe = runCatching {
                                    Timeframe.valueOf(cfg.optString("timeframe", Timeframe.M15.name))
                                }.getOrDefault(Timeframe.M15),
                                chartType = runCatching {
                                    ChartType.valueOf(cfg.optString("chartType", ChartType.CANDLES.name))
                                }.getOrDefault(ChartType.CANDLES),
                                showEma9 = cfg.optBoolean("showEma9", true),
                                showEma21 = cfg.optBoolean("showEma21", true),
                                showSma50 = cfg.optBoolean("showSma50", false),
                                showBollinger = cfg.optBoolean("showBollinger", false),
                                showPositions = cfg.optBoolean("showPositions", true),
                                showGrid = cfg.optBoolean("showGrid", true),
                                subPanel = runCatching {
                                    SubPanelType.valueOf(cfg.optString("subPanel", SubPanelType.RSI.name))
                                }.getOrDefault(SubPanelType.RSI),
                                colorTheme = runCatching {
                                    ChartColorTheme.valueOf(
                                        cfg.optString("colorTheme", ChartColorTheme.EMERALD_CRIMSON.name)
                                    )
                                }.getOrDefault(ChartColorTheme.EMERALD_CRIMSON),
                                showAutoSR = cfg.optBoolean("showAutoSR", true),
                            ),
                        )
                    )
                }
            }
        }.getOrElse { defaultPresets() }
    }

    suspend fun savePresets(presets: List<ChartPreset>) {
        val arr = JSONArray()
        presets.forEach { preset ->
            val cfg = preset.config
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put(
                        "config",
                        JSONObject().apply {
                            put("symbol", cfg.symbol)
                            put("timeframe", cfg.timeframe.name)
                            put("chartType", cfg.chartType.name)
                            put("showEma9", cfg.showEma9)
                            put("showEma21", cfg.showEma21)
                            put("showSma50", cfg.showSma50)
                            put("showBollinger", cfg.showBollinger)
                            put("showPositions", cfg.showPositions)
                            put("showGrid", cfg.showGrid)
                            put("subPanel", cfg.subPanel.name)
                            put("colorTheme", cfg.colorTheme.name)
                            put("showAutoSR", cfg.showAutoSR)
                        }
                    )
                }
            )
        }
        context.tradePulseStore.edit { it[Keys.CHART_PRESETS_JSON] = arr.toString() }
    }

    suspend fun loadPriceLines(): List<CustomPriceLine> {
        val raw = context.tradePulseStore.data.first()[Keys.PRICE_LINES_JSON] ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CustomPriceLine(
                            id = o.getString("id"),
                            symbol = o.getString("symbol"),
                            price = o.getDouble("price"),
                            label = o.optString("label", "Alert"),
                            colorHex = o.optLong("colorHex", 0xFF38BDF8),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun savePriceLines(lines: List<CustomPriceLine>) {
        val arr = JSONArray()
        lines.forEach { line ->
            arr.put(
                JSONObject().apply {
                    put("id", line.id)
                    put("symbol", line.symbol)
                    put("price", line.price)
                    put("label", line.label)
                    put("colorHex", line.colorHex)
                }
            )
        }
        context.tradePulseStore.edit { it[Keys.PRICE_LINES_JSON] = arr.toString() }
    }

    suspend fun loadChecklist(): List<ChecklistItem> {
        val raw = context.tradePulseStore.data.first()[Keys.CHECKLIST_JSON] ?: return defaultChecklist()
        val checkedMap = runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k -> put(k, obj.optBoolean(k, false)) }
            }
        }.getOrDefault(emptyMap())
        return defaultChecklist().map { it.copy(checked = checkedMap[it.id] ?: false) }
    }

    suspend fun saveChecklist(items: List<ChecklistItem>) {
        val obj = JSONObject()
        items.forEach { obj.put(it.id, it.checked) }
        context.tradePulseStore.edit { it[Keys.CHECKLIST_JSON] = obj.toString() }
    }

    private fun defaultPresets(): List<ChartPreset> = listOf(
        ChartPreset(
            id = "scalp-m5",
            name = "Scalp M5",
            config = ChartConfig(
                symbol = "EURUSD",
                timeframe = Timeframe.M5,
                chartType = ChartType.CANDLES,
                showEma9 = true,
                showEma21 = true,
                showSma50 = false,
                showBollinger = false,
                subPanel = SubPanelType.RSI,
                colorTheme = ChartColorTheme.EMERALD_CRIMSON,
            ),
        ),
        ChartPreset(
            id = "gold-swing",
            name = "Gold Swing",
            config = ChartConfig(
                symbol = "XAUUSD",
                timeframe = Timeframe.H1,
                chartType = ChartType.HEIKIN_ASHI,
                showEma9 = false,
                showEma21 = true,
                showSma50 = true,
                showBollinger = true,
                subPanel = SubPanelType.VOLUME,
                colorTheme = ChartColorTheme.GOLD_SLATE,
            ),
        ),
        ChartPreset(
            id = "clean-price",
            name = "Clean Price Action",
            config = ChartConfig(
                symbol = "GBPUSD",
                timeframe = Timeframe.M15,
                chartType = ChartType.AREA,
                showEma9 = false,
                showEma21 = false,
                showSma50 = false,
                showBollinger = false,
                showAutoSR = true,
                subPanel = SubPanelType.NONE,
                colorTheme = ChartColorTheme.CYAN_MAGENTA,
            ),
        ),
    )

    private fun defaultChecklist(): List<ChecklistItem> = listOf(
        ChecklistItem(
            id = "signup",
            title = "Create MetaApi account & token",
            detail = "Sign up on metaapi.cloud and generate your API token. Put it only in your backend .env as METAAPI_TOKEN.",
        ),
        ChecklistItem(
            id = "demo_test",
            title = "Test complete flow on Demo MT5",
            detail = "Verify connect, account equity, order placement, SL/TP, and position close on a demo account first.",
        ),
        ChecklistItem(
            id = "servers_dat",
            title = "Handle E_SRV_NOT_FOUND with servers.dat",
            detail = "If your prop firm server isn't found, upload servers.dat from your MT5 terminal config folder into a MetaApi provisioning profile.",
        ),
        ChecklistItem(
            id = "no_password_db",
            title = "Store only accountId on backend",
            detail = "Never save or log MT5 trading passwords. Verify every backend request owns its accountId.",
        ),
        ChecklistItem(
            id = "firm_rules",
            title = "Check prop firm terms & IP rules",
            detail = "Confirm your firm allows third-party APIs, copy-trading, or cloud execution before connecting a funded account.",
        ),
        ChecklistItem(
            id = "drawdown_guard",
            title = "Match drawdown guard to firm rules",
            detail = "Configure initial balance, max drawdown %, and daily start equity so orders stop before breaching limits.",
        ),
    )
}
