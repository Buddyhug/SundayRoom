package com.sundayroom.app.data

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class SubtitleConsent(
    val allowOpenSubtitles: Boolean = false,
    val allowAiTranslation: Boolean = false,
    val allowRemoteAi: Boolean = false
)

sealed class SubtitleDownloadOutcome {
    data class Parsed(val result: SubtitleFileParseOutcome.Parsed) : SubtitleDownloadOutcome()

    data class Rejected(val reason: String) : SubtitleDownloadOutcome()

    data class Unavailable(
        val reason: String,
        val retryable: Boolean
    ) : SubtitleDownloadOutcome()
}

data class SubtitleDownloadRequest(
    val candidate: SubtitleCandidate,
    val temporaryUrl: URL,
    val format: SubtitleFileFormat? = null
)

interface OpenSubtitlesDownloadLinkTransport {
    fun requestTemporaryUrl(candidate: SubtitleCandidate, format: SubtitleFileFormat? = null): URL
}

class HttpOpenSubtitlesDownloadLinkTransport(
    apiKey: CharArray,
    private val userAgent: String = "SundayRoom/0.1",
    private val baseUrl: URL = URL(DEFAULT_BASE_URL),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
    private val allowedHost: (String) -> Boolean = { host ->
        host == "opensubtitles.com" || host.endsWith(".opensubtitles.com")
    },
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    private val sleeper: (Long) -> Unit = Thread::sleep
) : OpenSubtitlesDownloadLinkTransport {
    private val key = apiKey.copyOf()

    init {
        require(key.isNotEmpty()) { "OpenSubtitles API key must not be empty" }
        require(userAgent.isNotBlank() && userAgent.length <= MAX_USER_AGENT_LENGTH) {
            "userAgent is invalid"
        }
        require(!userAgent.contains('\r') && !userAgent.contains('\n')) {
            "userAgent must not contain line breaks"
        }
        require(baseUrl.protocol.equals("https", ignoreCase = true)) {
            "OpenSubtitles base URL must use HTTPS"
        }
        require(baseUrl.userInfo == null && baseUrl.query == null && baseUrl.ref == null) {
            "OpenSubtitles base URL must not contain credentials or query data"
        }
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
        require(maxResponseBytes > 0) { "maxResponseBytes must be positive" }
        require(maxAttempts in 1..MAX_ALLOWED_ATTEMPTS) { "maxAttempts is out of range" }
        require(retryDelayMs >= 0L) { "retryDelayMs must not be negative" }
    }

    fun clearApiKey() {
        key.fill('\u0000')
    }

    override fun requestTemporaryUrl(candidate: SubtitleCandidate, format: SubtitleFileFormat?): URL {
        var attempt = 1
        while (true) {
            try {
                return request(candidate, format)
            } catch (error: SubtitleDownloadTransportException) {
                if (!error.retryable || attempt >= maxAttempts) throw error
                sleeper(retryDelayMs * attempt)
                attempt += 1
            }
        }
    }

    private fun request(candidate: SubtitleCandidate, format: SubtitleFileFormat?): URL {
        val endpoint = URL(baseUrl.toString().trimEnd('/') + "/download")
        val body = JSONObject().apply {
            put("file_id", candidate.fileId)
            format?.let { put("sub_format", it.name.lowercase()) }
        }.toString().toByteArray(StandardCharsets.UTF_8)
        val connection = try {
            connectionFactory(endpoint).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Api-Key", String(key))
                setRequestProperty("User-Agent", userAgent)
            }
        } catch (error: IOException) {
            throw SubtitleDownloadTransportException("subtitle download link request failed", true, error)
        }
        return try {
            connection.outputStream.use { output -> output.write(body) }
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw SubtitleDownloadTransportException(
                    reason = when {
                        statusCode == 401 || statusCode == 403 -> "subtitle authorization was rejected"
                        statusCode == 408 || statusCode == 429 || statusCode >= 500 ->
                            "subtitle service is temporarily unavailable"
                        else -> "subtitle download link request failed"
                    },
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            parseTemporaryUrl(readBounded(connection.inputStream, maxResponseBytes))
        } catch (error: SubtitleDownloadTransportException) {
            throw error
        } catch (error: IOException) {
            throw SubtitleDownloadTransportException("subtitle download link request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseTemporaryUrl(response: String): URL {
        val rawUrl = JSONObject(response).optString("link").trim()
        val temporaryUrl = runCatching { URL(rawUrl) }.getOrNull()
            ?: throw SubtitleDownloadTransportException("subtitle download link was invalid", false)
        require(temporaryUrl.protocol.equals("https", ignoreCase = true)) {
            "subtitle download link must use HTTPS"
        }
        require(temporaryUrl.userInfo == null && temporaryUrl.ref == null) {
            "subtitle download link must not contain credentials or fragments"
        }
        require(temporaryUrl.host.isNotBlank() && allowedHost(temporaryUrl.host.lowercase())) {
            "subtitle download link host is not allowed"
        }
        return temporaryUrl
    }

    private fun readBounded(input: InputStream, maxBytes: Int): String {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (output.size() + read > maxBytes) {
                    throw SubtitleDownloadTransportException("subtitle response was too large", false)
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.opensubtitles.com/api/v1"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        const val DEFAULT_READ_TIMEOUT_MS = 10_000
        const val DEFAULT_RESPONSE_BYTES = 64 * 1024
        const val DEFAULT_MAX_RESPONSE_BYTES = DEFAULT_RESPONSE_BYTES
        const val DEFAULT_MAX_ATTEMPTS = 2
        const val MAX_ALLOWED_ATTEMPTS = 3
        const val DEFAULT_RETRY_DELAY_MS = 250L
        const val MAX_USER_AGENT_LENGTH = 128
    }
}

class OpenSubtitlesCandidateDownloadService(
    private val linkTransport: OpenSubtitlesDownloadLinkTransport,
    private val fileTransport: SubtitleFileDownloadTransport,
    private val consent: () -> SubtitleConsent
) {
    fun download(candidate: SubtitleCandidate, format: SubtitleFileFormat? = null): SubtitleDownloadOutcome {
        if (!consent().allowOpenSubtitles) {
            return SubtitleDownloadOutcome.Unavailable("subtitle provider is disabled", retryable = false)
        }
        return try {
            val temporaryUrl = linkTransport.requestTemporaryUrl(candidate, format)
            OpenSubtitlesFileService(fileTransport, consent).download(
                SubtitleDownloadRequest(candidate, temporaryUrl, format)
            )
        } catch (error: SubtitleDownloadTransportException) {
            SubtitleDownloadOutcome.Unavailable(error.reason, error.retryable)
        } catch (_: IllegalArgumentException) {
            SubtitleDownloadOutcome.Unavailable("subtitle download link was invalid", retryable = false)
        }
    }
}

class ConsentAwareSubtitleProvider(
    private val upstream: SubtitleProvider,
    private val consent: () -> SubtitleConsent
) : SubtitleProvider {
    override fun search(query: SubtitleSearchQuery): SubtitleLookup {
        if (!consent().allowOpenSubtitles) {
            return SubtitleLookup.Unavailable("subtitle provider is disabled", retryable = false)
        }
        return upstream.search(query)
    }
}

interface SubtitleFileDownloadTransport {
    fun download(temporaryUrl: URL): ByteArray
}

class OpenSubtitlesFileService(
    private val transport: SubtitleFileDownloadTransport,
    private val consent: () -> SubtitleConsent
) {
    fun download(request: SubtitleDownloadRequest): SubtitleDownloadOutcome {
        if (!consent().allowOpenSubtitles) {
            return SubtitleDownloadOutcome.Unavailable("subtitle provider is disabled", retryable = false)
        }
        return try {
            when (val parsed = SubtitleFileParser.parse(
                fileId = request.candidate.fileId.toLong(),
                bytes = transport.download(request.temporaryUrl),
                requestedFormat = request.format
            )) {
                is SubtitleFileParseOutcome.Parsed -> SubtitleDownloadOutcome.Parsed(parsed)
                is SubtitleFileParseOutcome.Rejected -> SubtitleDownloadOutcome.Rejected(parsed.reason)
            }
        } catch (error: SubtitleDownloadTransportException) {
            SubtitleDownloadOutcome.Unavailable(error.reason, error.retryable)
        }
    }
}

class SubtitleDownloadTransportException(
    val reason: String,
    val retryable: Boolean,
    cause: Throwable? = null
) : IOException(reason, cause)

class HttpSubtitleFileDownloadTransport(
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxResponseBytes: Int = SubtitleFileParser.maxBytes,
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
    private val allowedHost: (String) -> Boolean = { host ->
        host == "opensubtitles.com" || host.endsWith(".opensubtitles.com")
    },
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    private val sleeper: (Long) -> Unit = Thread::sleep
) : SubtitleFileDownloadTransport {
    init {
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
        require(maxResponseBytes in 1..SubtitleFileParser.maxBytes) { "maxResponseBytes is out of range" }
        require(maxAttempts in 1..MAX_ALLOWED_ATTEMPTS) { "maxAttempts is out of range" }
        require(retryDelayMs >= 0L) { "retryDelayMs must not be negative" }
    }

    override fun download(temporaryUrl: URL): ByteArray {
        validateUrl(temporaryUrl)
        var attempt = 1
        while (true) {
            try {
                return request(temporaryUrl)
            } catch (error: SubtitleDownloadTransportException) {
                if (!error.retryable || attempt >= maxAttempts) throw error
                sleeper(retryDelayMs * attempt)
                attempt += 1
            }
        }
    }

    private fun validateUrl(url: URL) {
        require(url.protocol.equals("https", ignoreCase = true)) {
            "subtitle download URL must use HTTPS"
        }
        require(url.userInfo == null && url.ref == null) {
            "subtitle download URL must not contain credentials or fragments"
        }
        require(url.host.isNotBlank() && allowedHost(url.host.lowercase())) {
            "subtitle download host is not allowed"
        }
    }

    private fun request(endpoint: URL): ByteArray {
        val connection = try {
            connectionFactory(endpoint).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "text/plain, text/vtt, application/x-subrip")
                setRequestProperty("User-Agent", "SundayRoom/0.1")
            }
        } catch (error: IOException) {
            throw SubtitleDownloadTransportException("subtitle download connection failed", true, error)
        }
        return try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw SubtitleDownloadTransportException(
                    reason = when {
                        statusCode == 401 || statusCode == 403 -> "subtitle download authorization was rejected"
                        statusCode == 408 || statusCode == 429 || statusCode >= 500 ->
                            "subtitle download service is temporarily unavailable"
                        else -> "subtitle download service returned HTTP $statusCode"
                    },
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            readBounded(connection.inputStream, maxResponseBytes)
        } catch (error: SubtitleDownloadTransportException) {
            throw error
        } catch (error: IOException) {
            throw SubtitleDownloadTransportException("subtitle download failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (output.size() + read > maxBytes) {
                    throw SubtitleDownloadTransportException("subtitle download was too large", retryable = false)
                }
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }

    private companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        const val DEFAULT_READ_TIMEOUT_MS = 10_000
        const val DEFAULT_MAX_ATTEMPTS = 2
        const val MAX_ALLOWED_ATTEMPTS = 3
        const val DEFAULT_RETRY_DELAY_MS = 250L
    }
}
