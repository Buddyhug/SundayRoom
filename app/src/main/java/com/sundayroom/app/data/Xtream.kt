package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class XtreamSession(
    val serverUrl: String,
    val username: String,
    val channels: List<PlaylistChannel>,
    val connectionStatus: XtreamConnectionStatus = XtreamConnectionStatus.UNKNOWN
)

data class XtreamConnectionStatus(
    val activeConnections: Int?,
    val maxConnections: Int?
) {
    val hasKnownLimit: Boolean
        get() = maxConnections != null && maxConnections > 0 && activeConnections != null

    val atCapacity: Boolean
        get() = hasKnownLimit && activeConnections!! >= maxConnections!!

    companion object {
        val UNKNOWN = XtreamConnectionStatus(null, null)
    }
}

enum class XtreamConnectionDecision {
    ALLOW,
    SKIP_BUSY,
    ASK_TO_INTERRUPT
}

object XtreamConnectionPolicy {
    fun decide(
        status: XtreamConnectionStatus,
        sameStream: Boolean,
        currentAppOwnsStream: Boolean
    ): XtreamConnectionDecision = when {
        sameStream || !status.atCapacity -> XtreamConnectionDecision.ALLOW
        currentAppOwnsStream -> XtreamConnectionDecision.ASK_TO_INTERRUPT
        else -> XtreamConnectionDecision.SKIP_BUSY
    }
}

data class XtreamLibrary(
    val movies: List<MediaCard>,
    val series: List<MediaCard>
)

object XtreamParser {
    fun parseConnectionStatus(json: String): XtreamConnectionStatus {
        val userInfo = runCatching { JSONObject(json).optJSONObject("user_info") }.getOrNull()
            ?: return XtreamConnectionStatus.UNKNOWN
        return XtreamConnectionStatus(
            activeConnections = optionalInt(userInfo, "active_cons"),
            maxConnections = optionalInt(userInfo, "max_connections")
        )
    }

    fun parseLiveStreams(json: String, serverUrl: String, username: String, password: String): List<PlaylistChannel> {
        val streams = JSONArray(json)
        return buildList {
            for (index in 0 until streams.length()) {
                val stream = streams.optJSONObject(index) ?: continue
                val streamId = stream.optString("stream_id").trim()
                if (streamId.isBlank()) continue
                val name = stream.optString("name").trim().ifBlank { "Live channel $streamId" }
                val category = stream.optString("category_name").trim().ifBlank { "Live TV" }
                val extension = stream.optString("container_extension")
                    .trim()
                    .trimStart('.')
                    .ifBlank { "m3u8" }
                val epgId = stream.optString("epg_channel_id").trim().ifBlank { streamId }
                add(
                    PlaylistChannel(
                        id = epgId,
                        name = name,
                        url = streamUrl(serverUrl, username, password, streamId, extension),
                        group = category,
                        logoUrl = stream.optString("stream_icon").trim().ifBlank { null },
                        providerStreamId = streamId,
                        providerExtension = extension,
                        providerKind = ProviderSourceKind.XTREAM,
                        language = PlaylistMetadataClassifier.language(name, category),
                        hasEnglishSubtitles = PlaylistMetadataClassifier.hasEnglishSubtitles(name, category),
                        isAdult = PlaylistMetadataClassifier.isAdult(name, category, streamId)
                    )
                )
            }
        }.distinctBy { it.url }
            .sortedWith(
                compareByDescending<PlaylistChannel> { it.name.contains("redzone", ignoreCase = true) }
                    .thenBy { it.name.lowercase() }
            )
            .take(M3uParser.DEFAULT_MAX_CHANNELS)
    }

    fun parseVodStreams(json: String, serverUrl: String, username: String, password: String): List<MediaCard> {
        val streams = JSONArray(json)
        return buildList {
            for (index in 0 until streams.length()) {
                val stream = streams.optJSONObject(index) ?: continue
                val streamId = stream.optString("stream_id").trim()
                if (streamId.isBlank()) continue
                val title = stream.optString("name").trim().ifBlank { "Movie $streamId" }
                val category = stream.optString("category_name").trim().ifBlank { "Provider movies" }
                val extension = stream.optString("container_extension")
                    .trim()
                    .trimStart('.')
                    .ifBlank { "mp4" }
                val plot = stream.optString("plot").trim()
                add(
                    MediaCard(
                        id = "xtream-movie-$streamId",
                        title = title,
                        kind = MediaKind.MOVIE,
                        subtitle = category,
                        description = plot.ifBlank { "Provider movie from $category." },
                        runtimeLabel = runtimeLabel(stream.optString("duration")),
                        playbackUrl = mediaUrl(serverUrl, username, password, "movie", streamId, extension),
                        providerStreamId = streamId,
                        providerExtension = extension,
                        logoUrl = stream.optString("stream_icon").trim().ifBlank { null },
                        backdropUrl = backdropUrl(stream.opt("backdrop_path"))
                    )
                )
            }
        }.distinctBy { it.id }
            .sortedBy { it.title.lowercase() }
    }

    fun moviePlaybackUrl(
        serverUrl: String,
        username: String,
        password: String,
        streamId: String,
        extension: String
    ): String = mediaUrl(
        XtreamServerAddress.normalize(serverUrl),
        username,
        password,
        "movie",
        streamId,
        extension
    )

    fun parseSeries(json: String): List<MediaCard> {
        val streams = JSONArray(json)
        return buildList {
            for (index in 0 until streams.length()) {
                val stream = streams.optJSONObject(index) ?: continue
                val seriesId = stream.optString("series_id").trim()
                if (seriesId.isBlank()) continue
                val title = stream.optString("name").trim().ifBlank { "Series $seriesId" }
                val category = stream.optString("category_name").trim().ifBlank { "Provider series" }
                val plot = stream.optString("plot").trim()
                add(
                    MediaCard(
                        id = "xtream-series-$seriesId",
                        title = title,
                        kind = MediaKind.SERIES,
                        subtitle = category,
                        description = plot.ifBlank { "Provider series from $category." },
                        runtimeLabel = "Provider series",
                        providerSeriesId = seriesId,
                        logoUrl = stream.optString("cover").trim().ifBlank { null },
                        backdropUrl = backdropUrl(stream.opt("backdrop_path"))
                    )
                )
            }
        }.distinctBy { it.id }
            .sortedBy { it.title.lowercase() }
    }

    fun parseSeriesEpisodes(
        json: String,
        serverUrl: String,
        username: String,
        password: String,
        seriesId: String
    ): List<MediaEpisode> {
        val root = JSONObject(json)
        val seasons = root.optJSONObject("episodes") ?: return emptyList()
        return buildList {
            val seasonKeys = seasons.keys().asSequence().toList().sortedWith(compareBy { it.toIntOrNull() ?: Int.MAX_VALUE })
            seasonKeys.forEach { seasonKey ->
                val episodes = seasons.optJSONArray(seasonKey) ?: return@forEach
                val seasonNumber = seasonKey.toIntOrNull() ?: 0
                for (index in 0 until episodes.length()) {
                    val episode = episodes.optJSONObject(index) ?: continue
                    val episodeId = episode.optString("id").trim().ifBlank { continue }
                    val extension = episode.optString("container_extension")
                        .trim()
                        .trimStart('.')
                        .ifBlank { "mp4" }
                    val info = episode.optJSONObject("info")
                    val title = episode.optString("title").trim().ifBlank { "Episode $episodeId" }
                    add(
                        MediaEpisode(
                            id = episodeId,
                            title = "S$seasonNumber E${episode.optString("episode_num").ifBlank { "?" }} · $title",
                            seasonNumber = seasonNumber,
                            episodeNumber = episode.optInt("episode_num", 0),
                            description = info?.optString("plot").orEmpty().trim(),
                            runtimeLabel = runtimeLabel(info?.optString("duration").orEmpty()),
                            playbackUrl = mediaUrl(serverUrl, username, password, "series", episodeId, extension),
                            logoUrl = info?.optString("movie_image")?.trim()?.ifBlank { null }
                        )
                    )
                }
            }
        }.sortedWith(compareBy<MediaEpisode> { it.seasonNumber }.thenBy { it.episodeNumber }.thenBy { it.title })
    }

    private fun streamUrl(serverUrl: String, username: String, password: String, streamId: String, extension: String): String =
        "$serverUrl/live/${encode(username)}/${encode(password)}/${encode(streamId)}.$extension"

    private fun mediaUrl(
        serverUrl: String,
        username: String,
        password: String,
        type: String,
        streamId: String,
        extension: String
    ): String = "$serverUrl/$type/${encode(username)}/${encode(password)}/${encode(streamId)}.$extension"

    private fun runtimeLabel(value: String): String = value.trim()
        .takeIf { it.isNotBlank() && it != "0" }
        ?: "Runtime unavailable"

    private fun backdropUrl(value: Any?): String? = when (value) {
        is JSONArray -> value.optString(0).trim().ifBlank { null }
        else -> value?.toString()?.trim()?.ifBlank { null }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
        .replace("+", "%20")

    private fun optionalInt(json: JSONObject, key: String): Int? {
        val value = json.opt(key) ?: return null
        return when (value) {
            is Number -> value.toInt()
            else -> value.toString().trim().toIntOrNull()
        }
    }
}

class XtreamClient {
    fun loadLiveChannels(server: String, username: String, password: String): XtreamSession {
        val normalizedServer = XtreamServerAddress.normalize(server)
        val accountJson = request(apiUrl(normalizedServer, username, password))
        val userInfo = runCatching { JSONObject(accountJson).optJSONObject("user_info") }
            .getOrElse { throw XtreamException("Provider returned an invalid login response") }
        if (userInfo != null && userInfo.optInt("auth", 1) == 0) {
            throw XtreamException("Xtream login was rejected")
        }
        val connectionStatus = XtreamParser.parseConnectionStatus(accountJson)

        val streamsJson = request(apiUrl(normalizedServer, username, password, "get_live_streams"))
        val channels = runCatching {
            XtreamParser.parseLiveStreams(streamsJson, normalizedServer, username, password)
        }.getOrElse { throw XtreamException("Provider returned an invalid live-channel response") }
        if (channels.isEmpty()) {
            throw XtreamException("Login succeeded, but no live channels were returned")
        }
        return XtreamSession(normalizedServer, username, channels, connectionStatus)
    }

    fun loadConnectionStatus(server: String, username: String, password: String): XtreamConnectionStatus {
        val normalizedServer = XtreamServerAddress.normalize(server)
        return XtreamParser.parseConnectionStatus(request(apiUrl(normalizedServer, username, password)))
    }

    fun loadLibrary(server: String, username: String, password: String): XtreamLibrary {
        val normalizedServer = XtreamServerAddress.normalize(server)
        val movies = runCatching {
            XtreamParser.parseVodStreams(
                request(apiUrl(normalizedServer, username, password, "get_vod_streams")),
                normalizedServer,
                username,
                password
            )
        }.getOrDefault(emptyList())
        val series = runCatching {
            XtreamParser.parseSeries(request(apiUrl(normalizedServer, username, password, "get_series")))
        }.getOrDefault(emptyList())
        if (movies.isEmpty() && series.isEmpty()) {
            throw XtreamException("Provider returned no movies or series")
        }
        return XtreamLibrary(movies = movies, series = series)
    }

    fun loadSeriesEpisodes(
        server: String,
        username: String,
        password: String,
        seriesId: String
    ): List<MediaEpisode> {
        val normalizedServer = XtreamServerAddress.normalize(server)
        return XtreamParser.parseSeriesEpisodes(
            request(apiUrl(normalizedServer, username, password, "get_series_info", mapOf("series_id" to seriesId))),
            normalizedServer,
            username,
            password,
            seriesId
        )
    }

    private fun request(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) throw XtreamException("Provider request failed")
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (error: XtreamException) {
            throw error
        } catch (_: IOException) {
            throw XtreamException("Could not connect to the Xtream provider")
        } finally {
            connection.disconnect()
        }
    }

    private fun apiUrl(
        server: String,
        username: String,
        password: String,
        action: String? = null,
        parameters: Map<String, String> = emptyMap()
    ): String = buildString {
        append(server)
        append("/player_api.php?username=")
        append(encodeQuery(username))
        append("&password=")
        append(encodeQuery(password))
        if (action != null) {
            append("&action=")
            append(action)
        }
        parameters.forEach { (key, value) ->
            append('&')
            append(key)
            append('=')
            append(encodeQuery(value))
        }
    }

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}

object XtreamServerAddress {
    fun normalize(server: String): String {
        var candidate = server.trim()
            .removePrefix("\uFEFF")
            .trim()
        if (candidate.startsWith("url:", ignoreCase = true)) {
            candidate = candidate.substringAfter(':').trim()
        }
        if (candidate.isBlank()) throw XtreamException("Enter the provider server address")
        if (candidate.equals("https://provider.example:8080", ignoreCase = true)) {
            throw XtreamException("Enter the provider server address")
        }
        if (!candidate.contains("://")) candidate = "http://$candidate"

        val uri = runCatching { URI(candidate) }.getOrElse {
            throw XtreamException("Server address doesn't look right")
        }
        val scheme = uri.scheme?.lowercase()
        val authority = uri.rawAuthority.orEmpty()
        if (scheme !in setOf("http", "https") || uri.host.isNullOrBlank() || authority.contains('@')) {
            throw XtreamException("Server address doesn't look right")
        }

        var path = uri.path.orEmpty().trimEnd('/')
        if (path.endsWith("/player_api.php", ignoreCase = true)) {
            path = path.removeSuffix("/player_api.php")
        } else if (path.endsWith("/panel_api.php", ignoreCase = true)) {
            path = path.removeSuffix("/panel_api.php")
        }
        return "$scheme://$authority$path"
    }
}

class XtreamException(message: String) : Exception(message)
