package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamParserTest {
    @Test
    fun parsesLiveStreamsAndBuildsEncodedUrls() {
        val channels = XtreamParser.parseLiveStreams(
            """
            [
              {"stream_id":"42","name":"ESPN","category_name":"Sports","epg_channel_id":"espn.us","stream_icon":"https://img.example/espn.png","container_extension":"m3u8"},
              {"stream_id":"99","name":"NFL RedZone","category_name":"Sports","epg_channel_id":"redzone.us","container_extension":"ts"}
            ]
            """.trimIndent(),
            "http://provider.example:8080",
            "user name",
            "p@ss/word"
        )

        assertEquals(2, channels.size)
        assertEquals("NFL RedZone", channels.first().name)
        assertEquals("redzone.us", channels.first().id)
        assertEquals("99", channels.first().providerStreamId)
        assertEquals("ts", channels.first().providerExtension)
        assertEquals(ProviderSourceKind.XTREAM, channels.first().providerKind)
        assertEquals(
            "http://provider.example:8080/live/user%20name/p%40ss%2Fword/99.ts",
            channels.first().url
        )
        assertEquals("https://img.example/espn.png", channels.last().logoUrl)
        assertTrue(channels.last().url.endsWith("/42.m3u8"))
    }

    @Test
    fun normalizesLabeledProviderAddressAndApiEndpoint() {
        assertEquals(
            "https://provider.example",
            XtreamServerAddress.normalize("url: https://provider.example/player_api.php?username=ignored")
        )
        assertEquals(
            "http://provider.example:8080",
            XtreamServerAddress.normalize("provider.example:8080/")
        )
    }

    @Test(expected = XtreamException::class)
    fun rejectsPlaceholderProviderAddress() {
        XtreamServerAddress.normalize("https://provider.example:8080")
    }

    @Test
    fun parsesVodAndSeriesCatalogsIntoPlayableMediaCards() {
        val movies = XtreamParser.parseVodStreams(
            """
            [{"stream_id":"7","name":"Blue Hour","category_name":"Drama","container_extension":"mp4","stream_icon":"https://img/movie.png"}]
            """.trimIndent(),
            "https://provider.example",
            "user",
            "pass"
        )
        val series = XtreamParser.parseSeries(
            """
            [{"series_id":"21","name":"Archer","category_name":"Comedy","cover":"https://img/series.png"}]
            """.trimIndent()
        )

        assertEquals("https://provider.example/movie/user/pass/7.mp4", movies.single().playbackUrl)
        assertEquals("7", movies.single().providerStreamId)
        assertEquals(
            "https://provider.example/movie/user/pass/7.mp4",
            XtreamParser.moviePlaybackUrl("https://provider.example", "user", "pass", "7", "mp4")
        )
        assertEquals("xtream-series-21", series.single().id)
        assertEquals("21", series.single().providerSeriesId)
    }

    @Test
    fun parsesSeriesEpisodesAndBuildsDirectPlaybackUrls() {
        val episodes = XtreamParser.parseSeriesEpisodes(
            """
            {"episodes":{"1":[{"id":"101","episode_num":2,"title":"The Game","container_extension":"mp4","info":{"plot":"A fixture episode","duration":"00:42:00"}}]}}
            """.trimIndent(),
            "https://provider.example",
            "user",
            "pass",
            "21"
        )

        assertEquals("S1 E2 · The Game", episodes.single().title)
        assertEquals("https://provider.example/series/user/pass/101.mp4", episodes.single().playbackUrl)
    }
}
