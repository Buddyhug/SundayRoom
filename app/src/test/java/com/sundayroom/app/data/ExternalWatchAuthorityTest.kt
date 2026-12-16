package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ExternalWatchAuthorityTest {
    private val remote = ExternalWatchItem(
        profileId = "home",
        contentId = StableContentIds.media("tmdb", MediaKind.MOVIE, "550"),
        provider = ExternalWatchProvider.TRAKT,
        externalId = "1390",
        kind = ExternalWatchKind.MOVIE,
        watched = true,
        changedAtMs = 100L
    )

    @Test
    fun localAuthorityRejectsExternalChangesByDefault() {
        assertEquals(
            ExternalWatchMergeDecision.REJECT_AUTHORITY,
            ExternalWatchAuthorityPolicy.decide(
                WatchAuthoritySelection("home"),
                remote,
                localChangedAtMs = null,
                reset = null
            )
        )
    }

    @Test
    fun selectedAuthorityAppliesOnlyNewerRemoteChanges() {
        val selection = WatchAuthoritySelection("home", WatchAuthority.TRAKT)

        assertEquals(
            ExternalWatchMergeDecision.APPLY_REMOTE,
            ExternalWatchAuthorityPolicy.decide(selection, remote, localChangedAtMs = 99L, reset = null)
        )
        assertEquals(
            ExternalWatchMergeDecision.KEEP_LOCAL,
            ExternalWatchAuthorityPolicy.decide(selection, remote, localChangedAtMs = 100L, reset = null)
        )
        assertEquals(
            ExternalWatchMergeDecision.REJECT_PROFILE,
            ExternalWatchAuthorityPolicy.decide(selection, remote.copy(profileId = "guest"), null, null)
        )
    }

    @Test
    fun matchingResetWinsBeforeRemoteTimestampComparison() {
        val reset = ExternalWatchReset(
            profileId = "home",
            provider = ExternalWatchProvider.TRAKT,
            scope = HistoryResetScope.WATCH_HISTORY,
            resetAtMs = remote.changedAtMs,
            issuedAtMs = 101L
        )

        assertEquals(
            ExternalWatchMergeDecision.SUPPRESS_RESET,
            ExternalWatchAuthorityPolicy.decide(
                WatchAuthoritySelection("home", WatchAuthority.TRAKT),
                remote,
                localChangedAtMs = 0L,
                reset = reset
            )
        )
    }

    @Test
    fun selectionCodecAndStoreRoundTripWithoutUrls() {
        val repository = InMemoryRepository()
        val store = WatchAuthoritySelectionStore(repository)
        val selection = WatchAuthoritySelection("home", WatchAuthority.SIMKL, 123L)

        store.save(selection)

        assertEquals(selection, store.load("home"))
        assertEquals(selection, WatchAuthoritySelectionCodec.decode(WatchAuthoritySelectionCodec.encode(selection)))
        assertEquals(WatchAuthority.LOCAL, store.loadOrDefault("guest").authority)
        assertFalse(repository.payload.orEmpty().contains("://"))
    }

    @Test
    fun malformedSelectionIsIgnored() {
        assertEquals(
            null,
            WatchAuthoritySelectionCodec.decode(
                "sundayroom-watch-authority-v1\nprofile\thome\nauthority\tTRAKT\nunknown\tvalue\n"
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun profileLineSeparatorsAreRejected() {
        WatchAuthoritySelectionStore(InMemoryRepository()).save(
            WatchAuthoritySelection("home\tguest", WatchAuthority.LOCAL)
        )
    }

    private class InMemoryRepository : LocalFirstRepository<String> {
        var payload: String? = null

        override fun get(entityId: String): String? = payload

        override fun put(entityId: String, value: String, changedAtMs: Long) {
            payload = value
        }

        override fun delete(entityId: String, deletedAtMs: Long) {
            payload = null
        }
    }
}
