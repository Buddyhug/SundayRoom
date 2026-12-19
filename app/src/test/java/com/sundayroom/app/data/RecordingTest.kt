package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingTest {
    @Test
    fun buildsARecentGuidePreviewWithoutUnknownChannelsOrExpiredPrograms() {
        val now = 1_700_000_000_000L
        val guide = XmlTvGuide(
            channelNames = emptyMap(),
            programs = listOf(
                XmlTvProgram("sports", "Game A", "20231114221320 +0000", "20231114222320 +0000"),
                XmlTvProgram("unknown", "Unknown", "20231114221320 +0000", "20231114222320 +0000"),
                XmlTvProgram("sports", "Old Game", "20231114215320 +0000", "20231114220320 +0000")
            )
        )
        val channels = listOf(PlaylistChannel("sports", "Sports", "https://example.test/live", group = "Sports"))

        val preview = RecordingPlanner.fromGuide(guide, channels, nowMs = now, horizonMs = 60 * 60 * 1_000L)

        assertEquals(listOf("Game A"), preview.map { it.title })
        assertEquals("sports:20231114221320 +0000", preview.single().id)
    }

    @Test
    fun guidePreviewSharesOneTunerAcrossCategories() {
        val now = 1_700_000_000_000L
        val guide = XmlTvGuide(
            channelNames = emptyMap(),
            programs = listOf(
                XmlTvProgram("one", "Game A", "20231114221320 +0000", "20231114222320 +0000"),
                XmlTvProgram("two", "Game B", "20231114221820 +0000", "20231114222820 +0000")
            )
        )
        val channels = listOf(
            PlaylistChannel("one", "One", "https://example.test/one", group = "Sports"),
            PlaylistChannel("two", "Two", "https://example.test/two", group = "Movies")
        )

        val preview = RecordingPlanner.fromGuide(guide, channels, nowMs = now)

        assertEquals(1, RecordingPlanner.conflicts(preview).size)
        assertEquals(listOf("Game A"), RecordingPlanner.choose(preview, maxTuners = 1).map { it.title })
    }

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

    @Test
    fun multipleTunersCountActualConcurrentUse() {
        val first = RecordingRequest("a", "A", "pool", 0, 10, priority = 2)
        val second = RecordingRequest("b", "B", "pool", 10, 20, priority = 2)
        val long = RecordingRequest("c", "C", "pool", 0, 20)
        assertEquals(setOf("a", "b", "c"), RecordingPlanner.choose(listOf(first, second, long), 2).map { it.id }.toSet())
        assertEquals(2L, RecordingPlanner.countConflicts(listOf(first, second, long)))
        assertEquals(1, RecordingPlanner.conflicts(listOf(first, second, long), limit = 1).size)
    }

    @Test
    fun conflictSummaryIsBoundedForLargeGuides() {
        val requests = (1..1000).map { RecordingRequest("id$it", "Show", "pool", 0, 10) }
        assertEquals(499500L, RecordingPlanner.countConflicts(requests))
        assertEquals(5, RecordingPlanner.conflicts(requests, limit = 5).size)
        assertEquals(1, RecordingPlanner.choose(requests, 1).size)
    }

}
