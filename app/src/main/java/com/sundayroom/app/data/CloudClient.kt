package com.sundayroom.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class CloudClientException(
    message: String,
    val retryable: Boolean = false,
    cause: Throwable? = null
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

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        session: CloudSession? = null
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
            if (responseCode !in 200..299) {
                throw CloudClientException("cloud request failed", responseCode == 408 || responseCode == 429 || responseCode >= 500)
            }
            try {
                JSONObject(connection.inputStream.bufferedReader().use { it.readText().take(MAX_RESPONSE_CHARS) })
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

    private companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 2_000
        const val DEFAULT_READ_TIMEOUT_MS = 3_000
        const val MAX_RESPONSE_CHARS = 64 * 1024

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
