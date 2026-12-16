package com.sundayroom.app.data

private fun requireSafeUserStateContentId(contentId: StableContentId) {
    require(contentId.value.isNotBlank()) { "content ID must not be blank" }
    require(!contentId.value.contains("://")) { "content ID must not be a URL" }
}

data class UserStateSyncSnapshot(
    val favorites: Set<StableContentId> = emptySet(),
    val watchlist: Set<StableContentId> = emptySet(),
    val watchStates: Map<StableContentId, MediaWatchState> = emptyMap(),
    val channelCustomizations: Map<StableContentId, ChannelCustomization> = emptyMap(),
    val playlistRules: PlaylistRules = PlaylistRules()
) {
    init {
        (favorites + watchlist + watchStates.keys + channelCustomizations.keys).forEach {
            requireSafeUserStateContentId(it)
        }
        channelCustomizations.forEach { (contentId, customization) ->
            require(contentId == customization.contentId) {
                "channel customization key must match its content ID"
            }
        }
    }
}

object UserStateSyncPayloadCodec {
    private const val VERSION = "sundayroom-user-state-v1"
    private const val FIELD_SEPARATOR = "\t"
    private val unsafeTextPattern = Regex(
        "(?i)(?:https?|rtmp|rtsp|udp)://|(?:password|passwd|access[_-]?token|refresh[_-]?token|authorization|api[_-]?key|secret)\\s*[:=]"
    )

    fun encodeFavorite(): String = "$VERSION${FIELD_SEPARATOR}favorite"

    fun encodeWatchlist(): String = "$VERSION${FIELD_SEPARATOR}watchlist"

    fun encodeWatchState(contentId: StableContentId, state: MediaWatchState): String = listOf(
        VERSION,
        "watch-state",
        encodeText(contentId.value),
        state.positionMs.coerceAtLeast(0L),
        state.durationMs.coerceAtLeast(0L),
        state.watched
    ).joinToString(FIELD_SEPARATOR)

    fun encodeCustomization(customization: ChannelCustomization): String = listOf(
        VERSION,
        "channel-customization",
        encodeText(customization.contentId.value),
        encodeText(customization.customName),
        encodeText(customization.customGroup),
        encodeText(customization.customLogoUrl?.takeUnless { it.contains("://") }),
        encodeText(customization.guideChannelId),
        customization.hidden,
        customization.favorite,
        customization.updatedAtMs.coerceAtLeast(0L)
    ).joinToString(FIELD_SEPARATOR)

    fun encodePlaylistRules(rules: PlaylistRules): String = listOf(
        VERSION,
        "playlist-rules",
        encodeText(PlaylistRulesCodec.encode(rules))
    ).joinToString(FIELD_SEPARATOR)

    private fun encodeText(value: String?): String = value.orEmpty()
        .takeUnless { unsafeTextPattern.containsMatchIn(it) }
        .orEmpty()
        .replace("\r", " ")
        .replace("\n", " ")
        .toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

object UserStateSyncMapper {
    fun toChanges(
        profileId: String,
        deviceId: String,
        revision: Long,
        changedAtMs: Long,
        previous: UserStateSyncSnapshot,
        current: UserStateSyncSnapshot
    ): List<SyncEntity<String>> {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }
        require(revision >= 0L) { "revision must not be negative" }
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }

        val version = SyncVersion(revision, changedAtMs, deviceId)
        val changes = mutableListOf<SyncEntity<String>>()
        val allFavorites = previous.favorites + current.favorites
        allFavorites.sortedBy { it.value }.forEach { contentId ->
            if (contentId in previous.favorites != contentId in current.favorites) {
                changes += change(
                    profileId = profileId,
                    entityType = SyncEntityType.FAVORITE,
                    entityId = "favorite:${contentId.value}",
                    version = version,
                    payload = if (contentId in current.favorites) {
                        UserStateSyncPayloadCodec.encodeFavorite()
                    } else {
                        null
                    },
                    deletedAtMs = if (contentId in current.favorites) null else changedAtMs
                )
            }
        }

        val allWatchlist = previous.watchlist + current.watchlist
        allWatchlist.sortedBy { it.value }.forEach { contentId ->
            if (contentId in previous.watchlist != contentId in current.watchlist) {
                changes += change(
                    profileId = profileId,
                    entityType = SyncEntityType.WATCHLIST,
                    entityId = "watchlist:${contentId.value}",
                    version = version,
                    payload = if (contentId in current.watchlist) {
                        UserStateSyncPayloadCodec.encodeWatchlist()
                    } else {
                        null
                    },
                    deletedAtMs = if (contentId in current.watchlist) null else changedAtMs
                )
            }
        }

        val allWatchStates = previous.watchStates.keys + current.watchStates.keys
        allWatchStates.sortedBy { it.value }.forEach { contentId ->
            val previousState = previous.watchStates[contentId]?.normalized()
            val currentState = current.watchStates[contentId]?.normalized()
            if (previousState != currentState) {
                changes += change(
                    profileId = profileId,
                    entityType = SyncEntityType.WATCH_STATE,
                    entityId = "watch-state:${contentId.value}",
                    version = version,
                    payload = currentState?.let {
                        UserStateSyncPayloadCodec.encodeWatchState(contentId, it)
                    },
                    deletedAtMs = if (currentState == null) changedAtMs else null
                )
            }
        }

        val allCustomizations = previous.channelCustomizations.keys + current.channelCustomizations.keys
        allCustomizations.sortedBy { it.value }.forEach { contentId ->
            val previousCustomization = previous.channelCustomizations[contentId]?.normalized()
            val currentCustomization = current.channelCustomizations[contentId]?.normalized()
            if (previousCustomization != currentCustomization) {
                changes += change(
                    profileId = profileId,
                    entityType = SyncEntityType.CHANNEL_CUSTOMIZATION,
                    entityId = "channel-customization:${contentId.value}",
                    version = version,
                    payload = currentCustomization?.let(UserStateSyncPayloadCodec::encodeCustomization),
                    deletedAtMs = if (currentCustomization == null) changedAtMs else null
                )
            }
        }

        if (previous.playlistRules != current.playlistRules) {
            changes += change(
                profileId = profileId,
                entityType = SyncEntityType.PLAYLIST_RULES,
                entityId = "playlist-rules",
                version = version,
                payload = UserStateSyncPayloadCodec.encodePlaylistRules(current.playlistRules)
            )
        }
        return changes
    }

    private fun change(
        profileId: String,
        entityType: SyncEntityType,
        entityId: String,
        version: SyncVersion,
        payload: String?,
        deletedAtMs: Long? = null
    ): SyncEntity<String> {
        payload?.let(SyncPayloadSafety::requireSafe)
        return SyncEntity(
            entityType = entityType,
            entityId = entityId,
            profileId = profileId,
            version = version,
            payload = payload,
            deletedAtMs = deletedAtMs
        )
    }

    private fun MediaWatchState.normalized(): MediaWatchState = copy(
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = durationMs.coerceAtLeast(0L)
    )

    private fun ChannelCustomization.normalized(): ChannelCustomization = copy(
        customName = customName?.trim()?.takeUnless { it.isBlank() },
        customGroup = customGroup?.trim()?.takeUnless { it.isBlank() },
        customLogoUrl = customLogoUrl?.trim()?.takeUnless { it.isBlank() },
        guideChannelId = guideChannelId?.trim()?.takeUnless { it.isBlank() },
        updatedAtMs = updatedAtMs.coerceAtLeast(0L)
    )

}
