package com.sundayroom.app.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.PriorityQueue
import java.util.TreeMap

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
    val status: RecordingStatus = RecordingStatus.SCHEDULED,
    val displayGroup: String = sourceGroup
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
        // Playlist categories are not independent provider connections. Until
        // a verified tuner/source inventory exists, share one conservative pool.
        val channelsById = channels
            .flatMap { channel -> listOf(channel.id to channel, channel.name to channel) }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, matches) -> matches.distinct().singleOrNull() }
        val horizonEndMs = runCatching { Math.addExact(nowMs, horizonMs) }.getOrDefault(Long.MAX_VALUE)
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
                sourceGroup = "local-preview",
                displayGroup = channel.group,
                startAtMs = startAtMs,
                endAtMs = endAtMs,
                priority = if (
                    channel.name.contains("RedZone", ignoreCase = true) ||
                    channel.group.contains("RedZone", ignoreCase = true)
                ) 10 else 0
            )
        }.distinctBy { it.id }.sortedWith(compareBy<RecordingRequest> { it.startAtMs }.thenBy { it.id })
    }

    private fun valid(requests: List<RecordingRequest>) = requests.filter {
        it.endAtMs > it.startAtMs && it.status != RecordingStatus.FAILED && it.status != RecordingStatus.COMPLETED
    }.distinctBy { it.id }

    fun conflicts(requests: List<RecordingRequest>, limit: Int = Int.MAX_VALUE): List<RecordingConflict> {
        if (limit <= 0) return emptyList()
        val result = mutableListOf<RecordingConflict>()
        valid(requests).groupBy { it.sourceGroup }.values.forEach { group ->
            val sorted = group.sortedBy { it.startAtMs }
            sorted.forEachIndexed { index, request ->
                for (i in index + 1 until sorted.size) {
                    val other = sorted[i]
                    if (other.startAtMs >= request.endAtMs) break
                    result.add(RecordingConflict(minOf(request.id, other.id), maxOf(request.id, other.id)))
                    if (result.size >= limit) return result
                }
            }
        }
        return result
    }

    /** Count overlaps without materializing a quadratic number of pairs. */
    fun countConflicts(requests: List<RecordingRequest>): Long {
        var count = 0L
        valid(requests).groupBy { it.sourceGroup }.values.forEach { group ->
            val ends = PriorityQueue<Long>()
            group.sortedBy { it.startAtMs }.forEach { request ->
                while (ends.peek()?.let { it <= request.startAtMs } == true) ends.poll()
                count += ends.size
                ends.add(request.endAtMs)
            }
        }
        return count
    }

    fun choose(requests: List<RecordingRequest>, maxTuners: Int): List<RecordingRequest> {
        if (maxTuners <= 0) return emptyList()
        val selected = mutableListOf<RecordingRequest>()
        val pools = mutableMapOf<String, TreeMap<Long, Long>>()
        valid(requests)
            .sortedWith(compareByDescending<RecordingRequest> { it.priority }.thenBy { it.startAtMs }.thenBy { it.id })
            .forEach { candidate ->
                val fits = if (maxTuners == 1) {
                    val times = pools.getOrPut(candidate.sourceGroup) { TreeMap() }
                    val previous = times.floorEntry(candidate.startAtMs)
                    val next = times.ceilingEntry(candidate.startAtMs)
                    val free = (previous == null || previous.value <= candidate.startAtMs) &&
                        (next == null || next.key >= candidate.endAtMs)
                    if (free) times[candidate.startAtMs] = candidate.endAtMs
                    free
                } else {
                    // Count actual concurrent occupancy in the candidate's
                    // interval, not every programme that touches it.
                    val events = TreeMap<Long, Int>()
                    selected.asSequence().filter {
                        it.sourceGroup == candidate.sourceGroup &&
                            it.startAtMs < candidate.endAtMs && candidate.startAtMs < it.endAtMs
                    }.forEach {
                        val start = maxOf(it.startAtMs, candidate.startAtMs)
                        val end = minOf(it.endAtMs, candidate.endAtMs)
                        events[start] = (events[start] ?: 0) + 1
                        events[end] = (events[end] ?: 0) - 1
                    }
                    var concurrent = 0
                    events.values.all { delta -> concurrent += delta; concurrent < maxTuners }
                }
                if (fits) selected += candidate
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
