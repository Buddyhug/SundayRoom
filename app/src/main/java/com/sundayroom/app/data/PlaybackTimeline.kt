package com.sundayroom.app.data

import java.util.ArrayDeque

enum class PlaybackTimelineSessionKind {
    LIVE,
    VOD
}

enum class PlaybackTimelineEventType {
    ATTEMPT_STARTED,
    STATE_CHANGED,
    READY,
    FIRST_FRAME,
    RECOVERED,
    STALL,
    ERROR,
    FAILOVER
}

data class PlaybackTimelineEvent(
    val eventType: PlaybackTimelineEventType,
    val atMs: Long,
    val attemptId: Long,
    val sessionKind: PlaybackTimelineSessionKind,
    val state: String? = null,
    val positionMs: Long? = null,
    val bufferedAheadMs: Long? = null,
    val bufferedPercentage: Int? = null,
    val videoTrack: String? = null,
    val audioTrack: String? = null,
    val captionTrack: String? = null,
    val errorCode: String? = null,
    val detail: String? = null
)

data class PlaybackTimelineSnapshot(
    val playerIdentity: String,
    val profileKey: String,
    val activeAttemptId: Long?,
    val events: List<PlaybackTimelineEvent>,
    val prepareCount: Int = 0,
    val mediaItemChangeCount: Int = 0,
    val surfaceMoveCount: Int = 0
)

class PlaybackTimelineRecorder(
    private val maxEvents: Int = DEFAULT_MAX_EVENTS,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    playerIdentity: String = DEFAULT_PLAYER_IDENTITY
) {
    private val boundedMaxEvents = maxEvents.coerceAtLeast(1)
    private val events = ArrayDeque<PlaybackTimelineEvent>()
    private val safePlayerIdentity = sanitizeField(playerIdentity) ?: DEFAULT_PLAYER_IDENTITY
    private var safeProfileKey = DEFAULT_PROFILE_KEY
    private var nextAttemptId = 0L
    private var activeAttemptId: Long? = null
    private var activeSessionKind: PlaybackTimelineSessionKind? = null
    private var firstFrameAttemptId: Long? = null
    private var bufferingAttemptId: Long? = null
    private var prepareCount = 0
    private var mediaItemChangeCount = 0
    private var surfaceMoveCount = 0

    @Synchronized
    fun setProfileKey(profileKey: String) {
        safeProfileKey = sanitizeField(profileKey)?.ifBlank { DEFAULT_PROFILE_KEY } ?: DEFAULT_PROFILE_KEY
    }

    @Synchronized
    fun recordPrepare() {
        prepareCount++
    }

    @Synchronized
    fun recordMediaItemChange() {
        mediaItemChangeCount++
    }

    @Synchronized
    fun recordSurfaceMove() {
        surfaceMoveCount++
    }

    @Synchronized
    fun startAttempt(sessionKind: PlaybackTimelineSessionKind): Long {
        val attemptId = ++nextAttemptId
        activeAttemptId = attemptId
        activeSessionKind = sessionKind
        firstFrameAttemptId = null
        bufferingAttemptId = null
        append(
            eventType = PlaybackTimelineEventType.ATTEMPT_STARTED,
            attemptId = attemptId,
            sessionKind = sessionKind,
            detail = sessionKind.name.lowercase()
        )
        return attemptId
    }

    @Synchronized
    fun recordState(
        state: String,
        positionMs: Long,
        bufferedAheadMs: Long,
        bufferedPercentage: Int,
        videoTrack: String?,
        audioTrack: String?,
        captionTrack: String?
    ) {
        recordActive(
            eventType = PlaybackTimelineEventType.STATE_CHANGED,
            state = state,
            positionMs = positionMs,
            bufferedAheadMs = bufferedAheadMs,
            bufferedPercentage = bufferedPercentage,
            videoTrack = videoTrack,
            audioTrack = audioTrack,
            captionTrack = captionTrack
        )
    }

    @Synchronized
    fun recordReady(
        positionMs: Long,
        bufferedAheadMs: Long,
        bufferedPercentage: Int,
        videoTrack: String?,
        audioTrack: String?,
        captionTrack: String?
    ) {
        recordActive(
            eventType = PlaybackTimelineEventType.READY,
            state = "ready",
            positionMs = positionMs,
            bufferedAheadMs = bufferedAheadMs,
            bufferedPercentage = bufferedPercentage,
            videoTrack = videoTrack,
            audioTrack = audioTrack,
            captionTrack = captionTrack
        )
    }

    @Synchronized
    fun recordFirstFrame(
        positionMs: Long,
        bufferedAheadMs: Long,
        bufferedPercentage: Int,
        videoTrack: String?,
        audioTrack: String?,
        captionTrack: String?
    ) {
        val attemptId = activeAttemptId ?: return
        if (firstFrameAttemptId == attemptId) return
        firstFrameAttemptId = attemptId
        recordActive(
            eventType = PlaybackTimelineEventType.FIRST_FRAME,
            state = "first_frame",
            positionMs = positionMs,
            bufferedAheadMs = bufferedAheadMs,
            bufferedPercentage = bufferedPercentage,
            videoTrack = videoTrack,
            audioTrack = audioTrack,
            captionTrack = captionTrack
        )
    }

    @Synchronized
    fun recordRecovered(
        positionMs: Long,
        bufferedAheadMs: Long,
        bufferedPercentage: Int
    ) {
        val attemptId = activeAttemptId ?: return
        if (bufferingAttemptId != attemptId) return
        bufferingAttemptId = null
        recordActive(
            eventType = PlaybackTimelineEventType.RECOVERED,
            state = "recovered",
            positionMs = positionMs,
            bufferedAheadMs = bufferedAheadMs,
            bufferedPercentage = bufferedPercentage
        )
    }

    @Synchronized
    fun recordStall(detail: String = "watchdog") {
        recordActive(eventType = PlaybackTimelineEventType.STALL, detail = detail)
    }

    @Synchronized
    fun recordError(errorCode: String, detail: String? = null) {
        recordActive(
            eventType = PlaybackTimelineEventType.ERROR,
            errorCode = errorCode,
            detail = detail
        )
    }

    @Synchronized
    fun recordFailover(detail: String = "automatic") {
        recordActive(eventType = PlaybackTimelineEventType.FAILOVER, detail = detail)
    }

    @Synchronized
    fun snapshot(): PlaybackTimelineSnapshot = PlaybackTimelineSnapshot(
        playerIdentity = safePlayerIdentity,
        profileKey = safeProfileKey,
        activeAttemptId = activeAttemptId,
        events = events.toList(),
        prepareCount = prepareCount,
        mediaItemChangeCount = mediaItemChangeCount,
        surfaceMoveCount = surfaceMoveCount
    )

    @Synchronized
    fun export(): String {
        val firstEventAtMs = events.firstOrNull()?.atMs ?: clockMs()
        val output = StringBuilder()
        output.append(FORMAT_VERSION).append('\n')
        output.append("player\t").append(safePlayerIdentity).append('\n')
        output.append("profile\t").append(safeProfileKey).append('\n')
        output.append("active_attempt\t").append(activeAttemptId ?: "").append('\n')
        output.append("prepare_count\t").append(prepareCount).append('\n')
        output.append("media_item_change_count\t").append(mediaItemChangeCount).append('\n')
        output.append("surface_move_count\t").append(surfaceMoveCount).append('\n')
        output.append("events\t").append(events.size).append('\n')
        events.forEach { event ->
            output.append("event\t")
                .append(event.eventType.name).append('\t')
                .append(event.atMs - firstEventAtMs).append('\t')
                .append(event.attemptId).append('\t')
                .append(event.sessionKind.name).append('\t')
                .append(sanitizeField(event.state).orEmpty()).append('\t')
                .append(event.positionMs ?: "").append('\t')
                .append(event.bufferedAheadMs ?: "").append('\t')
                .append(event.bufferedPercentage ?: "").append('\t')
                .append(sanitizeField(event.videoTrack).orEmpty()).append('\t')
                .append(sanitizeField(event.audioTrack).orEmpty()).append('\t')
                .append(sanitizeField(event.captionTrack).orEmpty()).append('\t')
                .append(sanitizeField(event.errorCode).orEmpty()).append('\t')
                .append(sanitizeField(event.detail).orEmpty())
                .append('\n')
        }
        return output.toString()
    }

    @Synchronized
    fun clear() {
        events.clear()
        activeAttemptId = null
        activeSessionKind = null
        firstFrameAttemptId = null
        bufferingAttemptId = null
        prepareCount = 0
        mediaItemChangeCount = 0
        surfaceMoveCount = 0
    }

    private fun recordActive(
        eventType: PlaybackTimelineEventType,
        state: String? = null,
        positionMs: Long? = null,
        bufferedAheadMs: Long? = null,
        bufferedPercentage: Int? = null,
        videoTrack: String? = null,
        audioTrack: String? = null,
        captionTrack: String? = null,
        errorCode: String? = null,
        detail: String? = null
    ) {
        val attemptId = activeAttemptId ?: return
        val sessionKind = activeSessionKind ?: return
        if (eventType == PlaybackTimelineEventType.STATE_CHANGED && state == "buffering") {
            bufferingAttemptId = attemptId
        }
        append(
            eventType = eventType,
            attemptId = attemptId,
            sessionKind = sessionKind,
            state = state,
            positionMs = positionMs,
            bufferedAheadMs = bufferedAheadMs,
            bufferedPercentage = bufferedPercentage,
            videoTrack = videoTrack,
            audioTrack = audioTrack,
            captionTrack = captionTrack,
            errorCode = errorCode,
            detail = detail
        )
    }

    private fun append(
        eventType: PlaybackTimelineEventType,
        attemptId: Long,
        sessionKind: PlaybackTimelineSessionKind,
        state: String? = null,
        positionMs: Long? = null,
        bufferedAheadMs: Long? = null,
        bufferedPercentage: Int? = null,
        videoTrack: String? = null,
        audioTrack: String? = null,
        captionTrack: String? = null,
        errorCode: String? = null,
        detail: String? = null
    ) {
        while (events.size >= boundedMaxEvents) events.removeFirst()
        events.addLast(
            PlaybackTimelineEvent(
                eventType = eventType,
                atMs = clockMs(),
                attemptId = attemptId,
                sessionKind = sessionKind,
                state = sanitizeField(state),
                positionMs = positionMs?.coerceAtLeast(0L),
                bufferedAheadMs = bufferedAheadMs?.coerceAtLeast(0L),
                bufferedPercentage = bufferedPercentage?.coerceIn(0, 100),
                videoTrack = sanitizeField(videoTrack),
                audioTrack = sanitizeField(audioTrack),
                captionTrack = sanitizeField(captionTrack),
                errorCode = sanitizeField(errorCode),
                detail = sanitizeField(detail)
            )
        )
    }

    private fun sanitizeField(value: String?): String? {
        if (value == null) return null
        return value
            .replace(URL_PATTERN, "[redacted-url]")
            .replace(CREDENTIAL_PATTERN, "[redacted]")
            .replace(WHITESPACE_PATTERN, " ")
            .trim()
            .take(MAX_FIELD_LENGTH)
    }

    private companion object {
        const val DEFAULT_MAX_EVENTS = 120
        const val DEFAULT_PLAYER_IDENTITY = "media3-player-1"
        const val DEFAULT_PROFILE_KEY = "unknown"
        const val FORMAT_VERSION = "sundayroom-playback-timeline-v1"
        const val MAX_FIELD_LENGTH = 160
        val URL_PATTERN = Regex("(?i)(?:https?|rtmp|rtsp|file)://[^\\s]+")
        val CREDENTIAL_PATTERN = Regex(
            "(?i)(?:password|passwd|token|secret|authorization|api[_-]?key)\\s*[=:]\\s*[^\\s]+"
        )
        val WHITESPACE_PATTERN = Regex("[\\t\\r\\n]+")
    }
}
