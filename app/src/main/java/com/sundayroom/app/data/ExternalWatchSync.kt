package com.sundayroom.app.data

enum class ExternalWatchProvider(val wireName: String) {
    TRAKT("trakt"),
    SIMKL("simkl")
}

enum class ExternalWatchKind {
    MOVIE,
    EPISODE
}

data class ExternalWatchItem(
    val profileId: String,
    val contentId: StableContentId,
    val provider: ExternalWatchProvider,
    val externalId: String,
    val kind: ExternalWatchKind,
    val watched: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val changedAtMs: Long
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(externalId.matches(EXTERNAL_ID_PATTERN)) {
            "externalId must be a bounded provider identifier"
        }
        require(positionMs >= 0L) { "positionMs must not be negative" }
        require(durationMs >= 0L) { "durationMs must not be negative" }
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
    }

    val normalizedPositionMs: Long
        get() = positionMs.coerceAtMost(durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)

    companion object {
        private val EXTERNAL_ID_PATTERN = Regex("[A-Za-z0-9._~-]{1,128}")
    }
}

data class ExternalWatchReset(
    val profileId: String,
    val provider: ExternalWatchProvider,
    val scope: HistoryResetScope,
    val resetAtMs: Long,
    val issuedAtMs: Long
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(resetAtMs >= 0L) { "resetAtMs must not be negative" }
        require(issuedAtMs >= 0L) { "issuedAtMs must not be negative" }
    }
}

data class ExternalWatchSyncPage(
    val provider: ExternalWatchProvider,
    val cursor: String?,
    val items: List<ExternalWatchItem>,
    val resets: List<ExternalWatchReset> = emptyList()
)

object ExternalWatchSyncMapper {
    fun toSyncEntity(
        item: ExternalWatchItem,
        revision: Long,
        deviceId: String
    ): SyncEntity<MediaWatchState> = SyncEntity(
        entityType = SyncEntityType.WATCH_STATE,
        entityId = item.contentId.value,
        profileId = item.profileId,
        version = SyncVersion(revision, item.changedAtMs, deviceId),
        payload = MediaWatchState(
            positionMs = item.normalizedPositionMs,
            durationMs = item.durationMs,
            watched = item.watched
        )
    )

    fun toHistoryReset(reset: ExternalWatchReset, deviceId: String): HistoryReset = HistoryReset(
        profileId = reset.profileId,
        scope = reset.scope,
        resetAtMs = reset.resetAtMs,
        issuedAtMs = reset.issuedAtMs,
        deviceId = deviceId
    )

    fun isSuppressedByReset(item: ExternalWatchItem, reset: ExternalWatchReset?): Boolean =
        reset != null &&
            item.profileId == reset.profileId &&
            item.provider == reset.provider &&
            item.changedAtMs <= reset.resetAtMs
}

interface ExternalWatchSyncAdapter {
    val provider: ExternalWatchProvider

    fun pull(profileId: String, cursor: String?): ExternalWatchSyncPage

    fun push(profileId: String, items: List<ExternalWatchItem>): ExternalWatchSyncPage

    fun reset(profileId: String, scope: HistoryResetScope, resetAtMs: Long): ExternalWatchReset
}
