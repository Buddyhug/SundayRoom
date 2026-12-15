package com.sundayroom.app.data

const val SUNDAY_ROOM_API_V1 = "sundayroom.v1"

object SyncPayloadSafety {
    private const val MAX_PAYLOAD_CHARS = 64 * 1024
    private val urlPattern = Regex("(?i)\\b(?:https?|rtmp|rtsp|udp)://")
    private val secretFieldPattern = Regex(
        "(?i)(?:password|passwd|access[_-]?token|refresh[_-]?token|authorization|api[_-]?key|secret|stream[_-]?url|playback[_-]?url|playlist[_-]?url|xmltv[_-]?url)\\s*[\\\"']?\\s*[:=]"
    )

    fun requireSafe(encoded: String): String {
        require(encoded.length <= MAX_PAYLOAD_CHARS) { "sync payload is too large" }
        require(!urlPattern.containsMatchIn(encoded)) { "sync payload must not contain URLs" }
        require(!secretFieldPattern.containsMatchIn(encoded)) {
            "sync payload must not contain credentials or provider secrets"
        }
        return encoded
    }
}

enum class SyncEntityType {
    PROFILE,
    DEVICE,
    PROVIDER_SOURCE,
    CHANNEL_CUSTOMIZATION,
    PLAYLIST_RULES,
    FAVORITE,
    WATCH_STATE,
    WATCH_HISTORY,
    WATCHLIST,
    HISTORY_RESET
}

data class SyncVersion(
    val revision: Long,
    val changedAtMs: Long,
    val deviceId: String
) : Comparable<SyncVersion> {
    init {
        require(revision >= 0L) { "revision must not be negative" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }
    }

    override fun compareTo(other: SyncVersion): Int = compareValuesBy(
        this,
        other,
        { it.revision },
        { it.changedAtMs },
        { it.deviceId }
    )
}

data class SyncEntity<T>(
    val apiVersion: String = SUNDAY_ROOM_API_V1,
    val entityType: SyncEntityType,
    val entityId: String,
    val profileId: String,
    val version: SyncVersion,
    val payload: T?,
    val deletedAtMs: Long? = null
) {
    init {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(payload != null || deletedAtMs != null) {
            "an entity must have a payload or a deletion tombstone"
        }
    }

    val isDeleted: Boolean
        get() = deletedAtMs != null
}

data class SyncPage<T>(
    val apiVersion: String = SUNDAY_ROOM_API_V1,
    val cursor: String?,
    val changes: List<SyncEntity<T>>,
    val resets: List<HistoryReset> = emptyList()
)

data class SyncPushResult<T>(
    val apiVersion: String = SUNDAY_ROOM_API_V1,
    val acknowledgedChanges: List<SyncEntity<T>> = emptyList(),
    val acknowledgedResets: List<HistoryReset> = emptyList(),
    val serverPage: SyncPage<T>? = null
) {
    init {
        require(apiVersion == SUNDAY_ROOM_API_V1) { "unsupported sync API version" }
    }
}

class SyncTransportException(
    message: String,
    val retryable: Boolean = true,
    cause: Throwable? = null
) : RuntimeException(message, cause)

enum class HistoryResetScope {
    WATCH_PROGRESS,
    WATCH_HISTORY,
    ALL_PROFILE_HISTORY
}

data class HistoryReset(
    val profileId: String,
    val scope: HistoryResetScope,
    val resetAtMs: Long,
    val issuedAtMs: Long,
    val deviceId: String
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(resetAtMs >= 0L) { "resetAtMs must not be negative" }
        require(issuedAtMs >= 0L) { "issuedAtMs must not be negative" }
        require(deviceId.isNotBlank()) { "deviceId must not be blank" }
    }
}

object SyncConflictResolver {
    fun <T> merge(local: SyncEntity<T>?, remote: SyncEntity<T>?): SyncEntity<T>? {
        if (local == null) return remote
        if (remote == null) return local
        return when {
            local.version.revision == remote.version.revision &&
                local.version.changedAtMs == remote.version.changedAtMs &&
                local.isDeleted != remote.isDeleted -> if (local.isDeleted) local else remote
            local.version > remote.version -> local
            remote.version > local.version -> remote
            local.isDeleted && !remote.isDeleted -> local
            remote.isDeleted && !local.isDeleted -> remote
            local.version.deviceId >= remote.version.deviceId -> local
            else -> remote
        }
    }

    fun isSuppressedByReset(changedAtMs: Long, reset: HistoryReset?): Boolean =
        reset != null && changedAtMs <= reset.resetAtMs
}

interface LocalFirstRepository<T> {
    fun get(entityId: String): T?
    fun put(entityId: String, value: T, changedAtMs: Long)
    fun delete(entityId: String, deletedAtMs: Long)
}

interface SyncTransport<T> {
    fun pull(profileId: String, cursor: String?): SyncPage<T>
    fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset> = emptyList()
    ): SyncPushResult<T>
}

interface SyncAccessTokenProvider {
    fun <T> withAccessToken(block: (CharArray) -> T): T?
}

interface AuthenticatedSyncEndpoint<T> {
    fun pull(profileId: String, cursor: String?, accessToken: CharArray): SyncPage<T>

    fun push(
        profileId: String,
        changes: List<SyncEntity<T>>,
        resets: List<HistoryReset>,
        accessToken: CharArray
    ): SyncPushResult<T>
}

interface SecureCredentialStore {
    fun save(providerId: String, accountId: String, username: String, password: CharArray)
    fun <T> withCredentials(
        providerId: String,
        accountId: String,
        block: (username: String, password: CharArray) -> T
    ): T?

    fun delete(providerId: String, accountId: String)
}
