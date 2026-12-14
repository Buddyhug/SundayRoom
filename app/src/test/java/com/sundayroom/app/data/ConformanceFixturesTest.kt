package com.sundayroom.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConformanceFixturesTest {
    @Test
    fun m3uXmltvStableIdsAndRulesConverge() {
        val playlist = M3uParser.parse(
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="redzone" group-title="Sports",RedZone
            https://fixture.invalid/redzone.m3u8
            #EXTINF:-1 tvg-id="news" group-title="News",News
            https://fixture.invalid/news.m3u8
            """.trimIndent()
        )
        val guide = XmlTvParser.parse(
            """
            <tv>
              <channel id="redzone"><display-name>RedZone</display-name></channel>
              <programme channel="redzone" start="20261212120000 -0500" stop="20261212130000 -0500">
                <title>Fixture game</title>
              </programme>
            </tv>
            """.trimIndent()
        )
        val provider = ProviderCatalogSnapshot(
            providerId = "fixture-provider",
            sourceRevision = "1",
            fetchedAtMs = 100L,
            channels = playlist.map { channel ->
                ProviderChannelRecord(
                    providerId = "fixture-provider",
                    sourceId = channel.id,
                    name = channel.name,
                    group = channel.group,
                    guideChannelId = channel.id,
                    language = PlaylistLanguage.ENGLISH
                )
            }
        )
        val customizedId = StableContentIds.channel("fixture-provider", "news")
        val resolved = ProviderSourceResolver.resolve(
            snapshots = listOf(provider),
            customizations = mapOf(
                customizedId to ChannelCustomization(
                    contentId = customizedId,
                    customName = "News custom",
                    customGroup = "Favorites",
                    favorite = true
                )
            ),
            rules = PlaylistRules(sort = PlaylistSort.NAME)
        )

        assertEquals(2, playlist.size)
        assertEquals("Fixture game", guide.programs.single().title)
        assertEquals(2, resolved.size)
        assertEquals("News custom", resolved.first().name)
        assertEquals("Favorites", resolved.first().group)
        assertTrue(resolved.first().favorite)
        assertFalse(resolved.first().contentId.value.contains("fixture.invalid"))
    }

    @Test
    fun xtreamFixtureAndOfflineWatchStateRemainCredentialSafe() {
        val live = XtreamParser.parseLiveStreams(
            """
            [{"stream_id":"7","name":"Fixture RedZone","category_name":"Sports","container_extension":"m3u8"}]
            """.trimIndent(),
            "https://provider.invalid:8080",
            "fixture-user",
            "fixture-password"
        )
        val status = XtreamParser.parseConnectionStatus(
            JSONObject().put("user_info", JSONObject().put("active_cons", 1).put("max_connections", 2)).toString()
        )
        val encoded = WatchStateCodec.encode(mapOf("movie-1" to MediaWatchState(positionMs = 42_000L)))
        val decoded = WatchStateCodec.decode(encoded)

        assertEquals(1, live.size)
        assertEquals(1, status.activeConnections)
        assertEquals(2, status.maxConnections)
        assertEquals(42_000L, decoded.getValue("movie-1").positionMs)
        assertFalse(WatchStateCodec.encode(decoded).contains("fixture-password"))
    }
}
