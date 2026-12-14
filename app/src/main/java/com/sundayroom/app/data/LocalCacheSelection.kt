package com.sundayroom.app.data

data class LocalCacheSelection<T : Any>(
    val source: String,
    val value: T
)

object LocalCacheSelector {
    fun <T : Any> firstValid(
        candidates: List<Pair<String, String>>,
        decode: (String) -> T?
    ): LocalCacheSelection<T>? = candidates.asSequence()
        .mapNotNull { (source, text) -> decode(text)?.let { LocalCacheSelection(source, it) } }
        .firstOrNull()
}
