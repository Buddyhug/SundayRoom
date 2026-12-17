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

data class RecordingPlan(
    val requests: List<RecordingRequest>,
    val savedAtMs: Long
) {
    init {
        require(requests.size <= MAX_REQUESTS) { "recording plan is too large" }
        require(requests.map { it.id }.toSet().size == requests.size) {
            "recording plan contains duplicate request IDs"
        }
        require(savedAtMs >= 0L) { "savedAtMs must not be negative" }
        requests.forEach { request ->
            requireBoundedRecordingMetadata(request.id, "request id", 240)
            requireBoundedRecordingMetadata(request.title, "title", 240)
            requireBoundedRecordingMetadata(request.sourceGroup, "source group", 120)
            require(request.startAtMs >= 0L) { "startAtMs must not be negative" }
            require(request.endAtMs > request.startAtMs) { "endAtMs must be after startAtMs" }
            require(request.priority in -1_000..1_000) { "priority is outside the supported range" }
        }
    }

    private companion object {
        const val MAX_REQUESTS = 128
    }
}

class RecordingPlanStore(
    private val repository: LocalFirstRepository<String>,
    private val entityId: String = "recording_plan"
) {
    init {
        require(entityId.isNotBlank()) { "entityId must not be blank" }
    }

    fun load(): RecordingPlan? = repository.get(entityId)?.let(RecordingPlanCodec::decode)

    fun save(plan: RecordingPlan) {
        repository.put(entityId, RecordingPlanCodec.encode(plan), plan.savedAtMs)
    }

    fun clear(deletedAtMs: Long) {
        require(deletedAtMs >= 0L) { "deletedAtMs must not be negative" }
        repository.delete(entityId, deletedAtMs)
    }
}

object RecordingPlanCodec {
    private const val VERSION = "sundayroom-recording-plan-v1"
    private const val MAX_REQUESTS = 128
    private const val MAX_ENCODED_LENGTH = 512 * 1024

    fun encode(plan: RecordingPlan): String = buildString {
        appendLine(VERSION)
        append("savedAtMs\t").append(plan.savedAtMs).appendLine()
        plan.requests.sortedBy { it.id }.forEach { request ->
            append("request\t")
                .append(request.id.encodeField()).append('\t')
                .append(request.title.encodeField()).append('\t')
                .append(request.sourceGroup.encodeField()).append('\t')
                .append(request.startAtMs).append('\t')
                .append(request.endAtMs).append('\t')
                .append(request.priority).append('\t')
                .append(request.status.name).appendLine()
        }
    }.also { require(it.length <= MAX_ENCODED_LENGTH) { "recording plan is too large" } }

    fun decode(text: String): RecordingPlan? {
        if (text.length > MAX_ENCODED_LENGTH) return null
        return try {
            val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
            if (lines.firstOrNull() != VERSION || lines.size < 2) return null
            val savedFields = lines[1].split('\t')
            if (savedFields.size != 2 || savedFields[0] != "savedAtMs") return null
            val savedAtMs = savedFields[1].toLongOrNull() ?: return null
            val requests = lines.drop(2).map { line ->
                val fields = line.split('\t')
                require(fields.size == 8 && fields[0] == "request")
                RecordingRequest(
                    id = fields[1].decodeField(),
                    title = fields[2].decodeField(),
                    sourceGroup = fields[3].decodeField(),
                    startAtMs = fields[4].toLong(),
                    endAtMs = fields[5].toLong(),
                    priority = fields[6].toInt(),
                    status = RecordingStatus.valueOf(fields[7])
                )
            }
            require(requests.size <= MAX_REQUESTS)
            RecordingPlan(requests, savedAtMs)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun String.encodeField(): String = toByteArray(Charsets.UTF_8)
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun String.decodeField(): String {
        require(isNotEmpty() && length % 2 == 0 && all { it in "0123456789abcdefABCDEF" })
        return ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }.toString(Charsets.UTF_8).also { require(it.isNotBlank()) }
    }
}

private fun requireBoundedRecordingMetadata(value: String, fieldName: String, maxLength: Int) {
    require(value.isNotBlank() && value.length <= maxLength && !value.contains("://")) {
        "$fieldName must be bounded metadata"
    }
}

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
