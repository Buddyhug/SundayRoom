package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalCacheSelectionTest {
    @Test
    fun firstValidPrefersLocalSource() {
        val selected = LocalCacheSelector.firstValid(
            listOf("local" to "local-value", "external" to "external-value"),
            decode = { it.takeIf(String::isNotBlank) }
        )

        assertEquals(LocalCacheSelection("local", "local-value"), selected)
    }

    @Test
    fun firstValidFallsBackWhenLocalDecodeFails() {
        val selected = LocalCacheSelector.firstValid(
            listOf("local" to "bad", "external" to "good", "asset" to "sample"),
            decode = { it.takeIf { value -> value != "bad" } }
        )

        assertEquals(LocalCacheSelection("external", "good"), selected)
    }

    @Test
    fun firstValidReturnsNullWhenAllSourcesFail() {
        val selected = LocalCacheSelector.firstValid(
            listOf("local" to "bad", "external" to "also-bad"),
            decode = { null }
        )

        assertNull(selected)
    }
}
