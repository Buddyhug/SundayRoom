package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject

data class MediaLibraryCache(
    val server: String,
    val username: String,
    val library: XtreamLibrary,
    val savedAtMs: Long = 0L
)

object MediaLibraryStore {
    fun encode(
        server: String,
        username: String,
        library: XtreamLibrary,
        savedAtMs: Long = System.currentTimeMillis()
    ): String = JSONObject()
        .put("server", server)
        .put("username", username)
        .put("savedAtMs", savedAtMs)
        .put("movies", encodeCards(library.movies))
        .put("series", encodeCards(library.series))
        .toString()

    fun decode(text: String): MediaLibraryCache? = runCatching {
        val root = JSONObject(text)
        MediaLibraryCache(
            server = root.optString("server").trim(),
            username = root.optString("username").trim(),
            savedAtMs = root.optLong("savedAtMs", 0L),
            library = XtreamLibrary(
                movies = decodeCards(root.optJSONArray("movies"), MediaKind.MOVIE),
                series = decodeCards(root.optJSONArray("series"), MediaKind.SERIES)
            )
        )
    }.getOrNull()?.takeIf { it.server.isNotBlank() && it.username.isNotBlank() }

    private fun encodeCards(cards: List<MediaCard>): JSONArray = JSONArray().apply {
        cards.forEach { card ->
            put(
                JSONObject()
                    .put("id", card.id)
                    .put("title", card.title)
                    .put("subtitle", card.subtitle)
                    .put("description", card.description)
                    .put("runtimeLabel", card.runtimeLabel)
                    .put("progressLabel", card.progressLabel)
                    .put("seasonLabel", card.seasonLabel)
                    .put("providerSeriesId", card.providerSeriesId)
                    .put("providerStreamId", card.providerStreamId)
                    .put("providerExtension", card.providerExtension)
                    .put("logoUrl", card.logoUrl)
                    .put("backdropUrl", card.backdropUrl)
            )
        }
    }

    private fun decodeCards(array: JSONArray?, kind: MediaKind): List<MediaCard> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id").trim()
                val title = item.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                add(
                    MediaCard(
                        id = id,
                        title = title,
                        kind = kind,
                        subtitle = item.optString("subtitle").trim(),
                        description = item.optString("description").trim(),
                        runtimeLabel = item.optString("runtimeLabel").trim(),
                        progressLabel = optional(item, "progressLabel"),
                        seasonLabel = optional(item, "seasonLabel"),
                        providerSeriesId = optional(item, "providerSeriesId"),
                        providerStreamId = optional(item, "providerStreamId"),
                        providerExtension = optional(item, "providerExtension"),
                        logoUrl = optional(item, "logoUrl"),
                        backdropUrl = optional(item, "backdropUrl")
                    )
                )
            }
        }
    }

    private fun optional(item: JSONObject, key: String): String? = item.optString(key).trim().ifBlank { null }

    fun ageLabel(savedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (savedAtMs <= 0L || nowMs < savedAtMs) return "cache age unknown"
        val ageMinutes = (nowMs - savedAtMs) / 60_000L
        return when {
            ageMinutes < 1L -> "cached just now"
            ageMinutes < 60L -> "cached ${ageMinutes}m ago"
            ageMinutes < 1_440L -> "cached ${ageMinutes / 60L}h ago"
            else -> "cached ${ageMinutes / 1_440L}d ago"
        }
    }
}
