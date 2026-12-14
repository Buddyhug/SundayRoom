package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackResilienceTest {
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
