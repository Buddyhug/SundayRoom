package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class OpenSubtitlesTest {
    @Test
    fun repositoryCacheRoundTripsAndSurvivesProviderRecreation() {
        val repository = InMemorySubtitleRepository()
        val entry = SubtitleCacheEntry(
            result = SubtitleSearchResult(
                candidates = listOf(
                    SubtitleCandidate(
                        fileId = 42,
                        language = SubtitleLanguage.ENGLISH,
                        release = "Fixture release",
                        format = "srt",
                        trustedSource = true
                    )
                )
            ),
            cachedAtMs = 10L
        )
        val query = SubtitleSearchQuery(
            "tmdb:movie:42",
            MediaKind.MOVIE,
            "Fixture",
            SubtitleLanguage.ENGLISH
        )
        var upstreamCalls = 0
        val upstream = object : SubtitleProvider {
            override fun search(query: SubtitleSearchQuery): SubtitleLookup {
                upstreamCalls += 1
                return SubtitleLookup.Found(entry.result)
            }
        }

        assertTrue(
            CachedSubtitleProvider(upstream, RepositorySubtitleCache(repository, repository), clock = { 10L })
                .search(query) is SubtitleLookup.Found
        )
        assertEquals(1, upstreamCalls)
        assertEquals(entry, RepositorySubtitleCache(repository, repository).get(query.cacheKey()))
        assertTrue(
            CachedSubtitleProvider(upstream, RepositorySubtitleCache(repository, repository), clock = { 11L })
                .search(query) is SubtitleLookup.Found
        )
        assertEquals(1, upstreamCalls)
    }

    @Test
    fun repositoryCacheBoundsEntriesAndSkipsUnsafeMetadata() {
        val repository = InMemorySubtitleRepository()
        val cache = RepositorySubtitleCache(repository, repository, maxEntries = 2)
        fun entry(at: Long, release: String = "safe") = SubtitleCacheEntry(
            result = SubtitleSearchResult(
                candidates = listOf(SubtitleCandidate(1, SubtitleLanguage.ENGLISH, release = release))
            ),
            cachedAtMs = at
        )

        cache.put("one", entry(1L))
        cache.put("two", entry(2L))
        cache.put("three", entry(3L))
        assertNull(cache.get("one"))
        assertEquals(2, repository.liveEntries())

        cache.put("unsafe", entry(4L, "https://provider.invalid/caption"))
        assertNull(cache.get("unsafe"))
    }

    @Test
    fun cacheKeySeparatesReleaseYearsAndTranslationPolicy() {
        val base = SubtitleSearchQuery(
            stableId = "sr1:movie:fixture:blue-hour",
            kind = MediaKind.MOVIE,
            title = "Blue Hour",
            language = SubtitleLanguage.ENGLISH
        )

        assertFalse(base.cacheKey().contains("https://"))
        assertFalse(base.cacheKey() == base.copy(year = 2024).cacheKey())
        assertFalse(
            base.cacheKey() == base.copy(includeMachineTranslated = true).cacheKey()
        )
    }

    @Test
    fun parserKeepsRequestedLanguageAndSkipsMachineTranslationByDefault() {
        val query = SubtitleSearchQuery(
            stableId = "sr1:movie:fixture:blue-hour",
            kind = MediaKind.MOVIE,
            title = "Blue Hour",
            language = SubtitleLanguage.ENGLISH
        )
        val result = OpenSubtitlesParser.parse(query, """
            {
              "data": [
                {
                  "id": "one",
                  "attributes": {
                    "language": "en",
                    "machine_translated": true,
                    "files": [{"file_id": 11}]
                  }
                },
                {
                  "id": "two",
                  "attributes": {
                    "language": "en-US",
                    "release": "Fixture.Release",
                    "format": "srt",
                    "from_trusted": true,
                    "ai_translated": true,
                    "fps": 23.976,
                    "files": [{"file_id": 12}]
                  }
                },
                {
                  "id": "three",
                  "attributes": {
                    "language": "es",
                    "files": [{"file_id": 13}]
                  }
                }
              ]
            }
        """.trimIndent())

        val found = (result as SubtitleLookup.Found).result
        val candidate = found.candidates.single()

        assertEquals(12, candidate.fileId)
        assertEquals(SubtitleLanguage.ENGLISH, candidate.language)
        assertEquals("Fixture.Release", candidate.release)
        assertTrue(candidate.trustedSource)
        assertTrue(candidate.aiTranslated)
        assertEquals(23.976, candidate.framesPerSecond!!, 0.001)
        assertEquals("Subtitles provided by OpenSubtitles.com", found.attribution)
    }

    @Test
    fun parserSupportsDutchAndReturnsNotFoundWhenNoFilesMatch() {
        val query = SubtitleSearchQuery(
            stableId = "sr1:series:fixture:signals",
            kind = MediaKind.SERIES,
            title = "Sunday Signals",
            language = SubtitleLanguage.DUTCH
        )
        val result = OpenSubtitlesParser.parse(query, """
            {"data":[
              {"attributes":{"language":"nl","files":[{"file_id":77}]}},
              {"attributes":{"language":"en","files":[{"file_id":78}]}}
            ]}
        """.trimIndent())

        assertEquals(77, ((result as SubtitleLookup.Found).result.candidates).single().fileId)
        assertEquals(
            SubtitleLookup.NotFound,
            OpenSubtitlesParser.parse(query, "{\"data\":[{\"attributes\":{\"language\":\"nl\",\"files\":[]}}]}")
        )
    }

    @Test
    fun cachedProviderUsesFreshResultsAndRefreshesExpiredResults() {
        val query = SubtitleSearchQuery(
            stableId = "sr1:movie:fixture:blue-hour",
            kind = MediaKind.MOVIE,
            title = "Blue Hour",
            language = SubtitleLanguage.SPANISH
        )
        val cache = BoundedSubtitleCache(maxEntries = 1)
        var nowMs = 100L
        var calls = 0
        val upstream = object : SubtitleProvider {
            override fun search(query: SubtitleSearchQuery): SubtitleLookup {
                calls += 1
                return SubtitleLookup.Found(
                    SubtitleSearchResult(listOf(SubtitleCandidate(calls, query.language)))
                )
            }
        }
        val provider = CachedSubtitleProvider(upstream, cache, maxAgeMs = 10L) { nowMs }

        assertEquals(1, foundFileId(provider.search(query)))
        assertEquals(1, foundFileId(provider.search(query)))
        nowMs += 11L
        assertEquals(2, foundFileId(provider.search(query)))
        assertEquals(2, calls)
    }

    @Test
    fun transportKeepsApiKeyOutOfUrlAndRetriesRateLimitOnce() {
        val connections = ArrayDeque(
            listOf(
                FakeOpenSubtitlesConnection(URL("https://api.example/api/v1/subtitles"), 429, ""),
                FakeOpenSubtitlesConnection(URL("https://api.example/api/v1/subtitles"), 200, "{\"data\":[]}")
            )
        )
        var requestedUrl: URL? = null
        var apiKeyHeader: String? = null
        val delays = mutableListOf<Long>()
        val transport = HttpOpenSubtitlesApiTransport(
            apiKey = "runtime-api-key".toCharArray(),
            baseUrl = URL("https://api.example/api/v1/"),
            maxAttempts = 2,
            retryDelayMs = 17L,
            connectionFactory = { url ->
                requestedUrl = url
                connections.removeFirst().also { connection ->
                    connection.onRequestProperty = { key, value ->
                        if (key == "Api-Key") apiKeyHeader = value
                    }
                }
            },
            sleeper = { delays += it }
        )
        val query = SubtitleSearchQuery(
            stableId = "sr1:movie:fixture:blue-hour",
            kind = MediaKind.MOVIE,
            title = "Blue Hour",
            language = SubtitleLanguage.ENGLISH,
            year = 2024
        )

        assertEquals("{\"data\":[]}", transport.search(query))
        assertTrue(requestedUrl.toString().contains("languages=en"))
        assertTrue(requestedUrl.toString().contains("query=blue+hour"))
        assertTrue(requestedUrl.toString().contains("type=movie"))
        assertTrue(requestedUrl.toString().contains("year=2024"))
        assertFalse(requestedUrl.toString().contains("runtime-api-key"))
        assertEquals("runtime-api-key", apiKeyHeader)
        assertEquals(listOf(17L), delays)
    }

    @Test
    fun providerReturnsSafeStatusForUnauthorizedResponse() {
        val provider = OpenSubtitlesProvider(
            HttpOpenSubtitlesApiTransport(
                apiKey = "runtime-api-key".toCharArray(),
                baseUrl = URL("https://api.example/api/v1/"),
                connectionFactory = { url -> FakeOpenSubtitlesConnection(url, 403, "") },
                sleeper = { error("authorization failures must not retry") }
            )
        )

        val result = provider.search(
            SubtitleSearchQuery("sr1:movie:fixture:blue-hour", MediaKind.MOVIE, "Blue Hour", SubtitleLanguage.ENGLISH)
        )

        assertEquals(SubtitleLookup.Unavailable("subtitle authorization was rejected", false), result)
    }

    private fun foundFileId(result: SubtitleLookup): Int =
        (result as SubtitleLookup.Found).result.candidates.single().fileId

    private class InMemorySubtitleRepository : LocalFirstRepository<String>, LocalStateSnapshot {
        private val records = linkedMapOf<String, LocalStateRecord>()

        override fun get(entityId: String): String? = records[entityId]
            ?.takeIf { it.deletedAtMs == null }
            ?.payload

        override fun put(entityId: String, value: String, changedAtMs: Long) {
            records[entityId] = LocalStateRecord("subtitle_cache", entityId, value, changedAtMs)
        }

        override fun delete(entityId: String, deletedAtMs: Long) {
            records[entityId] = LocalStateRecord("subtitle_cache", entityId, null, deletedAtMs, deletedAtMs)
        }

        override fun snapshot(): List<LocalStateRecord> = records.values.toList()

        override fun exportSnapshot(): String = ""

        fun liveEntries(): Int = records.values.count { it.deletedAtMs == null }
    }

    private class FakeOpenSubtitlesConnection(
        url: URL,
        private val statusCode: Int,
        private val body: String
    ) : HttpURLConnection(url) {
        var onRequestProperty: ((String, String) -> Unit)? = null

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = statusCode

        override fun getInputStream() = body.byteInputStream()

        override fun setRequestProperty(key: String, value: String) {
            onRequestProperty?.invoke(key, value)
        }
    }
}
