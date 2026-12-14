package com.sundayroom.app.data

object MediaLibraryFilter {
    const val ALL_CATEGORIES = "All categories"

    fun categories(cards: List<MediaCard>): List<String> = listOf(ALL_CATEGORIES) + cards
        .map { it.subtitle.trim().ifBlank { "Other" } }
        .distinct()
        .sortedWith(String.CASE_INSENSITIVE_ORDER)

    fun filter(cards: List<MediaCard>, query: String, category: String): List<MediaCard> {
        val normalizedQuery = query.trim()
        return cards.filter { card ->
            val cardCategory = card.subtitle.trim().ifBlank { "Other" }
            val matchesCategory = category == ALL_CATEGORIES || cardCategory == category
            val matchesQuery = normalizedQuery.isBlank() || listOf(
                card.title,
                card.subtitle,
                card.description
            ).any { it.contains(normalizedQuery, ignoreCase = true) }
            matchesCategory && matchesQuery
        }
    }
}
