package com.sundayroom.app.data

enum class WatchAuthority {
    LOCAL,
    TRAKT,
    SIMKL
}

data class WatchAuthoritySelection(
    val profileId: String,
    val authority: WatchAuthority = WatchAuthority.LOCAL,
    val changedAtMs: Long = 0L
) {
    init {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(changedAtMs >= 0L) { "changedAtMs must not be negative" }
    }
}

class WatchAuthoritySelectionStore(
    private val repository: LocalFirstRepository<String>,
    private val entityPrefix: String = DEFAULT_ENTITY_PREFIX
) {
    init {
        require(entityPrefix.isNotBlank()) { "entityPrefix must not be blank" }
    }

    fun load(profileId: String): WatchAuthoritySelection? {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        return repository.get(entityId(profileId))
            ?.let(WatchAuthoritySelectionCodec::decode)
            ?.takeIf { it.profileId == profileId }
    }

    fun loadOrDefault(profileId: String): WatchAuthoritySelection =
        load(profileId) ?: WatchAuthoritySelection(profileId)

    fun save(selection: WatchAuthoritySelection) {
        repository.put(
            entityId(selection.profileId),
            WatchAuthoritySelectionCodec.encode(selection),
            selection.changedAtMs
        )
    }

    fun delete(profileId: String, deletedAtMs: Long) {
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(deletedAtMs >= 0L) { "deletedAtMs must not be negative" }
        repository.delete(entityId(profileId), deletedAtMs)
    }

    private fun entityId(profileId: String): String {
        require(!profileId.contains('\t') && !profileId.contains('\n')) {
            "profileId must not contain line separators"
        }
        return "$entityPrefix$profileId"
    }

    private companion object {
        const val DEFAULT_ENTITY_PREFIX = "watch_authority:"
    }
}

object WatchAuthoritySelectionCodec {
    private const val VERSION = "sundayroom-watch-authority-v1"

    fun encode(selection: WatchAuthoritySelection): String = buildString {
        appendLine(VERSION)
        append("profile\t").append(selection.profileId.encodeField()).appendLine()
        append("authority\t").append(selection.authority.name).appendLine()
        append("changedAtMs\t").append(selection.changedAtMs).appendLine()
    }

    fun decode(text: String): WatchAuthoritySelection? {
        val fields = text.lineSequence()
            .filter { it.isNotBlank() }
            .map { it.split('\t') }
            .toList()
        if (fields.firstOrNull() != listOf(VERSION)) return null
        val payloadFields = fields.drop(1)
        val expectedKeys = setOf("profile", "authority", "changedAtMs")
        if (payloadFields.size != expectedKeys.size ||
            payloadFields.any { it.size != 2 || it.first() !in expectedKeys } ||
            payloadFields.map { it.first() }.toSet() != expectedKeys
        ) {
            return null
        }
        val profile = payloadFields.firstOrNull { it.first() == "profile" }
            ?.getOrNull(1)?.decodeField() ?: return null
        val authority = payloadFields.firstOrNull { it.firstOrNull() == "authority" }
            ?.getOrNull(1)?.let { runCatching { WatchAuthority.valueOf(it) }.getOrNull() }
            ?: return null
        val changedAtMs = payloadFields.firstOrNull { it.firstOrNull() == "changedAtMs" }
            ?.getOrNull(1)?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
        return runCatching { WatchAuthoritySelection(profile, authority, changedAtMs) }.getOrNull()
    }

    private fun String.encodeField(): String = toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun String.decodeField(): String? {
        if (isEmpty() || length % 2 != 0 || any { it !in "0123456789abcdefABCDEF" }) return null
        return runCatching {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }.toString(Charsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}

enum class ExternalWatchMergeDecision {
    REJECT_PROFILE,
    REJECT_AUTHORITY,
    SUPPRESS_RESET,
    KEEP_LOCAL,
    APPLY_REMOTE
}

object ExternalWatchAuthorityPolicy {
    fun decide(
        selection: WatchAuthoritySelection,
        remote: ExternalWatchItem,
        localChangedAtMs: Long?,
        reset: ExternalWatchReset?
    ): ExternalWatchMergeDecision {
        if (selection.profileId != remote.profileId) {
            return ExternalWatchMergeDecision.REJECT_PROFILE
        }
        if (!selection.authority.matches(remote.provider)) {
            return ExternalWatchMergeDecision.REJECT_AUTHORITY
        }
        if (ExternalWatchSyncMapper.isSuppressedByReset(remote, reset)) {
            return ExternalWatchMergeDecision.SUPPRESS_RESET
        }
        if (localChangedAtMs != null && localChangedAtMs >= remote.changedAtMs) {
            return ExternalWatchMergeDecision.KEEP_LOCAL
        }
        return ExternalWatchMergeDecision.APPLY_REMOTE
    }

    private fun WatchAuthority.matches(provider: ExternalWatchProvider): Boolean = when (this) {
        WatchAuthority.TRAKT -> provider == ExternalWatchProvider.TRAKT
        WatchAuthority.SIMKL -> provider == ExternalWatchProvider.SIMKL
        WatchAuthority.LOCAL -> false
    }
}
