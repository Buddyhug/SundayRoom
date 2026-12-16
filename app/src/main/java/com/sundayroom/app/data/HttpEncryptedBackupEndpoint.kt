package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

interface AuthenticatedEncryptedBackupEndpoint {
    fun list(householdId: String, accessToken: CharArray): List<EncryptedBackupMetadata>

    fun put(artifact: EncryptedBackupArtifact, accessToken: CharArray): EncryptedBackupMetadata

    fun get(
        householdId: String,
        artifactId: String,
        accessToken: CharArray
    ): EncryptedBackupArtifact?

    fun delete(householdId: String, artifactId: String, accessToken: CharArray): Boolean
}

class HttpEncryptedBackupEndpoint(
    baseUrl: URL,
    private val connectTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) : AuthenticatedEncryptedBackupEndpoint {
    private val baseUrl = validateBaseUrl(baseUrl)

    init {
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
    }

    override fun list(householdId: String, accessToken: CharArray): List<EncryptedBackupMetadata> {
        requireSafeBackupEndpointIdentifier(householdId, "householdId")
        return request(
            method = "GET",
            path = "/api/v1/backups?householdId=${encode(householdId)}",
            accessToken = accessToken,
            acceptedStatuses = setOf(200)
        ) { response ->
            requireApiVersion(response)
            val values = response.optJSONArray("backups") ?: JSONArray()
            buildList {
                for (index in 0 until values.length()) {
                    add(decodeMetadata(values.getJSONObject(index)))
                }
            }
        }
    }

    override fun put(
        artifact: EncryptedBackupArtifact,
        accessToken: CharArray
    ): EncryptedBackupMetadata {
        requireSafeBackupEndpointIdentifier(artifact.householdId, "householdId")
        requireSafeBackupEndpointIdentifier(artifact.artifactId, "artifactId")
        return request(
            method = "POST",
            path = "/api/v1/backups",
            accessToken = accessToken,
            body = encodeArtifact(artifact),
            acceptedStatuses = setOf(200)
        ) { response ->
            requireApiVersion(response)
            decodeMetadata(response.getJSONObject("backup"))
        }
    }

    override fun get(
        householdId: String,
        artifactId: String,
        accessToken: CharArray
    ): EncryptedBackupArtifact? {
        requireSafeBackupEndpointIdentifier(householdId, "householdId")
        requireSafeBackupEndpointIdentifier(artifactId, "artifactId")
        return request(
            method = "GET",
            path = "/api/v1/backups/$artifactId?householdId=${encode(householdId)}",
            accessToken = accessToken,
            acceptedStatuses = setOf(200, 404, 410)
        ) { response ->
            if (response.getInt("status") == 404 || response.getInt("status") == 410) {
                null
            } else {
                requireApiVersion(response)
                decodeArtifact(response.getJSONObject("backup"))
            }
        }
    }

    override fun delete(
        householdId: String,
        artifactId: String,
        accessToken: CharArray
    ): Boolean {
        requireSafeBackupEndpointIdentifier(householdId, "householdId")
        requireSafeBackupEndpointIdentifier(artifactId, "artifactId")
        return request(
            method = "DELETE",
            path = "/api/v1/backups/$artifactId?householdId=${encode(householdId)}",
            accessToken = accessToken,
            acceptedStatuses = setOf(200, 404)
        ) { response ->
            if (response.getInt("status") == 404) {
                false
            } else {
                requireApiVersion(response)
                response.optBoolean("deleted", false)
            }
        }
    }

    private fun <T> request(
        method: String,
        path: String,
        accessToken: CharArray,
        body: JSONObject? = null,
        acceptedStatuses: Set<Int>,
        decode: (JSONObject) -> T
    ): T {
        val connection = try {
            connectionFactory(URL(baseUrl.toString().trimEnd('/') + path)).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                doOutput = body != null
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${String(accessToken)}")
                if (body != null) setRequestProperty("Content-Type", "application/json")
            }
        } catch (error: IOException) {
            throw SyncTransportException(
                message = "backup connection could not be created",
                retryable = true,
                cause = error
            )
        }

        return try {
            body?.let { payload ->
                connection.outputStream.use { output ->
                    output.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val statusCode = connection.responseCode
            if (statusCode !in acceptedStatuses) {
                throw SyncTransportException(
                    message = "backup endpoint returned HTTP $statusCode",
                    retryable = statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            val responseBody = connection.inputStream.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            }
            val response = try {
                if (responseBody.isBlank()) JSONObject() else JSONObject(responseBody)
            } catch (error: Exception) {
                throw SyncTransportException(
                    message = "backup endpoint returned an invalid response",
                    retryable = false,
                    cause = error
                )
            }
            response.put("status", statusCode)
            decode(response)
        } catch (error: SyncTransportException) {
            throw error
        } catch (error: IOException) {
            throw SyncTransportException(
                message = "backup request failed",
                retryable = true,
                cause = error
            )
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000

        fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

        fun validateBaseUrl(url: URL): URL {
            require(url.protocol.lowercase() == "https" || url.protocol.lowercase() == "http") {
                "backup base URL must use HTTP or HTTPS"
            }
            require(url.userInfo == null) { "backup base URL must not contain credentials" }
            require(url.query == null && url.ref == null) {
                "backup base URL must not contain query or fragment data"
            }
            return url
        }

        fun encodeArtifact(artifact: EncryptedBackupArtifact): JSONObject = JSONObject().apply {
            put("apiVersion", artifact.apiVersion)
            put("artifactId", artifact.artifactId)
            put("householdId", artifact.householdId)
            put("scope", artifact.scope)
            put("envelope", artifact.envelope)
            put("createdAtMs", artifact.createdAtMs)
            if (artifact.expiresAtMs == null) put("expiresAtMs", JSONObject.NULL)
            else put("expiresAtMs", artifact.expiresAtMs)
        }

        fun decodeMetadata(value: JSONObject): EncryptedBackupMetadata = EncryptedBackupMetadata(
            apiVersion = value.getString("apiVersion"),
            artifactId = value.getString("artifactId"),
            householdId = value.getString("householdId"),
            scope = value.getString("scope"),
            createdAtMs = value.getLong("createdAtMs"),
            expiresAtMs = value.optionalLong("expiresAtMs")
        )

        fun decodeArtifact(value: JSONObject): EncryptedBackupArtifact = EncryptedBackupArtifact(
            apiVersion = value.getString("apiVersion"),
            artifactId = value.getString("artifactId"),
            householdId = value.getString("householdId"),
            scope = value.getString("scope"),
            envelope = value.getString("envelope"),
            createdAtMs = value.getLong("createdAtMs"),
            expiresAtMs = value.optionalLong("expiresAtMs")
        )

        fun requireApiVersion(value: JSONObject) {
            require(value.getString("apiVersion") == SUNDAY_ROOM_API_V1) {
                "unsupported backup API version"
            }
        }

        fun requireSafeBackupEndpointIdentifier(value: String, fieldName: String) {
            require(value.matches(Regex("[A-Za-z0-9._-]{1,160}"))) {
                "$fieldName must use only bounded URL-safe identifier characters"
            }
        }

        fun JSONObject.optionalLong(name: String): Long? =
            if (isNull(name)) null else getLong(name)
    }
}
