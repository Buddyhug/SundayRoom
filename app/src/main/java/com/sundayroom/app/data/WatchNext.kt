package com.sundayroom.app.data

data class WatchNextItem(
    val media: MediaCard,
    val state: MediaWatchState?
)

object WatchNextSelector {
    fun select(
        cards: List<MediaCard>,
        states: Map<String, MediaWatchState>,
        limit: Int = 4
    ): List<WatchNextItem> = cards
        .asSequence()
        .mapNotNull { card ->
            val state = states[card.id]
            if (state?.watched == true) {
                null
            } else if (state != null && (state.positionMs > 0L || state.durationMs > 0L)) {
                WatchNextItem(card, state)
            } else if (!card.progressLabel.isNullOrBlank()) {
                WatchNextItem(card, null)
            } else {
                null
            }
        }
        .take(limit.coerceAtLeast(0))
        .toList()
}
