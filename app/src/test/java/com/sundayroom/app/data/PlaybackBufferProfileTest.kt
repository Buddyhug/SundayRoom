package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackBufferProfileTest {
    @Test
    fun profilesCycleAndRestoreByKey() {
        assertEquals(PlaybackBufferProfile.STEADY, PlaybackBufferProfile.BALANCED.next())
        assertEquals(PlaybackBufferProfile.BALANCED, PlaybackBufferProfile.fromKey("missing"))
        assertEquals(PlaybackBufferProfile.LOW_LATENCY, PlaybackBufferProfile.fromKey("low_latency"))
        assertTrue(PlaybackBufferProfile.STEADY.maxBufferMs > PlaybackBufferProfile.BALANCED.maxBufferMs)
    }
}
