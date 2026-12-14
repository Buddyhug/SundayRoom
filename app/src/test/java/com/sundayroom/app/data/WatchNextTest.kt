package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchNextTest {
    @Test
    fun selectsFixtureProgressAndLocalResumeState() {
        val resumed = MediaFixtures.movies.first().copy(progressLabel = null)
        val unwatched = MediaFixtures.movies[1]
        val watched = MediaFixtures.series.first()
        val items = WatchNextSelector.select(
            cards = listOf(resumed, unwatched, watched),
            states = mapOf(
                resumed.id to MediaWatchState(positionMs = 42_000L, durationMs = 600_000L),
                watched.id to MediaWatchState(positionMs = 600_000L, durationMs = 600_000L, watched = true)
            )
        )

        assertEquals(listOf(resumed.id), items.map { it.media.id })
        assertTrue(items.single().state?.positionMs == 42_000L)
    }

    @Test
    fun limitsQueueWithoutIncludingWatchedItems() {
        val cards = MediaFixtures.movies.map { it.copy(progressLabel = "Continue") }

        val items = WatchNextSelector.select(cards, emptyMap(), limit = 2)

        assertEquals(2, items.size)
        assertTrue(items.none { it.state?.watched == true })
    }
}
