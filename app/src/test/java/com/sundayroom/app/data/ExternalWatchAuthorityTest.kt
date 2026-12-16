package com.sundayroom.app.data

import org.junit.Assert.assertEquals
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
}
