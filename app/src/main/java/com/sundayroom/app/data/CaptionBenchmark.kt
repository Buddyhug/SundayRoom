package com.sundayroom.app.data

data class CaptionBenchmarkThresholds(
    val maxLiveLatencyMs: Long = 1_500L,
    val minNonBlankRate: Double = 1.0,
    val minExactMatchRate: Double = 0.8
) {
    init {
        require(maxLiveLatencyMs > 0L) { "maxLiveLatencyMs must be positive" }
        require(minNonBlankRate in 0.0..1.0) { "minNonBlankRate must be between zero and one" }
        require(minExactMatchRate in 0.0..1.0) { "minExactMatchRate must be between zero and one" }
    }
}

enum class CaptionBenchmarkStatus {
    PASSED,
    REJECTED,
    UNAVAILABLE
}

data class CaptionBenchmarkResult(
    val caseId: String,
    val elapsedMs: Long,
    val inputCueCount: Int,
    val outputCueCount: Int,
    val nonBlankRate: Double,
    val exactMatchRate: Double?,
    val withinLatencyBudget: Boolean,
    val qualityPassed: Boolean,
    val status: CaptionBenchmarkStatus,
    val readyForLive: Boolean
)

object LocalCaptionBenchmark {
    fun run(
        caseId: String,
        input: SubtitleTranslationInput,
        engine: SubtitleTranslationEngine,
        referenceTexts: List<String>? = null,
        thresholds: CaptionBenchmarkThresholds = CaptionBenchmarkThresholds(),
        clockNs: () -> Long = System::nanoTime
    ): CaptionBenchmarkResult {
        require(caseId.isNotBlank() && caseId.length <= 128) { "caseId is out of bounds" }
        require(!caseId.contains("://")) { "caseId must not be a URL" }
        require(referenceTexts == null || referenceTexts.size == input.cues.size) {
            "reference text count must match input cue count"
        }

        val startNs = clockNs()
        val outcome = engine.translate(input)
        val elapsedMs = ((clockNs() - startNs) / 1_000_000L).coerceAtLeast(0L)
        val translatedCues = (outcome as? SubtitleTranslationOutcome.Translated)?.result?.cues.orEmpty()
        val nonBlankRate = if (translatedCues.isEmpty()) {
            0.0
        } else {
            translatedCues.count { it.text.isNotBlank() }.toDouble() / translatedCues.size
        }
        val exactMatchRate = referenceTexts?.let { expected ->
            if (translatedCues.size != expected.size || expected.isEmpty()) {
                0.0
            } else {
                translatedCues.zip(expected).count { (actual, expectedText) ->
                    actual.text.trim().equals(expectedText.trim(), ignoreCase = true)
                }.toDouble() / expected.size
            }
        }
        val status = when (outcome) {
            is SubtitleTranslationOutcome.Translated -> CaptionBenchmarkStatus.PASSED
            is SubtitleTranslationOutcome.Rejected -> CaptionBenchmarkStatus.REJECTED
            is SubtitleTranslationOutcome.Unavailable -> CaptionBenchmarkStatus.UNAVAILABLE
        }
        val withinLatencyBudget = !input.live || elapsedMs <= thresholds.maxLiveLatencyMs
        val qualityPassed = status == CaptionBenchmarkStatus.PASSED &&
            nonBlankRate >= thresholds.minNonBlankRate &&
            (exactMatchRate == null || exactMatchRate >= thresholds.minExactMatchRate)
        return CaptionBenchmarkResult(
            caseId = caseId,
            elapsedMs = elapsedMs,
            inputCueCount = input.cues.size,
            outputCueCount = translatedCues.size,
            nonBlankRate = nonBlankRate,
            exactMatchRate = exactMatchRate,
            withinLatencyBudget = withinLatencyBudget,
            qualityPassed = qualityPassed,
            status = status,
            readyForLive = qualityPassed && withinLatencyBudget
        )
    }
}
