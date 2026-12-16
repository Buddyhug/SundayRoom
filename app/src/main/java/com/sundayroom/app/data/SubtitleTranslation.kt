package com.sundayroom.app.data

data class CaptionCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
) {
    init {
        require(startMs >= 0) { "caption start must not be negative" }
        require(endMs > startMs) { "caption end must be after start" }
        require(text.trim().isNotEmpty()) { "caption text must not be blank" }
        require(text.length <= SubtitleTranslationLimits.maxCueCharacters) {
            "caption cue is too large"
        }
    }

    fun normalized(): CaptionCue = copy(text = text.trim())
}

data class SubtitleTranslationInput(
    val stableContentId: String,
    val sourceLanguage: SubtitleLanguage,
    val targetLanguage: SubtitleLanguage,
    val live: Boolean,
    val userOptedIn: Boolean,
    val allowRemoteProcessing: Boolean = false,
    val cues: List<CaptionCue>,
    val provider: SubtitleTranslationProvider = SubtitleTranslationProvider.LOCAL_WHISPER
) {
    init {
        require(stableContentId.length in 1..128) { "stable content ID is out of bounds" }
        require(!stableContentId.contains("://")) { "stable content ID must not be a URL" }
    }
}

data class TranslatedCaptionCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val sourceLanguage: SubtitleLanguage,
    val targetLanguage: SubtitleLanguage,
    val provenance: String
) {
    init {
        require(startMs >= 0) { "translated caption start must not be negative" }
        require(endMs > startMs) { "translated caption end must be after start" }
        require(text.trim().isNotEmpty()) { "translated caption text must not be blank" }
        require(text.length <= SubtitleTranslationLimits.maxCueCharacters) {
            "translated caption cue is too large"
        }
        require(provenance.length in 1..64) { "translation provenance is out of bounds" }
    }
}

data class SubtitleTranslationResult(
    val stableContentId: String,
    val sourceLanguage: SubtitleLanguage,
    val targetLanguage: SubtitleLanguage,
    val provider: SubtitleTranslationProvider,
    val cues: List<TranslatedCaptionCue>
)

sealed class SubtitleTranslationOutcome {
    data class Translated(val result: SubtitleTranslationResult) : SubtitleTranslationOutcome()

    data class Rejected(val reason: String) : SubtitleTranslationOutcome()

    data class Unavailable(
        val reason: String,
        val retryable: Boolean
    ) : SubtitleTranslationOutcome()
}

object SubtitleTranslationLimits {
    const val maxLiveCues = 30
    const val maxRecordedCues = 120
    const val maxTotalCharacters = 12_000
    const val maxCueCharacters = 2_000
}

data class CaptionBudgetSnapshot(
    val requestCount: Int,
    val characterCount: Int,
    val maxRequests: Int,
    val maxCharacters: Int
) {
    val remainingRequests: Int
        get() = (maxRequests - requestCount).coerceAtLeast(0)

    val remainingCharacters: Int
        get() = (maxCharacters - characterCount).coerceAtLeast(0)
}

class SessionCaptionBudget(
    private val maxRequests: Int = DEFAULT_MAX_REQUESTS,
    private val maxCharacters: Int = DEFAULT_MAX_CHARACTERS
) {
    private var requestCount = 0
    private var characterCount = 0

    init {
        require(maxRequests > 0) { "maxRequests must be positive" }
        require(maxCharacters > 0) { "maxCharacters must be positive" }
    }

    @Synchronized
    fun reserve(cues: List<CaptionCue>): Boolean {
        val characters = cues.sumOf { it.text.length }
        if (cues.isEmpty() || requestCount >= maxRequests || characters > maxCharacters - characterCount) {
            return false
        }
        requestCount += 1
        characterCount += characters
        return true
    }

    @Synchronized
    fun snapshot(): CaptionBudgetSnapshot = CaptionBudgetSnapshot(
        requestCount = requestCount,
        characterCount = characterCount,
        maxRequests = maxRequests,
        maxCharacters = maxCharacters
    )

    @Synchronized
    fun reset() {
        requestCount = 0
        characterCount = 0
    }

    companion object {
        const val DEFAULT_MAX_REQUESTS = 20
        const val DEFAULT_MAX_CHARACTERS = 120_000
    }
}

fun interface LocalCaptionTranslationModel {
    fun translate(
        cues: List<CaptionCue>,
        sourceLanguage: SubtitleLanguage,
        targetLanguage: SubtitleLanguage
    ): List<String>
}

interface SubtitleTranslationEngine {
    fun translate(input: SubtitleTranslationInput): SubtitleTranslationOutcome
}

class LocalWhisperCaptionTranslator(
    private val model: LocalCaptionTranslationModel
) : SubtitleTranslationEngine {
    override fun translate(input: SubtitleTranslationInput): SubtitleTranslationOutcome {
        if (input.provider != SubtitleTranslationProvider.LOCAL_WHISPER) {
            return SubtitleTranslationOutcome.Rejected("local translator requires the local provider")
        }

        val request = SubtitleTranslationRequest(
            sourceLanguage = input.sourceLanguage,
            targetLanguage = input.targetLanguage,
            live = input.live,
            userOptedIn = input.userOptedIn,
            provider = input.provider
        )
        if (!SubtitlePolicy.supportsAiTranslation(request)) {
            return SubtitleTranslationOutcome.Rejected("translation requires consent and a supported language pair")
        }

        val normalizedCues = input.cues.map(CaptionCue::normalized)
        val maxCues = if (input.live) {
            SubtitleTranslationLimits.maxLiveCues
        } else {
            SubtitleTranslationLimits.maxRecordedCues
        }
        if (normalizedCues.isEmpty()) {
            return SubtitleTranslationOutcome.Rejected("no caption cues supplied")
        }
        if (normalizedCues.size > maxCues) {
            return SubtitleTranslationOutcome.Rejected("caption batch exceeds the translation limit")
        }
        if (normalizedCues.sumOf { it.text.length } > SubtitleTranslationLimits.maxTotalCharacters) {
            return SubtitleTranslationOutcome.Rejected("caption text exceeds the translation limit")
        }

        val translated = try {
            model.translate(normalizedCues, input.sourceLanguage, input.targetLanguage)
        } catch (_: RuntimeException) {
            return SubtitleTranslationOutcome.Unavailable("local translation failed", retryable = true)
        }
        if (translated.size != normalizedCues.size) {
            return SubtitleTranslationOutcome.Unavailable(
                "local translation returned a mismatched cue count",
                retryable = false
            )
        }

        val translatedCues = try {
            normalizedCues.zip(translated).map { (sourceCue, translatedText) ->
                TranslatedCaptionCue(
                    startMs = sourceCue.startMs,
                    endMs = sourceCue.endMs,
                    text = translatedText.trim(),
                    sourceLanguage = input.sourceLanguage,
                    targetLanguage = input.targetLanguage,
                    provenance = "local-whisper"
                )
            }
        } catch (_: IllegalArgumentException) {
            return SubtitleTranslationOutcome.Unavailable(
                "local translation returned invalid caption text",
                retryable = false
            )
        }
        return SubtitleTranslationOutcome.Translated(
            SubtitleTranslationResult(
                stableContentId = input.stableContentId,
                sourceLanguage = input.sourceLanguage,
                targetLanguage = input.targetLanguage,
                provider = input.provider,
                cues = translatedCues
            )
        )
    }
}

class LocalFirstCaptionTranslationCoordinator(
    private val local: SubtitleTranslationEngine?,
    private val remote: SubtitleTranslationEngine?,
    private val remoteProvider: SubtitleTranslationProvider = SubtitleTranslationProvider.GEMINI
) : SubtitleTranslationEngine {
    init {
        require(remoteProvider != SubtitleTranslationProvider.LOCAL_WHISPER) {
            "remote provider must not be local whisper"
        }
    }

    override fun translate(input: SubtitleTranslationInput): SubtitleTranslationOutcome {
        val localOutcome = local?.translate(
            input.copy(
                allowRemoteProcessing = false,
                provider = SubtitleTranslationProvider.LOCAL_WHISPER
            )
        )
        if (localOutcome is SubtitleTranslationOutcome.Translated) {
            return localOutcome
        }
        if (!input.userOptedIn || !input.allowRemoteProcessing || remote == null) {
            return localOutcome ?: SubtitleTranslationOutcome.Rejected(
                "no approved caption translation engine is available"
            )
        }
        return remote.translate(input.copy(provider = remoteProvider))
    }
}
