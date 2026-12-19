package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.net.URLDecoder

class YahooAuthorizationAttemptTest {
    private fun query(url: String) = URI(url).rawQuery.split('&').associate { item ->
        val parts = item.split('=', limit = 2)
        parts[0] to URLDecoder.decode(parts[1], "UTF-8")
    }

    @Test fun validatesStateAndRedirectAndConsumesOnce() {
        val attempt = YahooAuthorizationAttempt.create("fixture_client", 100)
        val params = query(attempt.authorizationUrl())
        assertEquals("S256", params["code_challenge_method"])
        assertEquals(YahooAuthorizationAttempt.REDIRECT_URI, params["redirect_uri"])
        val state = params.getValue("state")
        assertNull(attempt.receive("com.sundayroom.app.tv.preview://evil/yahoo?state=$state&code=abc", 101))
        assertNull(attempt.receive("${YahooAuthorizationAttempt.REDIRECT_URI}?state=wrong&code=abc", 101))
        assertNull(attempt.receive("${YahooAuthorizationAttempt.REDIRECT_URI}?state=$state&state=$state&code=abc", 101))
        val result = attempt.receive("${YahooAuthorizationAttempt.REDIRECT_URI}?state=$state&code=abc", 101)
        assertTrue(result is YahooAuthorizationAttempt.Result.Code)
        assertEquals("abc", (result as YahooAuthorizationAttempt.Result.Code).authorizationCode)
        assertEquals(43, result.codeVerifier.length)
        val expected = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            java.security.MessageDigest.getInstance("SHA-256").digest(result.codeVerifier.toByteArray(Charsets.US_ASCII)))
        assertEquals(expected, params["code_challenge"])
        assertNull(attempt.receive("${YahooAuthorizationAttempt.REDIRECT_URI}?state=$state&code=abc", 102))
    }

    @Test fun expiresAndDoesNotExposeVerifierInUrl() {
        val attempt = YahooAuthorizationAttempt.create("fixture_client", 0)
        val params = query(attempt.authorizationUrl())
        assertFalse(params.containsKey("code_verifier"))
        val callback = "${YahooAuthorizationAttempt.REDIRECT_URI}?state=${params.getValue("state")}&code=abc"
        assertNull(attempt.receive(callback, 300001))
        assertNull(attempt.receive(callback, -1))
    }

    @Test fun rejectsAmbiguousResponseAndHandlesDecline() {
        val attempt = YahooAuthorizationAttempt.create("fixture_client", 0)
        val state = query(attempt.authorizationUrl()).getValue("state")
        val prefix = "${YahooAuthorizationAttempt.REDIRECT_URI}?state=$state"
        assertNull(attempt.receive("$prefix&code=abc&error=denied", 1))
        assertTrue(attempt.receive("$prefix&error=access_denied", 1) is YahooAuthorizationAttempt.Result.Declined)
        assertNull(attempt.receive("$prefix&code=abc", 2))
    }
}
