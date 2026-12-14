package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
