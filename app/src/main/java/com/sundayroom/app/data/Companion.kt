package com.sundayroom.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class CompanionEndpoint(
    val baseUrl: String,
    val roomToken: String
) {
    fun url(path: String): String = "$baseUrl$path?room=${encode(roomToken)}"

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}

object CompanionEndpointParser {
    fun parse(value: String): CompanionEndpoint? = runCatching {
        val uri = URI(value.trim())
        require(uri.scheme?.lowercase() in setOf("http", "https"))
        require(uri.userInfo == null)
        require(uri.host != null)
        require(uri.fragment == null)
        val token = uri.rawQuery.orEmpty()
            .split('&')
            .mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val name = decode(part.substring(0, separator))
                if (name != "room") return@mapNotNull null
                decode(part.substring(separator + 1))
            }
            .single()
        require(token.isNotBlank() && token.length <= 128 && token.none { it.isWhitespace() })
        CompanionEndpoint(
            baseUrl = buildString {
                append(uri.scheme.lowercase())
                append("://")
                append(uri.rawAuthority)
            }.trimEnd('/'),
            roomToken = token
        )
    }.getOrNull()

    private fun decode(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8.name())
}

data class CompanionPlaybackState(
    val channel: String,
    val isPlaying: Boolean,
    val positionMs: Long
) {
    init {
        require(channel.isNotBlank()) { "channel must not be blank" }
        require(channel.length <= 120) { "channel is too long" }
        require(positionMs in 0L..86_400_000L) { "positionMs is outside the supported range" }
    }
}

data class CompanionStatus(
    val version: String,
    val playback: CompanionPlaybackState
)

class CompanionClient(private val endpoint: CompanionEndpoint) {
    fun check(): CompanionStatus {
        val health = request("GET", endpoint.baseUrl + "/healthz")
        require(health.optString("status") == "ok") { "Companion is not healthy" }
        val state = request("GET", endpoint.url("/api/state"))
        return CompanionStatus(
            version = health.optString("version").ifBlank { "unknown" },
            playback = state.optJSONObject("playback")?.toPlaybackState()
                ?: throw IOException("Companion returned no playback state")
        )
    }

    fun updatePlayback(state: CompanionPlaybackState): CompanionStatus {
        val response = request(
            method = "POST",
            requestUrl = endpoint.url("/api/state"),
            body = JSONObject().put(
                "playback",
                JSONObject()
                    .put("channel", state.channel)
                    .put("isPlaying", state.isPlaying)
                    .put("positionMs", state.positionMs)
            ).toString()
        )
        return CompanionStatus(
            version = response.optString("version").ifBlank { "unknown" },
            playback = response.optJSONObject("playback")?.toPlaybackState()
                ?: throw IOException("Companion returned no playback state")
        )
    }

    private fun request(method: String, requestUrl: String, body: String? = null): JSONObject {
        val connection = (java.net.URL(requestUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 2_000
            readTimeout = 3_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SundayRoom/0.1")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        return try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) throw IOException("Companion request failed: HTTP $responseCode")
            JSONObject(connection.inputStream.bufferedReader().use { it.readText().take(64 * 1024) })
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toPlaybackState(): CompanionPlaybackState = CompanionPlaybackState(
        channel = optString("channel").trim(),
        isPlaying = optBoolean("isPlaying", false),
        positionMs = optLong("positionMs", 0L).coerceAtLeast(0L)
    )
}
