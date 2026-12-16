package com.sundayroom.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpEncryptedBackupEndpointTest {
    @Test
    fun listSendsHouseholdAndBearerTokenAndReturnsMetadataOnly() {
        lateinit var connection: RecordingConnection
        val endpoint = endpoint(
            response = """
                {
                  "apiVersion":"$SUNDAY_ROOM_API_V1",
                  "backups":[{
                    "apiVersion":"$SUNDAY_ROOM_API_V1",
                    "artifactId":"backup-1",
                    "householdId":"household-1",
                    "scope":"household-directory",
                    "createdAtMs":100,
                    "expiresAtMs":200
                  }]
                }
            """.trimIndent()
        ) { created -> connection = created }

        val backups = endpoint.list("household-1", "fixture-token".toCharArray())

        assertEquals("GET", connection.requestMethod)
        assertEquals("/api/v1/backups", connection.url.path)
        assertEquals("household-1", connection.url.query.substringAfter('='))
        assertEquals("Bearer fixture-token", connection.getRequestProperty("Authorization"))
        assertEquals("backup-1", backups.single().artifactId)
        assertEquals("household-directory", backups.single().scope)
    }

    @Test
    fun putEncodesOpaqueEnvelopeAndDecodesReturnedMetadata() {
        lateinit var connection: RecordingConnection
        val endpoint = endpoint(
            response = """
                {
                  "apiVersion":"$SUNDAY_ROOM_API_V1",
                  "backup":{
                    "apiVersion":"$SUNDAY_ROOM_API_V1",
                    "artifactId":"backup-1",
                    "householdId":"household-1",
                    "scope":"household-directory",
                    "createdAtMs":100,
                    "expiresAtMs":200
                  }
                }
            """.trimIndent()
        ) { created -> connection = created }

        val result = endpoint.put(artifact(), "fixture-token".toCharArray())
        val body = JSONObject(connection.requestBody())

        assertEquals("POST", connection.requestMethod)
        assertEquals("/api/v1/backups", connection.url.path)
        assertEquals("Bearer fixture-token", connection.getRequestProperty("Authorization"))
        assertEquals("backup-1", body.getString("artifactId"))
        assertEquals(artifact().envelope, body.getString("envelope"))
        assertEquals("backup-1", result.artifactId)
    }

    @Test
    fun missingBackupIsAReadMissAndDeleteReturnsServerDecision() {
        lateinit var connection: RecordingConnection
        val missing = endpoint(response = "", statusCode = 404) { created -> connection = created }

        assertNull(missing.get("household-1", "backup-1", "fixture-token".toCharArray()))
        assertEquals("GET", connection.requestMethod)

        val deleted = endpoint(
            response = """{"apiVersion":"$SUNDAY_ROOM_API_V1","deleted":true}""",
        ) { created -> connection = created }
        assertTrue(deleted.delete("household-1", "backup-1", "fixture-token".toCharArray()))
        assertEquals("DELETE", connection.requestMethod)

        val notDeleted = endpoint(response = "", statusCode = 404)
        assertFalse(notDeleted.delete("household-1", "backup-1", "fixture-token".toCharArray()))
    }

    @Test
    fun baseUrlRejectsCredentialsAndUnsafeIdentifiers() {
        assertTrue(runCatching {
            HttpEncryptedBackupEndpoint(URL("https://user:password@example.test"))
        }.exceptionOrNull() is IllegalArgumentException)

        val endpoint = endpoint(
            response = """{"apiVersion":"$SUNDAY_ROOM_API_V1","backups":[]}"""
        )
        assertTrue(runCatching {
            endpoint.list("household://secret", "fixture-token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            endpoint.list("household?escape", "fixture-token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            endpoint.get("household-1", "backup/escape", "fixture-token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            endpoint.put(artifact().copy(artifactId = "backup/escape"), "fixture-token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
    }

    private fun endpoint(
        response: String,
        statusCode: Int = 200,
        onConnection: (RecordingConnection) -> Unit = {}
    ): HttpEncryptedBackupEndpoint = HttpEncryptedBackupEndpoint(
        baseUrl = URL("http://backup.test"),
        connectTimeoutMs = 2_000,
        readTimeoutMs = 2_000,
        connectionFactory = { url ->
            RecordingConnection(url, statusCode, response).also(onConnection)
        }
    )

    private fun artifact(): EncryptedBackupArtifact = EncryptedBackupArtifact(
        artifactId = "backup-1",
        householdId = "household-1",
        scope = "household-directory",
        envelope = "sundayroom-backup-v1\nhousehold-directory\n000000000000000000000000\n" + "a".repeat(32),
        createdAtMs = 100L,
        expiresAtMs = 200L
    )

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
