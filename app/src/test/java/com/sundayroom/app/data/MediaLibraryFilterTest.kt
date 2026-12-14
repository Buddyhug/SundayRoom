package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryFilterTest {
    private val cards = listOf(
        MediaCard("movie-1", "Blue Hour", MediaKind.MOVIE, "Drama", "A quiet thriller", "1h"),
        MediaCard("movie-2", "Soundings", MediaKind.MOVIE, "Documentary", "The Atlantic", "1h"),
        MediaCard("movie-3", "Night Signal", MediaKind.MOVIE, "Drama", "A radio producer", "1h")
    )

    @Test
    fun filtersByCategoryAndDescription() {
        assertEquals(listOf("Night Signal"), MediaLibraryFilter
            .filter(cards, "radio", MediaLibraryFilter.ALL_CATEGORIES)
            .map { it.title })
        assertEquals(listOf("Blue Hour", "Night Signal"), MediaLibraryFilter
            .filter(cards, "", "Drama")
            .map { it.title })
    }

    @Test
    fun categoriesAreStableAndSorted() {
        assertEquals(
            listOf("All categories", "Documentary", "Drama"),
            MediaLibraryFilter.categories(cards)
        )
    }
}
