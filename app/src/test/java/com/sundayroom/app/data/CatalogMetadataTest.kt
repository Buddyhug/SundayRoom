package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class CatalogMetadataTest {
    @Test
    fun metadataSubtitleRefreshDoesNotDuplicateReleaseOrGenres() {
        val metadata = fixtureMetadata("sr1:series:fixture:signals").copy(
            releaseDate = "2021-01-03",
            genres = listOf("Drama", "Medical")
        )

        assertEquals(
            "Season 1  ·  2021  ·  Drama, Medical",
            catalogSubtitleWithMetadata("Season 1", metadata)
        )
        assertEquals(
            "Season 1  ·  2021  ·  Drama, Medical",
            catalogSubtitleWithMetadata(
                "Season 1  ·  2021  ·  Drama, Medical  ·  2021  ·  Drama, Medical",
                metadata
            )
        )
    }

    @Test
    fun tmdbMovieResponseBecomesProviderNeutralMetadata() {
        val query = MetadataQuery("sr1:movie:fixture:blue-hour", MediaKind.MOVIE, "Blue Hour", 2024)
        val result = TmdbMetadataParser.parse(query, """
            {
              "results": [
                {
                  "id": 123,
                  "title": "Blue Hour",
                  "original_title": "L'heure bleue",
                  "overview": "A bounded fixture overview.",
                  "release_date": "2024-10-02",
                  "genres": [{"id": 18, "name": "Drama"}],
                  "poster_path": "/poster.jpg",
                  "backdrop_path": "/backdrop.jpg"
                }
              ]
            }
        """.trimIndent())

        val metadata = (result as MetadataLookup.Found).metadata

        assertEquals("sr1:movie:fixture:blue-hour", metadata.stableId)
        assertEquals("Blue Hour", metadata.title)
        assertEquals("L'heure bleue", metadata.originalTitle)
        assertEquals(listOf("Drama"), metadata.genres)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", metadata.posterUrl)
        assertEquals("tmdb", metadata.provider)
        assertFalse(metadata.overview.contains("https://"))
    }

    @Test
    fun tmdbSeriesUsesSeriesFieldsAndReturnsNotFoundForEmptyResults() {
        val query = MetadataQuery("sr1:series:fixture:signals", MediaKind.SERIES, "Sunday Signals")
        val result = TmdbMetadataParser.parse(query, """
            {
              "results": [
                {
                  "id": 77,
                  "name": "Sunday Signals",
                  "original_name": "Sunday Signals Original",
                  "first_air_date": "2021-01-03"
                }
              ]
            }
        """.trimIndent())

        val metadata = (result as MetadataLookup.Found).metadata
        assertEquals("Sunday Signals", metadata.title)
        assertEquals("2021-01-03", metadata.releaseDate)
        assertEquals(
            MetadataLookup.NotFound,
            TmdbMetadataParser.parse(query, "{\"results\":[]}")
        )
    }

    @Test
    fun cachedProviderUsesFreshEntryAndRefreshesExpiredEntry() {
        val query = MetadataQuery("sr1:movie:fixture:blue-hour", MediaKind.MOVIE, "Blue Hour")
        val cache = BoundedMetadataCache(maxEntries = 2)
        var nowMs = 10_000L
        var upstreamCalls = 0
        val metadata = fixtureMetadata(query, "First")
        val upstream = object : CatalogMetadataProvider {
            override fun lookup(query: MetadataQuery): MetadataLookup {
                upstreamCalls += 1
                return MetadataLookup.Found(metadata.copy(title = if (upstreamCalls == 1) "First" else "Second"))
            }
        }
        val provider = CachedCatalogMetadataProvider(upstream, cache, maxAgeMs = 100L) { nowMs }

        assertEquals("First", foundTitle(provider.lookup(query)))
        assertEquals("First", foundTitle(provider.lookup(query)))
        nowMs += 101L
        assertEquals("Second", foundTitle(provider.lookup(query)))
        assertEquals(2, upstreamCalls)
    }

    @Test
    fun boundedCacheEvictsLeastRecentlyUsedEntry() {
        val cache = BoundedMetadataCache(maxEntries = 2)
        val first = MetadataCacheEntry(fixtureMetadata("one"), 1L)
        val second = MetadataCacheEntry(fixtureMetadata("two"), 2L)
        val third = MetadataCacheEntry(fixtureMetadata("three"), 3L)

        cache.put("one", first)
        cache.put("two", second)
        cache.get("one")
        cache.put("three", third)

        assertTrue(cache.get("one") != null)
        assertTrue(cache.get("three") != null)
        assertTrue(cache.get("two") == null)
    }

    @Test
    fun httpTransportKeepsTokenOutOfRequestUrlAndBoundsResponse() {
        var requestedUrl: URL? = null
        var authorization: String? = null
        val connection = FakeTmdbConnection(URL("https://api.example/3/search/movie"), "{\"results\":[]}")
        val transport = HttpTmdbApiTransport(
            apiToken = "runtime-secret".toCharArray(),
            baseUrl = URL("https://api.example/3/"),
            connectionFactory = { url ->
                requestedUrl = url
                connection
            },
            minimumRequestIntervalMs = 0L
        )
        connection.onRequestProperty = { key, value ->
            if (key == "Authorization") authorization = value
        }

        val query = MetadataQuery("sr1:movie:fixture:blue-hour", MediaKind.MOVIE, "Blue Hour")
        transport.search(query)

        assertTrue(requestedUrl.toString().contains("query=Blue+Hour"))
        assertFalse(requestedUrl.toString().contains("runtime-secret"))
        assertEquals("Bearer runtime-secret", authorization)
    }

    private fun foundTitle(result: MetadataLookup): String =
        (result as MetadataLookup.Found).metadata.title

    private fun fixtureMetadata(query: MetadataQuery, title: String = query.title): CatalogMetadata =
        CatalogMetadata(
            stableId = query.stableId,
            kind = query.kind,
            title = title,
            provider = "fixture",
            providerId = "1",
            attribution = "Fixture metadata"
        )

    private fun fixtureMetadata(id: String): CatalogMetadata =
        CatalogMetadata(
            stableId = id,
            kind = MediaKind.MOVIE,
            title = id,
            provider = "fixture",
            providerId = id,
            attribution = "Fixture metadata"
        )

    private class FakeTmdbConnection(
        url: URL,
        private val body: String
    ) : HttpURLConnection(url) {
        var onRequestProperty: ((String, String) -> Unit)? = null

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = 200

        override fun getInputStream() = body.byteInputStream()

        override fun setRequestProperty(key: String, value: String) {
            onRequestProperty?.invoke(key, value)
        }
    }
}
