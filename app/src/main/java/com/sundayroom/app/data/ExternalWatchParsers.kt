package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

typealias ExternalWatchContentResolver = (
    provider: ExternalWatchProvider,
    kind: ExternalWatchKind,
    externalId: String
) -> StableContentId?

data class ExternalWatchParseResult(
    val items: List<ExternalWatchItem>,
    val skippedRows: Int
)

class TraktWatchHistoryParser(
    private val resolver: ExternalWatchContentResolver,
    private val timestampParser: (String?) -> Long? = ExternalWatchTimestamp::parse
) {
    fun parse(
        profileId: String,
        response: String,
        fallbackChangedAtMs: Long = 0L
    ): ExternalWatchParseResult = ExternalWatchJsonParser.parseRows(response) { row ->
        val item = row.optJSONObject("movie") ?: row.optJSONObject("episode") ?: return@parseRows null
        val kind = if (row.has("movie")) ExternalWatchKind.MOVIE else ExternalWatchKind.EPISODE
        val externalId = ExternalWatchJsonParser.preferredId(
            item.optJSONObject("ids"),
            "trakt",
            "tmdb",
            "imdb",
            "tvdb",
            "slug"
        ) ?: return@parseRows null
        val contentId = resolver(ExternalWatchProvider.TRAKT, kind, externalId)
            ?: return@parseRows null
        val durationMs = ExternalWatchJsonParser.runtimeMs(item)
        val watched = ExternalWatchJsonParser.isWatched(row)
        ExternalWatchItem(
            profileId = profileId,
            contentId = contentId,
            provider = ExternalWatchProvider.TRAKT,
            externalId = externalId,
            kind = kind,
            watched = watched,
            positionMs = ExternalWatchJsonParser.progressMs(row, durationMs, watched),
            durationMs = durationMs,
            changedAtMs = timestampParser(ExternalWatchJsonParser.changedAt(row))
                ?: fallbackChangedAtMs
        )
    }
}

class SimklWatchHistoryParser(
    private val resolver: ExternalWatchContentResolver,
    private val timestampParser: (String?) -> Long? = ExternalWatchTimestamp::parse
) {
    fun parse(
        profileId: String,
        response: String,
        fallbackChangedAtMs: Long = 0L
    ): ExternalWatchParseResult = ExternalWatchJsonParser.parseRows(response) { row ->
        val item = row.optJSONObject("movie") ?: row.optJSONObject("episode") ?: row
        val kind = when {
            row.has("movie") -> ExternalWatchKind.MOVIE
            row.has("episode") -> ExternalWatchKind.EPISODE
            item.has("type") && item.optString("type").equals("movie", ignoreCase = true) ->
                ExternalWatchKind.MOVIE
            item.has("type") && item.optString("type").equals("episode", ignoreCase = true) ->
                ExternalWatchKind.EPISODE
            else -> return@parseRows null
        }
        val externalId = ExternalWatchJsonParser.preferredId(
            item.optJSONObject("ids") ?: row.optJSONObject("ids"),
            "simkl_id",
            "tmdb",
            "imdb",
            "tvdb"
        ) ?: return@parseRows null
        val contentId = resolver(ExternalWatchProvider.SIMKL, kind, externalId)
            ?: return@parseRows null
        val durationMs = ExternalWatchJsonParser.runtimeMs(item)
        val watched = ExternalWatchJsonParser.isWatched(row)
        ExternalWatchItem(
            profileId = profileId,
            contentId = contentId,
            provider = ExternalWatchProvider.SIMKL,
            externalId = externalId,
            kind = kind,
            watched = watched,
            positionMs = ExternalWatchJsonParser.progressMs(row, durationMs, watched),
            durationMs = durationMs,
            changedAtMs = timestampParser(ExternalWatchJsonParser.changedAt(row))
                ?: fallbackChangedAtMs
        )
    }
}

private object ExternalWatchJsonParser {
    private const val MAX_RESPONSE_CHARS = 512 * 1024
    private const val MAX_ROWS = 500
    private const val MAX_RUNTIME_MINUTES = 24 * 60

    fun parseRows(response: String, parse: (JSONObject) -> ExternalWatchItem?): ExternalWatchParseResult {
        require(response.length <= MAX_RESPONSE_CHARS) { "watch response is too large" }
        val rows = JSONArray(response)
        var skippedRows = 0
        val items = (0 until rows.length().coerceAtMost(MAX_ROWS)).mapNotNull { index ->
            val item = rows.optJSONObject(index)?.let(parse)
            if (item == null) skippedRows += 1
            item
        }
        if (rows.length() > MAX_ROWS) skippedRows += rows.length() - MAX_ROWS
        return ExternalWatchParseResult(items, skippedRows)
    }

    fun preferredId(ids: JSONObject?, vararg keys: String): String? {
        if (ids == null) return null
        return keys.firstNotNullOfOrNull { key ->
            ids.opt(key)?.toString()?.trim()?.takeIf { it.isNotBlank() && it != "null" }
        }?.takeIf { it.matches(Regex("[A-Za-z0-9._~-]{1,128}")) }
    }

    fun runtimeMs(item: JSONObject): Long {
        val runtimeMinutes = item.optDouble("runtime", 0.0)
            .takeIf { it.isFinite() && it > 0.0 }
            ?.coerceAtMost(MAX_RUNTIME_MINUTES.toDouble())
            ?: 0.0
        return (runtimeMinutes * 60_000.0).toLong()
    }

    fun progressMs(row: JSONObject, durationMs: Long, watched: Boolean): Long {
        val progress = row.optDouble("progress", Double.NaN)
        if (progress.isFinite() && durationMs > 0L) {
            return (durationMs * (progress.coerceIn(0.0, 100.0) / 100.0)).toLong()
        }
        return if (watched) durationMs else 0L
    }

    fun isWatched(row: JSONObject): Boolean = when {
        row.has("watched") -> row.optBoolean("watched")
        row.optInt("plays", 0) > 0 -> true
        row.optString("action").equals("watch", ignoreCase = true) -> true
        row.optString("action").equals("scrobble", ignoreCase = true) -> true
        else -> false
    }

    fun changedAt(row: JSONObject): String? = listOf(
        "last_updated_at",
        "last_watched_at",
        "watched_at",
        "paused_at"
    ).firstNotNullOfOrNull { key ->
        row.optString(key).trim().takeIf { it.isNotBlank() }
    }
}

object ExternalWatchTimestamp {
    private val formats = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    fun parse(value: String?): Long? {
        val input = value?.trim().orEmpty()
        if (input.isBlank()) return null
        return formats.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(input)?.time
            }.getOrNull()
        }
    }
}
