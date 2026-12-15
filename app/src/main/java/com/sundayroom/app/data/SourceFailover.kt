package com.sundayroom.app.data

enum class SourceFailoverAction {
    KEEP_CURRENT,
    SWITCH_SOURCE,
    ASK_TO_INTERRUPT,
    SKIP_BUSY,
    NO_FALLBACK
}

enum class SourceFailoverReason {
    ALREADY_PLAYING,
    CAPACITY_AVAILABLE,
    AUTOMATIC_RECOVERY,
    INTERRUPT_CONFIRMATION_REQUIRED,
    ALL_CANDIDATES_BUSY,
    NO_ELIGIBLE_FALLBACK
}

data class SourceFailoverCandidate(
    val sourceId: String,
    val providerId: String,
    val contentId: StableContentId,
    val kind: ProviderSourceKind,
    val health: ProviderSourceHealthStatus = ProviderSourceHealthStatus.AUTO
) {
    init {
        require(sourceId.isNotBlank()) { "sourceId must not be blank" }
        require(providerId.isNotBlank()) { "providerId must not be blank" }
        require(!sourceId.contains("://")) { "sourceId must not be a playback URL" }
        require(!providerId.contains("://")) { "providerId must not be a playback URL" }
    }
}

data class SourceFailoverRequest(
    val current: SourceFailoverCandidate?,
    val candidates: List<SourceFailoverCandidate>,
    val attemptedSourceIds: Set<String> = emptySet(),
    val connectionStatus: XtreamConnectionStatus = XtreamConnectionStatus.UNKNOWN,
    val currentAppOwnsStream: Boolean = false,
    val automaticRecovery: Boolean = false
)

data class SourceFailoverDecision(
    val action: SourceFailoverAction,
    val reason: SourceFailoverReason,
    val candidate: SourceFailoverCandidate? = null
)

object SourceFailoverPlanner {
    fun decide(request: SourceFailoverRequest): SourceFailoverDecision {
        val current = request.current
        val sameStream = request.candidates.firstOrNull { candidate ->
            current != null && candidate.sourceId == current.sourceId && candidate.contentId == current.contentId
        }
        if (sameStream != null) {
            return SourceFailoverDecision(
                action = SourceFailoverAction.KEEP_CURRENT,
                reason = SourceFailoverReason.ALREADY_PLAYING,
                candidate = sameStream
            )
        }

        val eligible = request.candidates
            .withIndex()
            .filter { (_, candidate) ->
                candidate.sourceId !in request.attemptedSourceIds &&
                    candidate.health != ProviderSourceHealthStatus.OFFLINE
            }
            .sortedWith(compareBy<IndexedValue<SourceFailoverCandidate>> { healthRank(it.value.health) }.thenBy { it.index })

        var interruptCandidate: SourceFailoverCandidate? = null
        eligible.forEach { indexedCandidate ->
            val candidate = indexedCandidate.value
            val connectionDecision = when (candidate.kind) {
                ProviderSourceKind.XTREAM -> XtreamConnectionPolicy.decide(
                    status = request.connectionStatus,
                    sameStream = false,
                    currentAppOwnsStream = request.currentAppOwnsStream
                )
                ProviderSourceKind.M3U -> XtreamConnectionDecision.ALLOW
            }

            when (connectionDecision) {
                XtreamConnectionDecision.ALLOW -> return SourceFailoverDecision(
                    action = SourceFailoverAction.SWITCH_SOURCE,
                    reason = SourceFailoverReason.CAPACITY_AVAILABLE,
                    candidate = candidate
                )

                XtreamConnectionDecision.ASK_TO_INTERRUPT -> {
                    if (request.automaticRecovery && request.currentAppOwnsStream) {
                        return SourceFailoverDecision(
                            action = SourceFailoverAction.SWITCH_SOURCE,
                            reason = SourceFailoverReason.AUTOMATIC_RECOVERY,
                            candidate = candidate
                        )
                    }
                    if (interruptCandidate == null) interruptCandidate = candidate
                }

                XtreamConnectionDecision.SKIP_BUSY -> Unit
            }
        }

        if (interruptCandidate != null) {
            return SourceFailoverDecision(
                action = SourceFailoverAction.ASK_TO_INTERRUPT,
                reason = SourceFailoverReason.INTERRUPT_CONFIRMATION_REQUIRED,
                candidate = interruptCandidate
            )
        }

        return SourceFailoverDecision(
            action = if (eligible.isEmpty()) SourceFailoverAction.NO_FALLBACK else SourceFailoverAction.SKIP_BUSY,
            reason = if (eligible.isEmpty()) {
                SourceFailoverReason.NO_ELIGIBLE_FALLBACK
            } else {
                SourceFailoverReason.ALL_CANDIDATES_BUSY
            }
        )
    }

    private fun healthRank(status: ProviderSourceHealthStatus): Int = when (status) {
        ProviderSourceHealthStatus.HEALTHY -> 0
        ProviderSourceHealthStatus.AUTO -> 1
        ProviderSourceHealthStatus.DEGRADED -> 2
        ProviderSourceHealthStatus.OFFLINE -> 3
    }
}
