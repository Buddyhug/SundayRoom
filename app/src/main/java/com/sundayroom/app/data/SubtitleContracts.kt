package com.sundayroom.app.data

enum class SubtitleLanguage(val languageTag: String) {
    ENGLISH("en"),
    SPANISH("es"),
    DUTCH("nl")
}

enum class SubtitleMode {
    OFF,
    EMBEDDED,
    OPEN_SUBTITLES,
    AI_TRANSLATED
}

enum class SubtitleTranslationProvider {
    LOCAL_WHISPER,
    GEMINI,
    OPENAI
}

data class SubtitleTranslationRequest(
    val sourceLanguage: SubtitleLanguage,
    val targetLanguage: SubtitleLanguage,
    val live: Boolean,
    val userOptedIn: Boolean,
    val allowRemoteProcessing: Boolean = false,
    val provider: SubtitleTranslationProvider = SubtitleTranslationProvider.LOCAL_WHISPER
)

object SubtitlePolicy {
    private val supportedAiPairs = setOf(
        SubtitleLanguage.DUTCH to SubtitleLanguage.ENGLISH,
        SubtitleLanguage.SPANISH to SubtitleLanguage.ENGLISH
    )

    fun supportsAiTranslation(request: SubtitleTranslationRequest): Boolean =
        request.userOptedIn &&
            (request.provider == SubtitleTranslationProvider.LOCAL_WHISPER || request.allowRemoteProcessing) &&
            (request.sourceLanguage to request.targetLanguage) in supportedAiPairs

    fun preferredMode(
        embeddedAvailable: Boolean,
        externalAvailable: Boolean,
        request: SubtitleTranslationRequest?
    ): SubtitleMode = when {
        embeddedAvailable -> SubtitleMode.EMBEDDED
        externalAvailable -> SubtitleMode.OPEN_SUBTITLES
        request != null && supportsAiTranslation(request) -> SubtitleMode.AI_TRANSLATED
        else -> SubtitleMode.OFF
    }
}
