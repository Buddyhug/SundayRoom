package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MediaLibraryStoreTest {
    @Test
    fun cacheRoundTripOmitsPlaybackCredentials() {
        val library = XtreamLibrary(
            movies = listOf(
                MediaCard(
                    id = "xtream-movie-7",
                    title = "Blue Hour",
                    kind = MediaKind.MOVIE,
                    subtitle = "Drama",
                    description = "A fixture movie",
                    runtimeLabel = "1h",
                    playbackUrl = "https://provider.example/movie/user/secret/7.mp4",
                    providerStreamId = "7",
                    providerExtension = "mp4"
                )
            ),
            series = listOf(
                MediaCard(
                    id = "xtream-series-21",
                    title = "Archer",
                    kind = MediaKind.SERIES,
                    subtitle = "Comedy",
                    description = "A fixture series",
                    runtimeLabel = "Provider series",
                    providerSeriesId = "21"
                )
            )
        )

        val encoded = MediaLibraryStore.encode("https://provider.example", "user", library)
        val decoded = MediaLibraryStore.decode(encoded)!!

        assertFalse(encoded.contains("secret"))
        assertEquals("https://provider.example", decoded.server)
        assertEquals("user", decoded.username)
        assertEquals("7", decoded.library.movies.single().providerStreamId)
        assertEquals("mp4", decoded.library.movies.single().providerExtension)
        assertNull(decoded.library.movies.single().playbackUrl)
        assertEquals("21", decoded.library.series.single().providerSeriesId)
    }

    @Test
    fun cacheTimestampRoundTripsAndFormatsAge() {
        val savedAtMs = 1_000_000L
        val encoded = MediaLibraryStore.encode(
            "https://provider.example",
            "user",
            XtreamLibrary(emptyList(), emptyList()),
            savedAtMs
        )

        val decoded = MediaLibraryStore.decode(encoded)!!

        assertEquals(savedAtMs, decoded.savedAtMs)
        assertEquals("cached just now", MediaLibraryStore.ageLabel(savedAtMs, savedAtMs + 30_000L))
        assertEquals("cached 2h ago", MediaLibraryStore.ageLabel(savedAtMs, savedAtMs + 2 * 60 * 60 * 1_000L))
    }

    @Test
    fun legacyCacheWithoutTimestampStillDecodes() {
        val decoded = MediaLibraryStore.decode(
            """{"server":"https://provider.example","username":"user","movies":[],"series":[]}"""
        )!!

        assertEquals(0L, decoded.savedAtMs)
        assertEquals("cache age unknown", MediaLibraryStore.ageLabel(decoded.savedAtMs, 5_000L))
    }
}
