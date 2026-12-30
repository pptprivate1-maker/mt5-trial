package com.example.data

import com.example.model.AccountInfo
import com.example.model.Candle
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.PropRules
import com.example.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Direct MetaApi Cloud REST client for prototype/direct MT5 login from Android
 * without needing a separate Node.js relay server.
 *
 * Security note: Holds authToken, accountId, and region strictly in memory only
 * during an active session; the MT5 password is sent once if provisioning a new
 * MetaApi account and is never stored on disk or retained in fields.
 */
class DirectMetaApiClient {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val provisioningBase = "https://mt-provisioning-api-v1.agiliumtrade.agiliumtrade.ai"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var activeToken: String? = null
    @Volatile private var activeAccountId: String? = null
    @Volatile private var activeRegion: String = "new-york"
    @Volatile private var lastKnownEquity: Double? = null

    private fun clientBase(region: String): String =
        "https://mt-client-api-v1.${region.ifBlank { "new-york" }}.agiliumtrade.ai"

    private fun marketDataBase(region: String): String =
        "https://mt-market-data-client-api-v1.${region.ifBlank { "new-york" }}.agiliumtrade.ai"

    suspend fun connect(
        metaApiToken: String,
        login: String,
        server: String,
        password: String,
    ): ConnectResult = withContext(Dispatchers.IO) {
        val cleanToken = metaApiToken.trim()
        val cleanLogin = login.trim()
        val cleanServer = server.trim()

        if (cleanToken.isBlank()) {
            return@withContext ConnectResult(
                ok = false,
                errorCode = "MISSING_TOKEN",
                errorMessage = "Enter your MetaApi Token (get one free at metaapi.cloud) or set METAAPI_TOKEN in AI Studio Secrets.",
            )
        }
        if (cleanLogin.isBlank() || cleanServer.isBlank() || password.isBlank()) {
            return@withContext ConnectResult(
                ok = false,
                errorCode = "MISSING_FIELDS",
                errorMessage = "MT5 Login ID, Broker Server Name, and Trading Password are required.",
            )
        }

        try {
            // 1. Check existing provisioned MetaApi accounts matching login + server
            val existing = findExistingAccount(cleanToken, cleanLogin, cleanServer)
            var accountId = existing?.first
            var region = existing?.second ?: "new-york"

            // 2. If not found in user's MetaApi profile, provision a new MT5 cloud-g2 account
            if (accountId.isNullOrBlank()) {
                val created = createMetaApiAccount(cleanToken, cleanLogin, cleanServer, password)
                if (created.error != null) {
                    return@withContext created.error
                }
                accountId = created.accountId
                region = created.region ?: region
            }

            if (accountId.isNullOrBlank()) {
                return@withContext ConnectResult(
                    ok = false,
                    errorCode = "PROVISION_FAILED",
                    errorMessage = "MetaApi did not return an account ID. Please verify your token & MT5 credentials.",
                )
            }

            // 3. Ensure account is deployed and poll until CONNECTED (up to ~90s)
            val statusCheck = fetchAccountProvisioningStatus(cleanToken, accountId)
            if (statusCheck?.state != "DEPLOYED") {
                val deployError = deployAccount(cleanToken, accountId)
                if (deployError != null) {
                    return@withContext deployError
                }
            } else {
                region = statusCheck.region.ifBlank { region }
            }

            var connected = statusCheck?.connectionStatus == "CONNECTED"
            var attempts = 0
            while (!connected && attempts < 36) {
                delay(2500L)
                attempts++
                val latest = fetchAccountProvisioningStatus(cleanToken, accountId) ?: continue
                if (latest.region.isNotBlank()) region = latest.region
                if (latest.connectionStatus == "CONNECTED") {
                    connected = true
                    break
                }
                if (latest.state == "DEPLOY_FAILED" || latest.state == "DELETE_FAILED") {
                    return@withContext ConnectResult(
                        ok = false,
                        errorCode = "DEPLOY_FAILED",
                        errorMessage = "MetaApi failed to deploy account container (${latest.state}). Check broker server name.",
                    )
                }
                if (latest.connectionStatus == "CONNECTED_NO_DATA" || latest.connectionStatus == "DISCONNECTED") {
                    // keep polling within timeout window while MT5 terminal finishes handshake
                }
            }

            if (!connected) {
                return@withContext ConnectResult(
                    ok = false,
                    errorCode = "CONNECT_TIMEOUT",
                    errorMessage = "MetaApi account created & deploying, but broker handshake timed out. Wait 20s and tap Auto Login again.",
                )
            }

            activeToken = cleanToken
            activeAccountId = accountId
            activeRegion = region
            ConnectResult(ok = true)
        } catch (e: Exception) {
            ConnectResult(
                ok = false,
                errorCode = "NETWORK_ERROR",
                errorMessage = "MetaApi connection failed: ${e.localizedMessage ?: "network error"}",
            )
        }
    }

    suspend fun fetchState(fallbackRules: PropRules): RemoteStateResult = withContext(Dispatchers.IO) {
        val token = activeToken
        val accountId = activeAccountId
        val region = activeRegion
        if (token.isNullOrBlank() || accountId.isNullOrBlank()) {
            return@withContext RemoteStateResult(connected = false, errorMessage = "MetaApi session is not active.")
        }

        try {
            val base = "${clientBase(region)}/users/current/accounts/$accountId"
            val accReq = Request.Builder()
                .url("$base/account-information")
                .header("Accept", "application/json")
                .header("auth-token", token)
                .get()
                .build()
            val posReq = Request.Builder()
                .url("$base/positions")
                .header("Accept", "application/json")
                .header("auth-token", token)
                .get()
                .build()

            val account = client.newCall(accReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errMsg = extractMetaApiError(raw, res.code)
                    return@withContext RemoteStateResult(connected = false, errorMessage = errMsg)
                }
                parseAccountInfo(JSONObject(raw))
            }

            account?.let { lastKnownEquity = it.equity }

            val positions = client.newCall(posReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) emptyList()
                else parsePositions(runCatching { JSONArray(raw) }.getOrNull())
            }

            RemoteStateResult(
                connected = true,
                account = account,
                positions = positions,
                rules = fallbackRules,
            )
        } catch (e: Exception) {
            RemoteStateResult(
                connected = false,
                errorMessage = "MetaApi sync error: ${e.localizedMessage ?: "unreachable"}",
            )
        }
    }

    suspend fun fetchQuote(symbol: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val token = activeToken ?: return@withContext null
        val accountId = activeAccountId ?: return@withContext null
        val encoded = URLEncoder.encode(symbol.trim().uppercase(Locale.US), "UTF-8")
        val url = "${clientBase(activeRegion)}/users/current/accounts/$accountId/symbols/$encoded/current-price?keepSubscription=true"
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("auth-token", token)
                .get()
                .build()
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

    suspend fun fetchCandles(symbol: String, timeframe: Timeframe): List<Candle>? = withContext(Dispatchers.IO) {
        val token = activeToken ?: return@withContext null
        val accountId = activeAccountId ?: return@withContext null
        val tfParam = when (timeframe) {
            Timeframe.M1 -> "1m"
            Timeframe.M5 -> "5m"
            Timeframe.M15 -> "15m"
            Timeframe.H1 -> "1h"
            Timeframe.H4 -> "4h"
            Timeframe.D1 -> "1d"
        }
        val encoded = URLEncoder.encode(symbol.trim().uppercase(Locale.US), "UTF-8")
        val url = "${marketDataBase(activeRegion)}/users/current/accounts/$accountId/historical-market-data/symbols/$encoded/candles?timeframe=$tfParam&limit=80"
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("auth-token", token)
                .get()
                .build()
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
                    val timeMs = parseIsoTime(o.optString("time", "")) ?: System.currentTimeMillis()
                    val vol = o.optDouble("tickVolume", o.optDouble("volume", 100.0))
                    out.add(Candle(timeMs, open, high, low, close, vol))
                }
                out.takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun placeOrder(
        symbol: String,
        side: OrderSide,
        volume: Double,
        sl: Double?,
        tp: Double?,
        rules: PropRules,
    ): OrderResult = withContext(Dispatchers.IO) {
        val eq = lastKnownEquity
        if (eq != null && rules.isOrderBlocked(eq)) {
            return@withContext OrderResult(
                ok = false,
                code = "DRAWDOWN_BLOCKED",
                message = "Order blocked: Equity is near your ${rules.maxDrawdownPct}% max drawdown floor.",
            )
        }
        val body = JSONObject().apply {
            put("actionType", if (side == OrderSide.BUY) "ORDER_TYPE_BUY" else "ORDER_TYPE_SELL")
            put("symbol", symbol.trim().uppercase(Locale.US))
            put("volume", volume)
            if (sl != null && sl > 0.0) put("stopLoss", sl)
            if (tp != null && tp > 0.0) put("takeProfit", tp)
            put("comment", "tradepulse")
        }
        executeTrade(body, successFallback = "${side.label} $volume $symbol executed on MT5.")
    }

    suspend fun closePosition(positionId: String): OrderResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", "POSITION_CLOSE_ID")
            put("positionId", positionId)
        }
        executeTrade(body, successFallback = "Position #$positionId closed on MT5.")
    }

    suspend fun modifyPosition(positionId: String, sl: Double?, tp: Double?): OrderResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", "POSITION_MODIFY")
            put("positionId", positionId)
            if (sl != null && sl > 0.0) put("stopLoss", sl)
            if (tp != null && tp > 0.0) put("takeProfit", tp)
        }
        executeTrade(body, successFallback = "SL/TP updated on MT5.")
    }

    fun disconnect() {
        activeToken = null
        activeAccountId = null
        activeRegion = "new-york"
        lastKnownEquity = null
    }

    private fun executeTrade(body: JSONObject, successFallback: String): OrderResult {
        val token = activeToken
        val accountId = activeAccountId
        if (token.isNullOrBlank() || accountId.isNullOrBlank()) {
            return OrderResult(false, "NOT_CONNECTED", "Not connected to MetaApi.")
        }
        val url = "${clientBase(activeRegion)}/users/current/accounts/$accountId/trade"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("auth-token", token)
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = extractMetaApiError(raw, res.code)
                    return OrderResult(false, "HTTP_${res.code}", err)
                }
                val stringCode = json?.optString("stringCode").orEmpty().ifBlank { "TRADE_RETCODE_DONE" }
                val numericCode = json?.optInt("numericCode", 10009) ?: 10009
                val message = json?.optString("message").orEmpty().ifBlank { successFallback }
                val ok = numericCode == 10009 ||
                    numericCode == 10008 ||
                    stringCode.equals("TRADE_RETCODE_DONE", ignoreCase = true) ||
                    stringCode.equals("TRADE_RETCODE_PLACED", ignoreCase = true)
                OrderResult(ok = ok, code = stringCode, message = message)
            }
        } catch (e: Exception) {
            OrderResult(false, "NETWORK_ERROR", e.localizedMessage ?: "MetaApi trade request failed.")
        }
    }

    private fun findExistingAccount(
        token: String,
        login: String,
        server: String,
    ): Pair<String, String>? {
        val req = Request.Builder()
            .url("$provisioningBase/users/current/accounts")
            .header("Accept", "application/json")
            .header("auth-token", token)
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                if (res.code == 401 || res.code == 403) {
                    throw IllegalStateException("Invalid or expired MetaApi token (HTTP ${res.code}).")
                }
                return null
            }
            val arr = runCatching { JSONArray(res.body?.string().orEmpty()) }.getOrNull() ?: return null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val accLogin = obj.opt("login")?.toString()?.trim().orEmpty()
                val accServer = obj.optString("server", "").trim()
                val accPlatform = obj.optString("platform", "mt5").lowercase(Locale.US)
                if (accLogin == login && accServer.equals(server, ignoreCase = true) && accPlatform == "mt5") {
                    val id = obj.optString("_id").ifBlank { obj.optString("id") }
                    val region = obj.optString("region", "new-york").ifBlank { "new-york" }
                    if (id.isNotBlank()) return id to region
                }
            }
        }
        return null
    }

    private data class CreateAccountOutcome(
        val accountId: String? = null,
        val region: String? = null,
        val error: ConnectResult? = null,
    )

    private suspend fun createMetaApiAccount(
        token: String,
        login: String,
        server: String,
        password: String,
    ): CreateAccountOutcome {
        val txId = UUID.randomUUID().toString().replace("-", "")
        val payload = JSONObject().apply {
            put("login", login)
            put("password", password)
            put("name", "TradePulse-$login")
            put("server", server)
            put("platform", "mt5")
            put("type", "cloud-g2")
            put("magic", 1001)
        }

        // Handle synchronous 200/201 as well as async 202 Accepted retries with the same transaction-id
        for (attempt in 0 until 6) {
            val req = Request.Builder()
                .url("$provisioningBase/users/current/accounts")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("auth-token", token)
                .header("transaction-id", txId)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (res.code == 202) {
                    // Provisioning accepted asynchronously; wait briefly and retry with same transaction-id
                } else if (!res.isSuccessful) {
                    val err = extractMetaApiError(raw, res.code)
                    val code = when {
                        res.code == 401 || res.code == 403 -> "INVALID_METAAPI_TOKEN"
                        err.contains("E_AUTH", ignoreCase = true) -> "E_AUTH"
                        err.contains("E_SRV_NOT_FOUND", ignoreCase = true) -> "E_SRV_NOT_FOUND"
                        else -> "HTTP_${res.code}"
                    }
                    return CreateAccountOutcome(error = ConnectResult(false, code, err))
                } else {
                    val json = runCatching { JSONObject(raw) }.getOrNull()
                    val id = json?.optString("id")?.ifBlank { json.optString("_id") }.orEmpty()
                    val region = json?.optString("region")?.takeIf { it.isNotBlank() }
                    if (id.isNotBlank()) {
                        return CreateAccountOutcome(accountId = id, region = region)
                    }
                    // Fallback: look up newly created account in list
                    findExistingAccount(token, login, server)?.let { found ->
                        return CreateAccountOutcome(accountId = found.first, region = found.second)
                    }
                    return CreateAccountOutcome(
                        error = ConnectResult(false, "PROVISION_FAILED", "Account response missing ID.")
                    )
                }
            }
            if (attempt < 5) delay(2000L)
        }
        val fallback = findExistingAccount(token, login, server)
        return if (fallback != null) {
            CreateAccountOutcome(accountId = fallback.first, region = fallback.second)
        } else {
            CreateAccountOutcome(
                error = ConnectResult(
                    ok = false,
                    errorCode = "PROVISION_TIMEOUT",
                    errorMessage = "MetaApi is still provisioning your account. Wait 15 seconds and tap Auto Login again.",
                )
            )
        }
    }

    private fun deployAccount(token: String, accountId: String): ConnectResult? {
        val req = Request.Builder()
            .url("$provisioningBase/users/current/accounts/$accountId/deploy")
            .header("Accept", "application/json")
            .header("auth-token", token)
            .post("".toRequestBody(null))
            .build()
        return try {
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful && res.code != 202 && res.code != 204) {
                    val err = extractMetaApiError(raw, res.code)
                    val code = when {
                        res.code == 401 || res.code == 403 -> "INVALID_METAAPI_TOKEN"
                        err.contains("E_AUTH", ignoreCase = true) -> "E_AUTH"
                        err.contains("E_SRV_NOT_FOUND", ignoreCase = true) -> "E_SRV_NOT_FOUND"
                        else -> "DEPLOY_HTTP_${res.code}"
                    }
                    ConnectResult(ok = false, errorCode = code, errorMessage = err)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            ConnectResult(
                ok = false,
                errorCode = "DEPLOY_NETWORK_ERROR",
                errorMessage = "MetaApi deploy request failed: ${e.localizedMessage ?: "network error"}",
            )
        }
    }

    private data class ProvisionStatus(
        val state: String,
        val connectionStatus: String,
        val region: String,
    )

    private fun fetchAccountProvisioningStatus(token: String, accountId: String): ProvisionStatus? {
        val req = Request.Builder()
            .url("$provisioningBase/users/current/accounts/$accountId")
            .header("Accept", "application/json")
            .header("auth-token", token)
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val json = JSONObject(res.body?.string().orEmpty())
                ProvisionStatus(
                    state = json.optString("state", ""),
                    connectionStatus = json.optString("connectionStatus", ""),
                    region = json.optString("region", "new-york").ifBlank { "new-york" },
                )
            }
        }.getOrNull()
    }

    private fun parseAccountInfo(json: JSONObject): AccountInfo? {
        val balance = json.optDouble("balance", Double.NaN)
        if (balance.isNaN()) return null
        val equity = json.optDouble("equity", balance)
        val margin = json.optDouble("margin", 0.0)
        return AccountInfo(
            login = json.opt("login")?.toString().orEmpty().ifBlank { "MT5" },
            server = json.optString("server", "MT5 Server"),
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
            val typeRaw = obj.optString("type", "POSITION_TYPE_BUY").uppercase(Locale.US)
            val side = if (typeRaw.contains("SELL")) OrderSide.SELL else OrderSide.BUY
            val slRaw = obj.optDouble("stopLoss", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val tpRaw = obj.optDouble("takeProfit", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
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

    private fun extractMetaApiError(raw: String, httpCode: Int): String {
        val parsed = runCatching {
            val j = JSONObject(raw)
            val details = j.optString("details").trim()
            val message = j.optString("message").ifBlank { j.optString("error") }.trim()
            details to message
        }.getOrNull()
        val details = parsed?.first.orEmpty()
        val msg = parsed?.second.orEmpty()
        val combined = listOf(details, msg).filter { it.isNotBlank() }.joinToString(": ")
        return when {
            httpCode == 401 || httpCode == 403 ->
                "Invalid MetaApi Auth Token (HTTP $httpCode). Copy your API Token from app.metaapi.cloud -> API Access."
            combined.contains("E_AUTH", ignoreCase = true) ->
                "E_AUTH: MT5 Login ID, trading password, or broker server name was rejected by the broker."
            combined.contains("E_SRV_NOT_FOUND", ignoreCase = true) ->
                "E_SRV_NOT_FOUND: Broker server not found in MetaApi servers list. Check exact server spelling ($msg)."
            combined.isNotBlank() -> combined
            else -> "MetaApi error (HTTP $httpCode)"
        }
    }
}
