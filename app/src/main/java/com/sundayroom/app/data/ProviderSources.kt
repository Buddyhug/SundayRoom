package com.sundayroom.app.data

enum class ProviderSourceKind {
    M3U,
    XTREAM
}

enum class ProviderSourceHealthStatus {
    AUTO,
    HEALTHY,
    DEGRADED,
    OFFLINE
}

data class ProviderSourceHealth(
    val status: ProviderSourceHealthStatus = ProviderSourceHealthStatus.AUTO,
    val checkedAtMs: Long = 0L
) {
    init {
        require(checkedAtMs >= 0L) { "checkedAtMs must not be negative" }
    }
}

data class ProviderSourceRecord(
    val sourceId: String,
    val kind: ProviderSourceKind,
    val label: String,
    val serverHost: String? = null,
    val accountId: String? = null,
    val enabled: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    init {
        require(sourceId.isNotBlank()) { "sourceId must not be blank" }
        require(label.isNotBlank()) { "label must not be blank" }
    }
}

object ProviderSourceIds {
    fun m3u(sourceKey: String): String = "m3u:${normalize(sourceKey)}"

    fun xtream(serverHost: String, accountId: String): String =
        "xtream:${normalize(serverHost)}:${normalize(accountId)}"

    private fun normalize(value: String): String = value.trim().lowercase()
        .replace(Regex("[^a-z0-9._~-]+"), "-")
        .trim('-')
        .ifBlank { "unknown" }
}

data class ProviderSourceCatalog(
    val sources: List<ProviderSourceRecord> = emptyList(),
    val activeSourceId: String? = null
) {
    val activeSource: ProviderSourceRecord?
        get() = sources.firstOrNull { it.sourceId == activeSourceId && it.enabled }

    fun upsert(source: ProviderSourceRecord): ProviderSourceCatalog {
        val nextSources = sources.filterNot { it.sourceId == source.sourceId } + source
        val nextActive = activeSourceId ?: source.sourceId
        return copy(sources = nextSources, activeSourceId = nextActive)
    }

    fun remove(sourceId: String): ProviderSourceCatalog = copy(
        sources = sources.filterNot { it.sourceId == sourceId },
        activeSourceId = activeSourceId.takeUnless { it == sourceId }
    )
}

object ProviderSourceCatalogStore {
    private const val FIELD_SEPARATOR = "\u001f"

    fun encode(catalog: ProviderSourceCatalog): String = buildString {
        append("active\t")
        append(catalog.activeSourceId.orEmpty().safe())
        catalog.sources.forEach { source ->
            append('\n')
            append(
                listOf(
                    source.sourceId,
                    source.kind.name,
                    source.label,
                    source.serverHost.orEmpty(),
                    source.accountId.orEmpty(),
                    source.enabled,
                    source.createdAtMs,
                    source.updatedAtMs
                ).joinToString(FIELD_SEPARATOR) { it.toString().safe() }
            )
        }
    }

    fun decode(text: String): ProviderSourceCatalog = runCatching {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        val activeId = lines.firstOrNull()
            ?.takeIf { it.startsWith("active\t") }
            ?.substringAfter('\t')
            ?.ifBlank { null }
        val sources = lines.drop(if (activeId != null || lines.firstOrNull()?.startsWith("active\t") == true) 1 else 0)
            .mapNotNull { line ->
                val fields = line.split(FIELD_SEPARATOR)
                if (fields.size < 8) return@mapNotNull null
                val sourceId = fields[0].trim()
                val kind = runCatching { ProviderSourceKind.valueOf(fields[1].trim()) }.getOrNull()
                val label = fields[2].trim()
                if (sourceId.isBlank() || kind == null || label.isBlank()) return@mapNotNull null
                ProviderSourceRecord(
                    sourceId = sourceId,
                    kind = kind,
                    label = label,
                    serverHost = fields[3].trim().ifBlank { null },
                    accountId = fields[4].trim().ifBlank { null },
                    enabled = fields[5].toBooleanStrictOrNull() ?: true,
                    createdAtMs = fields[6].toLongOrNull() ?: 0L,
                    updatedAtMs = fields[7].toLongOrNull() ?: 0L
                )
            }
            .distinctBy { it.sourceId }
        ProviderSourceCatalog(sources = sources, activeSourceId = activeId)
    }.getOrDefault(ProviderSourceCatalog())

    private fun String.safe(): String = replace(FIELD_SEPARATOR, " ")
        .replace('\n', ' ')
        .replace('\r', ' ')
}

object ProviderSourceResolver {
    fun resolve(
        snapshots: List<ProviderCatalogSnapshot>,
        customizations: Map<StableContentId, ChannelCustomization>,
        rules: PlaylistRules = PlaylistRules(),
        sourceHealth: Map<String, ProviderSourceHealth> = emptyMap()
    ): List<ResolvedChannel> = PlaylistRulesEngine.resolve(
        records = snapshots.flatMap { it.channels },
        customizations = customizations,
        rules = rules,
        sourceHealth = sourceHealth
    )
}
