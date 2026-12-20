package com.sundayroom.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class HttpSyncEndpointTest {
    @Test
    fun pullSendsBearerTokenAndDecodesPage() {
        lateinit var connection: RecordingConnection
        val endpoint = endpoint(
            response = """
                {
                  "apiVersion":"$SUNDAY_ROOM_API_V1",
                  "cursor":"cursor-2",
                  "changes":[{
                    "apiVersion":"$SUNDAY_ROOM_API_V1",
                    "entityType":"FAVORITE",
                    "entityId":"channel-1",
                    "profileId":"profile-1",
                    "version":{"revision":2,"changedAtMs":20,"deviceId":"device-2"},
                    "payload":"saved"
                  }],
                  "resets":[]
                }
                """.trimIndent()
        ) { created -> connection = created }
        val page = endpoint.pull("profile-1", null, "fixture-token".toCharArray())

        assertEquals("POST", connection.requestMethod)
        assertEquals("/api/v1/sync/pull", connection.url.path)
        assertEquals("Bearer fixture-token", connection.getRequestProperty("Authorization"))
        val body = JSONObject(connection.requestBody())
        assertEquals(SUNDAY_ROOM_API_V1, body.getString("apiVersion"))
        assertEquals("profile-1", body.getString("profileId"))
        assertEquals("cursor", JSONObject.NULL, body.get("cursor"))
        assertEquals("cursor-2", page.cursor)
        assertEquals("saved", page.changes.single().payload)
        assertEquals("device-2", page.changes.single().version.deviceId)
    }

    @Test
    fun cloudScopedEndpointSendsHouseholdHeaderAlongsideBearerToken() {
        lateinit var connection: RecordingConnection
        val endpoint = HttpSyncEndpoint(
            baseUrl = URL("https://cloud.test"),
            payloadCodec = StringPayloadCodec,
            householdId = "home",
            connectionFactory = { url ->
                RecordingConnection(
                    url,
                    200,
                    """{"apiVersion":"$SUNDAY_ROOM_API_V1","cursor":"0","changes":[],"resets":[]}"""
                ).also { connection = it }
            }
        )

        endpoint.pull("profile-1", null, "fixture-token".toCharArray())

        assertEquals("Bearer fixture-token", connection.getRequestProperty("Authorization"))
        assertEquals("home", connection.getRequestProperty("X-SundayRoom-Household"))
    }

    @Test
    fun pushEncodesChangesAndDecodesAcknowledgements() {
        lateinit var connection: RecordingConnection
        val endpoint = endpoint(
            response = """
                {
                  "apiVersion":"$SUNDAY_ROOM_API_V1",
                  "acknowledgedChanges":[{
                    "apiVersion":"$SUNDAY_ROOM_API_V1",
                    "entityType":"FAVORITE",
                    "entityId":"channel-1",
                    "profileId":"profile-1",
                    "version":{"revision":3,"changedAtMs":30,"deviceId":"device-1"},
                    "payload":"saved"
                  }],
                  "acknowledgedResets":[],
                  "serverPage":null
                }
                """.trimIndent()
        ) { created -> connection = created }
        val result = endpoint.push(
            profileId = "profile-1",
            changes = listOf(favorite("saved")),
            resets = emptyList(),
            accessToken = "fixture-token".toCharArray()
        )

        assertEquals("/api/v1/sync/push", connection.url.path)
        assertEquals("Bearer fixture-token", connection.getRequestProperty("Authorization"))
        val body = JSONObject(connection.requestBody())
        assertEquals("profile-1", body.getString("profileId"))
        assertEquals("channel-1", body.getJSONArray("changes").getJSONObject(0).getString("entityId"))
        assertEquals("channel-1", result.acknowledgedChanges.single().entityId)
        assertEquals("saved", result.acknowledgedChanges.single().payload)
    }

    @Test
    fun statusClassificationDoesNotRetryAuthorizationFailures() {
        val endpoint = endpoint(response = "{}", statusCode = 401)
        val error = runCatching {
            endpoint.pull("profile-1", null, "fixture-token".toCharArray())
        }.exceptionOrNull()

        assertTrue(error is SyncTransportException)
        assertFalse((error as SyncTransportException).retryable)
        assertTrue(error.message!!.contains("401"))
    }

    @Test
    fun baseUrlRejectsEmbeddedCredentials() {
        val error = runCatching {
            HttpSyncEndpoint<String>(URL("https://user:password@example.test"), StringPayloadCodec)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun payloadRejectsProviderUrlsAndSecretFieldsBeforeSending() {
        val endpoint = endpoint(response = "{}")
        val error = runCatching {
            endpoint.push(
                profileId = "profile-1",
                changes = listOf(favorite("{\"stream_url\":\"https://provider.test/live\"}")),
                resets = emptyList(),
                accessToken = "fixture-token".toCharArray()
            )
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun payloadSafetyAcceptsBoundedMetadataWithoutUrls() {
        assertEquals("favorite=true", SyncPayloadSafety.requireSafe("favorite=true"))
        val error = runCatching {
            SyncPayloadSafety.requireSafe("apiKey=fixture")
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }

    private fun endpoint(
        response: String,
        statusCode: Int = 200,
        onConnection: (RecordingConnection) -> Unit = {}
    ): HttpSyncEndpoint<String> = HttpSyncEndpoint(
        baseUrl = URL("http://sync.test"),
        payloadCodec = StringPayloadCodec,
        connectTimeoutMs = 2_000,
        readTimeoutMs = 2_000,
        connectionFactory = { url ->
            RecordingConnection(url, statusCode, response).also(onConnection)
        }
    )

    private fun favorite(payload: String): SyncEntity<String> = SyncEntity(
        entityType = SyncEntityType.FAVORITE,
        entityId = "channel-1",
        profileId = "profile-1",
        version = SyncVersion(3, 30, "device-1"),
        payload = payload
    )

    private object StringPayloadCodec : SyncPayloadJsonCodec<String> {
        override fun encode(payload: String): String = payload

        override fun decode(encoded: String): String = encoded
    }

    private class RecordingConnection(
        url: URL,
        private val statusCode: Int,
        response: String
    ) : HttpURLConnection(url) {
        private val requestBytes = ByteArrayOutputStream()
        private val responseBytes = response.toByteArray(Charsets.UTF_8)

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getOutputStream(): ByteArrayOutputStream = requestBytes

        override fun getInputStream(): ByteArrayInputStream = ByteArrayInputStream(responseBytes)

        override fun getResponseCode(): Int = statusCode

        fun requestBody(): String = requestBytes.toByteArray().toString(Charsets.UTF_8)
    }
}
