package com.sundayroom.app.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

enum class RecordingStatus {
    SCHEDULED,
    RECORDING,
    COMPLETED,
    FAILED
}

data class RecordingRequest(
    val id: String,
    val title: String,
    val sourceGroup: String,
    val startAtMs: Long,
    val endAtMs: Long,
    val priority: Int = 0,
    val status: RecordingStatus = RecordingStatus.SCHEDULED
)

data class RecordingConflict(
    val requestId: String,
    val conflictingRequestId: String
)

object RecordingPlanner {
    fun fromGuide(
        guide: XmlTvGuide,
        channels: List<PlaylistChannel>,
        nowMs: Long = System.currentTimeMillis(),
        horizonMs: Long = 24 * 60 * 60 * 1_000L
    ): List<RecordingRequest> {
        require(horizonMs > 0L) { "horizonMs must be positive" }
        val channelsById = channels
            .flatMap { channel -> listOf(channel.id to channel, channel.name to channel) }
            .toMap()
        val horizonEndMs = nowMs + horizonMs
        return guide.programs.mapNotNull { program ->
            val channel = channelsById[program.channelId] ?: return@mapNotNull null
            val startAtMs = parseXmlTvTime(program.start) ?: return@mapNotNull null
            val endAtMs = parseXmlTvTime(program.end) ?: return@mapNotNull null
            if (endAtMs <= startAtMs || endAtMs <= nowMs || startAtMs >= horizonEndMs) {
                return@mapNotNull null
            }
            RecordingRequest(
                id = "${channel.id}:${program.start}",
                title = program.title,
                sourceGroup = channel.group,
                startAtMs = startAtMs,
                endAtMs = endAtMs,
                priority = if (
                    channel.name.contains("RedZone", ignoreCase = true) ||
                    channel.group.contains("RedZone", ignoreCase = true)
                ) 10 else 0
            )
        }.sortedWith(compareBy<RecordingRequest> { it.startAtMs }.thenBy { it.id })
    }

    fun conflicts(requests: List<RecordingRequest>): List<RecordingConflict> {
        val valid = requests.filter { it.endAtMs > it.startAtMs }
        return valid.flatMapIndexed { index, request ->
            valid.drop(index + 1)
                .filter { other ->
                    request.sourceGroup == other.sourceGroup &&
                        request.startAtMs < other.endAtMs &&
                        other.startAtMs < request.endAtMs
                }
                .map { other ->
                    val firstId = minOf(request.id, other.id)
                    val secondId = maxOf(request.id, other.id)
                    RecordingConflict(firstId, secondId)
                }
        }.distinct()
    }

    fun choose(requests: List<RecordingRequest>, maxTuners: Int): List<RecordingRequest> {
        if (maxTuners <= 0) return emptyList()
        val selected = mutableListOf<RecordingRequest>()
        requests
            .filter { it.endAtMs > it.startAtMs && it.status != RecordingStatus.FAILED }
            .sortedWith(compareByDescending<RecordingRequest> { it.priority }.thenBy { it.startAtMs })
            .forEach { candidate ->
                val overlapping = selected.count { existing ->
                    existing.sourceGroup == candidate.sourceGroup &&
                        existing.startAtMs < candidate.endAtMs &&
                        candidate.startAtMs < existing.endAtMs
                }
                if (overlapping < maxTuners) selected += candidate
            }
        return selected.sortedWith(compareBy<RecordingRequest> { it.startAtMs }.thenBy { it.id })
    }

    fun extendEnd(request: RecordingRequest, newEndAtMs: Long): RecordingRequest = request.copy(
        endAtMs = maxOf(request.endAtMs, newEndAtMs)
    )

    private fun parseXmlTvTime(value: String): Long? {
        val trimmed = value.trim()
        val position = ParsePosition(0)
        val parsed = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply {
            isLenient = false
        }.parse(trimmed, position)
        return parsed?.time?.takeIf { position.index == trimmed.length }
    }
}
