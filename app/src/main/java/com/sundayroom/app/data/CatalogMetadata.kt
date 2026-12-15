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

data class MetadataQuery(
    val stableId: String,
    val kind: MediaKind,
    val title: String,
    val year: Int? = null
) {
    init {
        require(stableId.isNotBlank()) { "stableId must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(stableId.length <= MAX_STABLE_ID_LENGTH) { "stableId is too long" }
        require(title.length <= MAX_TITLE_LENGTH) { "title is too long" }
        require(year == null || year in MIN_YEAR..MAX_YEAR) { "year is out of range" }
    }

    fun cacheKey(): String = "metadata:v1:${kind.name.lowercase()}:$stableId"

    private companion object {
        const val MAX_STABLE_ID_LENGTH = 256
        const val MAX_TITLE_LENGTH = 256
        const val MIN_YEAR = 1
        const val MAX_YEAR = 9_999
    }
}

data class CatalogMetadata(
    val stableId: String,
    val kind: MediaKind,
    val title: String,
    val originalTitle: String? = null,
    val overview: String = "",
    val releaseDate: String? = null,
    val genres: List<String> = emptyList(),
    val provider: String,
    val providerId: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val attribution: String
) {
    init {
        require(stableId.isNotBlank()) { "stableId must not be blank" }
        require(title.isNotBlank()) { "title must not be blank" }
        require(provider.isNotBlank()) { "provider must not be blank" }
        require(providerId.isNotBlank()) { "providerId must not be blank" }
        require(attribution.isNotBlank()) { "attribution must not be blank" }
        require(title.length <= MAX_TITLE_LENGTH) { "title is too long" }
        require((originalTitle?.length ?: 0) <= MAX_TITLE_LENGTH) { "originalTitle is too long" }
        require(overview.length <= MAX_OVERVIEW_LENGTH) { "overview is too long" }
        require(genres.size <= MAX_GENRES) { "too many genres" }
        require(genres.all { it.isNotBlank() && it.length <= MAX_GENRE_LENGTH }) {
            "genre labels are invalid"
        }
        require(posterUrl.isSafeMetadataUrl()) { "posterUrl must be an HTTPS metadata URL" }
        require(backdropUrl.isSafeMetadataUrl()) { "backdropUrl must be an HTTPS metadata URL" }
    }

    private fun String?.isSafeMetadataUrl(): Boolean = this == null || (
        startsWith("https://") &&
            length <= MAX_IMAGE_URL_LENGTH &&
            !contains('@') &&
            !contains('?') &&
            !contains('#')
        )

    private companion object {
        const val MAX_TITLE_LENGTH = 256
        const val MAX_OVERVIEW_LENGTH = 4_000
        const val MAX_GENRES = 20
        const val MAX_GENRE_LENGTH = 64
        const val MAX_IMAGE_URL_LENGTH = 512
    }
}

fun catalogSubtitleWithMetadata(baseSubtitle: String, metadata: CatalogMetadata): String {
    val metadataLabel = listOfNotNull(
        metadata.releaseDate?.take(4),
        metadata.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")
    ).joinToString("  ·  ")
    if (metadataLabel.isBlank()) return baseSubtitle

    val suffix = "  ·  $metadataLabel"
    var cleanSubtitle = baseSubtitle
    while (cleanSubtitle.endsWith(suffix)) {
        cleanSubtitle = cleanSubtitle.removeSuffix(suffix)
    }
    return listOf(cleanSubtitle, metadataLabel)
        .filter(String::isNotBlank)
        .joinToString("  ·  ")
}

sealed class MetadataLookup {
    data class Found(val metadata: CatalogMetadata) : MetadataLookup()

    data object NotFound : MetadataLookup()

    data class Unavailable(
        val reason: String,
        val retryable: Boolean
    ) : MetadataLookup() {
        init {
            require(reason.isNotBlank()) { "reason must not be blank" }
        }
    }
}

interface CatalogMetadataProvider {
    fun lookup(query: MetadataQuery): MetadataLookup
}

data class MetadataCacheEntry(
    val metadata: CatalogMetadata,
    val cachedAtMs: Long
) {
    init {
        require(cachedAtMs >= 0L) { "cachedAtMs must not be negative" }
    }
}

interface MetadataCache {
    fun get(key: String): MetadataCacheEntry?

    fun put(key: String, entry: MetadataCacheEntry)
}

class BoundedMetadataCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) : MetadataCache {
    private val entries = LinkedHashMap<String, MetadataCacheEntry>(maxEntries, LOAD_FACTOR, true)

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    @Synchronized
    override fun get(key: String): MetadataCacheEntry? = entries[key]

    @Synchronized
    override fun put(key: String, entry: MetadataCacheEntry) {
        require(key.isNotBlank()) { "cache key must not be blank" }
        entries[key] = entry
        while (entries.size > maxEntries) {
            entries.entries.iterator().apply { next(); remove() }
        }
    }

    @Synchronized
    fun size(): Int = entries.size

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 100
        const val LOAD_FACTOR = 0.75f
    }
}

class RepositoryMetadataCache(
    private val repository: LocalFirstRepository<String>,
    private val snapshot: LocalStateSnapshot,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) : MetadataCache {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    override fun get(key: String): MetadataCacheEntry? = repository.get(key)?.let(MetadataCacheCodec::decode)

    override fun put(key: String, entry: MetadataCacheEntry) {
        require(key.isNotBlank()) { "cache key must not be blank" }
        repository.put(key, MetadataCacheCodec.encode(entry), entry.cachedAtMs)
        snapshot.snapshot()
            .filter { it.entityId != key && it.deletedAtMs == null }
            .sortedByDescending { it.changedAtMs }
            .drop(maxEntries - 1)
            .forEach { repository.delete(it.entityId, entry.cachedAtMs) }
    }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 100
    }
}

class CachedCatalogMetadataProvider(
    private val upstream: CatalogMetadataProvider,
    private val cache: MetadataCache,
    private val maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    private val clock: () -> Long = System::currentTimeMillis
) : CatalogMetadataProvider {
    init {
        require(maxAgeMs > 0L) { "maxAgeMs must be positive" }
    }

    override fun lookup(query: MetadataQuery): MetadataLookup {
        val nowMs = clock().coerceAtLeast(0L)
        cache.get(query.cacheKey())?.let { entry ->
            if (nowMs >= entry.cachedAtMs && nowMs - entry.cachedAtMs <= maxAgeMs) {
                return MetadataLookup.Found(entry.metadata)
            }
        }
        return when (val result = upstream.lookup(query)) {
            is MetadataLookup.Found -> {
                cache.put(query.cacheKey(), MetadataCacheEntry(result.metadata, nowMs))
                result
            }
            MetadataLookup.NotFound -> MetadataLookup.NotFound
            is MetadataLookup.Unavailable -> result
        }
    }

    private companion object {
        const val DEFAULT_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1_000L
    }
}

interface TmdbApiTransport {
    fun search(query: MetadataQuery): String
}

class TmdbMetadataProvider(
    private val transport: TmdbApiTransport
) : CatalogMetadataProvider {
    override fun lookup(query: MetadataQuery): MetadataLookup = try {
        TmdbMetadataParser.parse(query, transport.search(query))
    } catch (error: TmdbTransportException) {
        MetadataLookup.Unavailable(error.reason, error.retryable)
    } catch (_: Exception) {
        MetadataLookup.Unavailable("metadata response was invalid", retryable = false)
    }
}

object TmdbMetadataParser {
    fun parse(query: MetadataQuery, response: String): MetadataLookup {
        val results = JSONObject(response).optJSONArray("results") ?: return MetadataLookup.NotFound
        val selected = selectResult(query, results) ?: return MetadataLookup.NotFound
        val providerId = selected.optInt("id", -1).takeIf { it > 0 }?.toString()
            ?: return MetadataLookup.NotFound
        val title = selected.optString(titleKey(query.kind)).trim().takeIf { it.isNotBlank() }
            ?: return MetadataLookup.NotFound
        val originalTitle = selected.optString(originalTitleKey(query.kind)).trim().ifBlank { null }
        val genres = decodeGenres(selected.optJSONArray("genres"))
        return MetadataLookup.Found(
            CatalogMetadata(
                stableId = query.stableId,
                kind = query.kind,
                title = title,
                originalTitle = originalTitle,
                overview = selected.optString("overview").trim().take(MAX_OVERVIEW_LENGTH),
                releaseDate = selected.optString(releaseDateKey(query.kind)).trim().ifBlank { null },
                genres = genres,
                provider = "tmdb",
                providerId = providerId,
                posterUrl = imageUrl(selected.optString("poster_path"), POSTER_SIZE),
                backdropUrl = imageUrl(selected.optString("backdrop_path"), BACKDROP_SIZE),
                attribution = "Metadata provided by TMDB"
            )
        )
    }

    private fun selectResult(query: MetadataQuery, results: JSONArray): JSONObject? {
        val expectedYear = query.year?.toString()
        val titleKey = titleKey(query.kind)
        val dateKey = releaseDateKey(query.kind)
        val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
        return candidates.firstOrNull { candidate ->
            candidate.optString(titleKey).trim().equals(query.title.trim(), ignoreCase = true) &&
                (expectedYear == null || candidate.optString(dateKey).startsWith(expectedYear))
        } ?: candidates.firstOrNull { candidate ->
            candidate.optString(titleKey).trim().equals(query.title.trim(), ignoreCase = true)
        } ?: candidates.firstOrNull()
    }

    private fun decodeGenres(array: JSONArray?): List<String> = if (array == null) {
        emptyList()
    } else {
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.optString("name")?.trim()
                ?.takeIf { it.isNotBlank() && it.length <= MAX_GENRE_LENGTH }
        }.distinct().take(MAX_GENRES)
    }

    private fun imageUrl(path: String, size: String): String? {
        val safePath = path.trim().takeIf { it.startsWith('/') && it.length <= 256 } ?: return null
        return "https://image.tmdb.org/t/p/$size$safePath"
    }

    private fun titleKey(kind: MediaKind): String = if (kind == MediaKind.MOVIE) "title" else "name"

    private fun originalTitleKey(kind: MediaKind): String =
        if (kind == MediaKind.MOVIE) "original_title" else "original_name"

    private fun releaseDateKey(kind: MediaKind): String =
        if (kind == MediaKind.MOVIE) "release_date" else "first_air_date"

    private const val MAX_OVERVIEW_LENGTH = 4_000
    private const val MAX_GENRES = 20
    private const val MAX_GENRE_LENGTH = 64
    private const val POSTER_SIZE = "w500"
    private const val BACKDROP_SIZE = "w780"
}

class TmdbTransportException(
    val reason: String,
    val retryable: Boolean,
    cause: Throwable? = null
) : IOException(reason, cause)

class HttpTmdbApiTransport(
    apiToken: CharArray,
    private val baseUrl: URL = URL(DEFAULT_BASE_URL),
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleeper: (Long) -> Unit = Thread::sleep,
    private val minimumRequestIntervalMs: Long = DEFAULT_MINIMUM_REQUEST_INTERVAL_MS
) : TmdbApiTransport {
    private val token = apiToken.copyOf()
    private var nextRequestAtMs = 0L

    init {
        require(token.isNotEmpty()) { "TMDB API token must not be empty" }
        require(baseUrl.protocol.equals("https", ignoreCase = true)) {
            "TMDB base URL must use HTTPS"
        }
        require(baseUrl.userInfo == null && baseUrl.query == null && baseUrl.ref == null) {
            "TMDB base URL must not contain credentials or query data"
        }
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
        require(maxResponseBytes > 0) { "maxResponseBytes must be positive" }
        require(minimumRequestIntervalMs >= 0L) { "minimumRequestIntervalMs must not be negative" }
    }

    @Synchronized
    override fun search(query: MetadataQuery): String {
        waitForRateLimit()
        val mediaPath = if (query.kind == MediaKind.MOVIE) "movie" else "tv"
        val endpoint = URL(
            baseUrl.toString().trimEnd('/') + "/search/$mediaPath" +
                "?query=${encode(query.title)}&include_adult=false&language=en-US" +
                query.yearParameter()
        )
        val connection = try {
            connectionFactory(endpoint).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${String(token)}")
            }
        } catch (error: IOException) {
            throw TmdbTransportException("metadata connection could not be created", true, error)
        }
        return try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw TmdbTransportException(
                    reason = when {
                        statusCode == 401 || statusCode == 403 -> "metadata authorization was rejected"
                        statusCode == 408 || statusCode == 429 || statusCode >= 500 -> "metadata service is temporarily unavailable"
                        else -> "metadata service returned HTTP $statusCode"
                    },
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            readBounded(connection.inputStream, maxResponseBytes)
        } catch (error: TmdbTransportException) {
            throw error
        } catch (error: IOException) {
            throw TmdbTransportException("metadata request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    private fun waitForRateLimit() {
        val nowMs = clock()
        val waitMs = (nextRequestAtMs - nowMs).coerceAtLeast(0L)
        if (waitMs > 0L) sleeper(waitMs)
        nextRequestAtMs = (clock() + minimumRequestIntervalMs).coerceAtLeast(nextRequestAtMs)
    }

    private fun MetadataQuery.yearParameter(): String = year?.let {
        "&${if (kind == MediaKind.MOVIE) "primary_release_year" else "first_air_date_year"}=$it"
    }.orEmpty()

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun readBounded(input: InputStream, maxBytes: Int): String {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (output.size() + read > maxBytes) {
                    throw TmdbTransportException("metadata response was too large", retryable = false)
                }
                output.write(buffer, 0, read)
            }
            return output.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.themoviedb.org/3/"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 5_000
        const val DEFAULT_READ_TIMEOUT_MS = 10_000
        const val DEFAULT_MAX_RESPONSE_BYTES = 512 * 1024
        const val DEFAULT_MINIMUM_REQUEST_INTERVAL_MS = 250L
    }
}

object MetadataCacheCodec {
    fun encode(entry: MetadataCacheEntry): String = JSONObject()
        .put("cachedAtMs", entry.cachedAtMs)
        .put("metadata", JSONObject().apply {
            put("stableId", entry.metadata.stableId)
            put("kind", entry.metadata.kind.name)
            put("title", entry.metadata.title)
            put("originalTitle", entry.metadata.originalTitle ?: JSONObject.NULL)
            put("overview", entry.metadata.overview)
            put("releaseDate", entry.metadata.releaseDate ?: JSONObject.NULL)
            put("genres", JSONArray(entry.metadata.genres))
            put("provider", entry.metadata.provider)
            put("providerId", entry.metadata.providerId)
            put("posterUrl", entry.metadata.posterUrl ?: JSONObject.NULL)
            put("backdropUrl", entry.metadata.backdropUrl ?: JSONObject.NULL)
            put("attribution", entry.metadata.attribution)
        })
        .toString()

    fun decode(text: String): MetadataCacheEntry? = runCatching {
        val root = JSONObject(text)
        val metadata = root.getJSONObject("metadata")
        val kind = MediaKind.valueOf(metadata.getString("kind"))
        val genres = metadata.optJSONArray("genres")?.let { array ->
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
        }.orEmpty()
        MetadataCacheEntry(
            cachedAtMs = root.getLong("cachedAtMs"),
            metadata = CatalogMetadata(
                stableId = metadata.getString("stableId"),
                kind = kind,
                title = metadata.getString("title"),
                originalTitle = metadata.optString("originalTitle").ifBlank { null },
                overview = metadata.optString("overview"),
                releaseDate = metadata.optString("releaseDate").ifBlank { null },
                genres = genres,
                provider = metadata.getString("provider"),
                providerId = metadata.getString("providerId"),
                posterUrl = metadata.optString("posterUrl").ifBlank { null },
                backdropUrl = metadata.optString("backdropUrl").ifBlank { null },
                attribution = metadata.getString("attribution")
            )
        )
    }.getOrNull()
}
