package com.sundayroom.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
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

data class CompanionCatalogSnapshot(
    val revision: Long,
    val sourceRevision: String,
    val fetchedAtMs: Long,
    val channels: List<ProviderChannelRecord>
) {
    init {
        require(revision >= 0L) { "revision must not be negative" }
        require(sourceRevision.length <= 240 && !sourceRevision.contains("://")) {
            "sourceRevision must be bounded metadata"
        }
        require(fetchedAtMs >= 0L) { "fetchedAtMs must not be negative" }
        require(channels.size <= MAX_COMPANION_CATALOG_CHANNELS) {
            "companion catalog is too large"
        }
        require(channels.map { it.contentId }.distinct().size == channels.size) {
            "companion catalog contains duplicate channels"
        }
    }
}

class CompanionDeviceGrant private constructor(
    val deviceId: String,
    val householdId: String,
    val createdAtMs: Long,
    token: CharArray
) {
    private val privateToken = token.copyOf()

    init {
        requireCompanionIdentifier(deviceId, "deviceId", 80)
        requireCompanionIdentifier(householdId, "householdId", 160)
        require(createdAtMs >= 0L) { "createdAtMs must not be negative" }
        require(privateToken.isNotEmpty() && privateToken.size <= 512) {
            "device token must be bounded and non-empty"
        }
        require(privateToken.none(Char::isWhitespace) && privateToken.all { it.code in 0..127 }) {
            "device token must be ASCII without whitespace"
        }
    }

    @Synchronized
    fun <T> withToken(block: (CharArray) -> T): T {
        val requestToken = privateToken.copyOf()
        return try {
            block(requestToken)
        } finally {
            requestToken.fill('\u0000')
        }
    }

    @Synchronized
    fun clear() {
        privateToken.fill('\u0000')
    }

    override fun toString(): String =
        "CompanionDeviceGrant(deviceId=$deviceId, householdId=$householdId, createdAtMs=$createdAtMs)"

    companion object {
        fun fromResponse(response: JSONObject): CompanionDeviceGrant {
            require(response.optString("apiVersion") == SUNDAY_ROOM_API_V1) {
                "unsupported companion pairing API version"
            }
            return CompanionDeviceGrant(
                deviceId = response.getString("deviceId"),
                householdId = response.getString("householdId"),
                createdAtMs = response.getLong("createdAtMs"),
                token = response.getString("deviceToken").toCharArray()
            )
        }
    }
}

class CompanionClient(
    private val endpoint: CompanionEndpoint,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) {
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

    fun updatePlayback(state: CompanionPlaybackState): CompanionStatus =
        updatePlayback(state, deviceToken = null)

    fun updatePlayback(
        state: CompanionPlaybackState,
        grant: CompanionDeviceGrant
    ): CompanionStatus = grant.withToken { token ->
        updatePlayback(state, deviceToken = token)
    }

    fun readCatalog(): CompanionCatalogSnapshot = readCatalog(deviceToken = null)

    fun readCatalog(grant: CompanionDeviceGrant): CompanionCatalogSnapshot = grant.withToken { token ->
        readCatalog(deviceToken = token)
    }

    private fun readCatalog(deviceToken: CharArray?): CompanionCatalogSnapshot =
        request(
            method = "GET",
            requestUrl = endpoint.url("/api/catalog"),
            deviceToken = deviceToken
        ).toCatalogSnapshot()

    private fun updatePlayback(
        state: CompanionPlaybackState,
        deviceToken: CharArray?
    ): CompanionStatus {
        val response = request(
            method = "POST",
            requestUrl = endpoint.url("/api/state"),
            deviceToken = deviceToken,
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

    fun pairDevice(
        deviceId: String,
        label: String,
        householdId: String = "default-household"
    ): CompanionDeviceGrant {
        requireCompanionIdentifier(deviceId, "deviceId", 80)
        require(label.isNotBlank() && label.length <= 120) { "label must be bounded and non-blank" }
        requireCompanionIdentifier(householdId, "householdId", 160)
        val grant = CompanionDeviceGrant.fromResponse(
            request(
                method = "POST",
                requestUrl = endpoint.url("/api/devices/pair"),
                body = JSONObject()
                    .put("deviceId", deviceId)
                    .put("label", label.trim())
                    .put("householdId", householdId)
                    .toString()
            )
        )
        require(grant.deviceId == deviceId && grant.householdId == householdId) {
            "Companion returned a mismatched device grant"
        }
        return grant
    }

    private fun request(
        method: String,
        requestUrl: String,
        deviceToken: CharArray? = null,
        body: String? = null
    ): JSONObject {
        val connection = connectionFactory(URL(requestUrl)).apply {
            requestMethod = method
            connectTimeout = 2_000
            readTimeout = 3_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SundayRoom/0.1")
            deviceToken?.let { setRequestProperty("X-SundayRoom-Device", String(it)) }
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

    private fun JSONObject.toCatalogSnapshot(): CompanionCatalogSnapshot {
        requireKeys(CATALOG_KEYS)
        require(optString("apiVersion") == SUNDAY_ROOM_API_V1) {
            "unsupported companion catalog API version"
        }
        val channelsJson = optJSONArray("channels") ?: throw IOException("Companion returned no catalog")
        require(channelsJson.length() <= MAX_COMPANION_CATALOG_CHANNELS) {
            "companion catalog is too large"
        }
        val channels = buildList(channelsJson.length()) {
            for (index in 0 until channelsJson.length()) {
                val channel = channelsJson.optJSONObject(index)
                    ?: throw IOException("Companion returned an invalid catalog channel")
                add(channel.toCatalogChannel())
            }
        }
        return CompanionCatalogSnapshot(
            revision = getLong("revision"),
            sourceRevision = optString("sourceRevision").trim(),
            fetchedAtMs = getLong("fetchedAtMs"),
            channels = channels
        )
    }

    private fun JSONObject.toCatalogChannel(): ProviderChannelRecord {
        requireKeys(CATALOG_CHANNEL_KEYS)
        val providerId = getString("providerId").trim()
        val sourceId = getString("sourceId").trim()
        val name = getString("name").trim()
        val group = optString("group", "Other").trim()
        val contentId = getString("contentId")
        require(contentId == StableContentIds.channel(providerId, sourceId).value) {
            "Companion returned a mismatched channel identity"
        }
        val language = runCatching {
            PlaylistLanguage.valueOf(optString("language", PlaylistLanguage.UNKNOWN.name))
        }.getOrElse { throw IOException("Companion returned an unknown channel language") }
        val logoUrl = optNullableString("logoUrl")?.also(::requireSafeCompanionMetadataUrl)
        val guideChannelId = optNullableString("guideChannelId")
        requireBoundedMetadata(providerId, "providerId", 120)
        requireBoundedMetadata(sourceId, "sourceId", 240)
        requireBoundedMetadata(name, "name", 240)
        requireBoundedMetadata(group, "group", 120)
        require(guideChannelId == null || guideChannelId.length <= 240) {
            "guideChannelId is too long"
        }
        return ProviderChannelRecord(
            providerId = providerId,
            sourceId = sourceId,
            name = name,
            group = group,
            logoUrl = logoUrl,
            guideChannelId = guideChannelId,
            language = language,
            hasEnglishSubtitles = optBoolean("hasEnglishSubtitles", false),
            isAdult = optBoolean("isAdult", false)
        )
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key).trim().ifBlank { null }

    private fun JSONObject.requireKeys(allowed: Set<String>) {
        keys().forEach { key -> require(key in allowed) { "unsupported companion field: $key" } }
    }
}

private const val MAX_COMPANION_CATALOG_CHANNELS = 5_000
private val CATALOG_KEYS = setOf("apiVersion", "revision", "sourceRevision", "fetchedAtMs", "channels")
private val CATALOG_CHANNEL_KEYS = setOf(
    "contentId", "providerId", "sourceId", "name", "group", "logoUrl",
    "guideChannelId", "language", "hasEnglishSubtitles", "isAdult"
)

private fun requireBoundedMetadata(value: String, fieldName: String, maxLength: Int) {
    require(value.isNotBlank() && value.length <= maxLength && !value.contains("://")) {
        "$fieldName must be bounded metadata"
    }
}

private fun requireSafeCompanionMetadataUrl(value: String) {
    val uri = runCatching { URI(value) }.getOrNull()
    require(
        uri != null && uri.scheme?.lowercase() in setOf("http", "https") &&
            uri.host != null && uri.userInfo == null &&
            value.length <= 2_048
    ) { "logoUrl must be a safe metadata URL" }
}

private fun requireCompanionIdentifier(value: String, fieldName: String, maxLength: Int) {
    require(value.matches(Regex("[A-Za-z0-9._-]{1,$maxLength}"))) {
        "$fieldName must use bounded URL-safe identifier characters"
    }
}
