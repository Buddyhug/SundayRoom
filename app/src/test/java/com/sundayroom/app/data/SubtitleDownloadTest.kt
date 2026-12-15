package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class SubtitleDownloadTest {
    @Test
    fun consentBlocksSearchAndDownloadBeforeTransport() {
        var searches = 0
        var downloads = 0
        val provider = ConsentAwareSubtitleProvider(object : SubtitleProvider {
            override fun search(query: SubtitleSearchQuery): SubtitleLookup {
                searches += 1
                return SubtitleLookup.NotFound
            }
        }) { SubtitleConsent() }
        val service = OpenSubtitlesFileService(object : SubtitleFileDownloadTransport {
            override fun download(temporaryUrl: URL): ByteArray {
                downloads += 1
                return ByteArray(0)
            }
        }) { SubtitleConsent() }
        val query = SubtitleSearchQuery("fixture:caption", MediaKind.MOVIE, "Fixture", SubtitleLanguage.ENGLISH)
        val request = SubtitleDownloadRequest(
            SubtitleCandidate(12, SubtitleLanguage.ENGLISH),
            URL("https://dl.opensubtitles.com/file?token=runtime")
        )

        assertEquals(SubtitleLookup.Unavailable("subtitle provider is disabled", false), provider.search(query))
        assertEquals(
            SubtitleDownloadOutcome.Unavailable("subtitle provider is disabled", false),
            service.download(request)
        )
        assertEquals(0, searches)
        assertEquals(0, downloads)
    }

    @Test
    fun serviceDownloadsAndParsesCuesOnlyWithConsent() {
        val service = OpenSubtitlesFileService(object : SubtitleFileDownloadTransport {
            override fun download(temporaryUrl: URL): ByteArray =
                "1\n00:00:01,000 --> 00:00:02,000\nHello".toByteArray()
        }) { SubtitleConsent(allowOpenSubtitles = true) }

        val result = service.download(
            SubtitleDownloadRequest(
                SubtitleCandidate(12, SubtitleLanguage.ENGLISH),
                URL("https://dl.opensubtitles.com/file?token=runtime")
            )
        )

        assertTrue(result is SubtitleDownloadOutcome.Parsed)
        val parsed = result as SubtitleDownloadOutcome.Parsed
        assertEquals(12L, parsed.result.fileId)
        assertEquals("Hello", parsed.result.cues.single().text)
    }

    @Test
    fun downloaderRetriesRateLimitWithoutExposingTemporaryUrl() {
        val connections = ArrayDeque(
            listOf(
                FakeSubtitleConnection(URL("https://dl.opensubtitles.com/file?token=runtime"), 429, ByteArray(0)),
                FakeSubtitleConnection(
                    URL("https://dl.opensubtitles.com/file?token=runtime"),
                    200,
                    "1\n00:00:01,000 --> 00:00:02,000\nHello".toByteArray()
                )
            )
        )
        val delays = mutableListOf<Long>()
        val transport = HttpSubtitleFileDownloadTransport(
            maxAttempts = 2,
            retryDelayMs = 19L,
            connectionFactory = { connections.removeFirst() },
            sleeper = { delays += it }
        )

        val bytes = transport.download(URL("https://dl.opensubtitles.com/file?token=runtime"))

        assertTrue(bytes.isNotEmpty())
        assertEquals(listOf(19L), delays)
    }

    @Test
    fun downloaderRejectsUnsafeTemporaryUrls() {
        val transport = HttpSubtitleFileDownloadTransport()

        val httpFailure = runCatching {
            transport.download(URL("http://dl.opensubtitles.com/file"))
        }.exceptionOrNull()
        val hostFailure = runCatching {
            transport.download(URL("https://example.invalid/file"))
        }.exceptionOrNull()
        val credentialFailure = runCatching {
            transport.download(URL("https://user:pass@dl.opensubtitles.com/file"))
        }.exceptionOrNull()

        assertTrue(httpFailure is IllegalArgumentException)
        assertTrue(hostFailure is IllegalArgumentException)
        assertTrue(credentialFailure is IllegalArgumentException)
        assertFalse(httpFailure!!.message.orEmpty().contains("user:pass"))
    }

    @Test
    fun downloadLinkTransportPostsFileIdWithoutPuttingKeyInUrl() {
        val connection = FakeSubtitleConnection(
            URL("https://api.example/api/v1/download"),
            200,
            "{\"link\":\"https://dl.example/file?token=runtime\"}".toByteArray()
        )
        var apiKeyHeader: String? = null
        connection.onRequestProperty = { key, value ->
            if (key == "Api-Key") apiKeyHeader = value
        }
        val transport = HttpOpenSubtitlesDownloadLinkTransport(
            apiKey = "runtime-api-key".toCharArray(),
            baseUrl = URL("https://api.example/api/v1"),
            allowedHost = { it == "dl.example" },
            connectionFactory = { connection }
        )

        val url = transport.requestTemporaryUrl(
            SubtitleCandidate(77, SubtitleLanguage.DUTCH),
            SubtitleFileFormat.SRT
        )

        assertEquals("https://dl.example/file?token=runtime", url.toString())
        assertEquals("runtime-api-key", apiKeyHeader)
        assertTrue(connection.requestBody.toString(Charsets.UTF_8.name()).contains("\"file_id\":77"))
        assertTrue(connection.requestBody.toString(Charsets.UTF_8.name()).contains("\"sub_format\":\"srt\""))
        assertFalse(url.toString().contains("runtime-api-key"))
        transport.clearApiKey()
    }

    @Test
    fun candidateDownloadServiceBlocksDownloadWithoutConsent() {
        var links = 0
        var downloads = 0
        val service = OpenSubtitlesCandidateDownloadService(
            linkTransport = object : OpenSubtitlesDownloadLinkTransport {
                override fun requestTemporaryUrl(candidate: SubtitleCandidate, format: SubtitleFileFormat?): URL {
                    links += 1
                    return URL("https://dl.example/file")
                }
            },
            fileTransport = object : SubtitleFileDownloadTransport {
                override fun download(temporaryUrl: URL): ByteArray {
                    downloads += 1
                    return "1\n00:00:01,000 --> 00:00:02,000\nHallo".toByteArray()
                }
            }
        ) { SubtitleConsent() }

        val result = service.download(SubtitleCandidate(77, SubtitleLanguage.DUTCH), SubtitleFileFormat.SRT)

        assertEquals(SubtitleDownloadOutcome.Unavailable("subtitle provider is disabled", false), result)
        assertEquals(0, links)
        assertEquals(0, downloads)
    }

    private class FakeSubtitleConnection(
        url: URL,
        private val statusCode: Int,
        private val body: ByteArray
    ) : HttpURLConnection(url) {
        val requestBody = ByteArrayOutputStream()
        var onRequestProperty: ((String, String) -> Unit)? = null

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = statusCode

        override fun getInputStream() = body.inputStream()

        override fun getOutputStream() = requestBody

        override fun setRequestProperty(key: String, value: String) {
            onRequestProperty?.invoke(key, value)
        }
    }
}
