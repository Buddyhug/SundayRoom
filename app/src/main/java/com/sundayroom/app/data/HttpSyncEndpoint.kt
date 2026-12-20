package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

interface SyncPayloadJsonCodec<T> {
    fun encode(payload: T): String

    fun decode(encoded: String): T
}

class HttpSyncEndpoint<T>(
    baseUrl: URL,
    private val payloadCodec: SyncPayloadJsonCodec<T>,
    private val connectTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    },
    householdId: String? = null
) : AuthenticatedSyncEndpoint<T> {
    private val baseUrl = validateBaseUrl(baseUrl)
    private val householdId = householdId?.also { validateHouseholdId(it) }

    init {
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
    }

    override fun pull(
        profileId: String,
        cursor: String?,
        accessToken: CharArray
    ): SyncPage<T> {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        return request(
            path = "/api/v1/sync/pull",
            accessToken = accessToken,
            body = JSONObject().apply {
                put("apiVersion", SUNDAY_ROOM_API_V1)
                put("profileId", profileId)
                if (cursor == null) put("cursor", JSONObject.NULL) else put("cursor", cursor)
            }
        ) { response ->
            SyncJsonCodec.decodePage(response, payloadCodec)
        }
    }

    override fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset>,
        accessToken: CharArray
    ): SyncPushResult<T> {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        return request(
            path = "/api/v1/sync/push",
            accessToken = accessToken,
            body = JSONObject().apply {
                put("apiVersion", SUNDAY_ROOM_API_V1)
                put("profileId", profileId)
                put("changes", SyncJsonCodec.encodeEntities(changes, payloadCodec))
                put("resets", SyncJsonCodec.encodeResets(resets))
            }
        ) { response ->
            SyncJsonCodec.decodePushResult(response, payloadCodec)
        }
    }

    private fun <R> request(
        path: String,
        accessToken: CharArray,
        body: JSONObject,
        decode: (JSONObject) -> R
    ): R {
        val connection = try {
            connectionFactory(URL(baseUrl.toString().trimEnd('/') + path)).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${String(accessToken)}")
                this@HttpSyncEndpoint.householdId?.let { setRequestProperty("X-SundayRoom-Household", it) }
            }
        } catch (error: IOException) {
            throw SyncTransportException(
                message = "sync connection could not be created",
                retryable = true,
                cause = error
            )
        }

        return try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw SyncTransportException(
                    message = "sync endpoint returned HTTP $statusCode",
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            val responseBody = connection.inputStream.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            }
            try {
                decode(JSONObject(responseBody))
            } catch (error: SyncTransportException) {
                throw error
            } catch (error: Exception) {
                throw SyncTransportException(
                    message = "sync endpoint returned an invalid response",
                    retryable = false,
                    cause = error
                )
            }
        } catch (error: SyncTransportException) {
            throw error
        } catch (error: IOException) {
            throw SyncTransportException(
                message = "sync request failed",
                retryable = true,
                cause = error
            )
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000

        fun validateBaseUrl(url: URL): URL {
            require(url.protocol.lowercase() == "https" || url.protocol.lowercase() == "http") {
                "sync base URL must use HTTP or HTTPS"
            }
            require(url.userInfo == null) { "sync base URL must not contain credentials" }
            require(url.query == null && url.ref == null) {
                "sync base URL must not contain query or fragment data"
            }
            return url
        }

        fun validateHouseholdId(value: String) {
            require(value.matches(Regex("[A-Za-z0-9._-]{1,160}"))) {
                "householdId must use bounded URL-safe identifier characters"
            }
        }
    }
}

object SyncJsonCodec {
    fun <T> encodeEntities(
        entities: List<SyncEntity<T>>,
        payloadCodec: SyncPayloadJsonCodec<T>
    ): JSONArray = JSONArray().apply {
        entities.forEach { put(encodeEntity(it, payloadCodec)) }
    }

    fun encodeResets(resets: List<HistoryReset>): JSONArray = JSONArray().apply {
        resets.forEach { reset ->
            put(
                JSONObject().apply {
                    put("profileId", reset.profileId)
                    put("scope", reset.scope.name)
                    put("resetAtMs", reset.resetAtMs)
                    put("issuedAtMs", reset.issuedAtMs)
                    put("deviceId", reset.deviceId)
                }
            )
        }
    }

    fun <T> decodePage(
        response: JSONObject,
        payloadCodec: SyncPayloadJsonCodec<T>
    ): SyncPage<T> {
        requireApiVersion(response)
        return SyncPage(
            cursor = response.optionalString("cursor"),
            changes = decodeEntities(response.getJSONArray("changes"), payloadCodec),
            resets = decodeResets(response.optJSONArray("resets") ?: JSONArray())
        )
    }

    fun <T> decodePushResult(
        response: JSONObject,
        payloadCodec: SyncPayloadJsonCodec<T>
    ): SyncPushResult<T> {
        requireApiVersion(response)
        val serverPage = response.optJSONObject("serverPage")?.let {
            decodePage(it, payloadCodec)
        }
        return SyncPushResult(
            acknowledgedChanges = decodeEntities(
                response.optJSONArray("acknowledgedChanges") ?: JSONArray(),
                payloadCodec
            ),
            acknowledgedResets = decodeResets(
                response.optJSONArray("acknowledgedResets") ?: JSONArray()
            ),
            serverPage = serverPage
        )
    }

    private fun <T> encodeEntity(
        entity: SyncEntity<T>,
        payloadCodec: SyncPayloadJsonCodec<T>
    ): JSONObject = JSONObject().apply {
        put("apiVersion", entity.apiVersion)
        put("entityType", entity.entityType.name)
        put("entityId", entity.entityId)
        put("profileId", entity.profileId)
        put(
            "version",
            JSONObject().apply {
                put("revision", entity.version.revision)
                put("changedAtMs", entity.version.changedAtMs)
                put("deviceId", entity.version.deviceId)
            }
        )
        if (entity.payload == null) {
            put("payload", JSONObject.NULL)
        } else {
            put("payload", SyncPayloadSafety.requireSafe(payloadCodec.encode(entity.payload)))
        }
        if (entity.deletedAtMs == null) {
            put("deletedAtMs", JSONObject.NULL)
        } else {
            put("deletedAtMs", entity.deletedAtMs)
        }
    }

    private fun <T> decodeEntities(
        values: JSONArray,
        payloadCodec: SyncPayloadJsonCodec<T>
    ): List<SyncEntity<T>> = buildList {
        for (index in 0 until values.length()) {
            val value = values.getJSONObject(index)
            val version = value.getJSONObject("version")
            val payload = if (value.isNull("payload")) {
                null
            } else {
                payloadCodec.decode(SyncPayloadSafety.requireSafe(value.getString("payload")))
            }
            add(
                SyncEntity(
                    apiVersion = value.getString("apiVersion"),
                    entityType = SyncEntityType.valueOf(value.getString("entityType")),
                    entityId = value.getString("entityId"),
                    profileId = value.getString("profileId"),
                    version = SyncVersion(
                        revision = version.getLong("revision"),
                        changedAtMs = version.getLong("changedAtMs"),
                        deviceId = version.getString("deviceId")
                    ),
                    payload = payload,
                    deletedAtMs = value.optionalLong("deletedAtMs")
                )
            )
        }
    }

    private fun decodeResets(values: JSONArray): List<HistoryReset> = buildList {
        for (index in 0 until values.length()) {
            val value = values.getJSONObject(index)
            add(
                HistoryReset(
                    profileId = value.getString("profileId"),
                    scope = HistoryResetScope.valueOf(value.getString("scope")),
                    resetAtMs = value.getLong("resetAtMs"),
                    issuedAtMs = value.getLong("issuedAtMs"),
                    deviceId = value.getString("deviceId")
                )
            )
        }
    }

    private fun requireApiVersion(value: JSONObject) {
        require(value.getString("apiVersion") == SUNDAY_ROOM_API_V1) {
            "unsupported sync API version"
        }
    }

    private fun JSONObject.optionalString(name: String): String? =
        if (isNull(name)) null else getString(name)

    private fun JSONObject.optionalLong(name: String): Long? =
        if (isNull(name)) null else getLong(name)
}
