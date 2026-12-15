package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EphemeralSyncAccessTokenStoreTest {
    @Test
    fun installCopiesTokenAndZeroesPerRequestBuffer() {
        var now = 100L
        val store = EphemeralSyncAccessTokenStore { now }
        val source = charArrayOf('o', 'l', 'd')
        store.install(source, expiresAtMs = 200L)
        source[0] = 'x'

        var request: CharArray? = null
        val value = store.withAccessToken {
            request = it
            it.concatToString()
        }

        assertEquals("old", value)
        assertTrue(request!!.all { it == '\u0000' })
        assertTrue(store.hasActiveToken())
        now = 200L
        assertNull(store.withAccessToken { it.concatToString() })
        assertFalse(store.hasActiveToken())
    }

    @Test
    fun installingNewTokenRotatesOldTokenAndClearRemovesIt() {
        val store = EphemeralSyncAccessTokenStore { 100L }
        store.install(charArrayOf('o', 'l', 'd'), expiresAtMs = 200L)
        store.install(charArrayOf('n', 'e', 'w'), expiresAtMs = 300L)

        assertEquals("new", store.withAccessToken { it.concatToString() })
        store.clear()
        assertNull(store.withAccessToken { it.concatToString() })
        assertFalse(store.hasActiveToken())
    }

    @Test
    fun invalidTokensAndExpiryAreRejected() {
        val store = EphemeralSyncAccessTokenStore { 100L }
        assertFails { store.install(charArrayOf(), expiresAtMs = 200L) }
        assertFails { store.install(charArrayOf('a', ' '), expiresAtMs = 200L) }
        assertFails { store.install(charArrayOf('a'), expiresAtMs = 100L) }

        assertFails {
            store.install(CharArray(4097) { 'a' }, expiresAtMs = 200L)
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected validation failure")
    }
}
