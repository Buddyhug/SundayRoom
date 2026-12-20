package com.sundayroom.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FantasyPlayEventsTransportTest {
    @Test
    fun runtimeTransportSendsBearerWithoutRetainingItInToString() {
        lateinit var connection: RecordingConnection
        val transport = HttpFantasyPlayEventTransport(
            endpoint = URL("https://events.example.test/v1/plays"),
            accessToken = "runtime-secret".toCharArray(),
            connectionFactory = { url ->
                RecordingConnection(url, 200, "{\"events\":[]}").also { connection = it }
            }
        )

        assertEquals("{\"events\":[]}", transport.get())
        assertEquals("Bearer runtime-secret", connection.requestProperty("Authorization"))
        assertFalse(transport.toString().contains("runtime-secret"))
        transport.clear()
        val error = runCatching { transport.get() }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
    }

    @Test
    fun apiKeyModeUsesExplicitHeader() {
        lateinit var connection: RecordingConnection
        val transport = HttpFantasyPlayEventTransport(
            endpoint = URL("https://events.example.test/v1/plays"),
            accessToken = "api-key".toCharArray(),
            authHeader = FantasyEventAuthHeader.API_KEY,
            connectionFactory = { url ->
                RecordingConnection(url, 200, "{\"events\":[]}").also { connection = it }
            }
        )

        transport.get()

        assertEquals("api-key", connection.requestProperty("X-API-Key"))
        assertEquals(null, connection.requestProperty("Authorization"))
        transport.clear()
    }

    @Test
    fun endpointRejectsInsecureOrCredentialBearingAddresses() {
        assertTrue(runCatching {
            HttpFantasyPlayEventTransport(URL("http://events.example.test/plays"), "token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            HttpFantasyPlayEventTransport(URL("https://user:pass@events.example.test/plays"), "token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            HttpFantasyPlayEventTransport(URL("https://events.example.test/plays?token=secret"), "token".toCharArray())
        }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun providerErrorsAreStatusOnlyAndClassified() {
        val transport = HttpFantasyPlayEventTransport(
            endpoint = URL("https://events.example.test/v1/plays"),
            accessToken = "token".toCharArray(),
            connectionFactory = { url -> RecordingConnection(url, 401, "{}") }
        )

        val error = runCatching { transport.get() }.exceptionOrNull()

        assertTrue(error is FantasyEventTransportException)
        assertFalse((error as FantasyEventTransportException).retryable)
        assertEquals("fantasy event provider request failed", error.message)
        transport.clear()
    }

    private class RecordingConnection(
        url: URL,
        private val statusCode: Int,
        response: String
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

        override fun setRequestProperty(key: String, value: String) {
            requestProperties[key] = value
        }

        fun requestProperty(key: String): String? = requestProperties[key]
    }
}
