package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTranslationTest {
    @Test
    fun translatesOptedInSpanishCuesWithoutChangingTiming() {
        val input = SubtitleTranslationInput(
            stableContentId = "movie:fixture-1",
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            cues = listOf(CaptionCue(1_000, 2_500, "  Hola mundo  "))
        )
        val engine = LocalWhisperCaptionTranslator { cues, _, _ ->
            assertEquals("Hola mundo", cues.single().text)
            listOf("Hello world")
        }

        val outcome = engine.translate(input)

        assertTrue(outcome is SubtitleTranslationOutcome.Translated)
        val result = (outcome as SubtitleTranslationOutcome.Translated).result
        assertEquals("movie:fixture-1", result.stableContentId)
        assertEquals(1_000, result.cues.single().startMs)
        assertEquals(2_500, result.cues.single().endMs)
        assertEquals("Hello world", result.cues.single().text)
        assertEquals("local-whisper", result.cues.single().provenance)
    }

    @Test
    fun translatesOptedInDutchCues() {
        val input = SubtitleTranslationInput(
            stableContentId = "series:fixture-2",
            sourceLanguage = SubtitleLanguage.DUTCH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = false,
            userOptedIn = true,
            cues = listOf(CaptionCue(0, 800, "Hallo"))
        )

        val outcome = LocalWhisperCaptionTranslator { _, _, _ -> listOf("Hello") }.translate(input)

        assertTrue(outcome is SubtitleTranslationOutcome.Translated)
    }

    @Test
    fun rejectsTranslationWithoutConsentOrForUnsupportedPair() {
        var calls = 0
        val engine = LocalWhisperCaptionTranslator { _, _, _ ->
            calls += 1
            listOf("ignored")
        }
        val noConsent = SubtitleTranslationInput(
            stableContentId = "fixture:no-consent",
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = false,
            cues = listOf(CaptionCue(0, 500, "Hola"))
        )
        val sameLanguage = noConsent.copy(
            stableContentId = "fixture:same-language",
            targetLanguage = SubtitleLanguage.SPANISH,
            userOptedIn = true
        )

        assertTrue(engine.translate(noConsent) is SubtitleTranslationOutcome.Rejected)
        assertTrue(engine.translate(sameLanguage) is SubtitleTranslationOutcome.Rejected)
        assertEquals(0, calls)
    }

    @Test
    fun rejectsOversizedLiveBatchBeforeCallingModel() {
        var calls = 0
        val engine = LocalWhisperCaptionTranslator { _, _, _ ->
            calls += 1
            emptyList()
        }
        val cues = (0 until SubtitleTranslationLimits.maxLiveCues + 1).map { index ->
            CaptionCue(index * 1_000L, index * 1_000L + 500, "cue")
        }
        val input = SubtitleTranslationInput(
            stableContentId = "fixture:too-many-cues",
            sourceLanguage = SubtitleLanguage.DUTCH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            cues = cues
        )

        val outcome = engine.translate(input)

        assertTrue(outcome is SubtitleTranslationOutcome.Rejected)
        assertEquals(0, calls)
    }

    @Test
    fun marksModelFailuresAndInvalidResultsUnavailable() {
        val mismatch = LocalWhisperCaptionTranslator { _, _, _ -> emptyList() }
        val invalid = LocalWhisperCaptionTranslator { _, _, _ -> listOf(" ") }
        val input = SubtitleTranslationInput(
            stableContentId = "fixture:failure",
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            cues = listOf(CaptionCue(0, 500, "Hola"))
        )

        val mismatchOutcome = mismatch.translate(input)
        val invalidOutcome = invalid.translate(input)

        assertTrue(mismatchOutcome is SubtitleTranslationOutcome.Unavailable)
        assertFalse((mismatchOutcome as SubtitleTranslationOutcome.Unavailable).retryable)
        assertTrue(invalidOutcome is SubtitleTranslationOutcome.Unavailable)
    }

    @Test
    fun localBenchmarkReportsBoundedLatencyAndFixtureQualityWithoutCaptionPayloads() {
        val input = SubtitleTranslationInput(
            stableContentId = "fixture:benchmark",
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            cues = listOf(CaptionCue(0, 500, "Hola"))
        )
        val clockValues = ArrayDeque(listOf(1_000_000_000L, 1_040_000_000L))

        val result = LocalCaptionBenchmark.run(
            caseId = "fixture:spanish-live",
            input = input,
            engine = LocalWhisperCaptionTranslator { _, _, _ -> listOf("Hello") },
            referenceTexts = listOf("hello"),
            thresholds = CaptionBenchmarkThresholds(maxLiveLatencyMs = 100L),
            clockNs = { clockValues.removeFirst() }
        )

        assertEquals(40L, result.elapsedMs)
        assertEquals(1, result.inputCueCount)
        assertEquals(1, result.outputCueCount)
        assertEquals(1.0, result.nonBlankRate, 0.0)
        assertEquals(1.0, result.exactMatchRate!!, 0.0)
        assertTrue(result.withinLatencyBudget)
        assertTrue(result.qualityPassed)
        assertTrue(result.readyForLive)
    }

    @Test
    fun localBenchmarkDoesNotTreatRejectedTranslationAsReady() {
        val input = SubtitleTranslationInput(
            stableContentId = "fixture:benchmark-rejected",
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = false,
            cues = listOf(CaptionCue(0, 500, "Hola"))
        )

        val result = LocalCaptionBenchmark.run(
            caseId = "fixture:rejected",
            input = input,
            engine = LocalWhisperCaptionTranslator { _, _, _ -> listOf("should not run") },
            clockNs = { 0L }
        )

        assertEquals(CaptionBenchmarkStatus.REJECTED, result.status)
        assertFalse(result.qualityPassed)
        assertFalse(result.readyForLive)
    }
}
