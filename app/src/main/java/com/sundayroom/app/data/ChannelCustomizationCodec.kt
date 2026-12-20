package com.sundayroom.app.data

object ChannelCustomizationCodec {
    private const val VERSION = "sundayroom-channel-customizations-v1"
    private const val SEPARATOR = '\t'

    fun encode(customizations: Map<StableContentId, ChannelCustomization>): String = buildString {
        appendLine(VERSION)
        customizations.toSortedMap(compareBy<StableContentId> { it.value }).forEach { (contentId, customization) ->
            append(listOf(
                encodeText(contentId.value),
                encodeText(customization.customName.orEmpty()),
                encodeText(customization.customGroup.orEmpty()),
                encodeText(customization.customLogoUrl.orEmpty()),
                encodeText(customization.guideChannelId.orEmpty()),
                customization.hidden,
                customization.favorite,
                customization.updatedAtMs
            ).joinToString(SEPARATOR.toString()))
            appendLine()
        }
    }

    fun decode(text: String): Map<StableContentId, ChannelCustomization> {
        if (text.lineSequence().firstOrNull() != VERSION) return emptyMap()
        return text.lineSequence().drop(1).mapNotNull { line ->
            val fields = line.split(SEPARATOR)
            if (fields.size != 8) return@mapNotNull null
            val contentIdText = decodeText(fields[0])
                ?.takeIf { it.isNotBlank() && !it.contains("://") }
                ?: return@mapNotNull null
            val contentId = StableContentId(contentIdText)
            val customization = ChannelCustomization(
                contentId = contentId,
                customName = decodeText(fields[1]).orEmpty().ifBlank { null },
                customGroup = decodeText(fields[2]).orEmpty().ifBlank { null },
                customLogoUrl = decodeText(fields[3]).orEmpty().ifBlank { null },
                guideChannelId = decodeText(fields[4]).orEmpty().ifBlank { null },
                hidden = fields[5].toBooleanStrictOrNull() ?: return@mapNotNull null,
                favorite = fields[6].toBooleanStrictOrNull() ?: return@mapNotNull null,
                updatedAtMs = fields[7].toLongOrNull()?.coerceAtLeast(0L) ?: return@mapNotNull null
            )
            contentId to customization
        }.toMap()
    }

    private fun encodeText(value: String): String = value
        .replace("\n", " ")
        .replace("\r", " ")
        .toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun decodeText(value: String): String? {
        if (value.isEmpty() || value.length % 2 != 0 || !value.matches(Regex("[0-9a-fA-F]+"))) return null
        return runCatching {
            value.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8)
        }.getOrNull()
    }
}

object ChannelGuideMapping {
    fun resolve(
        channel: PlaylistChannel,
        customizations: Map<StableContentId, ChannelCustomization>,
        legacyUrlMappings: Map<String, String>
    ): String? = channel.stableContentId()?.let { customizations[it]?.guideChannelId }
        ?: legacyUrlMappings[channel.url]

    private fun PlaylistChannel.stableContentId(): StableContentId? = runCatching {
        StableContentIds.channel(providerKind.name, providerStreamId ?: id)
    }.getOrNull()
}
