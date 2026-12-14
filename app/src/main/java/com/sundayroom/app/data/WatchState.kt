package com.sundayroom.app.data

data class MediaWatchState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watched: Boolean = false
)

object WatchStateCodec {
    fun encode(states: Map<String, MediaWatchState>): String = states
        .filterKeys { it.isNotBlank() }
        .toSortedMap()
        .entries
        .joinToString("\n") { (key, state) ->
            listOf(
                key.replace("\t", " ").replace("\n", " "),
                state.positionMs.coerceAtLeast(0L),
                state.durationMs.coerceAtLeast(0L),
                state.watched
            ).joinToString("\t")
        }

    fun decode(text: String): Map<String, MediaWatchState> = text.lineSequence()
        .map { it.split('\t') }
        .filter { it.size == 4 && it[0].isNotBlank() }
        .mapNotNull { fields ->
            val position = fields[1].toLongOrNull() ?: return@mapNotNull null
            val duration = fields[2].toLongOrNull() ?: return@mapNotNull null
            val watched = fields[3].toBooleanStrictOrNull() ?: return@mapNotNull null
            fields[0] to MediaWatchState(
                positionMs = position.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L),
                watched = watched
            )
        }
        .toMap()
}
