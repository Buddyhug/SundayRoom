package com.sundayroom.app.data

enum class LocalStateSource {
    SQLITE,
    EXTERNAL_FALLBACK,
    LEGACY_PREFERENCES,
    ASSET
}

data class LocalStateSelection<T : Any>(
    val source: LocalStateSource,
    val value: T
) {
    val isCanonical: Boolean
        get() = source == LocalStateSource.SQLITE
}

object LocalStateRecovery {
    fun <T : Any> firstValid(
        candidates: List<Pair<LocalStateSource, T?>>
    ): LocalStateSelection<T>? = candidates.asSequence()
        .mapNotNull { (source, value) -> value?.let { LocalStateSelection(source, it) } }
        .firstOrNull()
}

enum class LocalStateWriteResult {
    CANONICAL,
    FALLBACK,
    FAILED
}

object LocalStateAccess {
    fun <T> read(canonical: () -> T?, fallback: () -> T?): T? =
        runCatching { canonical() }.getOrNull()
            ?: runCatching { fallback() }.getOrNull()

    fun write(canonical: () -> Unit, fallback: () -> Unit): LocalStateWriteResult =
        if (runCatching { canonical() }.isSuccess) {
            LocalStateWriteResult.CANONICAL
        } else {
            runCatching {
                fallback()
                LocalStateWriteResult.FALLBACK
            }.getOrDefault(LocalStateWriteResult.FAILED)
        }
}
