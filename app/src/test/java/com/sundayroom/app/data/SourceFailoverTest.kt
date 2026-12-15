package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceFailoverTest {
    @Test
    fun selectingTheCurrentSourceKeepsTheExistingConnection() {
        val current = candidate("primary", "sports", "game")

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = current,
                candidates = listOf(current),
                attemptedSourceIds = setOf(current.sourceId),
                connectionStatus = XtreamConnectionStatus(activeConnections = 1, maxConnections = 1)
            )
        )

        assertEquals(SourceFailoverAction.KEEP_CURRENT, decision.action)
        assertEquals(SourceFailoverReason.ALREADY_PLAYING, decision.reason)
        assertEquals(current, decision.candidate)
    }

    @Test
    fun healthyAlternativeWinsAndDoesNotRetuneToTheBusySource() {
        val busy = candidate("busy", "sports", "game", ProviderSourceHealthStatus.HEALTHY)
        val fallback = candidate("fallback", "sports", "game", ProviderSourceHealthStatus.DEGRADED)

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = null,
                candidates = listOf(busy, fallback),
                connectionStatus = XtreamConnectionStatus(activeConnections = 1, maxConnections = 1),
                currentAppOwnsStream = false
            )
        )

        assertEquals(SourceFailoverAction.SKIP_BUSY, decision.action)
        assertEquals(SourceFailoverReason.ALL_CANDIDATES_BUSY, decision.reason)
        assertNull(decision.candidate)
    }

    @Test
    fun healthyCandidatePrecedesDegradedCandidateWhenCapacityAllows() {
        val degraded = candidate(
            "degraded",
            "sports",
            "game",
            ProviderSourceHealthStatus.DEGRADED,
            kind = ProviderSourceKind.M3U
        )
        val healthy = candidate(
            "healthy",
            "sports",
            "game",
            ProviderSourceHealthStatus.HEALTHY,
            kind = ProviderSourceKind.M3U
        )

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(current = null, candidates = listOf(degraded, healthy))
        )

        assertEquals(SourceFailoverAction.SWITCH_SOURCE, decision.action)
        assertEquals(healthy, decision.candidate)
    }

    @Test
    fun availableFallbackIsSelectedAfterBusyCandidate() {
        val busy = candidate("busy", "sports", "game", ProviderSourceHealthStatus.HEALTHY)
        val fallback = candidate(
            "fallback",
            "sports",
            "game",
            ProviderSourceHealthStatus.DEGRADED,
            kind = ProviderSourceKind.M3U
        )

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = null,
                candidates = listOf(busy, fallback),
                connectionStatus = XtreamConnectionStatus(activeConnections = 1, maxConnections = 1)
            )
        )

        assertEquals(SourceFailoverAction.SWITCH_SOURCE, decision.action)
        assertEquals(fallback, decision.candidate)
    }

    @Test
    fun ownedFullConnectionRequiresConfirmationWhenNoSafeAlternativeExists() {
        val current = candidate("current", "sports", "old-game")
        val fallback = candidate("fallback", "sports", "new-game")

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = current,
                candidates = listOf(fallback),
                connectionStatus = XtreamConnectionStatus(activeConnections = 1, maxConnections = 1),
                currentAppOwnsStream = true
            )
        )

        assertEquals(SourceFailoverAction.ASK_TO_INTERRUPT, decision.action)
        assertEquals(SourceFailoverReason.INTERRUPT_CONFIRMATION_REQUIRED, decision.reason)
        assertEquals(fallback, decision.candidate)
    }

    @Test
    fun automaticRecoveryCanReplaceOwnedFullConnectionWithoutSecondPrompt() {
        val current = candidate("current", "sports", "old-game")
        val fallback = candidate("fallback", "sports", "new-game")

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = current,
                candidates = listOf(fallback),
                connectionStatus = XtreamConnectionStatus(activeConnections = 1, maxConnections = 1),
                currentAppOwnsStream = true,
                automaticRecovery = true
            )
        )

        assertEquals(SourceFailoverAction.SWITCH_SOURCE, decision.action)
        assertEquals(SourceFailoverReason.AUTOMATIC_RECOVERY, decision.reason)
        assertEquals(fallback, decision.candidate)
    }

    @Test
    fun attemptedAndOfflineCandidatesAreExcludedWithoutReturningSensitiveData() {
        val attempted = candidate("attempted", "sports", "game")
        val offline = candidate("offline", "sports", "game", ProviderSourceHealthStatus.OFFLINE)

        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = null,
                candidates = listOf(attempted, offline),
                attemptedSourceIds = setOf(attempted.sourceId)
            )
        )

        assertEquals(SourceFailoverAction.NO_FALLBACK, decision.action)
        assertEquals(SourceFailoverReason.NO_ELIGIBLE_FALLBACK, decision.reason)
        assertNull(decision.candidate)
    }

    private fun candidate(
        sourceId: String,
        providerId: String,
        source: String,
        health: ProviderSourceHealthStatus = ProviderSourceHealthStatus.AUTO,
        kind: ProviderSourceKind = ProviderSourceKind.XTREAM
    ): SourceFailoverCandidate = SourceFailoverCandidate(
        sourceId = sourceId,
        providerId = providerId,
        contentId = StableContentIds.channel(providerId, source),
        kind = kind,
        health = health
    )
}
