package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTimelineTest {
    @Test
    fun recorderKeepsOnlyTheNewestBoundedEvents() {
        var now = 1_000L
        val recorder = PlaybackTimelineRecorder(maxEvents = 3, clockMs = { now })
        recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)
        now += 10
        recorder.recordState("buffering", 0L, 0L, 0, null, null, null)
        now += 10
        recorder.recordReady(0L, 30_000L, 80, "1080p", "en", null)
        now += 10
        recorder.recordStall()

        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.events.size)
        assertEquals(PlaybackTimelineEventType.STATE_CHANGED, snapshot.events[0].eventType)
        assertEquals(PlaybackTimelineEventType.READY, snapshot.events[1].eventType)
        assertEquals(PlaybackTimelineEventType.STALL, snapshot.events[2].eventType)
    }

    @Test
    fun exportUsesRelativeTimeAndRedactsSensitiveFields() {
        var now = 10_000L
        val recorder = PlaybackTimelineRecorder(clockMs = { now })
        recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)
        now += 25
        recorder.recordError(
            errorCode = "ERROR_IO",
            detail = "url=https://provider.example/live password=secret\nwatchdog"
        )

        val exported = recorder.export()
        assertTrue(exported.contains("sundayroom-playback-timeline-v1"))
        assertTrue(exported.contains("\t25\t1\tLIVE\t"))
        assertFalse(exported.contains("https://provider.example"))
        assertFalse(exported.contains("password=secret"))
        assertTrue(exported.contains("[redacted-url]"))
        assertTrue(exported.contains("[redacted]"))
    }

    @Test
    fun attemptsHaveStablePlayerIdentityAndIncrementingIds() {
        val recorder = PlaybackTimelineRecorder()
        val first = recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)
        val second = recorder.startAttempt(PlaybackTimelineSessionKind.VOD)

        assertEquals(1L, first)
        assertEquals(2L, second)
        assertEquals("media3-player-1", recorder.snapshot().playerIdentity)
        assertEquals("unknown", recorder.snapshot().profileKey)
        assertEquals(2L, recorder.snapshot().activeAttemptId)
        assertEquals(2, recorder.snapshot().events.size)
    }

    @Test
    fun profileKeyIsIncludedInTheRedactedExport() {
        val recorder = PlaybackTimelineRecorder()
        recorder.setProfileKey("steady")
        recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)

        assertTrue(recorder.export().contains("profile\tsteady"))
    }

    @Test
    fun exportTracksLifecycleCountersSeparatelyFromPlaybackEvents() {
        val recorder = PlaybackTimelineRecorder()
        recorder.recordMediaItemChange()
        recorder.recordPrepare()
        recorder.recordSurfaceMove()
        recorder.recordSurfaceMove()
        recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)

        val snapshot = recorder.snapshot()
        assertEquals(1, snapshot.mediaItemChangeCount)
        assertEquals(1, snapshot.prepareCount)
        assertEquals(2, snapshot.surfaceMoveCount)
        assertTrue(recorder.export().contains("prepare_count\t1"))
        assertTrue(recorder.export().contains("media_item_change_count\t1"))
        assertTrue(recorder.export().contains("surface_move_count\t2"))
    }

    @Test
    fun firstFrameIsRecordedOnceAndBufferingRecoveryIsRecorded() {
        var now = 2_000L
        val recorder = PlaybackTimelineRecorder(clockMs = { now })
        recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)
        recorder.recordState("buffering", 0L, 0L, 0, null, null, null)
        now += 40
        recorder.recordReady(0L, 20_000L, 60, "1080p", "en", null)
        recorder.recordRecovered(0L, 20_000L, 60)
        recorder.recordFirstFrame(0L, 20_000L, 60, "1080p", "en", null)
        recorder.recordFirstFrame(0L, 20_000L, 60, "1080p", "en", null)

        val eventTypes = recorder.snapshot().events.map { it.eventType }
        assertTrue(eventTypes.contains(PlaybackTimelineEventType.RECOVERED))
        assertEquals(1, eventTypes.count { it == PlaybackTimelineEventType.FIRST_FRAME })
    }

    @Test
    fun clearResetsDiagnosticsWithoutChangingPlayerIdentity() {
        val recorder = PlaybackTimelineRecorder()
        recorder.recordPrepare()
        recorder.startAttempt(PlaybackTimelineSessionKind.LIVE)
        recorder.recordState("ready", 0L, 10_000L, 50, null, "en", null)

        recorder.clear()

        val snapshot = recorder.snapshot()
        assertEquals("media3-player-1", snapshot.playerIdentity)
        assertEquals(0, snapshot.events.size)
        assertEquals(0, snapshot.prepareCount)
        assertEquals(0L, snapshot.activeAttemptId ?: 0L)
    }
}
