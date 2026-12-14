package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingTest {
    @Test
    fun findsOnlyOverlappingRequestsInTheSameSourceGroup() {
        val requests = listOf(
            RecordingRequest("a", "Game A", "tuner", 0L, 10_000L),
            RecordingRequest("b", "Game B", "tuner", 5_000L, 15_000L),
            RecordingRequest("c", "Movie", "other", 5_000L, 15_000L)
        )

        assertEquals(listOf(RecordingConflict("a", "b")), RecordingPlanner.conflicts(requests))
    }

    @Test
    fun priorityAndTunerCountControlTheAcceptedPlan() {
        val requests = listOf(
            RecordingRequest("low", "Low", "tuner", 0L, 10_000L, priority = 1),
            RecordingRequest("high", "High", "tuner", 1_000L, 9_000L, priority = 5),
            RecordingRequest("later", "Later", "tuner", 10_000L, 20_000L, priority = 1)
        )

        val selected = RecordingPlanner.choose(requests, maxTuners = 1)

        assertEquals(listOf("high", "later"), selected.map { it.id })
    }

    @Test
    fun endExtensionNeverShortensARecording() {
        val request = RecordingRequest("a", "Game", "tuner", 0L, 10_000L)

        assertEquals(10_000L, RecordingPlanner.extendEnd(request, 5_000L).endAtMs)
        assertTrue(RecordingPlanner.extendEnd(request, 15_000L).endAtMs > request.endAtMs)
    }
}
