package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaWatchlistTest {
    @Test
    fun encodesStableIdsDeterministicallyAndRejectsUrls() {
        val ids = setOf(
            StableContentId("sr1:movie:fixture:soundings"),
            StableContentId("sr1:movie:fixture:blue-hour"),
            StableContentId("https://provider.example/movie")
        )

        assertEquals(
            setOf(
                StableContentId("sr1:movie:fixture:blue-hour"),
                StableContentId("sr1:movie:fixture:soundings")
            ),
            MediaWatchlistCodec.decode(MediaWatchlistCodec.encode(ids))
        )
    }

    @Test
    fun ignoresBlankAndUrlRowsWhenReadingLegacyState() {
        assertEquals(
            setOf(StableContentId("movie-1")),
            MediaWatchlistCodec.decode("\nmovie-1\nhttps://provider.example/movie\n")
        )
    }
}
