package com.sundayroom.app.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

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
