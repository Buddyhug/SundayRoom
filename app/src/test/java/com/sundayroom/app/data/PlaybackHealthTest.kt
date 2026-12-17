package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackHealthTest {
    @Test
    fun emptyTimelineHasUnknownHealth() {
        val summary = PlaybackHealthAnalyzer.analyze(snapshot())

        assertEquals(PlaybackHealthStatus.UNKNOWN, summary.status)
        assertEquals("No playback yet", summary.statusLabel)
        assertFalse(summary.activeAttemptReady)
    }

    @Test
    fun cleanAttemptIsHealthyAndReportsStartupLatency() {
        val summary = PlaybackHealthAnalyzer.analyze(
            snapshot(
                event(PlaybackTimelineEventType.ATTEMPT_STARTED, 1, 1_000L),
                event(PlaybackTimelineEventType.FIRST_FRAME, 1, 2_200L)
            )
        )

        assertEquals(PlaybackHealthStatus.HEALTHY, summary.status)
        assertEquals(1, summary.attemptCount)
        assertEquals(1, summary.firstFrameCount)
        assertEquals(1_200L, summary.averageStartupLatencyMs)
        assertTrue(summary.detail.contains("startup 1200ms"))
    }

    @Test
    fun stallsRecoveryAndFailoverDegradeOtherwisePlayableSession() {
        val summary = PlaybackHealthAnalyzer.analyze(
            snapshot(
                event(PlaybackTimelineEventType.ATTEMPT_STARTED, 1, 1_000L),
                event(PlaybackTimelineEventType.FIRST_FRAME, 1, 2_000L),
                event(PlaybackTimelineEventType.STALL, 1, 8_000L),
                event(PlaybackTimelineEventType.RECOVERED, 1, 9_000L),
                event(PlaybackTimelineEventType.FAILOVER, 1, 10_000L)
            )
        )

        assertEquals(PlaybackHealthStatus.DEGRADED, summary.status)
        assertEquals(1, summary.stallCount)
        assertEquals(1, summary.recoveryCount)
        assertEquals(1, summary.failoverCount)
    }

    @Test
    fun failedAttemptWithoutAFirstFrameIsUnhealthy() {
        val summary = PlaybackHealthAnalyzer.analyze(
            snapshot(
                event(PlaybackTimelineEventType.ATTEMPT_STARTED, 1, 1_000L),
                event(PlaybackTimelineEventType.ERROR, 1, 3_000L)
            )
        )

        assertEquals(PlaybackHealthStatus.UNHEALTHY, summary.status)
        assertFalse(summary.activeAttemptReady)
    }

    @Test
    fun slowStartupIsDegradedEvenWhenPlaybackEventuallyStarts() {
        val summary = PlaybackHealthAnalyzer.analyze(
            snapshot(
                event(PlaybackTimelineEventType.ATTEMPT_STARTED, 1, 1_000L),
                event(PlaybackTimelineEventType.FIRST_FRAME, 1, 16_001L)
            )
        )

        assertEquals(PlaybackHealthStatus.DEGRADED, summary.status)
        assertEquals(15_001L, summary.averageStartupLatencyMs)
    }

    private fun snapshot(vararg events: PlaybackTimelineEvent): PlaybackTimelineSnapshot =
        PlaybackTimelineSnapshot(
            playerIdentity = "test-player",
            profileKey = "test",
            activeAttemptId = events.lastOrNull()?.attemptId,
            events = events.toList()
        )

    private fun event(
        eventType: PlaybackTimelineEventType,
        attemptId: Long,
        atMs: Long
    ): PlaybackTimelineEvent = PlaybackTimelineEvent(
        eventType = eventType,
        atMs = atMs,
        attemptId = attemptId,
        sessionKind = PlaybackTimelineSessionKind.LIVE
    )
}
