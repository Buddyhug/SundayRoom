package com.sundayroom.app.data

object MediaWatchlistCodec {
    fun encode(ids: Set<StableContentId>): String = ids
        .map { it.value.trim() }
        .filter { it.isNotBlank() && !it.contains("://") }
        .distinct()
        .sorted()
        .joinToString("\n")

    fun decode(text: String): Set<StableContentId> = text
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.contains("://") }
        .map(::StableContentId)
        .toSet()
}
