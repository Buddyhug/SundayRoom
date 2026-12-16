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

data class LocalCaptionRuntimeCapability(
    val runtimeId: String,
    val supportedSourceLanguages: Set<SubtitleLanguage>,
    val readyForLive: Boolean,
    val measuredLiveLatencyMs: Long,
    val measuredAtEpochMs: Long
) {
    init {
        require(runtimeId.isNotBlank() && runtimeId.length <= 128) {
            "runtime ID is out of bounds"
        }
        require(!runtimeId.contains("://")) { "runtime ID must not be a URL" }
        require(supportedSourceLanguages.isNotEmpty()) {
            "at least one source language is required"
        }
        require(measuredLiveLatencyMs >= 0L) { "measured latency must not be negative" }
        require(measuredAtEpochMs >= 0L) { "measurement time must not be negative" }
    }

    fun supports(input: SubtitleTranslationInput): Boolean =
        input.provider == SubtitleTranslationProvider.LOCAL_WHISPER &&
            input.targetLanguage == SubtitleLanguage.ENGLISH &&
            input.sourceLanguage in supportedSourceLanguages &&
            (!input.live || readyForLive)

    companion object {
        fun fromBenchmark(
            runtimeId: String,
            sourceLanguage: SubtitleLanguage,
            benchmark: CaptionBenchmarkResult,
            measuredAtEpochMs: Long
        ): LocalCaptionRuntimeCapability = LocalCaptionRuntimeCapability(
            runtimeId = runtimeId,
            supportedSourceLanguages = setOf(sourceLanguage),
            readyForLive = benchmark.readyForLive,
            measuredLiveLatencyMs = benchmark.elapsedMs,
            measuredAtEpochMs = measuredAtEpochMs
        )
    }
}

class CapabilityGatedLocalCaptionTranslator(
    private val capability: LocalCaptionRuntimeCapability,
    private val delegate: SubtitleTranslationEngine
) : SubtitleTranslationEngine {
    override fun translate(input: SubtitleTranslationInput): SubtitleTranslationOutcome {
        if (input.provider != SubtitleTranslationProvider.LOCAL_WHISPER) {
            return SubtitleTranslationOutcome.Rejected(
                "local runtime capability requires the local provider"
            )
        }
        if (!capability.supports(input)) {
            return SubtitleTranslationOutcome.Unavailable(
                "local runtime is not ready for this caption request",
                retryable = false
            )
        }
        return delegate.translate(input)
    }
}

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
