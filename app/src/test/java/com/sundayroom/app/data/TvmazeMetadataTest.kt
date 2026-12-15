package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class TvmazeMetadataTest {
    @Test
    fun tvmazeResponseBecomesCleanSeriesMetadataWithAttribution() {
        val query = MetadataQuery("sr1:series:fixture:archer", MediaKind.SERIES, "Archer 24/7", 2010)
        val result = TvmazeMetadataParser.parse(query, """
            [{
              "score": 0.9,
              "show": {
                "id": 42,
                "name": "Archer 24/7",
                "premiered": "2010-09-17",
                "summary": "<p>A sharp crew &amp; a strange signal.</p>",
                "genres": ["Comedy", "Action"],
                "image": {
                  "medium": "https://static.tvmaze.com/medium.jpg",
                  "original": "https://static.tvmaze.com/original.jpg"
                }
              }
            }]
        """.trimIndent())

        val metadata = (result as MetadataLookup.Found).metadata

        assertEquals("42", metadata.providerId)
        assertEquals("A sharp crew & a strange signal.", metadata.overview)
        assertEquals(listOf("Comedy", "Action"), metadata.genres)
        assertEquals("https://static.tvmaze.com/medium.jpg", metadata.posterUrl)
        assertEquals("Metadata provided by TVmaze", metadata.attribution)
        assertFalse(metadata.overview.contains("<"))
    }

    @Test
    fun tvmazeProviderDoesNotAnswerMovieQueries() {
        val provider = TvmazeMetadataProvider(object : TvmazeApiTransport {
            override fun search(query: MetadataQuery): String = error("movie query should not reach transport")
        })

        assertEquals(
            MetadataLookup.NotFound,
            provider.lookup(MetadataQuery("sr1:movie:fixture:blue-hour", MediaKind.MOVIE, "Blue Hour"))
        )
    }

    @Test
    fun publicTransportRetriesOneTransientFailureWithBoundedDelay() {
        val connections = ArrayDeque(
            listOf(
                FakeTvmazeConnection(URL("https://api.example/search/shows"), 503, ""),
                FakeTvmazeConnection(URL("https://api.example/search/shows"), 200, "[]")
            )
        )
        val requestedUrls = mutableListOf<URL>()
        val delays = mutableListOf<Long>()
        val transport = HttpTvmazeApiTransport(
            baseUrl = URL("https://api.example/"),
            maxAttempts = 2,
            retryDelayMs = 25L,
            connectionFactory = { url ->
                requestedUrls += url
                connections.removeFirst()
            },
            sleeper = { delays += it }
        )

        val response = transport.search(
            MetadataQuery("sr1:series:fixture:signals", MediaKind.SERIES, "Sunday Signals")
        )

        assertEquals("[]", response)
        assertEquals(2, requestedUrls.size)
        assertTrue(requestedUrls.first().toString().contains("q=Sunday+Signals"))
        assertEquals(listOf(25L), delays)
    }

    @Test
    fun publicTransportDoesNotRetryClientErrors() {
        var calls = 0
        val transport = HttpTvmazeApiTransport(
            baseUrl = URL("https://api.example/"),
            maxAttempts = 3,
            connectionFactory = { url ->
                calls += 1
                FakeTvmazeConnection(url, 404, "")
            },
            sleeper = { error("client errors must not sleep") }
        )
        val provider = TvmazeMetadataProvider(transport)

        val result = provider.lookup(
            MetadataQuery("sr1:series:fixture:missing", MediaKind.SERIES, "Missing")
        )

        assertEquals(MetadataLookup.Unavailable("metadata service returned HTTP 404", false), result)
        assertEquals(1, calls)
    }

    private class FakeTvmazeConnection(
        url: URL,
        private val statusCode: Int,
        private val body: String
    ) : HttpURLConnection(url) {
        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = statusCode

        override fun getInputStream() = body.byteInputStream()
    }
}
