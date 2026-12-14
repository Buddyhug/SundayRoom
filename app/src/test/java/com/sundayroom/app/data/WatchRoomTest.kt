package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRoomTest {
    @Test
    fun delayedMessagesRemainHiddenUntilTheirRoomDelayExpires() {
        val host = RoomParticipant("host", "Alex", isHost = true)
        val message = WatchRoomTimeline.linkedMessage(
            id = "m1",
            author = host,
            text = "Touchdown",
            sentAtMs = 1_000L,
            delayMs = 5_000L,
            linkedPositionMs = 42_000L
        )

        assertTrue(WatchRoomTimeline.visibleMessages(listOf(message), 5_999L).isEmpty())
        assertEquals(message, WatchRoomTimeline.visibleMessages(listOf(message), 6_000L).single())
        assertEquals(42_000L, message.linkedPositionMs)
    }

    @Test
    fun negativeDelaysAndPositionsAreClamped() {
        val participant = RoomParticipant("p", "Viewer")
        val message = WatchRoomTimeline.linkedMessage("m", participant, "Hi", 100L, -1L, -9L)

        assertEquals(100L, message.visibleAtMs)
        assertEquals(0L, message.linkedPositionMs)
    }
}
