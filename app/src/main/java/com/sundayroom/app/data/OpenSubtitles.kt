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
import java.util.LinkedHashMap
import java.util.Locale

data class SubtitleSearchQuery(
    val stableId: String,
    val kind: MediaKind,
    val title: String,
    val language: SubtitleLanguage,
    val year: Int? = null,
    val includeMachineTranslated: Boolean = false
) {
    init {
        require(stableId.isNotBlank()) { "stableId must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(stableId.length <= MAX_STABLE_ID_LENGTH) { "stableId is too long" }
        require(title.length <= MAX_TITLE_LENGTH) { "title is too long" }
        require(year == null || year in MIN_YEAR..MAX_YEAR) { "year is out of range" }
    }

    fun cacheKey(): String =
        "subtitles:v1:${kind.name.lowercase()}:$stableId:${language.languageTag}:${year ?: "unknown"}:$includeMachineTranslated"

    private companion object {
        const val MAX_STABLE_ID_LENGTH = 256
        const val MAX_TITLE_LENGTH = 256
        const val MIN_YEAR = 1
        const val MAX_YEAR = 9_999
    }
}

data class SubtitleCandidate(
    val fileId: Int,
    val language: SubtitleLanguage,
    val release: String? = null,
    val format: String? = null,
    val hearingImpaired: Boolean = false,
    val trustedSource: Boolean = false,
    val aiTranslated: Boolean = false,
    val machineTranslated: Boolean = false,
    val framesPerSecond: Double? = null
) {
    init {
        require(fileId > 0) { "fileId must be positive" }
        require((release?.length ?: 0) <= MAX_RELEASE_LENGTH) { "release is too long" }
        require((format?.length ?: 0) <= MAX_FORMAT_LENGTH) { "format is too long" }
        require(framesPerSecond == null || framesPerSecond in MIN_FPS..MAX_FPS) {
            "framesPerSecond is out of range"
        }
    }

    private companion object {
        const val MAX_RELEASE_LENGTH = 256
        const val MAX_FORMAT_LENGTH = 32
        const val MIN_FPS = 0.0
        const val MAX_FPS = 240.0
    }
}

data class SubtitleSearchResult(
    val candidates: List<SubtitleCandidate>,
    val attribution: String = "Subtitles provided by OpenSubtitles.com"
) {
    init {
        require(candidates.size <= MAX_CANDIDATES) { "too many subtitle candidates" }
        require(attribution.isNotBlank()) { "attribution must not be blank" }
    }

    private companion object {
        const val MAX_CANDIDATES = 50
    }
}

sealed class SubtitleLookup {
    data class Found(val result: SubtitleSearchResult) : SubtitleLookup()

    data object NotFound : SubtitleLookup()

    data class Unavailable(
        val reason: String,
        val retryable: Boolean
    ) : SubtitleLookup() {
        init {
            require(reason.isNotBlank()) { "reason must not be blank" }
        }
    }
}

interface SubtitleProvider {
    fun search(query: SubtitleSearchQuery): SubtitleLookup
}

data class SubtitleCacheEntry(
    val result: SubtitleSearchResult,
    val cachedAtMs: Long
) {
    init {
        require(cachedAtMs >= 0L) { "cachedAtMs must not be negative" }
    }
}

interface SubtitleCache {
    fun get(key: String): SubtitleCacheEntry?

    fun put(key: String, entry: SubtitleCacheEntry)
}

class BoundedSubtitleCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) : SubtitleCache {
    private val entries = LinkedHashMap<String, SubtitleCacheEntry>(maxEntries, LOAD_FACTOR, true)

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    @Synchronized
    override fun get(key: String): SubtitleCacheEntry? = entries[key]

    @Synchronized
    override fun put(key: String, entry: SubtitleCacheEntry) {
        require(key.isNotBlank()) { "cache key must not be blank" }
        entries[key] = entry
        while (entries.size > maxEntries) {
            entries.entries.iterator().apply { next(); remove() }
        }
    }

    @Synchronized
    fun size(): Int = entries.size

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 50
        const val LOAD_FACTOR = 0.75f
    }
}

class RepositorySubtitleCache(
    private val repository: LocalFirstRepository<String>,
    private val snapshot: LocalStateSnapshot,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) : SubtitleCache {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    override fun get(key: String): SubtitleCacheEntry? =
        repository.get(key)?.let(SubtitleCacheCodec::decode)

    override fun put(key: String, entry: SubtitleCacheEntry) {
        require(key.isNotBlank()) { "cache key must not be blank" }
        val encoded = runCatching { SubtitleCacheCodec.encode(entry) }.getOrNull() ?: return
        repository.put(key, encoded, entry.cachedAtMs)
        snapshot.snapshot()
            .filter { it.entityId != key && it.deletedAtMs == null }
            .sortedByDescending { it.changedAtMs }
            .drop(maxEntries - 1)
            .forEach { repository.delete(it.entityId, entry.cachedAtMs) }
    }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 50
    }
}

class CachedSubtitleProvider(
    private val upstream: SubtitleProvider,
    private val cache: SubtitleCache,
    private val maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    private val clock: () -> Long = System::currentTimeMillis
) : SubtitleProvider {
    init {
        require(maxAgeMs > 0L) { "maxAgeMs must be positive" }
    }

    override fun search(query: SubtitleSearchQuery): SubtitleLookup {
        val nowMs = clock().coerceAtLeast(0L)
        cache.get(query.cacheKey())?.let { entry ->
            if (nowMs >= entry.cachedAtMs && nowMs - entry.cachedAtMs <= maxAgeMs) {
                return SubtitleLookup.Found(entry.result)
            }
        }
        return when (val result = upstream.search(query)) {
            is SubtitleLookup.Found -> {
                cache.put(query.cacheKey(), SubtitleCacheEntry(result.result, nowMs))
                result
            }
            SubtitleLookup.NotFound -> SubtitleLookup.NotFound
            is SubtitleLookup.Unavailable -> result
        }
    }

    private companion object {
        const val DEFAULT_MAX_AGE_MS = 24L * 60L * 60L * 1_000L
    }
}

interface OpenSubtitlesApiTransport {
    fun search(query: SubtitleSearchQuery): String
}

class OpenSubtitlesProvider(
    private val transport: OpenSubtitlesApiTransport
) : SubtitleProvider {
    override fun search(query: SubtitleSearchQuery): SubtitleLookup = try {
        OpenSubtitlesParser.parse(query, transport.search(query))
    } catch (error: OpenSubtitlesTransportException) {
        SubtitleLookup.Unavailable(error.reason, error.retryable)
    } catch (_: Exception) {
        SubtitleLookup.Unavailable("subtitle response was invalid", retryable = false)
    }
}

object OpenSubtitlesParser {
    fun parse(query: SubtitleSearchQuery, response: String): SubtitleLookup {
        val data = JSONObject(response).optJSONArray("data") ?: return SubtitleLookup.NotFound
        val candidates = buildList {
            for (index in 0 until data.length()) {
                val candidate = parseCandidate(data.optJSONObject(index), query) ?: continue
                if (none { existing: SubtitleCandidate -> existing.fileId == candidate.fileId }) add(candidate)
                if (size == MAX_CANDIDATES) break
            }
        }
        return if (candidates.isEmpty()) {
            SubtitleLookup.NotFound
        } else {
            SubtitleLookup.Found(SubtitleSearchResult(candidates))
        }
    }

    private fun parseCandidate(item: JSONObject?, query: SubtitleSearchQuery): SubtitleCandidate? {
        val attributes = item?.optJSONObject("attributes") ?: return null
        val language = subtitleLanguageFromTag(attributes.optString("language")) ?: return null
        if (language != query.language) return null
        val machineTranslated = attributes.optBoolean("machine_translated", false)
        if (machineTranslated && !query.includeMachineTranslated) return null
        val fileId = firstFileId(attributes.optJSONArray("files")) ?: return null
        val fps = attributes.optDouble("fps", Double.NaN).takeIf { it.isFinite() }
        return SubtitleCandidate(
            fileId = fileId,
            language = language,
            release = attributes.optString("release").trim().ifBlank { null },
            format = attributes.optString("format").trim().ifBlank { null },
            hearingImpaired = attributes.optBoolean("hearing_impaired", false),
            trustedSource = attributes.optBoolean("from_trusted", false),
            aiTranslated = attributes.optBoolean("ai_translated", false),
            machineTranslated = machineTranslated,
            framesPerSecond = fps
        )
    }

    private fun firstFileId(files: JSONArray?): Int? {
        if (files == null) return null
        for (index in 0 until files.length()) {
            val fileId = files.optJSONObject(index)?.optInt("file_id", -1) ?: -1
            if (fileId > 0) return fileId
        }
        return null
    }

    private fun subtitleLanguageFromTag(value: String): SubtitleLanguage? = when (
        value.trim().lowercase(Locale.ROOT).substringBefore('-')
    ) {
        SubtitleLanguage.ENGLISH.languageTag -> SubtitleLanguage.ENGLISH
        SubtitleLanguage.SPANISH.languageTag -> SubtitleLanguage.SPANISH
        SubtitleLanguage.DUTCH.languageTag -> SubtitleLanguage.DUTCH
        else -> null
    }

    private const val MAX_CANDIDATES = 50
}

object SubtitleCacheCodec {
    fun encode(entry: SubtitleCacheEntry): String {
        require(entry.result.attribution.isSafeSubtitleCacheText()) {
            "subtitle attribution is not safe to persist"
        }
        val candidates = JSONArray().apply {
            entry.result.candidates.forEach { candidate ->
                require(candidate.release.orEmpty().isSafeSubtitleCacheText()) {
                    "subtitle release is not safe to persist"
                }
                require(candidate.format.orEmpty().isSafeSubtitleCacheText()) {
                    "subtitle format is not safe to persist"
                }
                put(JSONObject().apply {
                    put("fileId", candidate.fileId)
                    put("language", candidate.language.name)
                    put("release", candidate.release ?: JSONObject.NULL)
                    put("format", candidate.format ?: JSONObject.NULL)
                    put("hearingImpaired", candidate.hearingImpaired)
                    put("trustedSource", candidate.trustedSource)
                    put("aiTranslated", candidate.aiTranslated)
                    put("machineTranslated", candidate.machineTranslated)
                    put("framesPerSecond", candidate.framesPerSecond ?: JSONObject.NULL)
                })
            }
        }
        return JSONObject()
            .put("cachedAtMs", entry.cachedAtMs)
            .put("attribution", entry.result.attribution)
            .put("candidates", candidates)
            .toString()
    }

    fun decode(text: String): SubtitleCacheEntry? = runCatching {
        if (text.contains("://")) return null
        val root = JSONObject(text)
        val candidatesJson = root.optJSONArray("candidates") ?: return null
        val candidates = (0 until candidatesJson.length()).mapNotNull { index ->
            val item = candidatesJson.optJSONObject(index) ?: return@mapNotNull null
            val language = runCatching {
                SubtitleLanguage.valueOf(item.getString("language"))
            }.getOrNull() ?: return@mapNotNull null
            SubtitleCandidate(
                fileId = item.getInt("fileId"),
                language = language,
                release = item.optString("release").ifBlank { null },
                format = item.optString("format").ifBlank { null },
                hearingImpaired = item.optBoolean("hearingImpaired", false),
                trustedSource = item.optBoolean("trustedSource", false),
                aiTranslated = item.optBoolean("aiTranslated", false),
                machineTranslated = item.optBoolean("machineTranslated", false),
                framesPerSecond = item.optDouble("framesPerSecond", Double.NaN)
                    .takeIf { it.isFinite() }
            )
        }
        val result = SubtitleSearchResult(
            candidates = candidates,
            attribution = root.getString("attribution")
        ).takeIf { it.candidates.isNotEmpty() } ?: return null
        SubtitleCacheEntry(
            result = result,
            cachedAtMs = root.getLong("cachedAtMs")
        )
    }.getOrNull()

    private fun String.isSafeSubtitleCacheText(): Boolean =
        length <= 256 && !contains("://") && !contains('\r') && !contains('\n')
}

class OpenSubtitlesTransportException(
    val reason: String,
    val retryable: Boolean,
    cause: Throwable? = null
) : IOException(reason, cause)

class HttpOpenSubtitlesApiTransport(
    apiKey: CharArray,
    private val userAgent: String = "SundayRoom/0.1",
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
) : OpenSubtitlesApiTransport {
    private val key = apiKey.copyOf()

    fun clearApiKey() {
        key.fill('\u0000')
    }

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

    override fun search(query: SubtitleSearchQuery): String {
        val endpoint = URL(baseUrl.toString().trimEnd('/') + "/subtitles?" + queryParameters(query))
        var attempt = 1
        while (true) {
            try {
                return request(endpoint)
            } catch (error: OpenSubtitlesTransportException) {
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
                setRequestProperty("Api-Key", String(key))
                setRequestProperty("User-Agent", userAgent)
            }
        } catch (error: IOException) {
            throw OpenSubtitlesTransportException("subtitle connection could not be created", true, error)
        }
        return try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw OpenSubtitlesTransportException(
                    reason = when {
                        statusCode == 401 || statusCode == 403 -> "subtitle authorization was rejected"
                        statusCode == 408 || statusCode == 429 || statusCode >= 500 ->
                            "subtitle service is temporarily unavailable"
                        else -> "subtitle service returned HTTP $statusCode"
                    },
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            readBounded(connection.inputStream, maxResponseBytes)
        } catch (error: OpenSubtitlesTransportException) {
            throw error
        } catch (error: IOException) {
            throw OpenSubtitlesTransportException("subtitle request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    private fun queryParameters(query: SubtitleSearchQuery): String = buildList {
        add("languages=${encode(query.language.languageTag)}")
        add("query=${encode(query.title.trim().lowercase(Locale.ROOT))}")
        if (query.kind == MediaKind.MOVIE) add("type=movie")
        query.year?.let { add("year=$it") }
    }.joinToString("&")

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun readBounded(input: InputStream, maxBytes: Int): String {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (output.size() + read > maxBytes) {
                    throw OpenSubtitlesTransportException("subtitle response was too large", retryable = false)
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.opensubtitles.com/api/v1/"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        const val DEFAULT_READ_TIMEOUT_MS = 10_000
        const val DEFAULT_MAX_RESPONSE_BYTES = 512 * 1024
        const val DEFAULT_MAX_ATTEMPTS = 2
        const val MAX_ALLOWED_ATTEMPTS = 3
        const val DEFAULT_RETRY_DELAY_MS = 250L
        const val MAX_USER_AGENT_LENGTH = 128
    }
}
