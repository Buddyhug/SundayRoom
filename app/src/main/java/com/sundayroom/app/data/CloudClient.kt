package com.sundayroom.app.data

import org.json.JSONObject
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class CloudClientException(
    message: String,
    val retryable: Boolean = false,
    cause: Throwable? = null,
    val code: String? = null,
    val currentRevision: Int? = null
) : RuntimeException(message, cause)

class CloudSession private constructor(
    val householdId: String,
    val deviceId: String?,
    token: CharArray
) {
    private var privateToken = token.copyOf()
    private var cleared = false

    init {
        requireCloudIdentifier(householdId, "householdId", 160)
        deviceId?.let { requireCloudIdentifier(it, "deviceId", 80) }
        requireToken(privateToken)
    }

    @Synchronized
    fun <T> withToken(block: (CharArray) -> T): T? {
        if (cleared) return null
        val requestToken = privateToken.copyOf()
        return try {
            block(requestToken)
        } finally {
            requestToken.fill('\u0000')
        }
    }

    @Synchronized
    fun clear() {
        if (!cleared) {
            cleared = true
            privateToken.fill('\u0000')
        }
    }

    override fun toString(): String =
        "CloudSession(householdId=$householdId, deviceId=$deviceId)"

    companion object {
        fun fromAccountResponse(response: JSONObject): CloudSession {
            requireApiVersion(response)
            return CloudSession(
                householdId = response.getString("householdId"),
                deviceId = null,
                token = response.getString("token").toCharArray()
            )
        }

        fun fromDeviceResponse(response: JSONObject): CloudSession {
            requireApiVersion(response)
            return CloudSession(
                householdId = response.getString("householdId"),
                deviceId = response.getString("deviceId"),
                token = response.getString("deviceToken").toCharArray()
            )
        }

        private fun requireApiVersion(response: JSONObject) {
            require(response.optString("apiVersion") == SUNDAY_ROOM_API_V1) {
                "unsupported cloud API version"
            }
        }
    }
}

data class CloudProfile(
    val profileId: String,
    val name: String,
    val createdAtMs: Long
)

data class CloudDevice(
    val deviceId: String,
    val label: String,
    val revoked: Boolean,
    val createdAtMs: Long
)

data class CloudHousehold(
    val householdId: String,
    val name: String,
    val createdAtMs: Long,
    val profiles: List<CloudProfile>,
    val devices: List<CloudDevice>
)

data class CloudStudioRule(
    val id: String,
    val name: String,
    val search: String,
    val group: String,
    val language: String,
    val subtitles: String,
    val sort: String,
    val source: String,
    val excludeAdult: Boolean,
    val dedupe: Boolean,
    val favoritesOnly: Boolean
)

data class CloudStudioCustomization(
    val contentId: String,
    val name: String,
    val group: String,
    val guideChannelId: String,
    val hidden: Boolean,
    val favorite: Boolean,
    val logoUrl: String?
)

data class CloudStudioState(
    val revision: Int,
    val rules: List<CloudStudioRule>,
    val customizations: List<CloudStudioCustomization>,
    val sourceHealth: Map<String, String>
)

data class CloudStudioRevision(
    val revision: Int,
    val ruleCount: Int,
    val customizationCount: Int,
    val sourceCount: Int
)

data class CloudCatalogChannel(
    val contentId: String,
    val providerId: String,
    val sourceId: String,
    val name: String,
    val group: String,
    val logoUrl: String?,
    val guideChannelId: String?,
    val language: String,
    val hasEnglishSubtitles: Boolean,
    val isAdult: Boolean
)

data class CloudCatalog(
    val revision: Int,
    val sourceRevision: String,
    val fetchedAtMs: Long,
    val channels: List<CloudCatalogChannel>
)

data class CloudCatalogRevision(
    val revision: Int,
    val sourceRevision: String,
    val fetchedAtMs: Long,
    val channelCount: Int
)

class CloudClient(
    baseUrl: URL,
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) {
    private val baseUrl = validateBaseUrl(baseUrl)

    init {
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
    }

    fun register(email: String, password: CharArray, householdName: String = "Home"): CloudSession {
        require(email.isNotBlank() && email.length <= 240) { "email must be bounded and non-blank" }
        require(householdName.isNotBlank() && householdName.length <= 100) {
            "householdName must be bounded and non-blank"
        }
        return CloudSession.fromAccountResponse(
            request(
                "POST",
                "/api/v1/auth/register",
                JSONObject()
                    .put("email", email.trim())
                    .put("password", String(password))
                    .put("householdName", householdName.trim())
            )
        )
    }

    fun login(email: String, password: CharArray): CloudSession {
        require(email.isNotBlank() && email.length <= 240) { "email must be bounded and non-blank" }
        return CloudSession.fromAccountResponse(
            request(
                "POST",
                "/api/v1/auth/login",
                JSONObject().put("email", email.trim()).put("password", String(password))
            )
        )
    }

    fun rotate(session: CloudSession): CloudSession {
        val replacement = request("POST", "/api/v1/auth/rotate", JSONObject(), session)
        val next = CloudSession.fromAccountResponse(replacement)
        session.clear()
        return next
    }

    fun logout(session: CloudSession) {
        try {
            request("POST", "/api/v1/auth/logout", JSONObject(), session)
        } finally {
            session.clear()
        }
    }

    fun pairDevice(session: CloudSession, deviceId: String, label: String): CloudSession {
        requireCloudIdentifier(deviceId, "deviceId", 80)
        require(label.isNotBlank() && label.length <= 120) { "label must be bounded and non-blank" }
        return CloudSession.fromDeviceResponse(
            request(
                "POST",
                "/api/v1/devices/pair",
                JSONObject()
                    .put("householdId", session.householdId)
                    .put("deviceId", deviceId)
                    .put("label", label.trim()),
                session
            )
        )
    }

    fun household(session: CloudSession): CloudHousehold {
        val response = request("GET", "/api/v1/households", null, session)
        val household = response.getJSONObject("household")
        require(household.getString("householdId") == session.householdId) {
            "cloud returned a mismatched household"
        }
        val profiles = response.getJSONArray("profiles").let { values ->
            buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    add(CloudProfile(value.getString("profileId"), value.getString("name"), value.getLong("createdAtMs")))
                }
            }
        }
        val devices = response.getJSONArray("devices").let { values ->
            buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    add(CloudDevice(value.getString("deviceId"), value.getString("label"), value.getBoolean("revoked"), value.getLong("createdAtMs")))
                }
            }
        }
        return CloudHousehold(
            householdId = household.getString("householdId"),
            name = household.getString("name"),
            createdAtMs = household.getLong("createdAtMs"),
            profiles = profiles,
            devices = devices
        )
    }

    fun createProfile(session: CloudSession, profileId: String, name: String) {
        requireCloudIdentifier(profileId, "profileId", 80)
        require(name.isNotBlank() && name.length <= 100) { "name must be bounded and non-blank" }
        request(
            "POST",
            "/api/v1/households/profiles",
            JSONObject().put("householdId", session.householdId).put("profileId", profileId).put("name", name.trim()),
            session
        )
    }

    fun deleteProfile(session: CloudSession, profileId: String) {
        requireCloudIdentifier(profileId, "profileId", 80)
        request(
            "POST",
            "/api/v1/households/profiles/delete",
            JSONObject().put("householdId", session.householdId).put("profileId", profileId),
            session
        )
    }

    fun deleteAccount(session: CloudSession) {
        try {
            request("POST", "/api/v1/account/delete", JSONObject().put("confirmation", "DELETE"), session)
        } finally {
            session.clear()
        }
    }

    fun listBackups(session: CloudSession): List<CloudBackupMetadata> {
        val values = request("GET", "/api/v1/backups", null, session).getJSONArray("backups")
        return buildList {
            for (index in 0 until values.length()) {
                val value = values.getJSONObject(index)
                add(
                    CloudBackupMetadata(
                        backupId = value.getString("backupId"),
                        algorithm = value.getString("algorithm"),
                        keyRef = value.getString("keyRef"),
                        createdAtMs = value.getLong("createdAtMs")
                    )
                )
            }
        }
    }

    fun uploadBackup(session: CloudSession, backup: CloudBackupEnvelope): String {
        val response = request(
            "POST",
            "/api/v1/backups",
            JSONObject()
                .put("backupId", backup.backupId)
                .put("algorithm", backup.algorithm)
                .put("keyRef", backup.keyRef)
                .put("ciphertextBase64", backup.ciphertextBase64)
                .put("createdAtMs", backup.createdAtMs),
            session,
            maxResponseChars = MAX_BACKUP_RESPONSE_CHARS
        )
        require(response.optBoolean("stored", false)) { "cloud backup was not stored" }
        return response.getString("backupId")
    }

    fun downloadBackup(session: CloudSession, backupId: String): CloudBackupEnvelope {
        requireCloudIdentifier(backupId, "backupId", 100)
        val value = request(
            "GET",
            "/api/v1/backups/$backupId",
            null,
            session,
            maxResponseChars = MAX_BACKUP_RESPONSE_CHARS
        )
        return CloudBackupEnvelope(
            backupId = value.getString("backupId"),
            algorithm = value.getString("algorithm"),
            keyRef = value.getString("keyRef"),
            ciphertextBase64 = value.getString("ciphertextBase64"),
            createdAtMs = value.getLong("createdAtMs")
        )
    }

    fun studioState(session: CloudSession): CloudStudioState = parseStudioState(
        request("GET", "/api/v1/studio/state", null, session)
    )

    fun updateStudioState(session: CloudSession, state: CloudStudioState, expectedRevision: Int): CloudStudioState {
        require(expectedRevision >= 0) { "expectedRevision must be non-negative" }
        return parseStudioState(
            request("POST", "/api/v1/studio/state", studioStateJson(state).put("expectedRevision", expectedRevision), session)
        )
    }

    fun studioStateHistory(session: CloudSession): List<CloudStudioRevision> {
        val values = request("GET", "/api/v1/studio/state/history", null, session).getJSONArray("history")
        return buildList {
            for (index in 0 until values.length()) {
                val value = values.getJSONObject(index)
                add(
                    CloudStudioRevision(
                        revision = value.getInt("revision"),
                        ruleCount = value.getInt("ruleCount"),
                        customizationCount = value.getInt("customizationCount"),
                        sourceCount = value.getInt("sourceCount")
                    )
                )
            }
        }
    }

    fun restoreStudioState(session: CloudSession, revision: Int, expectedRevision: Int): CloudStudioState {
        require(revision > 0) { "revision must be positive" }
        require(expectedRevision >= 0) { "expectedRevision must be non-negative" }
        return parseStudioState(
            request(
                "POST",
                "/api/v1/studio/state/restore",
                JSONObject().put("revision", revision).put("expectedRevision", expectedRevision),
                session
            )
        )
    }

    fun catalog(session: CloudSession): CloudCatalog = parseCatalog(
        request("GET", "/api/v1/catalog", null, session)
    )

    fun updateCatalog(session: CloudSession, catalog: CloudCatalog, expectedRevision: Int): CloudCatalog {
        require(expectedRevision >= 0) { "expectedRevision must be non-negative" }
        return parseCatalog(
            request("POST", "/api/v1/catalog", catalogJson(catalog).put("expectedRevision", expectedRevision), session)
        )
    }

    fun catalogHistory(session: CloudSession): List<CloudCatalogRevision> {
        val values = request("GET", "/api/v1/catalog/history", null, session).getJSONArray("history")
        return buildList {
            for (index in 0 until values.length()) {
                val value = values.getJSONObject(index)
                add(
                    CloudCatalogRevision(
                        revision = value.getInt("revision"),
                        sourceRevision = value.optString("sourceRevision"),
                        fetchedAtMs = value.optLong("fetchedAtMs", 0L),
                        channelCount = value.getInt("channelCount")
                    )
                )
            }
        }
    }

    fun restoreCatalog(session: CloudSession, revision: Int, expectedRevision: Int): CloudCatalog {
        require(revision > 0) { "revision must be positive" }
        require(expectedRevision >= 0) { "expectedRevision must be non-negative" }
        return parseCatalog(
            request(
                "POST",
                "/api/v1/catalog/restore",
                JSONObject().put("revision", revision).put("expectedRevision", expectedRevision),
                session
            )
        )
    }

    fun <T> syncEndpoint(
        session: CloudSession,
        payloadCodec: SyncPayloadJsonCodec<T>
    ): AuthenticatedSyncEndpoint<T> = HttpSyncEndpoint(
        baseUrl = baseUrl,
        payloadCodec = payloadCodec,
        connectTimeoutMs = connectTimeoutMs,
        readTimeoutMs = readTimeoutMs,
        connectionFactory = connectionFactory,
        householdId = session.householdId
    )

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        session: CloudSession? = null,
        maxResponseChars: Int = MAX_RESPONSE_CHARS
    ): JSONObject {
        val connection = try {
            connectionFactory(URL(baseUrl.toString().trimEnd('/') + path)).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SundayRoom/0.1")
                session?.let { value ->
                    setRequestProperty("X-SundayRoom-Household", value.householdId)
                    value.withToken { token ->
                        setRequestProperty("Authorization", "Bearer ${String(token)}")
                    } ?: throw CloudClientException("cloud authorization is unavailable")
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
        } catch (error: CloudClientException) {
            throw error
        } catch (error: IOException) {
            throw CloudClientException("cloud connection could not be created", true, error)
        }

        return try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val responseCode = connection.responseCode
            val responseText = try {
                val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
                stream?.bufferedReader()?.use { it.readText().take(maxResponseChars) }.orEmpty()
            } catch (_: IOException) {
                ""
            }
            if (responseCode !in 200..299) {
                val errorBody = runCatching { JSONObject(responseText) }.getOrNull()
                val code = errorBody?.optString("error")?.takeIf { it.isNotBlank() }
                val revision = errorBody?.optInt("currentRevision", -1)?.takeIf { it >= 0 }
                throw CloudClientException(
                    message = "cloud request failed",
                    retryable = responseCode == 408 || responseCode == 429 || responseCode >= 500,
                    code = code,
                    currentRevision = revision
                )
            }
            try {
                JSONObject(responseText)
            } catch (error: Exception) {
                throw CloudClientException("cloud response was invalid", false, error)
            }
        } catch (error: CloudClientException) {
            throw error
        } catch (error: IOException) {
            throw CloudClientException("cloud request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    private fun studioStateJson(state: CloudStudioState): JSONObject = JSONObject().apply {
        put("apiVersion", SUNDAY_ROOM_API_V1)
        put("rules", JSONArray().apply {
            state.rules.forEach { rule ->
                put(JSONObject().apply {
                    put("id", rule.id)
                    put("name", rule.name)
                    put("rules", JSONObject().apply {
                        put("search", rule.search)
                        put("group", rule.group)
                        put("language", rule.language)
                        put("subtitles", rule.subtitles)
                        put("sort", rule.sort)
                        put("source", rule.source)
                        put("excludeAdult", rule.excludeAdult)
                        put("dedupe", rule.dedupe)
                        put("favoritesOnly", rule.favoritesOnly)
                    })
                })
            }
        })
        put("customizations", JSONArray().apply {
            state.customizations.forEach { customization ->
                put(JSONObject().apply {
                    put("contentId", customization.contentId)
                    put("name", customization.name)
                    put("group", customization.group)
                    put("guideChannelId", customization.guideChannelId)
                    put("hidden", customization.hidden)
                    put("favorite", customization.favorite)
                    put("logoUrl", customization.logoUrl ?: "")
                })
            }
        })
        put("sourceHealth", JSONObject().apply {
            state.sourceHealth.forEach { (providerId, status) -> put(providerId, status) }
        })
    }

    private fun catalogJson(catalog: CloudCatalog): JSONObject = JSONObject().apply {
        put("apiVersion", SUNDAY_ROOM_API_V1)
        put("sourceRevision", catalog.sourceRevision)
        put("fetchedAtMs", catalog.fetchedAtMs)
        put("channels", JSONArray().apply {
            catalog.channels.forEach { channel ->
                put(JSONObject().apply {
                    put("contentId", channel.contentId)
                    put("providerId", channel.providerId)
                    put("sourceId", channel.sourceId)
                    put("name", channel.name)
                    put("group", channel.group)
                    put("logoUrl", channel.logoUrl ?: "")
                    put("guideChannelId", channel.guideChannelId ?: "")
                    put("language", channel.language)
                    put("hasEnglishSubtitles", channel.hasEnglishSubtitles)
                    put("isAdult", channel.isAdult)
                })
            }
        })
    }

    private fun parseCatalog(response: JSONObject): CloudCatalog {
        require(response.optString("apiVersion") == SUNDAY_ROOM_API_V1) { "unsupported cloud API version" }
        val channels = response.getJSONArray("channels").let { values ->
            buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    add(
                        CloudCatalogChannel(
                            contentId = value.getString("contentId"),
                            providerId = value.getString("providerId"),
                            sourceId = value.getString("sourceId"),
                            name = value.getString("name"),
                            group = value.getString("group"),
                            logoUrl = value.optString("logoUrl").ifBlank { null },
                            guideChannelId = value.optString("guideChannelId").ifBlank { null },
                            language = value.optString("language"),
                            hasEnglishSubtitles = value.optBoolean("hasEnglishSubtitles", false),
                            isAdult = value.optBoolean("isAdult", false)
                        )
                    )
                }
            }
        }
        return CloudCatalog(
            revision = response.optInt("revision", 0),
            sourceRevision = response.optString("sourceRevision"),
            fetchedAtMs = response.optLong("fetchedAtMs", 0L),
            channels = channels
        )
    }

    private fun parseStudioState(response: JSONObject): CloudStudioState {
        require(response.optString("apiVersion") == SUNDAY_ROOM_API_V1) { "unsupported cloud API version" }
        val rules = response.getJSONArray("rules").let { values ->
            buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    val filters = value.getJSONObject("rules")
                    add(
                        CloudStudioRule(
                            id = value.getString("id"),
                            name = value.getString("name"),
                            search = filters.optString("search"),
                            group = filters.optString("group"),
                            language = filters.optString("language"),
                            subtitles = filters.optString("subtitles"),
                            sort = filters.optString("sort", "source"),
                            source = filters.optString("source"),
                            excludeAdult = filters.optBoolean("excludeAdult", true),
                            dedupe = filters.optBoolean("dedupe", true),
                            favoritesOnly = filters.optBoolean("favoritesOnly", false)
                        )
                    )
                }
            }
        }
        val customizations = response.getJSONArray("customizations").let { values ->
            buildList {
                for (index in 0 until values.length()) {
                    val value = values.getJSONObject(index)
                    add(
                        CloudStudioCustomization(
                            contentId = value.getString("contentId"),
                            name = value.optString("name"),
                            group = value.optString("group"),
                            guideChannelId = value.optString("guideChannelId"),
                            hidden = value.optBoolean("hidden", false),
                            favorite = value.optBoolean("favorite", false),
                            logoUrl = value.optString("logoUrl").ifBlank { null }
                        )
                    )
                }
            }
        }
        val health = response.optJSONObject("sourceHealth")?.let { values ->
            buildMap {
                values.keys().forEach { key -> put(key, values.getString(key)) }
            }
        } ?: emptyMap()
        return CloudStudioState(response.optInt("revision", 0), rules, customizations, health)
    }

    private companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 2_000
        const val DEFAULT_READ_TIMEOUT_MS = 3_000
        const val MAX_RESPONSE_CHARS = 64 * 1024
        const val MAX_BACKUP_RESPONSE_CHARS = EncryptedBackupCodec.MAX_PAYLOAD_BYTES * 3

        fun validateBaseUrl(url: URL): URL {
            require(url.protocol.lowercase() in setOf("http", "https")) {
                "cloud base URL must use HTTP or HTTPS"
            }
            require(url.userInfo == null) { "cloud base URL must not contain credentials" }
            require(url.query == null && url.ref == null) {
                "cloud base URL must not contain query or fragment data"
            }
            return url
        }
    }
}

private fun requireToken(token: CharArray) {
    require(token.isNotEmpty() && token.size <= 512) { "cloud token must be bounded and non-empty" }
    require(token.none(Char::isWhitespace) && token.all { it.code in 0..127 }) {
        "cloud token must be ASCII without whitespace"
    }
}

private fun requireCloudIdentifier(value: String, fieldName: String, maxLength: Int) {
    require(value.matches(Regex("[A-Za-z0-9._-]{1,$maxLength}"))) {
        "$fieldName must use bounded URL-safe identifier characters"
    }
}
