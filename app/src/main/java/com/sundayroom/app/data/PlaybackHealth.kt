package com.sundayroom.app.data

enum class PlaybackHealthStatus {
    UNKNOWN,
    HEALTHY,
    DEGRADED,
    UNHEALTHY
}

data class PlaybackHealthSummary(
    val status: PlaybackHealthStatus,
    val attemptCount: Int,
    val firstFrameCount: Int,
    val stallCount: Int,
    val errorCount: Int,
    val recoveryCount: Int,
    val failoverCount: Int,
    val averageStartupLatencyMs: Long?,
    val activeAttemptReady: Boolean
) {
    val statusLabel: String
        get() = when (status) {
            PlaybackHealthStatus.UNKNOWN -> "No playback yet"
            PlaybackHealthStatus.HEALTHY -> "Healthy"
            PlaybackHealthStatus.DEGRADED -> "Degraded"
            PlaybackHealthStatus.UNHEALTHY -> "Unhealthy"
        }

    val detail: String
        get() {
            val latency = averageStartupLatencyMs?.let { " · startup ${it}ms" }.orEmpty()
            return "$firstFrameCount/$attemptCount first frames · $stallCount stalls · $errorCount errors$latency"
        }
}

object PlaybackHealthAnalyzer {
    private const val DEGRADED_STARTUP_LATENCY_MS = 15_000L

    fun analyze(snapshot: PlaybackTimelineSnapshot): PlaybackHealthSummary {
        val events = snapshot.events
        val attempts = events
            .filter { it.eventType == PlaybackTimelineEventType.ATTEMPT_STARTED }
            .associateBy { it.attemptId }
        val firstFrames = events
            .filter { it.eventType == PlaybackTimelineEventType.FIRST_FRAME }
            .groupBy { it.attemptId }
        val startupLatencies = attempts.values.mapNotNull { attempt ->
            firstFrames[attempt.attemptId]
                ?.minByOrNull { it.atMs }
                ?.let { firstFrame -> (firstFrame.atMs - attempt.atMs).coerceAtLeast(0L) }
        }
        val attemptCount = attempts.size
        val firstFrameCount = firstFrames.keys.count { it in attempts }
        val stallCount = events.count { it.eventType == PlaybackTimelineEventType.STALL }
        val errorCount = events.count { it.eventType == PlaybackTimelineEventType.ERROR }
        val recoveryCount = events.count { it.eventType == PlaybackTimelineEventType.RECOVERED }
        val failoverCount = events.count { it.eventType == PlaybackTimelineEventType.FAILOVER }
        val activeAttemptReady = snapshot.activeAttemptId?.let { firstFrames[it].orEmpty().isNotEmpty() } ?: false
        val averageStartupLatencyMs = startupLatencies
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toLong()

        val status = when {
            attemptCount == 0 -> PlaybackHealthStatus.UNKNOWN
            !activeAttemptReady && snapshot.activeAttemptId != null &&
                events.any { it.attemptId == snapshot.activeAttemptId && it.eventType == PlaybackTimelineEventType.ERROR } ->
                PlaybackHealthStatus.UNHEALTHY
            firstFrameCount == 0 && errorCount > 0 -> PlaybackHealthStatus.UNHEALTHY
            stallCount > 0 || errorCount > 0 || recoveryCount > 0 || failoverCount > 0 ||
                !activeAttemptReady || startupLatencies.any { it > DEGRADED_STARTUP_LATENCY_MS } ->
                PlaybackHealthStatus.DEGRADED
            else -> PlaybackHealthStatus.HEALTHY
        }

        return PlaybackHealthSummary(
            status = status,
            attemptCount = attemptCount,
            firstFrameCount = firstFrameCount,
            stallCount = stallCount,
            errorCount = errorCount,
            recoveryCount = recoveryCount,
            failoverCount = failoverCount,
            averageStartupLatencyMs = averageStartupLatencyMs,
            activeAttemptReady = activeAttemptReady
        )
    }
}
