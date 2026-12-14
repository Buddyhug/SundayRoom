package com.sundayroom.app.data

@JvmInline
value class StableContentId(val value: String)

object StableContentIds {
    private const val SCHEMA = "sr1"

    fun channel(providerId: String, sourceId: String): StableContentId =
        build("channel", providerId, sourceId)

    fun media(providerId: String, kind: MediaKind, sourceId: String): StableContentId =
        build(kind.name.lowercase(), providerId, sourceId)

    private fun build(kind: String, providerId: String, sourceId: String): StableContentId {
        val normalizedProvider = normalize(providerId, "providerId")
        require(!sourceId.trim().contains("://")) {
            "Stable IDs require a provider source ID, not a playback URL"
        }
        val normalizedSource = normalize(sourceId, "sourceId")
        return StableContentId("$SCHEMA:$kind:$normalizedProvider:$normalizedSource")
    }

    private fun normalize(value: String, field: String): String {
        val normalized = value.trim().lowercase().replace(Regex("[^a-z0-9._~-]+"), "-")
            .trim('-')
        require(normalized.isNotBlank()) { "$field must not be blank" }
        return normalized
    }
}

data class ProviderChannelRecord(
    val providerId: String,
    val sourceId: String,
    val name: String,
    val group: String = "Other",
    val logoUrl: String? = null,
    val guideChannelId: String? = null,
    val language: PlaylistLanguage = PlaylistLanguage.UNKNOWN,
    val hasEnglishSubtitles: Boolean = false,
    val isAdult: Boolean = false
) {
    val contentId: StableContentId
        get() = StableContentIds.channel(providerId, sourceId)
}

data class ChannelCustomization(
    val contentId: StableContentId,
    val customName: String? = null,
    val customGroup: String? = null,
    val customLogoUrl: String? = null,
    val guideChannelId: String? = null,
    val hidden: Boolean = false,
    val favorite: Boolean = false,
    val updatedAtMs: Long = 0L
)

data class ProviderCatalogSnapshot(
    val providerId: String,
    val sourceRevision: String,
    val fetchedAtMs: Long,
    val channels: List<ProviderChannelRecord>
)

data class ResolvedChannel(
    val contentId: StableContentId,
    val providerId: String,
    val sourceId: String,
    val name: String,
    val group: String,
    val logoUrl: String?,
    val guideChannelId: String?,
    val language: PlaylistLanguage,
    val favorite: Boolean
)
