package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistParserTest {
    @Test
    fun parsesRedZoneMetadataAndUrl() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="redzone" tvg-name="NFL RedZone" group-title="Sports",Fallback name
            https://example.test/redzone.m3u8
        """.trimIndent()

        val channels = M3uParser.parse(playlist)

        assertEquals(1, channels.size)
        assertEquals("redzone", channels.single().id)
        assertEquals("NFL RedZone", channels.single().name)
        assertEquals("Sports", channels.single().group)
        assertEquals(ProviderSourceKind.M3U, channels.single().providerKind)
        assertTrue(channels.single().url.endsWith("redzone.m3u8"))
    }

    @Test
    fun parsesLanguageSubtitleAndAdultMetadataForRules() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-language="Spanish" tvg-subtitles="English" group-title="Noticias",Noticias ES
            https://example.test/news-es.m3u8
            #EXTINF:-1 group-title="Adult",Late Night
            https://example.test/adult.m3u8
        """.trimIndent()

        val channels = M3uParser.parse(playlist)

        assertEquals(PlaylistLanguage.SPANISH, channels[0].language)
        assertTrue(channels[0].hasEnglishSubtitles)
        assertTrue(channels[1].isAdult)
    }

    @Test
    fun ignoresDuplicateUrls() {
        val playlist = """
            #EXTINF:-1,One
            https://example.test/stream.m3u8
            #EXTINF:-1,Two
            https://example.test/stream.m3u8
        """.trimIndent()

        assertEquals(1, M3uParser.parse(playlist).size)
    }

    @Test
    fun playlistStoreKeepsProviderIdentityWhenPresent() {
        val channel = PlaylistChannel(
            id = "redzone",
            name = "NFL RedZone",
            url = "https://provider.example/live/user/secret/99.ts",
            group = "Sports",
            providerStreamId = "99",
            providerExtension = "ts",
            providerKind = ProviderSourceKind.XTREAM
        )

        val restored = PlaylistStore.decode(PlaylistStore.encode(listOf(channel))).single()

        assertEquals("99", restored.providerStreamId)
        assertEquals("ts", restored.providerExtension)
        assertEquals(ProviderSourceKind.XTREAM, restored.providerKind)
    }

    @Test
    fun playlistStoreInfersXtreamForLegacyRows() {
        val legacyRow = listOf(
            "redzone",
            "NFL RedZone",
            "https://example.test/live",
            "Sports",
            "",
            "99",
            "ts"
        ).joinToString("\u001f")

        val restored = PlaylistStore.decode(legacyRow).single()

        assertEquals(ProviderSourceKind.XTREAM, restored.providerKind)
    }

    @Test
    fun playlistStoreBoundsCachedRowsWhileRetainingRedZone() {
        val channels = (0 until 4).map { index ->
            PlaylistChannel("channel-$index", "Channel $index", "https://example.test/$index")
        } + PlaylistChannel("redzone", "NFL RedZone", "https://example.test/redzone")

        val restored = PlaylistStore.decode(PlaylistStore.encode(channels), maxChannels = 3)

        assertEquals(3, restored.size)
        assertTrue(restored.any { it.name == "NFL RedZone" })
    }

    @Test
    fun prioritizesFavoritesThenRedZoneAndCapsTheUiList() {
        val channels = listOf(
            PlaylistChannel("other", "Movie", "https://example.test/movie"),
            PlaylistChannel("redzone", "NFL RedZone", "https://example.test/redzone"),
            PlaylistChannel("favorite", "News", "https://example.test/news")
        )

        val ordered = ChannelOrdering.prioritize(
            channels,
            favoriteUrls = setOf("https://example.test/news"),
            maxChannels = 2
        )

        assertEquals(listOf("News", "NFL RedZone"), ordered.map { it.name })
    }

    @Test
    fun handlesCommasInsideQuotedAttributesAndExtGrp() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-name="Sports, Live",Channel label
            #EXTGRP:Sports
            https://example.test/live.m3u8
        """.trimIndent()

        val channel = M3uParser.parse(playlist).single()

        assertEquals("Sports, Live", channel.name)
        assertEquals("Sports", channel.group)
    }

    @Test
    fun boundsLargePlaylistsWhileRetainingRedZone() {
        val playlist = buildString {
            appendLine("#EXTM3U")
            repeat(4) { index ->
                appendLine("#EXTINF:-1,Channel $index")
                appendLine("https://example.test/$index.m3u8")
            }
            appendLine("#EXTINF:-1 group-title=\"Sports\",NFL RedZone")
            appendLine("https://example.test/redzone.m3u8")
        }

        val channels = M3uParser.parse(playlist, maxChannels = 3)

        assertEquals(3, channels.size)
        assertTrue(channels.any { it.name == "NFL RedZone" })
    }

    @Test
    fun filtersChannelsBySearchAndGroup() {
        val channels = listOf(
            PlaylistChannel("redzone", "NFL RedZone", "https://example.test/redzone", "Sports"),
            PlaylistChannel("news", "Morning News", "https://example.test/news", "News"),
            PlaylistChannel("sports2", "College Football", "https://example.test/college", "Sports")
        )

        assertEquals(
            listOf("NFL RedZone"),
            ChannelFilter.filter(channels, "red", "Sports").map { it.name }
        )
        assertEquals(
            listOf("Morning News"),
            ChannelFilter.filter(channels, "", "News").map { it.name }
        )
        assertEquals(
            listOf("All groups", "News", "Sports"),
            ChannelFilter.groups(channels)
        )
    }

    @Test
    fun excludesAdultCategoriesWhenSafetyFilterIsEnabled() {
        val channels = listOf(
            PlaylistChannel("sports", "NFL RedZone", "https://example.test/sports", "Sports"),
            PlaylistChannel("adult", "Late Night", "https://example.test/adult", "Adult")
        )

        assertEquals(
            listOf("NFL RedZone"),
            ChannelFilter.filter(channels, "", ChannelFilter.ALL_GROUP, excludeAdult = true).map { it.name }
        )
        assertEquals(2, ChannelFilter.filter(channels, "", ChannelFilter.ALL_GROUP).size)
    }

    @Test
    fun appliesPlaylistRulesWithoutChangingChannelUrls() {
        val channels = listOf(
            PlaylistChannel(
                "en-news",
                "English News",
                "https://example.test/en",
                "News",
                language = PlaylistLanguage.ENGLISH
            ),
            PlaylistChannel(
                "es-news",
                "Spanish News",
                "https://example.test/es",
                "News",
                language = PlaylistLanguage.SPANISH
            ),
            PlaylistChannel(
                "foreign",
                "Dutch News",
                "https://example.test/nl",
                "News",
                language = PlaylistLanguage.FOREIGN,
                hasEnglishSubtitles = true
            )
        )

        val visible = ChannelFilter.filterByRules(
            channels,
            query = "",
            selectedGroup = ChannelFilter.ALL_GROUP,
            rules = PlaylistRules(languageMode = PlaylistLanguageMode.ENGLISH_OR_SUBTITLED_FOREIGN)
        )

        assertEquals(listOf("https://example.test/en", "https://example.test/nl"), visible.map { it.url })
    }
}
