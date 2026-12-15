package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleCandidateRankingTest {
    @Test
    fun rankPrefersTrustedNonMachineSrtAndKeepsStableTies() {
        val candidates = listOf(
            SubtitleCandidate(
                fileId = 11,
                language = SubtitleLanguage.ENGLISH,
                format = "srt",
                machineTranslated = true
            ),
            SubtitleCandidate(
                fileId = 12,
                language = SubtitleLanguage.ENGLISH,
                format = "vtt",
                trustedSource = true
            ),
            SubtitleCandidate(
                fileId = 13,
                language = SubtitleLanguage.ENGLISH,
                format = "srt",
                trustedSource = true
            ),
            SubtitleCandidate(
                fileId = 14,
                language = SubtitleLanguage.ENGLISH,
                format = "srt",
                trustedSource = true
            )
        )

        assertEquals(listOf(13, 14, 12, 11), SubtitleCandidateRanking.rank(candidates).map { it.fileId })
    }

    @Test
    fun rankingDoesNotMutateProviderOrderWhenCandidatesTie() {
        val candidates = listOf(
            SubtitleCandidate(21, SubtitleLanguage.DUTCH),
            SubtitleCandidate(22, SubtitleLanguage.DUTCH),
            SubtitleCandidate(23, SubtitleLanguage.DUTCH)
        )

        assertEquals(listOf(21, 22, 23), SubtitleCandidateRanking.rank(candidates).map { it.fileId })
        assertEquals(0, SubtitleCandidateRanking.rank(emptyList()).size)
    }
}
