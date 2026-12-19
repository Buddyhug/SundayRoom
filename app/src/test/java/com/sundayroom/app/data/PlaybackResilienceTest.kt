package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackResilienceTest {
    @Test
    fun givesSteadyProfileMoreTimeToRecoverBeforeFailover() {
        assertEquals(30_000L, PlaybackResilience.failoverAfterMs(PlaybackBufferProfile.BALANCED))
        assertEquals(36_000L, PlaybackResilience.failoverAfterMs(PlaybackBufferProfile.STEADY))
        assertEquals(30_000L, PlaybackResilience.failoverAfterMs(PlaybackBufferProfile.LOW_LATENCY))
        assertEquals(24_000L, PlaybackResilience.remainingFailoverDelayMs(12_000L, PlaybackBufferProfile.STEADY))
        assertEquals(0L, PlaybackResilience.remainingFailoverDelayMs(36_001L, PlaybackBufferProfile.STEADY))
    }

    @Test
    fun selectsTheNextUntriedRedZoneFeed() {
        val current = PlaylistChannel("one", "NFL RedZone East", "https://example.test/one")
        val fallback = PlaylistChannel("two", "NFL RedZone West", "https://example.test/two")
        val laterFallback = PlaylistChannel("three", "NFL RedZone Backup", "https://example.test/three")
        val channels = listOf(current, fallback, laterFallback)

        assertEquals(
            fallback,
            PlaybackResilience.nextRedZoneFallback(current, channels, setOf(current.url))
        )
        assertEquals(
            laterFallback,
            PlaybackResilience.nextRedZoneFallback(current, channels, setOf(current.url, fallback.url))
        )
    }
}
