package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

interface GeminiCaptionTranslationTransport {
    fun translate(
        cues: List<CaptionCue>,
        sourceLanguage: SubtitleLanguage,
        targetLanguage: SubtitleLanguage
    ): List<String>
}

class GeminiCaptionTranslationException(
    val reason: String,
    val retryable: Boolean,
    cause: Throwable? = null
) : IOException(reason, cause)

class GeminiCaptionTranslator(
    private val transport: GeminiCaptionTranslationTransport,
    private val budget: SessionCaptionBudget = SessionCaptionBudget()
) : SubtitleTranslationEngine {
    override fun translate(input: SubtitleTranslationInput): SubtitleTranslationOutcome {
        if (input.provider != SubtitleTranslationProvider.GEMINI) {
            return SubtitleTranslationOutcome.Rejected("Gemini translator requires the Gemini provider")
        }
        val request = SubtitleTranslationRequest(
            sourceLanguage = input.sourceLanguage,
            targetLanguage = input.targetLanguage,
            live = input.live,
            userOptedIn = input.userOptedIn,
            allowRemoteProcessing = input.allowRemoteProcessing,
            provider = input.provider
        )
        if (!SubtitlePolicy.supportsAiTranslation(request)) {
            return SubtitleTranslationOutcome.Rejected("translation requires consent and a supported language pair")
        }

        val normalizedCues = input.cues.map(CaptionCue::normalized)
        val maxCues = if (input.live) {
            SubtitleTranslationLimits.maxLiveCues
        } else {
            SubtitleTranslationLimits.maxRecordedCues
        }
        if (normalizedCues.isEmpty()) {
            return SubtitleTranslationOutcome.Rejected("no caption cues supplied")
        }
        if (normalizedCues.size > maxCues) {
            return SubtitleTranslationOutcome.Rejected("caption batch exceeds the translation limit")
        }
        if (normalizedCues.sumOf { it.text.length } > SubtitleTranslationLimits.maxTotalCharacters) {
            return SubtitleTranslationOutcome.Rejected("caption text exceeds the translation limit")
        }
        if (!budget.reserve(normalizedCues)) {
            return SubtitleTranslationOutcome.Rejected("remote caption session budget exhausted")
        }

        val translated = try {
            transport.translate(normalizedCues, input.sourceLanguage, input.targetLanguage)
        } catch (error: GeminiCaptionTranslationException) {
            return SubtitleTranslationOutcome.Unavailable(error.reason, error.retryable)
        } catch (_: RuntimeException) {
            return SubtitleTranslationOutcome.Unavailable("Gemini translation failed", retryable = true)
        }
        if (translated.size != normalizedCues.size) {
            return SubtitleTranslationOutcome.Unavailable(
                "Gemini translation returned a mismatched cue count",
                retryable = false
            )
        }

        val translatedCues = try {
            normalizedCues.zip(translated).map { (sourceCue, translatedText) ->
                TranslatedCaptionCue(
                    startMs = sourceCue.startMs,
                    endMs = sourceCue.endMs,
                    text = translatedText.trim(),
                    sourceLanguage = input.sourceLanguage,
                    targetLanguage = input.targetLanguage,
                    provenance = "gemini"
                )
            }
        } catch (_: IllegalArgumentException) {
            return SubtitleTranslationOutcome.Unavailable(
                "Gemini translation returned invalid caption text",
                retryable = false
            )
        }
        return SubtitleTranslationOutcome.Translated(
            SubtitleTranslationResult(
                stableContentId = input.stableContentId,
                sourceLanguage = input.sourceLanguage,
                targetLanguage = input.targetLanguage,
                provider = input.provider,
                cues = translatedCues
            )
        )
    }
}

object GeminiCaptionResponseParser {
    fun parse(response: String): List<String> {
        val root = JSONObject(response)
        val outputText = root.optString("output_text").trim().takeIf { it.isNotEmpty() }
            ?: findInteractionText(root)
            ?: throw GeminiCaptionTranslationException("AI translation response was missing text", false)
        val translations = JSONObject(outputText).optJSONArray("translations")
            ?: throw GeminiCaptionTranslationException("AI translation response was invalid", false)
        return (0 until translations.length()).map { index ->
            translations.optString(index).trim().takeIf { it.isNotEmpty() }
                ?: throw GeminiCaptionTranslationException("AI translation response contained blank text", false)
        }
    }

    private fun findInteractionText(root: JSONObject): String? {
        val output = root.optJSONArray("output") ?: return null
        for (index in 0 until output.length()) {
            val block = output.optJSONObject(index) ?: continue
            if (block.optString("type").equals("text", ignoreCase = true)) {
                val text = block.optString("text").trim()
                if (text.isNotEmpty()) return text
            }
        }
        return null
    }
}

class HttpGeminiCaptionTranslationTransport(
    apiKey: CharArray,
    private val model: String = DEFAULT_MODEL,
    private val baseUrl: URL = URL(DEFAULT_BASE_URL),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) : GeminiCaptionTranslationTransport {
    private val apiKey = apiKey.copyOf()

    init {
        require(this.apiKey.isNotEmpty()) { "Gemini API key must not be empty" }
        require(model.matches(MODEL_PATTERN)) { "Gemini model is invalid" }
        require(baseUrl.protocol.equals("https", ignoreCase = true)) {
            "Gemini base URL must use HTTPS"
        }
        require(baseUrl.userInfo == null && baseUrl.query == null && baseUrl.ref == null) {
            "Gemini base URL must not contain credentials or query data"
        }
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
        require(maxResponseBytes > 0) { "maxResponseBytes must be positive" }
    }

    override fun translate(
        cues: List<CaptionCue>,
        sourceLanguage: SubtitleLanguage,
        targetLanguage: SubtitleLanguage
    ): List<String> {
        val endpoint = URL(baseUrl.toString().trimEnd('/') + "/interactions")
        val requestBody = buildRequest(cues, sourceLanguage, targetLanguage)
        val connection = try {
            connectionFactory(endpoint).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", String(apiKey))
            }
        } catch (error: IOException) {
            throw GeminiCaptionTranslationException("AI translation connection could not be created", true, error)
        }

        return try {
            connection.outputStream.use { output ->
                output.write(requestBody.toByteArray(Charsets.UTF_8))
            }
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw GeminiCaptionTranslationException(
                    reason = when {
                        statusCode == 401 || statusCode == 403 -> "AI translation authorization was rejected"
                        statusCode == 408 || statusCode == 429 || statusCode >= 500 -> "AI translation service is temporarily unavailable"
                        else -> "AI translation service returned HTTP $statusCode"
                    },
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            GeminiCaptionResponseParser.parse(readBounded(connection.inputStream, maxResponseBytes))
        } catch (error: GeminiCaptionTranslationException) {
            throw error
        } catch (error: IOException) {
            throw GeminiCaptionTranslationException("AI translation request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    fun clearApiKey() {
        apiKey.fill('\u0000')
    }

    private fun buildRequest(
        cues: List<CaptionCue>,
        sourceLanguage: SubtitleLanguage,
        targetLanguage: SubtitleLanguage
    ): String {
        val cueArray = JSONArray().apply {
            cues.forEachIndexed { index, cue ->
                put(JSONObject().apply {
                    put("index", index)
                    put("text", cue.text)
                })
            }
        }
        val input = "Translate each caption from ${sourceLanguage.languageTag} to ${targetLanguage.languageTag}. " +
            "Return one translated string for every input index, preserving order. " +
            "Return only the requested JSON object and do not add commentary.\n" +
            JSONObject().put("cues", cueArray).toString()
        val schema = JSONObject()
            .put("type", "object")
            .put("properties", JSONObject().put(
                "translations",
                JSONObject().put("type", "array").put("items", JSONObject().put("type", "string"))
            ))
            .put("required", JSONArray().put("translations"))
        return JSONObject()
            .put("model", model)
            .put("input", input)
            .put("response_format", JSONObject()
                .put("type", "text")
                .put("mime_type", "application/json")
                .put("schema", schema))
            .toString()
    }

    private fun readBounded(input: InputStream, maxBytes: Int): String {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var totalBytes = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                totalBytes += count
                if (totalBytes > maxBytes) {
                    throw GeminiCaptionTranslationException("AI translation response was too large", false)
                }
                output.write(buffer, 0, count)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 8_000
        const val DEFAULT_READ_TIMEOUT_MS = 15_000
        const val DEFAULT_MAX_RESPONSE_BYTES = 128 * 1024
        private val MODEL_PATTERN = Regex("[A-Za-z0-9._-]{1,64}")
    }
}
