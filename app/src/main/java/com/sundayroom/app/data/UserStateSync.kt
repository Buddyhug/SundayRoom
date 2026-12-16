package com.sundayroom.app.data

private fun requireSafeUserStateContentId(contentId: StableContentId) {
    require(contentId.value.isNotBlank()) { "content ID must not be blank" }
    require(!contentId.value.contains("://")) { "content ID must not be a URL" }
}

private fun contentIdFromEntityId(entityId: String, prefix: String): StableContentId? {
    val value = entityId.removePrefix("$prefix:")
    if (value == entityId || value.isBlank() || value.contains("://")) return null
    return StableContentId(value)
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
    ).joinToString(FIELD_SEPARATOR).also {
        requireSafeUserStateContentId(contentId)
    }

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
    ).joinToString(FIELD_SEPARATOR).also {
        requireSafeUserStateContentId(customization.contentId)
    }

    fun encodePlaylistRules(rules: PlaylistRules): String = listOf(
        VERSION,
        "playlist-rules",
        encodeStructuredText(PlaylistRulesCodec.encode(rules))
    ).joinToString(FIELD_SEPARATOR)

    fun decode(entityType: SyncEntityType, encoded: String): UserStateSyncPayload? {
        val fields = encoded.split(FIELD_SEPARATOR)
        if (fields.firstOrNull() != VERSION) return null
        return runCatching {
            when (entityType) {
                SyncEntityType.FAVORITE ->
                    UserStateSyncPayload.Favorite.takeIf { fields == listOf(VERSION, "favorite") }
                SyncEntityType.WATCHLIST ->
                    UserStateSyncPayload.Watchlist.takeIf { fields == listOf(VERSION, "watchlist") }
                SyncEntityType.WATCH_STATE -> if (fields.size == 6 && fields[1] == "watch-state") {
                    val contentId = decodeContentId(fields[2]) ?: return@runCatching null
                    val positionMs = fields[3].toLongOrNull()?.coerceAtLeast(0L) ?: return@runCatching null
                    val durationMs = fields[4].toLongOrNull()?.coerceAtLeast(0L) ?: return@runCatching null
                    val watched = fields[5].toBooleanStrictOrNull() ?: return@runCatching null
                    UserStateSyncPayload.WatchState(
                        contentId = contentId,
                        state = MediaWatchState(positionMs, durationMs, watched)
                    )
                } else {
                    null
                }
                SyncEntityType.CHANNEL_CUSTOMIZATION -> if (
                    fields.size == 10 && fields[1] == "channel-customization"
                ) {
                    val contentId = decodeContentId(fields[2]) ?: return@runCatching null
                    val updatedAtMs = fields[9].toLongOrNull()?.coerceAtLeast(0L)
                        ?: return@runCatching null
                    UserStateSyncPayload.ChannelCustomization(
                        customization = ChannelCustomization(
                            contentId = contentId,
                            customName = decodeText(fields[3]),
                            customGroup = decodeText(fields[4]),
                            customLogoUrl = decodeText(fields[5]),
                            guideChannelId = decodeText(fields[6]),
                            hidden = fields[7].toBooleanStrictOrNull() ?: return@runCatching null,
                            favorite = fields[8].toBooleanStrictOrNull() ?: return@runCatching null,
                            updatedAtMs = updatedAtMs
                        )
                    )
                } else {
                    null
                }
                SyncEntityType.PLAYLIST_RULES -> if (
                    fields.size == 3 && fields[1] == "playlist-rules"
                ) {
                    val rulesText = decodeText(fields[2]) ?: return@runCatching null
                    val rules = PlaylistRulesCodec.decode(rulesText)
                    if (PlaylistRulesCodec.encode(rules) != rulesText) return@runCatching null
                    UserStateSyncPayload.PlaylistRules(rules)
                } else {
                    null
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun decodeContentId(encoded: String): StableContentId? =
        decodeText(encoded)?.let(::StableContentId)?.also(::requireSafeUserStateContentId)

    private fun decodeText(encoded: String): String? {
        if (encoded.isEmpty() || encoded.length % 2 != 0 || !encoded.matches(Regex("[0-9a-fA-F]+"))) {
            return null
        }
        val bytes = ByteArray(encoded.length / 2)
        encoded.chunked(2).forEachIndexed { index, pair ->
            bytes[index] = pair.toInt(16).toByte()
        }
        val value = bytes.toString(Charsets.UTF_8)
        return value.takeUnless { unsafeTextPattern.containsMatchIn(it) || it.contains("://") }
    }

    private fun encodeText(value: String?): String = value.orEmpty()
        .takeUnless { unsafeTextPattern.containsMatchIn(it) }
        .orEmpty()
        .replace("\r", " ")
        .replace("\n", " ")
        .toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun encodeStructuredText(value: String): String = value
        .takeUnless { unsafeTextPattern.containsMatchIn(it) }
        .orEmpty()
        .toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

sealed class UserStateSyncPayload {
    data object Favorite : UserStateSyncPayload()

    data object Watchlist : UserStateSyncPayload()

    data class WatchState(
        val contentId: StableContentId,
        val state: MediaWatchState
    ) : UserStateSyncPayload()

    data class ChannelCustomization(
        val customization: com.sundayroom.app.data.ChannelCustomization
    ) : UserStateSyncPayload()

    data class PlaylistRules(
        val rules: com.sundayroom.app.data.PlaylistRules
    ) : UserStateSyncPayload()
}

data class UserStateSyncLedger(
    val profileId: String,
    val entities: Map<SyncEntityKey, SyncEntity<String>> = emptyMap(),
    val resets: Map<HistoryResetScope, HistoryReset> = emptyMap()
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        entities.forEach { (key, entity) ->
            require(key.profileId == profileId) { "ledger entity belongs to another profile" }
            require(entity.profileId == profileId) { "ledger entity belongs to another profile" }
        }
        resets.values.forEach { reset ->
            require(reset.profileId == profileId) { "ledger reset belongs to another profile" }
        }
    }

    companion object {
        fun empty(profileId: String): UserStateSyncLedger = UserStateSyncLedger(profileId)
    }
}

object UserStateSyncApplier {
    fun applyRemote(
        ledger: UserStateSyncLedger,
        page: SyncPage<String>
    ): UserStateSyncLedger {
        require(page.apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
        val nextEntities = ledger.entities.toMutableMap()
        val nextResets = ledger.resets.toMutableMap()

        page.changes.forEach { change ->
            if (!isValidChange(ledger.profileId, change)) return@forEach
            val winner = SyncConflictResolver.merge(nextEntities[change.key()], change)
            if (winner == change) nextEntities[change.key()] = change
        }
        page.resets.forEach { reset ->
            if (reset.profileId != ledger.profileId) return@forEach
            val current = nextResets[reset.scope]
            if (current == null || compareResets(reset, current) > 0) {
                nextResets[reset.scope] = reset
            }
        }
        return UserStateSyncLedger(
            profileId = ledger.profileId,
            entities = nextEntities,
            resets = nextResets
        )
    }

    fun snapshot(ledger: UserStateSyncLedger): UserStateSyncSnapshot {
        val favorites = mutableSetOf<StableContentId>()
        val watchlist = mutableSetOf<StableContentId>()
        val watchStates = mutableMapOf<StableContentId, MediaWatchState>()
        val customizations = mutableMapOf<StableContentId, ChannelCustomization>()
        var playlistRules = PlaylistRules()

        ledger.entities.values
            .sortedWith(compareBy<SyncEntity<String>> { it.entityType.name }.thenBy { it.entityId })
            .forEach { entity ->
                if (entity.isDeleted || isSuppressed(entity, ledger.resets)) return@forEach
                when (val payload = entity.payload?.let {
                    UserStateSyncPayloadCodec.decode(entity.entityType, it)
                }) {
                    UserStateSyncPayload.Favorite ->
                        contentIdFromEntityId(entity.entityId, "favorite")?.let(favorites::add)
                    UserStateSyncPayload.Watchlist ->
                        contentIdFromEntityId(entity.entityId, "watchlist")?.let(watchlist::add)
                    is UserStateSyncPayload.WatchState -> if (
                        entityIdMatches(entity.entityId, "watch-state", payload.contentId)
                    ) {
                        watchStates[payload.contentId] = payload.state
                    }
                    is UserStateSyncPayload.ChannelCustomization -> {
                        val customization = payload.customization
                        if (entityIdMatches(entity.entityId, "channel-customization", customization.contentId)) {
                            customizations[customization.contentId] = customization
                        }
                    }
                    is UserStateSyncPayload.PlaylistRules -> playlistRules = payload.rules
                    null -> Unit
                }
            }
        return UserStateSyncSnapshot(
            favorites = favorites,
            watchlist = watchlist,
            watchStates = watchStates,
            channelCustomizations = customizations,
            playlistRules = playlistRules
        )
    }

    private fun isValidChange(profileId: String, change: SyncEntity<String>): Boolean {
        if (change.apiVersion != SUNDAY_ROOM_API_V1 || change.profileId != profileId) return false
        if (change.payload != null && runCatching { SyncPayloadSafety.requireSafe(change.payload) }.isFailure) {
            return false
        }
        if (change.isDeleted) return validEntityId(change)
        val payload = change.payload ?: return false
        return when (val decoded = UserStateSyncPayloadCodec.decode(change.entityType, payload)) {
            UserStateSyncPayload.Favorite -> validEntityId(change, "favorite")
            UserStateSyncPayload.Watchlist -> validEntityId(change, "watchlist")
            is UserStateSyncPayload.WatchState ->
                entityIdMatches(change.entityId, "watch-state", decoded.contentId)
            is UserStateSyncPayload.ChannelCustomization ->
                entityIdMatches(change.entityId, "channel-customization", decoded.customization.contentId)
            is UserStateSyncPayload.PlaylistRules -> change.entityId == "playlist-rules"
            null -> false
        }
    }

    private fun validEntityId(entity: SyncEntity<String>, prefix: String? = null): Boolean = when {
        prefix == null -> entity.entityId.isNotBlank() && !entity.entityId.contains("://")
        else -> contentIdFromEntityId(entity.entityId, prefix) != null
    }

    private fun entityIdMatches(entityId: String, prefix: String, contentId: StableContentId): Boolean =
        contentIdFromEntityId(entityId, prefix) == contentId

    private fun isSuppressed(
        entity: SyncEntity<String>,
        resets: Map<HistoryResetScope, HistoryReset>
    ): Boolean {
        val reset = when (entity.entityType) {
            SyncEntityType.WATCH_STATE -> resets[HistoryResetScope.WATCH_PROGRESS]
            SyncEntityType.WATCH_HISTORY -> resets[HistoryResetScope.WATCH_HISTORY]
            else -> null
        } ?: resets[HistoryResetScope.ALL_PROFILE_HISTORY]
        return SyncConflictResolver.isSuppressedByReset(entity.version.changedAtMs, reset)
    }

    private fun compareResets(first: HistoryReset, second: HistoryReset): Int = compareValuesBy(
        first,
        second,
        { it.resetAtMs },
        { it.issuedAtMs },
        { it.deviceId }
    )

    private fun <T> SyncEntity<T>.key(): SyncEntityKey =
        SyncEntityKey(profileId, entityType, entityId)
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
