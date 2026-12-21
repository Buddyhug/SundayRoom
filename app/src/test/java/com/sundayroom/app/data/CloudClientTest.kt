package com.sundayroom.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudClientTest {
    @Test
    fun cloudSessionKeepsTokenRuntimeOnlyAndRedacted() {
        val session = CloudSession.fromAccountResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("token", "account-token")
                .put("householdId", "home")
        )
        var requestCopy: CharArray? = null
        session.withToken {
            requestCopy = it
            String(it)
        }

        assertTrue(requestCopy!!.all { it == '\u0000' })
        assertFalse(session.toString().contains("account-token"))
        session.clear()
        assertNull(session.withToken { "unexpected" })
    }

    @Test
    fun serverConflictExposesOnlySafeErrorCodeAndRevision() {
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(
                url,
                "{\"error\":\"catalog_conflict\",\"currentRevision\":7,\"redacted\":true}",
                statusCode = 409
            )
        }
        val session = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "runtime-token").put("householdId", "home")
        )

        val error = runCatching { client.catalog(session) }.exceptionOrNull()

        assertTrue(error is CloudClientException)
        assertEquals("catalog_conflict", (error as CloudClientException).code)
        assertEquals(7, error.currentRevision)
        assertFalse(error.message!!.contains("runtime-token"))
        session.clear()
    }

    @Test
    fun registerPostsCredentialsOnlyToTheRuntimeRequest() {
        lateinit var connection: RecordingConnection
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(
                url,
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("token", "account-token")
                    .put("householdId", "home")
                    .toString()
            ).also { connection = it }
        }
        val password = "long-runtime-password".toCharArray()

        val session = client.register("owner@example.test", password, "Home")

        assertEquals("POST", connection.requestMethod)
        assertNull(connection.requestProperty("Authorization"))
        assertEquals("owner@example.test", JSONObject(connection.requestBody()).getString("email"))
        assertEquals("long-runtime-password", JSONObject(connection.requestBody()).getString("password"))
        assertEquals("home", session.householdId)
        password.fill('\u0000')
        session.clear()
    }

    @Test
    fun pairDeviceUsesAccountAuthorizationAndReturnsDeviceSession() {
        lateinit var connection: RecordingConnection
        val client = CloudClient(URL("http://cloud.test")) { url ->
            RecordingConnection(
                url,
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("deviceId", "shield-1")
                    .put("householdId", "home")
                    .put("deviceToken", "device-token")
                    .toString()
            ).also { connection = it }
        }
        val account = CloudSession.fromAccountResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("token", "account-token")
                .put("householdId", "home")
        )

        val device = client.pairDevice(account, "shield-1", "Living Shield")
        val body = JSONObject(connection.requestBody())

        assertEquals("/api/v1/devices/pair", connection.url.path)
        assertEquals("Bearer account-token", connection.requestProperty("Authorization"))
        assertEquals("home", connection.requestProperty("X-SundayRoom-Household"))
        assertEquals("shield-1", body.getString("deviceId"))
        assertEquals("Living Shield", body.getString("label"))
        assertFalse(body.has("deviceToken"))
        assertEquals("shield-1", device.deviceId)
        assertFalse(device.toString().contains("device-token"))
        account.clear()
        device.clear()
    }

    @Test
    fun rotateReplacesSessionAndLogoutClearsIt() {
        val connections = ArrayDeque(
            listOf(
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("token", "rotated-token")
                    .put("householdId", "home")
                    .toString(),
                JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("loggedOut", true).toString()
            )
        )
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(url, connections.removeFirst())
        }
        val original = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "old-token").put("householdId", "home")
        )

        val rotated = client.rotate(original)
        assertNull(original.withToken { "unexpected" })
        assertEquals("home", rotated.householdId)
        client.logout(rotated)
        assertNull(rotated.withToken { "unexpected" })
    }

    @Test
    fun householdResponseIsTypedWithoutReturningSecrets() {
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(
                url,
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("household", JSONObject().put("householdId", "home").put("name", "Home").put("createdAtMs", 1))
                    .put("profiles", listOf(JSONObject().put("profileId", "home").put("name", "Home").put("createdAtMs", 1)))
                    .put("devices", listOf(JSONObject().put("deviceId", "shield-1").put("label", "Shield").put("revoked", false).put("createdAtMs", 2)))
                    .toString()
            )
        }
        val session = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "runtime-token").put("householdId", "home")
        )

        val household = client.household(session)

        assertEquals("Home", household.name)
        assertEquals(listOf("home"), household.profiles.map { it.profileId })
        assertEquals(listOf("shield-1"), household.devices.map { it.deviceId })
        session.clear()
    }

    @Test
    fun studioStateUsesVersionedMetadataWithoutPlaybackFields() {
        lateinit var connection: RecordingConnection
        val response = JSONObject()
            .put("apiVersion", SUNDAY_ROOM_API_V1)
            .put("revision", 3)
            .put("rules", org.json.JSONArray().put(
                JSONObject()
                    .put("id", "sports")
                    .put("name", "Sports")
                    .put("rules", JSONObject().put("sort", "favorite").put("excludeAdult", true).put("dedupe", true).put("favoritesOnly", true))
            ))
            .put("customizations", org.json.JSONArray().put(
                JSONObject()
                    .put("contentId", "sr1:channel:provider-a:redzone")
                    .put("name", "Sunday Room RedZone")
                    .put("group", "Sunday Sports")
                    .put("guideChannelId", "redzone")
                    .put("hidden", false)
                    .put("favorite", true)
                    .put("logoUrl", "https://cdn.example.test/logo.png")
            ))
            .put("sourceHealth", JSONObject().put("provider-a", "healthy"))
            .toString()
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(url, response).also { connection = it }
        }
        val session = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "runtime-token").put("householdId", "home")
        )

        val state = client.studioState(session)

        assertEquals(3, state.revision)
        assertEquals("Sports", state.rules.single().name)
        assertEquals("Sunday Room RedZone", state.customizations.single().name)
        assertEquals("healthy", state.sourceHealth["provider-a"])
        client.updateStudioState(session, state, 3)
        assertEquals("POST", connection.requestMethod)
        assertFalse(connection.requestBody().contains("playback"))
        assertFalse(connection.requestBody().contains("token"))
        session.clear()
    }

    @Test
    fun catalogUsesStableMetadataAndNeverSendsPlaybackFields() {
        lateinit var connection: RecordingConnection
        val response = JSONObject()
            .put("apiVersion", SUNDAY_ROOM_API_V1)
            .put("revision", 2)
            .put("sourceRevision", "source-a")
            .put("fetchedAtMs", 10)
            .put("channels", org.json.JSONArray().put(
                JSONObject()
                    .put("contentId", "sr1:channel:provider-a:redzone")
                    .put("providerId", "provider-a")
                    .put("sourceId", "redzone")
                    .put("name", "RedZone")
                    .put("group", "Sports")
                    .put("logoUrl", "https://cdn.example.test/redzone.png")
                    .put("guideChannelId", "redzone")
                    .put("language", "english")
                    .put("hasEnglishSubtitles", true)
                    .put("isAdult", false)
            ))
            .toString()
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(url, response).also { connection = it }
        }
        val session = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "runtime-token").put("householdId", "home")
        )

        val catalog = client.catalog(session)

        assertEquals(2, catalog.revision)
        assertEquals("sr1:channel:provider-a:redzone", catalog.channels.single().contentId)
        client.updateCatalog(session, catalog, 2)
        assertEquals("POST", connection.requestMethod)
        assertFalse(connection.requestBody().contains("playback"))
        assertFalse(connection.requestBody().contains("streamUrl"))
        session.clear()
    }

    @Test
    fun cloudClientBuildsHouseholdScopedSyncEndpoint() {
        lateinit var connection: RecordingConnection
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(
                url,
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("cursor", "cursor-1")
                    .put("changes", org.json.JSONArray())
                    .put("resets", org.json.JSONArray())
                    .toString()
            ).also { connection = it }
        }
        val session = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "runtime-token").put("householdId", "home")
        )

        val endpoint = client.syncEndpoint(session, StringPayloadCodec)
        val page = endpoint.pull("home", null, "runtime-token".toCharArray())

        assertEquals("cursor-1", page.cursor)
        assertEquals("Bearer runtime-token", connection.requestProperty("Authorization"))
        assertEquals("home", connection.requestProperty("X-SundayRoom-Household"))
        session.clear()
    }

    @Test
    fun cloudBackupListUploadAndDownloadStayHouseholdScoped() {
        val responses = ArrayDeque(
            listOf(
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("backups", JSONArray().put(
                        JSONObject()
                            .put("backupId", "backup-1")
                            .put("algorithm", "AES-256-GCM")
                            .put("keyRef", "shield-key")
                            .put("createdAtMs", 10)
                    ))
                    .toString(),
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("backupId", "backup-1")
                    .put("stored", true)
                    .toString(),
                JSONObject()
                    .put("apiVersion", SUNDAY_ROOM_API_V1)
                    .put("backupId", "backup-1")
                    .put("algorithm", "AES-256-GCM")
                    .put("keyRef", "shield-key")
                    .put("ciphertextBase64", "A".repeat(40))
                    .put("createdAtMs", 10)
                    .toString()
            )
        )
        val connections = mutableListOf<RecordingConnection>()
        val client = CloudClient(URL("https://cloud.test")) { url ->
            RecordingConnection(url, responses.removeFirst()).also(connections::add)
        }
        val session = CloudSession.fromAccountResponse(
            JSONObject().put("apiVersion", SUNDAY_ROOM_API_V1).put("token", "runtime-token").put("householdId", "home")
        )
        val backup = CloudBackupEnvelope("backup-1", "AES-256-GCM", "shield-key", "A".repeat(40), 10)

        assertEquals("backup-1", client.listBackups(session).single().backupId)
        assertEquals("backup-1", client.uploadBackup(session, backup))
        assertEquals(backup, client.downloadBackup(session, "backup-1"))
        assertEquals("home", connections[1].requestProperty("X-SundayRoom-Household"))
        assertTrue(connections[1].requestBody().contains("ciphertextBase64"))
        assertFalse(connections[1].requestBody().contains("runtime-token"))
        assertEquals("/api/v1/backups/backup-1", connections[2].url.path)
        session.clear()
    }

    @Test
    fun cloudBackupRejectsUrlsAndUnsupportedAlgorithmsBeforeTransport() {
        assertFails { CloudBackupMetadata("backup-1", "AES-128-GCM", "shield-key", 1) }
        assertFails { CloudBackupMetadata("backup-1", "AES-256-GCM", "https://key", 1) }
        assertFails { CloudBackupEnvelope("backup-1", "AES-256-GCM", "shield-key", "too-short", 1) }
        assertFails { CloudBackupEnvelope("backup-1", "AES-256-GCM", "shield-key", "A".repeat(40), -1) }
    }

    @Test
    fun cloudSessionTransportUsesEphemeralTokenAndStopsAfterClear() {
        val session = CloudSession.fromDeviceResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "home")
                .put("deviceToken", "device-token")
        )
        var requestToken: CharArray? = null
        val endpoint = object : AuthenticatedSyncEndpoint<String> {
            override fun pull(profileId: String, cursor: String?, accessToken: CharArray): SyncPage<String> {
                requestToken = accessToken
                assertEquals("device-token", String(accessToken))
                return SyncPage(cursor = "cursor-1", changes = emptyList())
            }

            override fun push(
                profileId: String,
                changes: List<SyncEntity<String>>,
                resets: List<HistoryReset>,
                accessToken: CharArray
            ): SyncPushResult<String> = SyncPushResult()
        }
        val transport = CloudSessionSyncTransport(endpoint, session)

        assertEquals("cursor-1", transport.pull("home", null).cursor)
        assertTrue(requestToken!!.all { it == '\u0000' })
        transport.clear()

        var failed = false
        try {
            transport.pull("home", null)
        } catch (error: SyncTransportException) {
            failed = true
            assertFalse(error.retryable)
        }
        assertTrue(failed)
    }

    private class RecordingConnection(
        url: URL,
        response: String,
        private val statusCode: Int = 200
    ) : HttpURLConnection(url) {
        private val requestBytes = ByteArrayOutputStream()
        private val responseBytes = response.toByteArray(Charsets.UTF_8)
        private val requestProperties = mutableMapOf<String, String>()

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getOutputStream(): ByteArrayOutputStream = requestBytes

        override fun getInputStream(): ByteArrayInputStream = ByteArrayInputStream(responseBytes)

        override fun getResponseCode(): Int = statusCode

        override fun getErrorStream(): ByteArrayInputStream? =
            if (statusCode !in 200..299) ByteArrayInputStream(responseBytes) else null

        override fun setRequestProperty(key: String, value: String) {
            requestProperties[key] = value
        }

        fun requestBody(): String = requestBytes.toByteArray().toString(Charsets.UTF_8)

        fun requestProperty(key: String): String? = requestProperties[key]
    }

    private object StringPayloadCodec : SyncPayloadJsonCodec<String> {
        override fun encode(payload: String): String = payload

        override fun decode(encoded: String): String = encoded
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected validation failure")
        } catch (_: IllegalArgumentException) {
        }
    }
}
