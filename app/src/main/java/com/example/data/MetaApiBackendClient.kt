package com.example.data

import com.example.model.AccountInfo
import com.example.model.BackendMode
import com.example.model.BridgeAccountSummary
import com.example.model.Candle
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.PropRules
import com.example.model.Timeframe
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class ConnectResult(
    val ok: Boolean,
    val errorCode: String? = null,
    val errorMessage: String? = null,
)

data class OrderResult(
    val ok: Boolean,
    val code: String,
    val message: String,
)

data class RemoteStateResult(
    val connected: Boolean,
    val account: AccountInfo? = null,
    val positions: List<Position> = emptyList(),
    val rules: PropRules? = null,
    val bridgeAccounts: List<BridgeAccountSummary> = emptyList(),
    val bridgeTotalCount: Int = 0,
    val bridgeOnlineCount: Int = 0,
    val activeBridgeKey: String? = null,
    val bridgeQuotes: Map<String, Pair<Double, Double>> = emptyMap(),
    val errorMessage: String? = null,
)

/**
 * Talks ONLY to the user's own MetaApi proxy backend (never embeds METAAPI_TOKEN in the APK).
 * Passwords are sent once in the POST body of /connect and are never persisted or logged.
 */
class MetaApiBackendClient {

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS) // MetaApi deploy + waitConnected can take ~60-90s
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    fun validateBackendUrl(rawUrl: String): String? {
        val trimmed = normalizeBaseUrl(rawUrl)
        if (trimmed.isEmpty()) return "Paste your deployed backend URL first (e.g. https://your-app.onrender.com)."
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return "Invalid URL format."
        }
        val scheme = uri.scheme?.lowercase() ?: return "URL must start with https://."
        val host = uri.host?.lowercase() ?: return "URL is missing a host."
        val isLocalLoopback = host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        if (scheme == "http" && !isLocalLoopback) {
            return "For security, remote backends must use HTTPS. HTTP is allowed only for localhost / 10.0.2.2 testing."
        }
        if (scheme != "https" && scheme != "http") {
            return "Only HTTPS (or local loopback HTTP) URLs are supported."
        }
        return null
    }

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty() || trimmed.contains("://")) return trimmed
        val lower = trimmed.lowercase()
        val isLocal = lower.startsWith("localhost") || lower.startsWith("127.0.0.1") || lower.startsWith("10.0.2.2")
        return if (isLocal) "http://$trimmed" else "https://$trimmed"
    }

    private fun buildRequest(
        baseUrl: String,
        path: String,
        userId: String,
        bearerToken: String?,
        bodyJson: JSONObject? = null,
    ): Request {
        val builder = Request.Builder()
            .url(normalizeBaseUrl(baseUrl) + path)
            .header("Accept", "application/json")
        if (userId.isNotBlank()) {
            builder.header("x-user-id", userId.trim())
        }
        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${bearerToken.trim()}")
        }
        if (bodyJson != null) {
            builder.post(bodyJson.toString().toRequestBody(jsonMedia))
        } else {
            builder.get()
        }
        return builder.build()
    }

    suspend fun connect(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        login: String,
        server: String,
        password: String,
        rules: PropRules,
    ): ConnectResult = withContext(Dispatchers.IO) {
        validateBackendUrl(baseUrl)?.let {
            return@withContext ConnectResult(false, "INVALID_URL", it)
        }
        if (mode == BackendMode.EA_BRIDGE) {
            try {
                val req = buildRequest(baseUrl, "/bridge/accounts", userId, bearerToken)
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    val json = runCatching { JSONObject(raw) }.getOrNull()
                    if (!res.isSuccessful) {
                        val err = json?.optString("error").orEmpty().ifBlank { "HTTP ${res.code}" }
                        return@withContext ConnectResult(false, "HTTP_${res.code}", err)
                    }
                    val list = parseBridgeAccounts(json?.optJSONArray("accounts"))
                    return@withContext if (list.isEmpty()) {
                        ConnectResult(
                            ok = false,
                            errorCode = "NO_EA_ONLINE",
                            errorMessage = "Server reached, but no MT5 terminal is heartbeating yet. Attach TradePulseBridge.mq5 to a chart in MT5.",
                        )
                    } else {
                        ConnectResult(ok = true)
                    }
                }
            } catch (e: Exception) {
                return@withContext ConnectResult(
                    ok = false,
                    errorCode = "NETWORK_ERROR",
                    errorMessage = "Could not reach bridge server: ${e.localizedMessage ?: "connection failed"}",
                )
            }
        }
        val path = if (mode == BackendMode.LOCAL_SERVER) "/api/connect" else "/mt5/connect"
        val body = JSONObject().apply {
            put("login", login.trim())
            put("server", server.trim())
            put("password", password)
            if (mode == BackendMode.LOCAL_SERVER) {
                put("start", rules.initialBalance)
                put("maxdd", rules.maxDrawdownPct)
            }
        }
        try {
            val req = buildRequest(baseUrl, path, userId, bearerToken, body)
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (res.isSuccessful && (json?.optBoolean("ok", true) != false)) {
                    ConnectResult(ok = true)
                } else {
                    val rawError = json?.optString("error").orEmpty().ifBlank { "HTTP ${res.code}" }
                    ConnectResult(
                        ok = false,
                        errorCode = extractErrorCode(rawError),
                        errorMessage = formatFriendlyError(rawError),
                    )
                }
            }
        } catch (e: Exception) {
            ConnectResult(
                ok = false,
                errorCode = "NETWORK_ERROR",
                errorMessage = "Could not reach backend: ${e.localizedMessage ?: "connection failed"}",
            )
        }
    }

    suspend fun fetchState(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        fallbackRules: PropRules,
        bridgeAccountKey: String = "",
    ): RemoteStateResult = withContext(Dispatchers.IO) {
        try {
            if (mode == BackendMode.EA_BRIDGE) {
                val encodedKey = URLEncoder.encode(bridgeAccountKey, "UTF-8")
                val path = if (bridgeAccountKey.isNotBlank()) "/bridge/state?accountKey=$encodedKey" else "/bridge/state"
                val req = buildRequest(baseUrl, path, userId, bearerToken)
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext RemoteStateResult(
                            connected = false,
                            errorMessage = formatFriendlyError(extractJsonError(raw) ?: "HTTP ${res.code}"),
                        )
                    }
                    val json = JSONObject(raw)
                    val list = parseBridgeAccounts(json.optJSONArray("accounts"))
                    val summary = json.optJSONObject("summary")
                    val totalCount = summary?.optInt("total", list.size) ?: list.size
                    val onlineCount = summary?.optInt("onlineCount", list.count { it.online }) ?: list.count { it.online }
                    if (!json.optBoolean("connected", false)) {
                        return@withContext RemoteStateResult(
                            connected = false,
                            bridgeAccounts = list,
                            bridgeTotalCount = totalCount,
                            bridgeOnlineCount = onlineCount,
                        )
                    }
                    val info = parseAccount(json.optJSONObject("info"))
                    val positions = parsePositions(json.optJSONArray("positions"))
                    val quotesMap = parseQuotesMap(json.optJSONObject("quotes"))
                    val activeKey = json.optString("accountKey", bridgeAccountKey).takeIf { it.isNotBlank() }
                    return@withContext RemoteStateResult(
                        connected = true,
                        account = info,
                        positions = positions,
                        rules = fallbackRules,
                        bridgeAccounts = list,
                        bridgeTotalCount = totalCount,
                        bridgeOnlineCount = onlineCount,
                        activeBridgeKey = activeKey,
                        bridgeQuotes = quotesMap,
                    )
                }
            }
            if (mode == BackendMode.LOCAL_SERVER) {
                val req = buildRequest(baseUrl, "/api/state", userId, bearerToken)
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext RemoteStateResult(
                            connected = false,
                            errorMessage = formatFriendlyError(raw.ifBlank { "HTTP ${res.code}" }),
                        )
                    }
                    val json = JSONObject(raw)
                    if (!json.optBoolean("connected", false)) {
                        return@withContext RemoteStateResult(connected = false)
                    }
                    val info = parseAccount(json.optJSONObject("info"))
                    val positions = parsePositions(json.optJSONArray("positions"))
                    val rulesJson = json.optJSONObject("rules")
                    val rules = if (rulesJson != null) {
                        fallbackRules.copy(
                            initialBalance = rulesJson.optDouble("start", fallbackRules.initialBalance),
                            maxDrawdownPct = rulesJson.optDouble("maxdd", fallbackRules.maxDrawdownPct),
                        )
                    } else fallbackRules
                    RemoteStateResult(true, info, positions, rules)
                }
            } else {
                val accReq = buildRequest(baseUrl, "/mt5/account", userId, bearerToken)
                val posReq = buildRequest(baseUrl, "/mt5/positions", userId, bearerToken)
                val account = client.newCall(accReq).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext RemoteStateResult(
                            connected = false,
                            errorMessage = formatFriendlyError(extractJsonError(raw) ?: "HTTP ${res.code}"),
                        )
                    }
                    parseAccount(JSONObject(raw))
                }
                val positions = client.newCall(posReq).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) emptyList()
                    else parsePositions(runCatching { JSONArray(raw) }.getOrNull())
                }
                RemoteStateResult(true, account, positions, fallbackRules)
            }
        } catch (e: Exception) {
            RemoteStateResult(
                connected = false,
                errorMessage = "Sync error: ${e.localizedMessage ?: "unreachable"}",
            )
        }
    }

    suspend fun fetchBridgeAccounts(
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        query: String = "",
        limit: Int = 1000,
    ): List<BridgeAccountSummary>? = withContext(Dispatchers.IO) {
        val encodedQ = URLEncoder.encode(query.trim(), "UTF-8")
        val clampedLimit = limit.coerceIn(1, 1000)
        try {
            val req = buildRequest(baseUrl, "/bridge/accounts?q=$encodedQ&limit=$clampedLimit", userId, bearerToken)
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val json = JSONObject(res.body?.string().orEmpty())
                parseBridgeAccounts(json.optJSONArray("accounts"))
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun placeOrder(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
        bridgeAccountKey: String = "",
        rules: PropRules = PropRules(),
    ): OrderResult = withContext(Dispatchers.IO) {
        val path = when (mode) {
            BackendMode.EA_BRIDGE -> "/bridge/order"
            BackendMode.LOCAL_SERVER -> "/api/order"
            else -> "/mt5/order"
        }
        val body = JSONObject().apply {
            if (mode == BackendMode.EA_BRIDGE) {
                put("accountKey", bridgeAccountKey)
                put("initialBalance", rules.initialBalance)
                put("maxDrawdownPct", rules.maxDrawdownPct)
            }
            put("symbol", symbol.trim().uppercase())
            put("side", side.apiValue)
            put("volume", volume)
            if (sl != null && sl > 0.0) put("sl", sl)
            if (tp != null && tp > 0.0) put("tp", tp)
        }
        try {
            val req = buildRequest(baseUrl, path, userId, bearerToken, body)
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank { "HTTP ${res.code}" }
                    return@withContext OrderResult(false, "HTTP_${res.code}", formatFriendlyError(err))
                }
                val code = json?.optString("stringCode").orEmpty().ifBlank { "TRADE_RETCODE_DONE" }
                val message = json?.optString("message").orEmpty().ifBlank { "Order submitted successfully." }
                val ok = !code.contains("ERROR", ignoreCase = true) &&
                    !code.contains("REJECT", ignoreCase = true) &&
                    (json?.optString("error").isNullOrBlank())
                OrderResult(ok, code, message)
            }
        } catch (e: Exception) {
            OrderResult(false, "NETWORK_ERROR", e.localizedMessage ?: "Order request failed.")
        }
    }

    suspend fun placeOrderAllBridge(
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
        rules: PropRules,
    ): OrderResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("symbol", symbol.trim().uppercase(Locale.US))
            put("side", side.apiValue)
            put("volume", volume)
            put("maxDrawdownPct", rules.maxDrawdownPct)
            if (sl != null && sl > 0.0) put("sl", sl)
            if (tp != null && tp > 0.0) put("tp", tp)
        }
        try {
            val req = buildRequest(baseUrl, "/bridge/order-all", userId, bearerToken, body)
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (res.code == 404) {
                    return@withContext OrderResult(false, "ENDPOINT_MISSING", "Update mt5-backend/server.mjs for broadcast.")
                }
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank { "HTTP ${res.code}" }
                    return@withContext OrderResult(false, "HTTP_${res.code}", formatFriendlyError(err))
                }
                OrderResult(
                    ok = json?.optBoolean("ok", true) ?: true,
                    code = json?.optString("stringCode").orEmpty().ifBlank { "BROADCAST_QUEUED" },
                    message = json?.optString("message").orEmpty().ifBlank { "Broadcast queued to online terminals." },
                )
            }
        } catch (e: Exception) {
            OrderResult(false, "NETWORK_ERROR", e.localizedMessage ?: "Broadcast request failed.")
        }
    }

    suspend fun closePosition(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        positionId: String,
        bridgeAccountKey: String = "",
    ): OrderResult = withContext(Dispatchers.IO) {
        val path = when (mode) {
            BackendMode.EA_BRIDGE -> "/bridge/close"
            BackendMode.LOCAL_SERVER -> "/api/close"
            else -> "/mt5/close"
        }
        val body = JSONObject().apply {
            if (mode == BackendMode.EA_BRIDGE) put("accountKey", bridgeAccountKey)
            put("positionId", positionId)
        }
        try {
            val req = buildRequest(baseUrl, path, userId, bearerToken, body)
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank { "HTTP ${res.code}" }
                    return@withContext OrderResult(false, "HTTP_${res.code}", formatFriendlyError(err))
                }
                val code = json?.optString("stringCode").orEmpty().ifBlank { "TRADE_RETCODE_DONE" }
                OrderResult(true, code, json?.optString("message").orEmpty().ifBlank { "Position closed." })
            }
        } catch (e: Exception) {
            OrderResult(false, "NETWORK_ERROR", e.localizedMessage ?: "Close request failed.")
        }
    }

    suspend fun modifyPosition(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        positionId: String,
        sl: Double?,
        tp: Double?,
        bridgeAccountKey: String = "",
    ): OrderResult = withContext(Dispatchers.IO) {
        val path = when (mode) {
            BackendMode.EA_BRIDGE -> "/bridge/modify"
            BackendMode.LOCAL_SERVER -> "/api/modify"
            else -> "/mt5/modify"
        }
        val body = JSONObject().apply {
            if (mode == BackendMode.EA_BRIDGE) put("accountKey", bridgeAccountKey)
            put("positionId", positionId)
            if (sl != null && sl > 0.0) put("sl", sl)
            if (tp != null && tp > 0.0) put("tp", tp)
        }
        try {
            val req = buildRequest(baseUrl, path, userId, bearerToken, body)
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank { "HTTP ${res.code}" }
                    return@withContext OrderResult(false, "HTTP_${res.code}", formatFriendlyError(err))
                }
                val code = json?.optString("stringCode").orEmpty().ifBlank { "TRADE_RETCODE_DONE" }
                OrderResult(true, code, json?.optString("message").orEmpty().ifBlank { "SL/TP updated." })
            }
        } catch (e: Exception) {
            OrderResult(false, "NETWORK_ERROR", e.localizedMessage ?: "Modify request failed.")
        }
    }

    suspend fun fetchQuote(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        symbol: String,
        bridgeAccountKey: String = "",
    ): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val prefix = when (mode) {
            BackendMode.EA_BRIDGE -> "/bridge/quote"
            BackendMode.LOCAL_SERVER -> "/api/quote"
            else -> "/mt5/quote"
        }
        val encoded = URLEncoder.encode(symbol.trim().uppercase(), "UTF-8")
        val keyPart = if (mode == BackendMode.EA_BRIDGE && bridgeAccountKey.isNotBlank()) {
            "&accountKey=${URLEncoder.encode(bridgeAccountKey, "UTF-8")}"
        } else ""
        try {
            val req = buildRequest(baseUrl, "$prefix?symbol=$encoded$keyPart", userId, bearerToken)
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val json = JSONObject(res.body?.string().orEmpty())
                val bid = json.optDouble("bid", Double.NaN)
                val ask = json.optDouble("ask", Double.NaN)
                if (!bid.isNaN() && !ask.isNaN() && bid > 0.0 && ask > 0.0) bid to ask else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchCandles(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
        symbol: String,
        timeframe: Timeframe,
        bridgeAccountKey: String = "",
    ): List<Candle>? = withContext(Dispatchers.IO) {
        val prefix = when (mode) {
            BackendMode.EA_BRIDGE -> "/bridge/candles"
            BackendMode.LOCAL_SERVER -> "/api/candles"
            else -> "/mt5/candles"
        }
        val tfParam = when (timeframe) {
            Timeframe.M1 -> "1m"
            Timeframe.M5 -> "5m"
            Timeframe.M15 -> "15m"
            Timeframe.H1 -> "1h"
            Timeframe.H4 -> "4h"
            Timeframe.D1 -> "1d"
        }
        val encoded = URLEncoder.encode(symbol.trim().uppercase(), "UTF-8")
        val keyPart = if (mode == BackendMode.EA_BRIDGE && bridgeAccountKey.isNotBlank()) {
            "&accountKey=${URLEncoder.encode(bridgeAccountKey, "UTF-8")}"
        } else ""
        try {
            val req = buildRequest(baseUrl, "$prefix?symbol=$encoded&timeframe=$tfParam&limit=100$keyPart", userId, bearerToken)
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val arr = JSONArray(res.body?.string().orEmpty())
                val out = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val open = o.optDouble("open", Double.NaN)
                    val high = o.optDouble("high", Double.NaN)
                    val low = o.optDouble("low", Double.NaN)
                    val close = o.optDouble("close", Double.NaN)
                    if (open.isNaN() || high.isNaN() || low.isNaN() || close.isNaN()) continue
                    val timeMs = o.optLong("timeMs", 0L).takeIf { it > 0L }
                        ?: parseIsoTime(o.optString("time", ""))
                        ?: System.currentTimeMillis()
                    val vol = o.optDouble("tickVolume", o.optDouble("volume", 100.0))
                    out.add(Candle(timeMs, open, high, low, close, vol))
                }
                out.takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun disconnect(
        mode: BackendMode,
        baseUrl: String,
        userId: String,
        bearerToken: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        if (mode == BackendMode.EA_BRIDGE) return@withContext true
        val path = if (mode == BackendMode.LOCAL_SERVER) "/api/disconnect" else "/mt5/disconnect"
        return@withContext try {
            val req = buildRequest(baseUrl, path, userId, bearerToken, JSONObject())
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    private fun parseBridgeAccounts(array: JSONArray?): List<BridgeAccountSummary> {
        if (array == null) return emptyList()
        val out = ArrayList<BridgeAccountSummary>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val key = o.optString("accountKey", "").trim()
            if (key.isEmpty()) continue
            out.add(
                BridgeAccountSummary(
                    accountKey = key,
                    tag = o.optString("tag", key),
                    login = o.optString("login", ""),
                    server = o.optString("server", ""),
                    currency = o.optString("currency", "USD"),
                    balance = o.optDouble("balance", 0.0),
                    equity = o.optDouble("equity", 0.0),
                    openCount = o.optInt("openCount", 0),
                    online = o.optBoolean("online", false),
                )
            )
        }
        return out
    }

    private fun parseQuotesMap(obj: JSONObject?): Map<String, Pair<Double, Double>> {
        if (obj == null) return emptyMap()
        val out = mutableMapOf<String, Pair<Double, Double>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val sym = keys.next()
            val q = obj.optJSONObject(sym) ?: continue
            val bid = q.optDouble("bid", Double.NaN)
            val ask = q.optDouble("ask", Double.NaN)
            if (!bid.isNaN() && !ask.isNaN() && bid > 0.0 && ask > 0.0) {
                out[sym.uppercase(Locale.US)] = bid to ask
            }
        }
        return out
    }

    private fun parseIsoTime(raw: String): Long? {
        if (raw.isBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
        )
        for (p in patterns) {
            val fmt = SimpleDateFormat(p, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { fmt.parse(raw)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseAccount(json: JSONObject?): AccountInfo? {
        if (json == null) return null
        val balance = json.optDouble("balance", 0.0)
        val equity = json.optDouble("equity", balance)
        val margin = json.optDouble("margin", 0.0)
        return AccountInfo(
            login = json.opt("login")?.toString().orEmpty().ifBlank { "MT5" },
            server = json.optString("server", "Unknown Server"),
            currency = json.optString("currency", "USD").ifBlank { "USD" },
            balance = balance,
            equity = equity,
            margin = margin,
            freeMargin = json.optDouble("freeMargin", (equity - margin).coerceAtLeast(0.0)),
            leverage = json.optInt("leverage", 100),
            name = json.optString("name", "MT5 Trader").ifBlank { "MT5 Trader" },
        )
    }

    private fun parsePositions(array: JSONArray?): List<Position> {
        if (array == null) return emptyList()
        val result = ArrayList<Position>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val typeRaw = obj.optString("type", "POSITION_TYPE_BUY").uppercase()
            val side = if (typeRaw.contains("SELL")) OrderSide.SELL else OrderSide.BUY
            val slRaw = obj.optDouble("stopLoss", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                ?: obj.optDouble("sl", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val tpRaw = obj.optDouble("takeProfit", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                ?: obj.optDouble("tp", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val openPrice = obj.optDouble("openPrice", 0.0)
            result.add(
                Position(
                    id = obj.opt("id")?.toString().orEmpty().ifBlank { "pos-$i" },
                    symbol = obj.optString("symbol", "EURUSD"),
                    side = side,
                    volume = obj.optDouble("volume", 0.01),
                    openPrice = openPrice,
                    currentPrice = obj.optDouble("currentPrice", openPrice),
                    sl = slRaw,
                    tp = tpRaw,
                    profit = obj.optDouble("profit", 0.0),
                    swap = obj.optDouble("swap", 0.0),
                    comment = obj.optString("comment", ""),
                )
            )
        }
        return result
    }

    private fun extractJsonError(raw: String): String? =
        runCatching { JSONObject(raw).optString("error").takeIf { it.isNotBlank() } }.getOrNull()

    private fun extractErrorCode(rawError: String): String = when {
        rawError.contains("E_AUTH", ignoreCase = true) -> "E_AUTH"
        rawError.contains("E_SRV_NOT_FOUND", ignoreCase = true) -> "E_SRV_NOT_FOUND"
        rawError.contains("Drawdown", ignoreCase = true) -> "DRAWDOWN_BLOCKED"
        else -> "BACKEND_ERROR"
    }

    private fun formatFriendlyError(rawError: String): String = when {
        rawError.contains("E_AUTH", ignoreCase = true) ->
            "E_AUTH: Login ID, trading password, or server name is incorrect."
        rawError.contains("E_SRV_NOT_FOUND", ignoreCase = true) ->
            "E_SRV_NOT_FOUND: Server not found. Upload servers.dat to your MetaApi provisioning profile or check the exact broker server name."
        else -> rawError
    }
}
