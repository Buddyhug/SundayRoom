package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLibraryTest {
    @Test
    fun fixturesKeepMoviesAndSeriesInSeparateShelves() {
        assertTrue(MediaFixtures.movies.isNotEmpty())
        assertTrue(MediaFixtures.series.isNotEmpty())
        assertTrue(MediaFixtures.movies.all { it.kind == MediaKind.MOVIE })
        assertTrue(MediaFixtures.series.all { it.kind == MediaKind.SERIES })
        assertEquals("Archer 24/7", MediaFixtures.series.first().title)
    }

    @Test
    fun watchStateRoundTripsAndSanitizesNegativeValues() {
        val encoded = WatchStateCodec.encode(
            mapOf("blue-hour" to MediaWatchState(positionMs = -4L, durationMs = 90_000L, watched = true))
        )

        assertEquals(
            MediaWatchState(positionMs = 0L, durationMs = 90_000L, watched = true),
            WatchStateCodec.decode(encoded)["blue-hour"]
        )
    }
}
