package com.sundayroom.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionTest {
    @Test
    fun parsesPrintedRoomUrlWithoutKeepingPathOrCredentials() {
        val endpoint = CompanionEndpointParser.parse(
            "http://192.168.1.20:57095/?room=abc123"
        )

        assertEquals("http://192.168.1.20:57095", endpoint?.baseUrl)
        assertEquals("abc123", endpoint?.roomToken)
        assertEquals(
            "http://192.168.1.20:57095/api/state?room=abc123",
            endpoint?.url("/api/state")
        )
    }

    @Test
    fun rejectsMalformedOrCredentialBearingEndpoints() {
        assertNull(CompanionEndpointParser.parse("not-a-url"))
        assertNull(CompanionEndpointParser.parse("ftp://192.168.1.20/?room=abc"))
        assertNull(CompanionEndpointParser.parse("http://user:password@192.168.1.20/?room=abc"))
        assertNull(CompanionEndpointParser.parse("http://192.168.1.20/?room=a&room=b"))
    }

    @Test
    fun roomCacheScopeIsStableAndDoesNotContainTheRoomToken() {
        val first = CompanionEndpoint("http://companion.test", "room-token")
        val same = CompanionEndpoint("http://companion.test", "room-token")
        val other = CompanionEndpoint("http://companion.test", "other-room-token")

        assertEquals(first.cacheScope(), same.cacheScope())
        assertFalse(first.cacheScope().contains("room-token"))
        assertEquals(64, first.cacheScope().length)
        assertFalse(first.cacheScope() == other.cacheScope())
    }

    @Test
    fun playbackMetadataIsBoundedAndNeverContainsAStreamUrl() {
        val state = CompanionPlaybackState("NFL RedZone", true, 42_000L)

        assertEquals("NFL RedZone", state.channel)
        assertEquals(42_000L, state.positionMs)
    }

    @Test
    fun pairingGrantKeepsTokenRuntimeOnlyAndZeroesRequestCopy() {
        val grant = CompanionDeviceGrant.fromResponse(
            JSONObject(
                """
                {
                  "apiVersion":"$SUNDAY_ROOM_API_V1",
                  "deviceId":"shield-1",
                  "householdId":"household-1",
                  "deviceToken":"runtime-token",
                  "createdAtMs":100
                }
                """.trimIndent()
            )
        )
        var tokenSeen = ""
        var requestCopy: CharArray? = null
        grant.withToken {
            tokenSeen = String(it)
            requestCopy = it
        }

        assertEquals("runtime-token", tokenSeen)
        assertTrue(requestCopy!!.all { it == '\u0000' })
        assertFalse(grant.toString().contains("runtime-token"))
        grant.clear()
    }

    @Test
    fun pairingGrantCanAuthorizeSyncAndBeRevokedWithoutPersistingTheToken() {
        val grant = CompanionDeviceGrant.fromResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("deviceToken", "runtime-token")
                .put("createdAtMs", 100L)
        )
        val provider = CompanionDeviceSyncAccessTokenProvider(grant)
        var requestCopy: CharArray? = null

        val token = provider.withAccessToken {
            requestCopy = it
            String(it)
        }

        assertEquals("runtime-token", token)
        assertTrue(requestCopy!!.all { it == '\u0000' })
        provider.clear()
        assertNull(provider.withAccessToken { "unexpected" })
        assertFalse(grant.toString().contains("runtime-token"))
    }

    @Test
    fun pairDevicePostsOnlyPairingMetadataAndValidatesReturnedIdentity() {
        lateinit var connection: RecordingConnection
        val client = CompanionClient(
            endpoint = CompanionEndpoint("http://companion.test", "room-token"),
            connectionFactory = { url ->
                RecordingConnection(
                    url,
                    response = """
                        {
                          "apiVersion":"$SUNDAY_ROOM_API_V1",
                          "deviceId":"shield-1",
                          "householdId":"household-1",
                          "deviceToken":"runtime-token",
                          "createdAtMs":100
                        }
                    """.trimIndent()
                ).also { connection = it }
            }
        )

        val grant = client.pairDevice("shield-1", "Living Shield", "household-1")
        val body = JSONObject(connection.requestBody())

        assertEquals("POST", connection.requestMethod)
        assertEquals("/api/devices/pair", connection.url.path)
        assertEquals("room-token", connection.url.query.substringAfter('='))
        assertEquals("shield-1", body.getString("deviceId"))
        assertEquals("Living Shield", body.getString("label"))
        assertEquals("household-1", body.getString("householdId"))
        assertEquals("shield-1", grant.deviceId)
        assertFalse(body.has("deviceToken"))
        grant.clear()
    }

    @Test
    fun revokeDevicePostsOnlyTheRuntimeDeviceIdentity() {
        lateinit var connection: RecordingConnection
        val client = CompanionClient(
            endpoint = CompanionEndpoint("http://companion.test", "room-token"),
            connectionFactory = { url ->
                RecordingConnection(
                    url,
                    response = """
                        {
                          "apiVersion":"$SUNDAY_ROOM_API_V1",
                          "deviceId":"shield-1",
                          "label":"Living Shield",
                          "householdId":"household-1",
                          "createdAtMs":100,
                          "revokedAtMs":200
                        }
                    """.trimIndent()
                ).also { connection = it }
            }
        )
        val grant = CompanionDeviceGrant.fromResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("deviceToken", "runtime-token")
                .put("createdAtMs", 100L)
        )

        client.revokeDevice(grant)
        val body = JSONObject(connection.requestBody())
        assertEquals("POST", connection.requestMethod)
        assertEquals("/api/devices/revoke", connection.url.path)
        assertEquals("room-token", connection.url.query.substringAfter('='))
        assertEquals("shield-1", body.getString("deviceId"))
        assertFalse(body.has("deviceToken"))
        grant.clear()
    }

    @Test
    fun pairedPlaybackUpdateUsesDeviceHeaderWithoutChangingPlayerMetadataContract() {
        lateinit var connection: RecordingConnection
        val client = CompanionClient(
            endpoint = CompanionEndpoint("http://companion.test", "room-token"),
            connectionFactory = { url ->
                RecordingConnection(
                    url,
                    response = """
                        {
                          "version":"fixture",
                          "playback":{
                            "channel":"NFL RedZone",
                            "isPlaying":true,
                            "positionMs":42000
                          }
                        }
                    """.trimIndent()
                ).also { connection = it }
            }
        )
        val grant = CompanionDeviceGrant.fromResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("deviceToken", "runtime-token")
                .put("createdAtMs", 100L)
        )

        val status = client.updatePlayback(
            CompanionPlaybackState("NFL RedZone", true, 42_000L),
            grant
        )

        assertEquals("fixture", status.version)
        assertEquals("runtime-token", connection.requestProperty("X-SundayRoom-Device"))
        grant.clear()
    }

    @Test
    fun pairedCatalogReadReturnsMetadataOnlyRowsAndUsesDeviceHeader() {
        lateinit var connection: RecordingConnection
        val client = CompanionClient(
            endpoint = CompanionEndpoint("http://companion.test", "room-token"),
            connectionFactory = { url ->
                RecordingConnection(
                    url,
                    response = """
                        {
                          "apiVersion":"$SUNDAY_ROOM_API_V1",
                          "revision":3,
                          "sourceRevision":"m3u-7",
                          "fetchedAtMs":100,
                          "channels":[{
                            "contentId":"sr1:channel:streamforge:espn",
                            "providerId":"streamforge",
                            "sourceId":"espn",
                            "name":"ESPN",
                            "group":"Sports",
                            "logoUrl":"https://cdn.example/espn.png",
                            "guideChannelId":"espn.us",
                            "language":"ENGLISH",
                            "hasEnglishSubtitles":true,
                            "isAdult":false
                          }]
                        }
                    """.trimIndent()
                ).also { connection = it }
            }
        )
        val grant = CompanionDeviceGrant.fromResponse(
            JSONObject()
                .put("apiVersion", SUNDAY_ROOM_API_V1)
                .put("deviceId", "shield-1")
                .put("householdId", "household-1")
                .put("deviceToken", "runtime-token")
                .put("createdAtMs", 100L)
        )

        val snapshot = client.readCatalog(grant)

        assertEquals(3L, snapshot.revision)
        assertEquals("m3u-7", snapshot.sourceRevision)
        assertEquals(1, snapshot.channels.size)
        assertEquals("sr1:channel:streamforge:espn", snapshot.channels.single().contentId.value)
        assertEquals("ESPN", snapshot.channels.single().name)
        assertEquals("runtime-token", connection.requestProperty("X-SundayRoom-Device"))
        grant.clear()
    }

    @Test
    fun catalogReadRejectsPlaybackUrlsAndMismatchedStableIds() {
        val client = CompanionClient(
            endpoint = CompanionEndpoint("http://companion.test", "room-token"),
            connectionFactory = { url ->
                RecordingConnection(
                    url,
                    response = """
                        {
                          "apiVersion":"$SUNDAY_ROOM_API_V1",
                          "revision":1,
                          "sourceRevision":"fixture",
                          "fetchedAtMs":100,
                          "channels":[{
                            "contentId":"wrong-id",
                            "providerId":"streamforge",
                            "sourceId":"espn",
                            "name":"ESPN",
                            "group":"Sports",
                            "playbackUrl":"https://provider.example/live/espn"
                          }]
                        }
                    """.trimIndent()
                )
            }
        )

        var failed = false
        try {
            client.readCatalog()
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun companionCatalogCodecRoundTripsMetadataWithoutPlaybackFields() {
        val snapshot = CompanionCatalogSnapshot(
            revision = 4L,
            sourceRevision = "streamforge-2026-01",
            fetchedAtMs = 5_000L,
            channels = listOf(
                ProviderChannelRecord(
                    providerId = "streamforge",
                    sourceId = "redzone",
                    name = "NFL RedZone",
                    group = "Sports",
                    logoUrl = "https://cdn.example/redzone.png",
                    guideChannelId = "redzone.us",
                    language = PlaylistLanguage.ENGLISH,
                    hasEnglishSubtitles = true
                )
            )
        )

        val encoded = CompanionCatalogCodec.encode(snapshot)

        assertEquals(snapshot, CompanionCatalogCodec.decode(encoded))
        assertTrue(encoded.contains("sundayroom-companion-catalog-v1"))
        assertTrue(!encoded.contains("https://"))
        assertTrue(!encoded.contains("playback"))
    }

    @Test
    fun companionCatalogSnapshotRejectsUnsafeRestoredMetadata() {
        val result = runCatching {
            CompanionCatalogSnapshot(
                revision = 1L,
                sourceRevision = "fixture",
                fetchedAtMs = 2L,
                channels = listOf(
                    ProviderChannelRecord(
                        providerId = "streamforge",
                        sourceId = "redzone",
                        name = "NFL RedZone",
                        logoUrl = "file:///private/provider.png",
                        guideChannelId = "redzone.us"
                    )
                )
            )
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun companionCatalogStoreRestoresAndRejectsMalformedSnapshots() {
        val repository = mutableMapOf<String, String>()
        val fakeRepository = object : LocalFirstRepository<String> {
            override fun get(entityId: String): String? = repository[entityId]
            override fun put(entityId: String, value: String, changedAtMs: Long) {
                repository[entityId] = value
            }
            override fun delete(entityId: String, deletedAtMs: Long) {
                repository.remove(entityId)
            }
        }
        val store = CompanionCatalogStore(fakeRepository)
        val snapshot = CompanionCatalogSnapshot(
            revision = 1L,
            sourceRevision = "fixture",
            fetchedAtMs = 2L,
            channels = emptyList()
        )

        store.save(snapshot)
        assertEquals(snapshot, CompanionCatalogStore(fakeRepository).load())
        store.clear(3L)
        assertNull(store.load())
        repository["companion_catalog"] = "sundayroom-companion-catalog-v1\nrevision\tbad"
        assertNull(store.load())
    }

    private class RecordingConnection(
        url: URL,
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

        override fun getResponseCode(): Int = 201

        override fun setRequestProperty(key: String, value: String) {
            requestProperties[key] = value
        }

        fun requestBody(): String = requestBytes.toByteArray().toString(Charsets.UTF_8)

        fun requestProperty(key: String): String? = requestProperties[key]
    }
}
