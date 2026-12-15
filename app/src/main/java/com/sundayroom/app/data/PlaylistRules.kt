package com.sundayroom.app.data

enum class PlaylistLanguage {
    ENGLISH,
    SPANISH,
    FOREIGN,
    UNKNOWN
}

enum class PlaylistLanguageMode {
    ALL,
    ENGLISH,
    SPANISH,
    ENGLISH_OR_SPANISH,
    ENGLISH_OR_SUBTITLED_FOREIGN
}

enum class PlaylistSort {
    SOURCE_ORDER,
    NAME,
    GROUP_THEN_NAME
}

data class PlaylistRules(
    val languageMode: PlaylistLanguageMode = PlaylistLanguageMode.ALL,
    val excludeAdult: Boolean = true,
    val deduplicate: Boolean = true,
    val sort: PlaylistSort = PlaylistSort.SOURCE_ORDER
)

object PlaylistRulesCodec {
    private const val VERSION = "sundayroom-playlist-rules-v1"

    fun encode(rules: PlaylistRules): String = listOf(
        VERSION,
        "languageMode\t${rules.languageMode.name}",
        "excludeAdult\t${rules.excludeAdult}",
        "deduplicate\t${rules.deduplicate}",
        "sort\t${rules.sort.name}"
    ).joinToString("\n")

    fun decode(text: String): PlaylistRules = runCatching {
        val lines = text.lineSequence().toList()
        require(lines.firstOrNull() == VERSION) { "Unsupported playlist rules version" }
        val fields = lines.drop(1)
            .mapNotNull { line -> line.split('\t', limit = 2).takeIf { it.size == 2 } }
            .associate { it[0] to it[1] }
        PlaylistRules(
            languageMode = fields["languageMode"]?.let(PlaylistLanguageMode::valueOf)
                ?: PlaylistLanguageMode.ALL,
            excludeAdult = fields["excludeAdult"]?.toBooleanStrictOrNull() ?: true,
            deduplicate = fields["deduplicate"]?.toBooleanStrictOrNull() ?: true,
            sort = fields["sort"]?.let(PlaylistSort::valueOf) ?: PlaylistSort.SOURCE_ORDER
        )
    }.getOrDefault(PlaylistRules())
}

object PlaylistRulesEngine {
    fun resolve(
        records: List<ProviderChannelRecord>,
        customizations: Map<StableContentId, ChannelCustomization>,
        rules: PlaylistRules = PlaylistRules(),
        sourceHealth: Map<String, ProviderSourceHealth> = emptyMap()
    ): List<ResolvedChannel> {
        val resolved = records.asSequence()
            .map { record -> record to customizations[record.contentId] }
            .filter { (record, customization) ->
                customization?.hidden != true &&
                    (!rules.excludeAdult || !record.isAdult) &&
                    languageMatches(record, rules.languageMode)
            }
            .map { (record, customization) ->
                ResolvedCandidate(
                    dedupeKey = dedupeKey(record),
                    channel = ResolvedChannel(
                        contentId = record.contentId,
                        providerId = record.providerId,
                        sourceId = record.sourceId,
                        name = customization?.customName?.trim().takeUnless { it.isNullOrBlank() } ?: record.name,
                        group = customization?.customGroup?.trim().takeUnless { it.isNullOrBlank() } ?: record.group,
                        logoUrl = customization?.customLogoUrl?.trim().takeUnless { it.isNullOrBlank() } ?: record.logoUrl,
                        guideChannelId = customization?.guideChannelId?.trim().takeUnless { it.isNullOrBlank() }
                            ?: record.guideChannelId,
                        language = record.language,
                        favorite = customization?.favorite == true
                    )
                )
            }
            .let { sequence ->
                if (rules.deduplicate) deduplicateBySourceHealth(sequence, sourceHealth) else sequence
            }
            .map { it.channel }
            .toList()

        return when (rules.sort) {
            PlaylistSort.SOURCE_ORDER -> resolved
            PlaylistSort.NAME -> resolved.sortedBy { it.name.lowercase() }
            PlaylistSort.GROUP_THEN_NAME -> resolved.sortedWith(
                compareBy<ResolvedChannel> { it.group.lowercase() }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    private fun languageMatches(record: ProviderChannelRecord, mode: PlaylistLanguageMode): Boolean = when (mode) {
        PlaylistLanguageMode.ALL -> true
        PlaylistLanguageMode.ENGLISH -> record.language == PlaylistLanguage.ENGLISH
        PlaylistLanguageMode.SPANISH -> record.language == PlaylistLanguage.SPANISH
        PlaylistLanguageMode.ENGLISH_OR_SPANISH -> record.language in setOf(
            PlaylistLanguage.ENGLISH,
            PlaylistLanguage.SPANISH
        )
        PlaylistLanguageMode.ENGLISH_OR_SUBTITLED_FOREIGN ->
            record.language == PlaylistLanguage.ENGLISH ||
                (record.language == PlaylistLanguage.FOREIGN && record.hasEnglishSubtitles)
    }

    private fun dedupeKey(record: ProviderChannelRecord): String =
        "${record.name.trim().lowercase()}|${record.group.trim().lowercase()}"

    private fun deduplicateBySourceHealth(
        candidates: Sequence<ResolvedCandidate>,
        sourceHealth: Map<String, ProviderSourceHealth>
    ): Sequence<ResolvedCandidate> {
        val selected = linkedMapOf<String, ResolvedCandidate>()
        candidates.forEach { candidate ->
            val current = selected[candidate.dedupeKey]
            if (current == null || healthRank(candidate.channel.providerId, sourceHealth) <
                healthRank(current.channel.providerId, sourceHealth)
            ) {
                selected[candidate.dedupeKey] = candidate
            }
        }
        return selected.values.asSequence()
    }

    private fun healthRank(
        providerId: String,
        sourceHealth: Map<String, ProviderSourceHealth>
    ): Int = when (sourceHealth[providerId]?.status ?: ProviderSourceHealthStatus.AUTO) {
        ProviderSourceHealthStatus.HEALTHY -> 0
        ProviderSourceHealthStatus.AUTO -> 1
        ProviderSourceHealthStatus.DEGRADED -> 2
        ProviderSourceHealthStatus.OFFLINE -> 3
    }

    private data class ResolvedCandidate(
        val dedupeKey: String,
        val channel: ResolvedChannel
    )
}
