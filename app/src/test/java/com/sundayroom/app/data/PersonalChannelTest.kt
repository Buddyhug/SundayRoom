package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalChannelTest {
    @Test
    fun scheduleIsStableAcrossLateJoiners() {
        val schedule = PersonalChannelSchedule(
            name = "Archer 24/7",
            items = listOf(
                PersonalChannelItem("a", "Episode A", 10_000L, "a"),
                PersonalChannelItem("b", "Episode B", 20_000L, "b")
            )
        )

        val first = PersonalChannelScheduler.current(schedule, 5_000L, 0L)
        val second = PersonalChannelScheduler.current(schedule, 15_000L, 0L)
        val nextCycle = PersonalChannelScheduler.current(schedule, 35_000L, 0L)

        assertEquals("Episode A", first?.item?.title)
        assertEquals(5_000L, first?.elapsedMs)
        assertEquals("Episode B", second?.item?.title)
        assertEquals(1L, nextCycle?.occurrenceIndex)
    }

    @Test
    fun ignoresEmptyOrZeroLengthSchedules() {
        val schedule = PersonalChannelSchedule(
            name = "Empty",
            items = listOf(PersonalChannelItem("bad", "Bad", 0L, "bad"))
        )

        assertNull(PersonalChannelScheduler.current(schedule, 1_000L, 0L))
    }

    @Test
    fun shuffleIsDeterministicAndDoesNotDropEpisodesAcrossCycles() {
        val items = (1..5).map { PersonalChannelItem("id$it", "Episode $it", 1000, "media$it") }
        val schedule = PersonalChannelSchedule("Test", items, shuffle = true)
        val preview = PersonalChannelScheduler.preview(schedule, 0, 0, 10_000)
        assertEquals(10, preview.size)
        assertEquals(items.toSet(), preview.take(5).map { it.item }.toSet())
        assertEquals(items.toSet(), preview.drop(5).map { it.item }.toSet())
        assertTrue(preview.take(5).map { it.item } != items)
        assertEquals(preview, PersonalChannelScheduler.preview(schedule, 0, 0, 10_000))
        preview.forEach { window ->
            assertEquals(window.item, PersonalChannelScheduler.current(schedule, window.startsAtMs + 500, 0)?.item)
        }
    }

    @Test
    fun guideWindowsMatchLateJoinAndIncludeTheCurrentEpisode() {
        val schedule = PersonalChannelSchedule("Test", listOf(
            PersonalChannelItem("a", "A", 10_000, "a"),
            PersonalChannelItem("b", "B", 20_000, "b")))
        val preview = PersonalChannelScheduler.preview(schedule, 0, 5_000, 35_000)
        assertEquals(listOf(0L, 10_000L, 30_000L), preview.map { it.startsAtMs })
        assertEquals(listOf(10_000L, 30_000L, 40_000L), preview.map { it.endsAtMs })
        assertEquals(1L, preview.last().cycleIndex)
        assertEquals("B", PersonalChannelScheduler.current(schedule, -1, 0)?.item?.title)
    }

    @Test
    fun rejectsOverflowAndCapsPreview() {
        val clip = PersonalChannelItem("a", "A", 1, "a")
        val schedule = PersonalChannelSchedule("Test", listOf(clip))
        assertEquals(500, PersonalChannelScheduler.preview(schedule, 0, 0, 10_000).size)
        assertNull(PersonalChannelScheduler.current(schedule.copy(items = listOf(clip, clip.copy(durationMs = Long.MAX_VALUE))), 0, 0))
        assertNull(PersonalChannelScheduler.current(schedule, Long.MAX_VALUE, Long.MIN_VALUE))
        assertTrue(PersonalChannelScheduler.preview(schedule, 0, 5, 5).isEmpty())
    }

}
