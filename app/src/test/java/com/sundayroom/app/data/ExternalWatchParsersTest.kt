package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalWatchParsersTest {
    private val movieId = StableContentIds.media("tmdb", MediaKind.MOVIE, "550")
    private val episodeId = StableContentIds.media("tvdb", MediaKind.SERIES, "1234")

    @Test
    fun traktParserMapsMoviesAndEpisodesWithoutGuessingUnresolvedRows() {
        val result = TraktWatchHistoryParser(resolver = { _, kind, externalId ->
            when (kind to externalId) {
                ExternalWatchKind.MOVIE to "1390" -> movieId
                ExternalWatchKind.EPISODE to "9001" -> episodeId
                else -> null
            }
        }).parse("home", """
            [
              {
                "plays": 1,
                "last_updated_at": "2026-12-15T12:00:00.000Z",
                "movie": {"runtime": 100, "ids": {"trakt": 1390, "tmdb": 550}}
              },
              {
                "progress": 25,
                "paused_at": "2026-12-15T12:01:00Z",
                "episode": {"runtime": 40, "ids": {"trakt": 9001}}
              },
              {"movie": {"ids": {"trakt": 9999}}}
            ]
        """.trimIndent())

        assertEquals(2, result.items.size)
        assertEquals(1, result.skippedRows)
        assertTrue(result.items[0].watched)
        assertEquals(6_000_000L, result.items[0].durationMs)
        assertEquals(600_000L, result.items[1].positionMs)
        assertFalse(result.items.any { it.toString().contains("://") })
    }

    @Test
    fun simklParserAcceptsDirectTypedRowsAndUsesFallbackTimestamp() {
        val result = SimklWatchHistoryParser(resolver = { _, kind, externalId ->
            if (kind == ExternalWatchKind.MOVIE && externalId == "42") movieId else null
        }).parse("home", """
            [
              {
                "type": "movie",
                "watched": true,
                "runtime": 120,
                "ids": {"simkl_id": 42}
              },
              {"type": "show", "ids": {"simkl_id": 77}}
            ]
        """.trimIndent(), fallbackChangedAtMs = 777L)

        assertEquals(1, result.items.size)
        assertEquals(1, result.skippedRows)
        assertEquals(777L, result.items.single().changedAtMs)
        assertEquals(7_200_000L, result.items.single().positionMs)
        assertTrue(result.items.single().watched)
    }

    @Test
    fun parserBoundsRowsAndRejectsOversizedResponses() {
        val rows = (1..501).joinToString(prefix = "[", postfix = "]") {
            "{\"movie\":{\"ids\":{\"trakt\":$it}}}"
        }
        val result = TraktWatchHistoryParser(resolver = { _, _, _ -> movieId }).parse("home", rows)

        assertEquals(500, result.items.size)
        assertEquals(1, result.skippedRows)

        try {
            TraktWatchHistoryParser(resolver = { _, _, _ -> movieId })
                .parse("home", "x".repeat(512 * 1024 + 1))
            throw AssertionError("oversized responses must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected bounded parser rejection.
        }
    }
}
