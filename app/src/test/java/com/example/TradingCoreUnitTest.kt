package com.example

import com.example.data.DemoTradingEngine
import com.example.data.MetaApiBackendClient
import com.example.model.OrderSide
import com.example.model.PropRules
import com.example.model.Timeframe
import com.example.ui.charts.IndicatorMath
import com.example.data.Mt5Secrets
import com.example.data.SecretsConfig
import com.example.model.BackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingCoreUnitTest {

    @Test
    fun propRules_blocksOrderNearDrawdownFloor() {
        val rules = PropRules(initialBalance = 10000.0, maxDrawdownPct = 10.0, safetyBufferPct = 1.0)
        assertEquals(9000.0, rules.maxDrawdownFloor, 0.001)
        assertEquals(9100.0, rules.safetyBlockFloor, 0.001)
        assertFalse(rules.isOrderBlocked(9500.0))
        assertTrue(rules.isOrderBlocked(9100.0))
        assertTrue(rules.isOrderBlocked(8950.0))
        assertEquals(0.5f, rules.drawdownProgress(9500.0), 0.001f)
    }

    @Test
    fun backendUrlValidation_enforcesHttpsForRemoteHosts() {
        val client = MetaApiBackendClient()
        assertNull(client.validateBackendUrl("https://my-mt5-backend.example.com"))
        assertNull(client.validateBackendUrl("http://127.0.0.1:3000"))
        assertNull(client.validateBackendUrl("http://10.0.2.2:3000"))
        assertNull(client.validateBackendUrl("http://localhost:3000"))
        assertNotNull(client.validateBackendUrl("http://remote-insecure-server.com"))
        assertNotNull(client.validateBackendUrl(""))
    }

    @Test
    fun demoEngine_surfacesAuthAndServerErrorsAndExecutesOrders() {
        val engine = DemoTradingEngine()
        val rules = PropRules(initialBalance = 10000.0, maxDrawdownPct = 10.0)

        val badPass = engine.connectDemo("123", "PropFirm-Demo", "wrong", rules)
        assertFalse(badPass.ok)
        assertEquals("E_AUTH", badPass.errorCode)

        val badServer = engine.connectDemo("123", "Missing-Server", "demo", rules)
        assertFalse(badServer.ok)
        assertEquals("E_SRV_NOT_FOUND", badServer.errorCode)

        val ok = engine.connectDemo("1234567", "PropFirm-Demo", "", rules)
        assertTrue(ok.ok)

        val fleet = engine.getAccountSummaries()
        assertEquals(3, fleet.size)

        val initialCount = engine.getPositions().size
        val order = engine.placeOrder("EURUSD", OrderSide.BUY, 0.10, 1.07, 1.10)
        assertTrue(order.ok)
        assertEquals("TRADE_RETCODE_DONE", order.code)
        assertEquals(initialCount + 1, engine.getPositions().size)

        val broadcast = engine.placeOrderAllAccounts("GBPUSD", OrderSide.SELL, 0.05, null, null)
        assertTrue(broadcast.ok)
        engine.selectAccount("demo-the5ers-25k")
        assertTrue(engine.getPositions().any { it.symbol == "GBPUSD" && it.side == OrderSide.SELL })
        engine.selectAccount("demo-primary")

        val firstId = engine.getPositions().first().id
        val closed = engine.closePosition(firstId)
        assertTrue(closed.ok)
        assertEquals(initialCount + 1, engine.getPositions().size)
    }

    @Test
    fun indicatorMath_computesValidSeriesAndBounds() {
        val engine = DemoTradingEngine()
        val candles = engine.getCandles("EURUSD", Timeframe.M15)
        assertTrue(candles.size >= 50)

        val ha = IndicatorMath.toHeikinAshi(candles)
        assertEquals(candles.size, ha.size)

        val closes = candles.map { it.close }
        val ema9 = IndicatorMath.ema(closes, 9)
        assertNotNull(ema9.last())

        val bb = IndicatorMath.bollinger(closes, 20, 2.0)
        val upper = bb.upper.last()!!
        val mid = bb.middle.last()!!
        val lower = bb.lower.last()!!
        assertTrue(upper >= mid && mid >= lower)

        val rsi = IndicatorMath.rsi(closes, 14)
        val lastRsi = rsi.last()!!
        assertTrue(lastRsi in 0.0..100.0)
    }

    @Test
    fun secretsConfig_ignoresPlaceholdersAndSelectsMode() {
        assertEquals("", SecretsConfig.cleanSecret("MT5_BACKEND_URL_PLACEHOLDER"))
        assertEquals("", SecretsConfig.cleanSecret("   "))
        assertEquals("https://relay.example.com", SecretsConfig.cleanSecret(" https://relay.example.com "))
        assertEquals("eyJhbGciOi", SecretsConfig.cleanSecret("\"eyJhbGciOi\""))
        assertEquals("'p@ss'", SecretsConfig.cleanSecret("'p@ss'", stripQuotes = false))
        assertEquals("https://relay.example.com", SecretsConfig.normalizeUrl("relay.example.com/"))
        assertEquals("http://10.0.2.2:3000", SecretsConfig.normalizeUrl("10.0.2.2:3000"))

        val empty = Mt5Secrets()
        assertNull(empty.preferredMode)

        val bridgeOnly = Mt5Secrets(backendUrl = "https://relay.example.com")
        assertEquals(BackendMode.EA_BRIDGE, bridgeOnly.preferredMode)

        val fullLive = Mt5Secrets(
            backendUrl = "https://relay.example.com",
            login = "12345",
            server = "FTMO-Demo",
            password = "secret",
        )
        assertEquals(BackendMode.FULL_METAAPI, fullLive.preferredMode)

        val directMetaApi = Mt5Secrets(
            metaApiToken = "test-token",
            login = "12345",
            server = "FTMO-Demo",
            password = "secret",
        )
        assertEquals(BackendMode.DIRECT_METAAPI, directMetaApi.preferredMode)
        assertNull(directMetaApi.missingAutoLoginReason())

        val jwtInBridgeField = Mt5Secrets(
            bridgeToken = "eyJhbGciOiJSUzUxMiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.signature_payload_here",
            login = "12345",
            server = "FTMO-Demo",
            password = "secret",
        )
        assertEquals(BackendMode.DIRECT_METAAPI, jwtInBridgeField.preferredMode)

        val missingTokenOrUrl = Mt5Secrets(
            login = "12345",
            server = "FTMO-Demo",
            password = "secret",
        )
        assertNull(missingTokenOrUrl.preferredMode)
        assertTrue(missingTokenOrUrl.missingAutoLoginReason()?.contains("METAAPI_TOKEN") == true)
    }
}
