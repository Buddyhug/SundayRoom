package com.sundayroom.app.data

object SubtitleCandidateRanking {
    fun rank(candidates: List<SubtitleCandidate>): List<SubtitleCandidate> =
        candidates.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<SubtitleCandidate>> { score(it.value) }
                    .thenBy { it.index }
            )
            .map { it.value }

    fun score(candidate: SubtitleCandidate): Int =
        (if (candidate.trustedSource) 100 else 0) +
            (if (!candidate.machineTranslated) 30 else -30) +
            (if (!candidate.aiTranslated) 10 else 0) +
            when (candidate.format?.lowercase()) {
                "srt" -> 5
                "vtt" -> 4
                else -> 0
            } +
            (if (!candidate.hearingImpaired) 3 else 0) +
            (if (!candidate.release.isNullOrBlank()) 1 else 0)
}
