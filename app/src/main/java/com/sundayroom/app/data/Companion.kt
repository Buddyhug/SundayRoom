package com.sundayroom.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class CompanionEndpoint(
    val baseUrl: String,
    val roomToken: String
) {
    fun url(path: String): String = "$baseUrl$path?room=${encode(roomToken)}"

    /**
     * Returns a non-secret, stable cache namespace for this room link.
     * The room token is intentionally hashed so it is never persisted in the
     * SQLite entity id alongside the metadata-only catalog snapshot.
     */
    fun cacheScope(): String = MessageDigest.getInstance("SHA-256")
        .digest("$baseUrl\n$roomToken".toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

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
        channels.forEach { channel ->
            requireBoundedMetadata(channel.providerId, "providerId", 120)
            requireBoundedMetadata(channel.sourceId, "sourceId", 240)
            requireBoundedMetadata(channel.name, "name", 240)
            requireBoundedMetadata(channel.group, "group", 120)
            channel.logoUrl?.let(::requireSafeCompanionMetadataUrl)
            channel.guideChannelId?.let {
                require(it.length <= 240 && !it.contains("://")) {
                    "guideChannelId must be bounded metadata"
                }
            }
        }
    }
}

class CompanionCatalogStore(
    private val repository: LocalFirstRepository<String>,
    private val entityId: String = "companion_catalog"
) {
    init {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
    }

    fun load(): CompanionCatalogSnapshot? = repository.get(entityId)?.let(CompanionCatalogCodec::decode)

    fun save(snapshot: CompanionCatalogSnapshot) {
        repository.put(entityId, CompanionCatalogCodec.encode(snapshot), snapshot.fetchedAtMs)
    }

    fun clear(deletedAtMs: Long) {
        require(deletedAtMs >= 0L) { "deletedAtMs must not be negative" }
        repository.delete(entityId, deletedAtMs)
    }
}

object CompanionCatalogCodec {
    private const val VERSION = "sundayroom-companion-catalog-v1"
    private const val MAX_ENCODED_LENGTH = 512 * 1024

    fun encode(snapshot: CompanionCatalogSnapshot): String = buildString {
        appendLine(VERSION)
        append("revision\t").append(snapshot.revision).appendLine()
        append("sourceRevision\t").append(snapshot.sourceRevision.encodeField()).appendLine()
        append("fetchedAtMs\t").append(snapshot.fetchedAtMs).appendLine()
        snapshot.channels.sortedBy { it.contentId.value }.forEach { channel ->
            append("channel\t")
                .append(channel.providerId.encodeField()).append('\t')
                .append(channel.sourceId.encodeField()).append('\t')
                .append(channel.name.encodeField()).append('\t')
                .append(channel.group.encodeField()).append('\t')
                .append(channel.logoUrl.orEmpty().encodeField()).append('\t')
                .append(channel.guideChannelId.orEmpty().encodeField()).append('\t')
                .append(channel.language.name).append('\t')
                .append(channel.hasEnglishSubtitles).append('\t')
                .append(channel.isAdult).appendLine()
        }
    }.also { require(it.length <= MAX_ENCODED_LENGTH) { "companion catalog is too large" } }

    fun decode(text: String): CompanionCatalogSnapshot? {
        if (text.length > MAX_ENCODED_LENGTH) return null
        return try {
            val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
            if (lines.firstOrNull() != VERSION || lines.size < 4) return null
            val headers = lines.drop(1).take(3).map { line ->
                line.split('\t', limit = 2).takeIf { it.size == 2 }
                    ?: throw IllegalArgumentException("invalid companion catalog header")
            }.associate { it[0] to it[1] }
            require(headers.keys == setOf("revision", "sourceRevision", "fetchedAtMs"))
            val channels = lines.drop(4).map { line ->
                val fields = line.split('\t')
                require(fields.size == 10 && fields[0] == "channel")
                ProviderChannelRecord(
                    providerId = fields[1].decodeRequiredField(),
                    sourceId = fields[2].decodeRequiredField(),
                    name = fields[3].decodeRequiredField(),
                    group = fields[4].decodeRequiredField(),
                    logoUrl = fields[5].decodeOptionalField(),
                    guideChannelId = fields[6].decodeOptionalField(),
                    language = PlaylistLanguage.valueOf(fields[7]),
                    hasEnglishSubtitles = fields[8].toBooleanStrict(),
                    isAdult = fields[9].toBooleanStrict()
                )
            }
            CompanionCatalogSnapshot(
                revision = headers.getValue("revision").toLong(),
                sourceRevision = headers.getValue("sourceRevision").decodeField(),
                fetchedAtMs = headers.getValue("fetchedAtMs").toLong(),
                channels = channels
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun String.encodeField(): String = toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun String.decodeField(): String {
        require(isNotEmpty() && length % 2 == 0 && all { it in "0123456789abcdefABCDEF" })
        return ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }.toString(Charsets.UTF_8)
    }

    private fun String.decodeRequiredField(): String = decodeField().also {
        require(it.isNotBlank()) { "required companion catalog field is blank" }
    }

    private fun String.decodeOptionalField(): String? = decodeField().ifBlank { null }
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

    fun revokeDevice(grant: CompanionDeviceGrant) {
        val response = request(
            method = "POST",
            requestUrl = endpoint.url("/api/devices/revoke"),
            body = JSONObject().put("deviceId", grant.deviceId).toString()
        )
        require(response.optString("deviceId") == grant.deviceId) {
            "Companion revoked a mismatched device"
        }
        require(response.has("revokedAtMs") && response.optLong("revokedAtMs") >= 0L) {
            "Companion returned an invalid revocation timestamp"
        }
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
