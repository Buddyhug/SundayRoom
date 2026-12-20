package com.sundayroom.app.data

data class PlaylistChannel(
    val id: String,
    val name: String,
    val url: String,
    val group: String = "Other",
    val logoUrl: String? = null,
    val providerStreamId: String? = null,
    val providerExtension: String? = null,
    val providerKind: ProviderSourceKind = ProviderSourceKind.M3U,
    val language: PlaylistLanguage = PlaylistLanguage.UNKNOWN,
    val hasEnglishSubtitles: Boolean = false,
    val isAdult: Boolean = false
)

object PlaylistMetadataClassifier {
    fun language(name: String, group: String, explicit: String? = null): PlaylistLanguage {
        val value = listOfNotNull(explicit, name, group).joinToString(" ").lowercase()
        return when {
            Regex("\\b(es|spa|spanish|espanol|español)\\b").containsMatchIn(value) -> PlaylistLanguage.SPANISH
            Regex("\\b(en|eng|english)\\b").containsMatchIn(value) -> PlaylistLanguage.ENGLISH
            Regex("\\b(nl|nld|dutch|nederlands)\\b").containsMatchIn(value) -> PlaylistLanguage.FOREIGN
            explicit?.isNullOrBlank() == false -> PlaylistLanguage.FOREIGN
            else -> PlaylistLanguage.UNKNOWN
        }
    }

    fun hasEnglishSubtitles(name: String, group: String, explicit: String? = null): Boolean {
        val value = listOfNotNull(explicit, name, group).joinToString(" ").lowercase()
        return explicit?.let { Regex("\\b(en|eng|english)\\b").containsMatchIn(it.lowercase()) } == true ||
            Regex("\\b(en|eng|english)\\b.*(sub|subtitle|cc)|\\b(sub|subtitle|cc).*\\b(en|eng|english)\\b")
                .containsMatchIn(value)
    }

    fun isAdult(name: String, group: String, id: String = ""): Boolean {
        val value = "$name $group $id".lowercase()
        return listOf("adult", "xxx", "porn", "18+", "erotic", "playboy", "hustler")
            .any(value::contains)
    }
}

object M3uParser {
    const val DEFAULT_MAX_CHANNELS = 5_000
    private const val MAX_LINE_LENGTH = 64 * 1024
    private val attributePattern = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")

    fun parse(text: String, maxChannels: Int = DEFAULT_MAX_CHANNELS): List<PlaylistChannel> =
        parse(text.lineSequence(), maxChannels)

    fun parse(lines: Sequence<String>, maxChannels: Int = DEFAULT_MAX_CHANNELS): List<PlaylistChannel> {
        require(maxChannels > 0) { "maxChannels must be positive" }
        val channels = ArrayList<PlaylistChannel>(maxChannels)
        val retainedUrls = HashSet<String>(maxChannels)
        var pending: PendingChannel? = null

        lines.forEach { rawLine ->
            if (rawLine.length > MAX_LINE_LENGTH) {
                pending = null
                return@forEach
            }
            val line = rawLine.trim()
            when {
                line.isBlank() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val metadata = line.substringAfter(':', "")
                    val comma = indexOfNameSeparator(metadata)
                    val attributesText = if (comma >= 0) metadata.substring(0, comma) else metadata
                    val fallbackName = if (comma >= 0) metadata.substring(comma + 1).trim() else "Unnamed channel"
                    val attributes = attributePattern.findAll(attributesText)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    pending = PendingChannel(
                        name = attributes["tvg-name"].orEmpty().ifBlank { fallbackName },
                        group = attributes["group-title"].orEmpty().ifBlank { "Other" },
                        id = attributes["tvg-id"].orEmpty().ifBlank { fallbackName.slug() },
                        logoUrl = attributes["tvg-logo"]?.ifBlank { null },
                        language = PlaylistMetadataClassifier.language(
                            name = attributes["tvg-name"].orEmpty().ifBlank { fallbackName },
                            group = attributes["group-title"].orEmpty().ifBlank { "Other" },
                            explicit = attributes["tvg-language"] ?: attributes["language"]
                        ),
                        hasEnglishSubtitles = PlaylistMetadataClassifier.hasEnglishSubtitles(
                            name = attributes["tvg-name"].orEmpty().ifBlank { fallbackName },
                            group = attributes["group-title"].orEmpty().ifBlank { "Other" },
                            explicit = attributes["tvg-subtitles"] ?: attributes["subtitles"]
                        )
                    )
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val group = line.substringAfter(':').trim()
                    if (pending != null && group.isNotBlank()) {
                        pending = pending?.copy(group = group)
                    }
                }
                line.startsWith("#") -> Unit
                pending != null -> {
                    val channel = pending ?: return@forEach
                    val parsedChannel = PlaylistChannel(
                        id = channel.id,
                        name = channel.name,
                        url = line,
                        group = channel.group,
                        logoUrl = channel.logoUrl,
                        language = channel.language,
                        hasEnglishSubtitles = channel.hasEnglishSubtitles,
                        isAdult = PlaylistMetadataClassifier.isAdult(channel.name, channel.group, channel.id)
                    )
                    if (channels.size < maxChannels) {
                        if (retainedUrls.add(parsedChannel.url)) channels += parsedChannel
                    } else if (!retainedUrls.contains(parsedChannel.url) && parsedChannel.isPriority()) {
                        val replacementIndex = channels.indexOfLast { !it.isPriority() }
                        if (replacementIndex >= 0) {
                            retainedUrls.remove(channels[replacementIndex].url)
                            channels[replacementIndex] = parsedChannel
                            retainedUrls.add(parsedChannel.url)
                        }
                    }
                    pending = null
                }
            }
        }

        return channels
    }

    private fun PlaylistChannel.isPriority(): Boolean =
        name.contains("RedZone", ignoreCase = true) || group.contains("RedZone", ignoreCase = true)

    private fun indexOfNameSeparator(value: String): Int {
        var inQuotes = false
        value.forEachIndexed { index, character ->
            when {
                character == '"' -> inQuotes = !inQuotes
                character == ',' && !inQuotes -> return index
            }
        }
        return -1
    }

    private data class PendingChannel(
        val id: String,
        val name: String,
        val group: String,
        val logoUrl: String?,
        val language: PlaylistLanguage,
        val hasEnglishSubtitles: Boolean
    )

    private fun String.slug(): String = lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { "channel" }
}

object PlaylistStore {
    private const val SEPARATOR = "\t"
    private const val FIELD_SEPARATOR = "\u001f"

    fun encode(channels: List<PlaylistChannel>): String = channels.joinToString("\n") { channel ->
        listOf(
            channel.id,
            channel.name,
            channel.url,
            channel.group,
            channel.logoUrl.orEmpty(),
            channel.providerStreamId.orEmpty(),
            channel.providerExtension.orEmpty(),
            channel.providerKind.name,
            channel.language.name,
            channel.hasEnglishSubtitles.toString(),
            channel.isAdult.toString()
        )
            .joinToString(FIELD_SEPARATOR) { it.replace(FIELD_SEPARATOR, " ").replace("\n", " ") }
    }

    fun decode(text: String, maxChannels: Int = M3uParser.DEFAULT_MAX_CHANNELS): List<PlaylistChannel> {
        require(maxChannels > 0) { "maxChannels must be positive" }
        val channels = ArrayList<PlaylistChannel>(maxChannels)
        val retainedUrls = HashSet<String>(maxChannels)
        text.lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line ->
                val fields = line.split(FIELD_SEPARATOR)
                if (fields.size < 5) return@forEach
                val channel = PlaylistChannel(
                    id = fields[0],
                    name = fields[1],
                    url = fields[2],
                    group = fields[3],
                    logoUrl = fields[4].ifBlank { null },
                    providerStreamId = fields.getOrNull(5)?.ifBlank { null },
                    providerExtension = fields.getOrNull(6)?.ifBlank { null },
                    providerKind = fields.getOrNull(7)
                        ?.let { runCatching { ProviderSourceKind.valueOf(it) }.getOrNull() }
                        ?: if (fields.getOrNull(5)?.isNotBlank() == true) {
                            ProviderSourceKind.XTREAM
                        } else {
                            ProviderSourceKind.M3U
                        },
                    language = fields.getOrNull(8)
                        ?.let { runCatching { PlaylistLanguage.valueOf(it) }.getOrNull() }
                        ?: PlaylistMetadataClassifier.language(fields[1], fields[3]),
                    hasEnglishSubtitles = fields.getOrNull(9)?.toBooleanStrictOrNull()
                        ?: PlaylistMetadataClassifier.hasEnglishSubtitles(fields[1], fields[3]),
                    isAdult = fields.getOrNull(10)?.toBooleanStrictOrNull()
                        ?: PlaylistMetadataClassifier.isAdult(fields[1], fields[3], fields[0])
                )
                if (retainedUrls.contains(channel.url)) return@forEach
                if (channels.size < maxChannels) {
                    retainedUrls.add(channel.url)
                    channels += channel
                } else if (channel.isPriority()) {
                    val replacementIndex = channels.indexOfLast { !it.isPriority() }
                    if (replacementIndex >= 0) {
                        retainedUrls.remove(channels[replacementIndex].url)
                        retainedUrls.add(channel.url)
                        channels[replacementIndex] = channel
                    }
                }
            }
        return channels
    }

    private fun PlaylistChannel.isPriority(): Boolean =
        name.contains("RedZone", ignoreCase = true) || group.contains("RedZone", ignoreCase = true)
}

object ChannelOrdering {
    fun prioritize(
        channels: List<PlaylistChannel>,
        favoriteUrls: Set<String>,
        maxChannels: Int
    ): List<PlaylistChannel> {
        val favorites = channels.filter { it.url in favoriteUrls }
        val redZone = channels.filter { it.name.contains("RedZone", ignoreCase = true) }
        val otherChannels = channels.filterNot { it.name.contains("RedZone", ignoreCase = true) }
        return (favorites + redZone + otherChannels)
            .distinctBy { it.url }
            .take(maxChannels)
    }
}

object ChannelFilter {
    const val ALL_GROUP = "All groups"

    fun groups(channels: List<PlaylistChannel>): List<String> {
        return listOf(ALL_GROUP) + channels
            .map { it.group.trim().ifBlank { "Other" } }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun filter(
        channels: List<PlaylistChannel>,
        query: String,
        selectedGroup: String,
        excludeAdult: Boolean = false
    ): List<PlaylistChannel> {
        val normalizedQuery = query.trim()
        return channels.filter { channel ->
            val channelGroup = channel.group.trim().ifBlank { "Other" }
            val matchesGroup = selectedGroup == ALL_GROUP || channelGroup == selectedGroup
            val matchesSafety = !excludeAdult || !isAdult(channel)
            val matchesQuery = normalizedQuery.isBlank() ||
                channel.name.contains(normalizedQuery, ignoreCase = true) ||
                channel.group.contains(normalizedQuery, ignoreCase = true) ||
                channel.id.contains(normalizedQuery, ignoreCase = true)
            matchesGroup && matchesSafety && matchesQuery
        }
    }

    fun filterByRules(
        channels: List<PlaylistChannel>,
        query: String,
        selectedGroup: String,
        rules: PlaylistRules
    ): List<PlaylistChannel> {
        val filtered = channels.filter { channel ->
            val channelGroup = channel.group.trim().ifBlank { "Other" }
            val matchesGroup = selectedGroup == ALL_GROUP || channelGroup == selectedGroup
            val matchesSafety = !rules.excludeAdult || (!channel.isAdult && !isAdult(channel))
            val matchesLanguage = when (rules.languageMode) {
                PlaylistLanguageMode.ALL -> true
                PlaylistLanguageMode.ENGLISH -> channel.language == PlaylistLanguage.ENGLISH
                PlaylistLanguageMode.SPANISH -> channel.language == PlaylistLanguage.SPANISH
                PlaylistLanguageMode.ENGLISH_OR_SPANISH -> channel.language in setOf(
                    PlaylistLanguage.ENGLISH,
                    PlaylistLanguage.SPANISH
                )
                PlaylistLanguageMode.ENGLISH_OR_SUBTITLED_FOREIGN ->
                    channel.language == PlaylistLanguage.ENGLISH ||
                        (channel.language == PlaylistLanguage.FOREIGN && channel.hasEnglishSubtitles)
            }
            val normalizedQuery = query.trim()
            val matchesQuery = normalizedQuery.isBlank() ||
                channel.name.contains(normalizedQuery, ignoreCase = true) ||
                channel.group.contains(normalizedQuery, ignoreCase = true) ||
                channel.id.contains(normalizedQuery, ignoreCase = true)
            matchesGroup && matchesSafety && matchesLanguage && matchesQuery
        }
        val deduplicated = if (rules.deduplicate) {
            filtered.distinctBy { "${it.name.trim().lowercase()}|${it.group.trim().lowercase()}" }
        } else {
            filtered
        }
        return when (rules.sort) {
            PlaylistSort.SOURCE_ORDER -> deduplicated
            PlaylistSort.NAME -> deduplicated.sortedBy { it.name.lowercase() }
            PlaylistSort.GROUP_THEN_NAME -> deduplicated.sortedWith(
                compareBy<PlaylistChannel> { it.group.lowercase() }.thenBy { it.name.lowercase() }
            )
        }
    }

    fun isAdult(channel: PlaylistChannel): Boolean {
        val searchableText = "${channel.name} ${channel.group} ${channel.id}".lowercase()
        return listOf("adult", "xxx", "porn", "18+", "erotic", "playboy", "hustler")
            .any { marker -> searchableText.contains(marker) }
    }
}
