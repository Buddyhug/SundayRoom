package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class GeminiCaptionTranslationTest {
    @Test
    fun translatesOptedInDutchCuesAndPreservesTiming() {
        val engine = GeminiCaptionTranslator(object : GeminiCaptionTranslationTransport {
            override fun translate(
                cues: List<CaptionCue>,
                sourceLanguage: SubtitleLanguage,
                targetLanguage: SubtitleLanguage
            ): List<String> {
                assertEquals("Hallo wereld", cues.single().text)
                assertEquals(SubtitleLanguage.DUTCH, sourceLanguage)
                assertEquals(SubtitleLanguage.ENGLISH, targetLanguage)
                return listOf("Hello world")
            }
        })

        val outcome = engine.translate(
            SubtitleTranslationInput(
                stableContentId = "movie:fixture-1",
                sourceLanguage = SubtitleLanguage.DUTCH,
                targetLanguage = SubtitleLanguage.ENGLISH,
                live = true,
                userOptedIn = true,
                allowRemoteProcessing = true,
                provider = SubtitleTranslationProvider.GEMINI,
                cues = listOf(CaptionCue(1_000, 2_500, "  Hallo wereld  "))
            )
        )

        val result = (outcome as SubtitleTranslationOutcome.Translated).result
        assertEquals(1_000, result.cues.single().startMs)
        assertEquals(2_500, result.cues.single().endMs)
        assertEquals("Hello world", result.cues.single().text)
        assertEquals("gemini", result.cues.single().provenance)
    }

    @Test
    fun rejectsWithoutConsentBeforeCallingTransport() {
        var calls = 0
        val engine = GeminiCaptionTranslator(object : GeminiCaptionTranslationTransport {
            override fun translate(
                cues: List<CaptionCue>,
                sourceLanguage: SubtitleLanguage,
                targetLanguage: SubtitleLanguage
            ): List<String> {
                calls += 1
                return listOf("ignored")
            }
        })

        val outcome = engine.translate(
            SubtitleTranslationInput(
                stableContentId = "movie:no-consent",
                sourceLanguage = SubtitleLanguage.SPANISH,
                targetLanguage = SubtitleLanguage.ENGLISH,
                live = false,
                userOptedIn = false,
                provider = SubtitleTranslationProvider.GEMINI,
                cues = listOf(CaptionCue(0, 500, "Hola"))
            )
        )

        assertTrue(outcome is SubtitleTranslationOutcome.Rejected)
        assertEquals(0, calls)
    }

    @Test
    fun rejectsAfterRemoteSessionBudgetIsExhausted() {
        var calls = 0
        val budget = SessionCaptionBudget(maxRequests = 1, maxCharacters = 8)
        val engine = GeminiCaptionTranslator(object : GeminiCaptionTranslationTransport {
            override fun translate(
                cues: List<CaptionCue>,
                sourceLanguage: SubtitleLanguage,
                targetLanguage: SubtitleLanguage
            ): List<String> {
                calls += 1
                return listOf("Hello")
            }
        }, budget)
        val input = SubtitleTranslationInput(
            stableContentId = "movie:budget",
            sourceLanguage = SubtitleLanguage.DUTCH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            allowRemoteProcessing = true,
            provider = SubtitleTranslationProvider.GEMINI,
            cues = listOf(CaptionCue(0, 500, "Hallo"))
        )

        assertTrue(engine.translate(input) is SubtitleTranslationOutcome.Translated)
        val outcome = engine.translate(input)

        assertTrue(outcome is SubtitleTranslationOutcome.Rejected)
        assertEquals("remote caption session budget exhausted", (outcome as SubtitleTranslationOutcome.Rejected).reason)
        assertEquals(1, calls)
        assertEquals(0, budget.snapshot().remainingRequests)
        budget.reset()
        assertEquals(1, budget.snapshot().remainingRequests)
    }

    @Test
    fun parserSupportsInteractionsOutputTextAndRejectsBlankValues() {
        assertEquals(
            listOf("Hello", "World"),
            GeminiCaptionResponseParser.parse("""
                {"output":[{"type":"text","text":"{\"translations\":[\"Hello\",\"World\"]}"}]}
            """.trimIndent())
        )

        val error = runCatching {
            GeminiCaptionResponseParser.parse("""
                {"output_text":"{\"translations\":[\"\"]}"}
            """.trimIndent())
        }.exceptionOrNull()
        assertTrue(error is GeminiCaptionTranslationException)
        assertFalse((error as GeminiCaptionTranslationException).retryable)
    }

    @Test
    fun httpTransportUsesHeaderAuthAndDoesNotPutKeyInRequestBodyOrUrl() {
        val connection = FakeGeminiConnection(
            URL("https://api.example/v1beta/interactions"),
            200,
            """{"output_text":"{\"translations\":[\"Hello\"]}"}"""
        )
        var requestedUrl: URL? = null
        var apiKeyHeader: String? = null
        val transport = HttpGeminiCaptionTranslationTransport(
            apiKey = "runtime-gemini-key".toCharArray(),
            baseUrl = URL("https://api.example/v1beta"),
            connectionFactory = { url ->
                requestedUrl = url
                connection
            }
        )
        connection.onRequestProperty = { key, value ->
            if (key == "x-goog-api-key") apiKeyHeader = value
        }

        assertEquals(
            listOf("Hello"),
            transport.translate(
                listOf(CaptionCue(0, 500, "Hola")),
                SubtitleLanguage.SPANISH,
                SubtitleLanguage.ENGLISH
            )
        )

        assertEquals("https://api.example/v1beta/interactions", requestedUrl.toString())
        assertFalse(requestedUrl.toString().contains("runtime-gemini-key"))
        assertEquals("runtime-gemini-key", apiKeyHeader)
        assertFalse(connection.requestBody.toString(Charsets.UTF_8).contains("runtime-gemini-key"))
        assertTrue(connection.requestBody.toString(Charsets.UTF_8).contains("Hola"))
    }

    private class FakeGeminiConnection(
        url: URL,
        private val statusCode: Int,
        private val body: String
    ) : HttpURLConnection(url) {
        val requestBody = ByteArrayOutputStream()
        var onRequestProperty: ((String, String) -> Unit)? = null

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = statusCode

        override fun getInputStream() = body.byteInputStream()

        override fun getOutputStream() = requestBody

        override fun setRequestProperty(key: String, value: String) {
            onRequestProperty?.invoke(key, value)
        }
    }
}
