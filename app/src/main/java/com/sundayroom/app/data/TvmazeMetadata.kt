package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class TvmazeMetadataProvider(
    private val transport: TvmazeApiTransport
) : CatalogMetadataProvider {
    override fun lookup(query: MetadataQuery): MetadataLookup {
        if (query.kind != MediaKind.SERIES) return MetadataLookup.NotFound
        return try {
            TvmazeMetadataParser.parse(query, transport.search(query))
        } catch (error: TvmazeTransportException) {
            MetadataLookup.Unavailable(error.reason, error.retryable)
        } catch (_: Exception) {
            MetadataLookup.Unavailable("metadata response was invalid", retryable = false)
        }
    }
}

interface TvmazeApiTransport {
    fun search(query: MetadataQuery): String
}

object TvmazeMetadataParser {
    fun parse(query: MetadataQuery, response: String): MetadataLookup {
        if (query.kind != MediaKind.SERIES) return MetadataLookup.NotFound
        val results = JSONArray(response)
        val selected = selectResult(query, results) ?: return MetadataLookup.NotFound
        val show = selected.optJSONObject("show") ?: return MetadataLookup.NotFound
        val providerId = show.optInt("id", -1).takeIf { it > 0 }?.toString()
            ?: return MetadataLookup.NotFound
        val title = show.optString("name").trim().takeIf { it.isNotBlank() }
            ?: return MetadataLookup.NotFound
        val image = show.optJSONObject("image")
        return MetadataLookup.Found(
            CatalogMetadata(
                stableId = query.stableId,
                kind = MediaKind.SERIES,
                title = title,
                overview = stripMarkup(show.optString("summary")),
                releaseDate = show.optString("premiered").trim().ifBlank { null },
                genres = decodeGenres(show.optJSONArray("genres")),
                provider = "tvmaze",
                providerId = providerId,
                posterUrl = safeImageUrl(image?.optString("medium")),
                backdropUrl = safeImageUrl(image?.optString("original")),
                attribution = "Metadata provided by TVmaze"
            )
        )
    }

    private fun selectResult(query: MetadataQuery, results: JSONArray): JSONObject? {
        val expectedYear = query.year?.toString()
        val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
        return candidates.firstOrNull { candidate ->
            val show = candidate.optJSONObject("show") ?: return@firstOrNull false
            show.optString("name").trim().equals(query.title.trim(), ignoreCase = true) &&
                (expectedYear == null || show.optString("premiered").startsWith(expectedYear))
        } ?: candidates.firstOrNull { candidate ->
            candidate.optJSONObject("show")?.optString("name")?.trim()
                ?.equals(query.title.trim(), ignoreCase = true) == true
        } ?: candidates.firstOrNull()
    }

    private fun decodeGenres(array: JSONArray?): List<String> = if (array == null) {
        emptyList()
    } else {
        (0 until array.length()).mapNotNull { index ->
            array.optString(index).trim().takeIf { it.isNotBlank() && it.length <= MAX_GENRE_LENGTH }
        }.distinct().take(MAX_GENRES)
    }

    private fun safeImageUrl(value: String?): String? = value?.trim()?.takeIf {
        it.startsWith("https://") && it.length <= MAX_IMAGE_URL_LENGTH &&
            !it.contains('@') && !it.contains('?') && !it.contains('#')
    }

    private fun stripMarkup(value: String): String = value
        .replace(Regex("<[^>]*>"), " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_OVERVIEW_LENGTH)

    private const val MAX_OVERVIEW_LENGTH = 4_000
    private const val MAX_GENRES = 20
    private const val MAX_GENRE_LENGTH = 64
    private const val MAX_IMAGE_URL_LENGTH = 512
}

class TvmazeTransportException(
    val reason: String,
    val retryable: Boolean,
    cause: Throwable? = null
) : IOException(reason, cause)

class HttpTvmazeApiTransport(
    private val baseUrl: URL = URL(DEFAULT_BASE_URL),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    private val sleeper: (Long) -> Unit = Thread::sleep
) : TvmazeApiTransport {
    init {
        require(baseUrl.protocol.equals("https", ignoreCase = true)) {
            "TVmaze base URL must use HTTPS"
        }
        require(baseUrl.userInfo == null && baseUrl.query == null && baseUrl.ref == null) {
            "TVmaze base URL must not contain credentials or query data"
        }
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
        require(maxResponseBytes > 0) { "maxResponseBytes must be positive" }
        require(maxAttempts in 1..MAX_ALLOWED_ATTEMPTS) { "maxAttempts is out of range" }
        require(retryDelayMs >= 0L) { "retryDelayMs must not be negative" }
    }

    override fun search(query: MetadataQuery): String {
        if (query.kind != MediaKind.SERIES) return "[]"
        val endpoint = URL(
            baseUrl.toString().trimEnd('/') + "/search/shows?q=" + encode(query.title)
        )
        var attempt = 1
        while (true) {
            try {
                return request(endpoint)
            } catch (error: TvmazeTransportException) {
                if (!error.retryable || attempt >= maxAttempts) throw error
                sleeper(retryDelayMs * attempt)
                attempt += 1
            }
        }
    }

    private fun request(endpoint: URL): String {
        val connection = try {
            connectionFactory(endpoint).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SundayRoom/0.1")
            }
        } catch (error: IOException) {
            throw TvmazeTransportException("metadata connection could not be created", true, error)
        }
        return try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw TvmazeTransportException(
                    reason = when {
                        statusCode == 408 || statusCode == 429 || statusCode >= 500 ->
                            "metadata service is temporarily unavailable"
                        else -> "metadata service returned HTTP $statusCode"
                    },
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            readBounded(connection.inputStream, maxResponseBytes)
        } catch (error: TvmazeTransportException) {
            throw error
        } catch (error: IOException) {
            throw TvmazeTransportException("metadata request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun readBounded(input: InputStream, maxBytes: Int): String {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (output.size() + read > maxBytes) {
                    throw TvmazeTransportException("metadata response was too large", retryable = false)
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.tvmaze.com/"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        const val DEFAULT_READ_TIMEOUT_MS = 10_000
        const val DEFAULT_MAX_RESPONSE_BYTES = 512 * 1024
        const val DEFAULT_MAX_ATTEMPTS = 2
        const val MAX_ALLOWED_ATTEMPTS = 3
        const val DEFAULT_RETRY_DELAY_MS = 250L
    }
}
