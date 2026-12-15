package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalStateRecoveryTest {
    @Test
    fun restartPrefersCanonicalSqliteAfterLegacyMigration() {
        val migrated = LocalStateRecovery.firstValid(
            listOf(
                LocalStateSource.SQLITE to null,
                LocalStateSource.LEGACY_PREFERENCES to "legacy-playlist"
            )
        )
        assertEquals(LocalStateSource.LEGACY_PREFERENCES, migrated?.source)

        val restarted = LocalStateRecovery.firstValid(
            listOf(
                LocalStateSource.SQLITE to "sqlite-playlist",
                LocalStateSource.EXTERNAL_FALLBACK to "external-playlist",
                LocalStateSource.LEGACY_PREFERENCES to "legacy-playlist"
            )
        )
        assertEquals(LocalStateSource.SQLITE, restarted?.source)
        assertEquals("sqlite-playlist", restarted?.value)
        assertTrue(restarted?.isCanonical == true)
    }

    @Test
    fun invalidCanonicalStateFallsBackWithoutPretendingItIsRetired() {
        val selection = LocalStateRecovery.firstValid(
            listOf(
                LocalStateSource.SQLITE to null,
                LocalStateSource.EXTERNAL_FALLBACK to "external-guide",
                LocalStateSource.ASSET to "sample-guide"
            )
        )

        assertEquals(LocalStateSource.EXTERNAL_FALLBACK, selection?.source)
        assertFalse(selection?.isCanonical == true)
    }

    @Test
    fun noValidSourceReturnsNull() {
        assertNull(
            LocalStateRecovery.firstValid<String>(
                listOf(
                    LocalStateSource.SQLITE to null,
                    LocalStateSource.EXTERNAL_FALLBACK to null
                )
            )
        )
    }

    @Test
    fun accessReadsFallbackWhenCanonicalThrows() {
        assertEquals(
            "legacy",
            LocalStateAccess.read(
                canonical = { error("database unavailable") },
                fallback = { "legacy" }
            )
        )
    }

    @Test
    fun accessWritesFallbackWhenCanonicalThrows() {
        var fallbackWrites = 0

        val saved = LocalStateAccess.write(
            canonical = { error("database unavailable") },
            fallback = { fallbackWrites += 1 }
        )

        assertEquals(LocalStateWriteResult.FALLBACK, saved)
        assertEquals(1, fallbackWrites)
    }

    @Test
    fun accessReportsFailureWhenBothStoresRejectWrite() {
        val saved = LocalStateAccess.write(
            canonical = { error("database unavailable") },
            fallback = { error("fallback unavailable") }
        )

        assertEquals(LocalStateWriteResult.FAILED, saved)
    }
}
