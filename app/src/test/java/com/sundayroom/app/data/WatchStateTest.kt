package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchStateTest {
    @Test
    fun roundTripsResumePositionAndWatchedFlag() {
        val original = mapOf(
            "movie-7" to MediaWatchState(positionMs = 42_000L, durationMs = 600_000L),
            "episode-2" to MediaWatchState(positionMs = 600_000L, durationMs = 600_000L, watched = true)
        )

        assertEquals(original, WatchStateCodec.decode(WatchStateCodec.encode(original)))
    }

    @Test
    fun ignoresMalformedRowsWithoutDroppingValidState() {
        val decoded = WatchStateCodec.decode(
            "bad\trow\nmovie-7\t12000\t600000\tfalse\ninvalid\t0\t0\tmaybe"
        )

        assertEquals(MediaWatchState(positionMs = 12_000L, durationMs = 600_000L), decoded["movie-7"])
        assertTrue(decoded.keys == setOf("movie-7"))
    }
}
