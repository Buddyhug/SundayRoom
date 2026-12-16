package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalWatchSyncTest {
    private val contentId = StableContentIds.media(
        providerId = "tmdb",
        kind = MediaKind.MOVIE,
        sourceId = "550"
    )

    @Test
    fun externalProgressMapsToExistingLocalSyncEntityWithoutUrls() {
        val item = ExternalWatchItem(
            profileId = "home",
            contentId = contentId,
            provider = ExternalWatchProvider.TRAKT,
            externalId = "550",
            kind = ExternalWatchKind.MOVIE,
            watched = false,
            positionMs = 125_000L,
            durationMs = 100_000L,
            changedAtMs = 42L
        )

        val entity = ExternalWatchSyncMapper.toSyncEntity(item, revision = 7L, deviceId = "shield")

        assertEquals(contentId.value, entity.entityId)
        assertEquals(100_000L, entity.payload?.positionMs)
        assertEquals(7L, entity.version.revision)
        assertFalse(entity.payload?.watched == true)
        assertFalse(entity.toString().contains("://"))
    }

    @Test
    fun resetSuppressesOnlyMatchingProviderAndProfileBeforeResetBoundary() {
        val reset = ExternalWatchReset(
            profileId = "home",
            provider = ExternalWatchProvider.SIMKL,
            scope = HistoryResetScope.WATCH_HISTORY,
            resetAtMs = 100L,
            issuedAtMs = 110L
        )
        val before = ExternalWatchItem(
            profileId = "home",
            contentId = contentId,
            provider = ExternalWatchProvider.SIMKL,
            externalId = "simkl-1",
            kind = ExternalWatchKind.MOVIE,
            watched = true,
            changedAtMs = 100L
        )
        val after = before.copy(changedAtMs = 101L)
        val otherProvider = before.copy(provider = ExternalWatchProvider.TRAKT)
        val otherProfile = before.copy(profileId = "guest")

        assertTrue(ExternalWatchSyncMapper.isSuppressedByReset(before, reset))
        assertFalse(ExternalWatchSyncMapper.isSuppressedByReset(after, reset))
        assertFalse(ExternalWatchSyncMapper.isSuppressedByReset(otherProvider, reset))
        assertFalse(ExternalWatchSyncMapper.isSuppressedByReset(otherProfile, reset))
        assertEquals("home", ExternalWatchSyncMapper.toHistoryReset(reset, "phone").profileId)
    }

    @Test
    fun identifiersAndTimesAreBoundedBeforeAnyAdapterCanSendThem() {
        expectInvalid { ExternalWatchItem("home", contentId, ExternalWatchProvider.TRAKT, "bad id", ExternalWatchKind.MOVIE, true, changedAtMs = 1L) }
        expectInvalid { ExternalWatchItem("home", contentId, ExternalWatchProvider.TRAKT, "https://550", ExternalWatchKind.MOVIE, true, changedAtMs = 1L) }
        expectInvalid { ExternalWatchItem("home", contentId, ExternalWatchProvider.TRAKT, "550", ExternalWatchKind.MOVIE, true, positionMs = -1L, changedAtMs = 1L) }
        expectInvalid { ExternalWatchItem("home", contentId, ExternalWatchProvider.TRAKT, "550", ExternalWatchKind.MOVIE, true, changedAtMs = -1L) }
    }

    private fun expectInvalid(block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected validation failure")
        } catch (_: IllegalArgumentException) {
            // Expected contract rejection.
        }
    }
}
