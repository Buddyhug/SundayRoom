package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder

class YahooTokenExchangeTest {
    private class Fake(var response: YahooTokenHttpResponse) : YahooTokenTransport {
        var calls = 0
        var form = ""
        override fun post(form: String): YahooTokenHttpResponse { calls++; this.form = form; return response }
    }
    private fun fields(form: String) = form.split('&').associate { entry ->
        val pair = entry.split('=', limit = 2)
        pair[0] to URLDecoder.decode(pair[1], "UTF-8")
    }
    private val verifier = "a".repeat(43)
    @Test fun codeExchangeUsesPublicClientAndReturnsRedactedResult() {
        val fake = Fake(YahooTokenHttpResponse(200, """{"access_token":"private-access","refresh_token":"private-refresh","expires_in":3600,"token_type":"bearer"}"""))
        val result = YahooTokenExchange(fake).exchangeCode("client", "code+value", verifier)
        assertTrue(result is YahooTokenResult.Success)
        val params = fields(fake.form)
        assertEquals("code+value", params["code"])
        assertEquals(verifier, params["code_verifier"])
        assertEquals(YahooAuthorizationAttempt.REDIRECT_URI, params["redirect_uri"])
        assertFalse(params.containsKey("client_secret"))
        assertFalse(result.toString().contains("private"))
        assertFalse(fake.response.toString().contains("private"))
    }
    @Test fun refreshTokenRotationIsReturnedButMissingRotationIsExplicit() {
        val fake = Fake(YahooTokenHttpResponse(200, """{"access_token":"new","expires_in":10,"token_type":"Bearer"}"""))
        val result = YahooTokenExchange(fake).refresh("client", "previous") as YahooTokenResult.Success
        assertNull(result.tokens.refreshToken)
        assertEquals("previous", fields(fake.form)["refresh_token"])
        fake.response = YahooTokenHttpResponse(200, """{"access_token":"new","refresh_token":"rotated","expires_in":10,"token_type":"Bearer"}""")
        assertEquals("rotated", (YahooTokenExchange(fake).refresh("client", "previous") as YahooTokenResult.Success).tokens.refreshToken)
    }
    @Test fun errorsAreClassifiedWithoutLeakingBodiesOrRetrying() {
        val fake = Fake(YahooTokenHttpResponse(400, """{"error":"invalid_grant","message":"secret"}"""))
        val exchange = YahooTokenExchange(fake)
        assertTrue(exchange.refresh("client", "token") is YahooTokenResult.AuthorizationRequired)
        fake.response = YahooTokenHttpResponse(503, "secret")
        assertTrue(exchange.refresh("client", "token") is YahooTokenResult.TemporaryFailure)
        fake.response = YahooTokenHttpResponse(200, """{"access_token":"x","expires_in":1,"token_type":"bearer"}""")
        assertTrue(exchange.exchangeCode("client", "code", verifier) is YahooTokenResult.InvalidResponse)
        fake.response = YahooTokenHttpResponse(200, """{"access_token":123,"refresh_token":"r","expires_in":1,"token_type":"bearer"}""")
        assertTrue(exchange.exchangeCode("client", "code", verifier) is YahooTokenResult.InvalidResponse)
        val before = fake.calls
        assertTrue(exchange.exchangeCode("client", "code", "short") is YahooTokenResult.InvalidResponse)
        assertEquals(before, fake.calls)
    }
}
