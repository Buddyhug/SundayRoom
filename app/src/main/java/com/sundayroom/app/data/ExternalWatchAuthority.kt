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
