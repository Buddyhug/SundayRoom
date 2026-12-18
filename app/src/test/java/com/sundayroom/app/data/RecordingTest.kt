package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun guidePreviewKeepsSameGroupConflictsForTunerPlanning() {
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
            PlaylistChannel("two", "Two", "https://example.test/two", group = "Sports")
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
    fun recordingPlanCodecRoundTripsMetadataWithoutProviderFields() {
        val plan = RecordingPlan(
            requests = listOf(
                RecordingRequest(
                    id = "sports:game-1",
                    title = "Sunday RedZone",
                    sourceGroup = "Sports",
                    startAtMs = 1_000L,
                    endAtMs = 2_000L,
                    priority = 10
                )
            ),
            savedAtMs = 3_000L
        )

        val encoded = RecordingPlanCodec.encode(plan)
        val decoded = RecordingPlanCodec.decode(encoded)

        assertEquals(plan, decoded)
        assertTrue(encoded.contains("sundayroom-recording-plan-v1"))
        assertTrue(encoded.contains("Sunday RedZone".toByteArray().joinToString("") { "%02x".format(it.toInt() and 0xff) }))
        assertTrue(!encoded.contains("https://"))
    }

    @Test
    fun recordingPlanRejectsUnsafeRestoredMetadata() {
        val result = runCatching {
            RecordingPlan(
                requests = listOf(
                    RecordingRequest(
                        id = "sports:game-1",
                        title = "Sunday RedZone",
                        sourceGroup = "https://provider.example/live",
                        startAtMs = 1_000L,
                        endAtMs = 2_000L
                    )
                ),
                savedAtMs = 3_000L
            )
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun recordingPlanStoreRestoresAndRejectsMalformedPlans() {
        val repository = mutableMapOf<String, String>()
        val fakeRepository = object : LocalFirstRepository<String> {
            override fun get(entityId: String): String? = repository[entityId]
            override fun put(entityId: String, value: String, changedAtMs: Long) { repository[entityId] = value }
            override fun delete(entityId: String, deletedAtMs: Long) { repository.remove(entityId) }
        }
        val store = RecordingPlanStore(fakeRepository)
        val plan = RecordingPlan(
            listOf(RecordingRequest("game", "Game", "Sports", 1L, 2L)),
            savedAtMs = 4L
        )

        store.save(plan)
        assertEquals(plan, RecordingPlanStore(fakeRepository).load())
        store.clear(5L)
        assertNull(store.load())
        repository["recording_plan"] = "sundayroom-recording-plan-v1\nsavedAtMs\tbad"
        assertNull(store.load())
    }
}
