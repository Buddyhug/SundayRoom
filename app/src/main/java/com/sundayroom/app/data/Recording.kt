package com.sundayroom.app.data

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
}
