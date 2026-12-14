package com.sundayroom.app.data

import java.util.Locale

data class PlaybackTrackPreferences(
    val audioLanguage: String? = null,
    val captionLanguage: String? = null
) {
    fun normalized(): PlaybackTrackPreferences = copy(
        audioLanguage = normalize(audioLanguage),
        captionLanguage = normalize(captionLanguage)
    )

    companion object {
        fun fromStored(audioLanguage: String?, captionLanguage: String?): PlaybackTrackPreferences =
            PlaybackTrackPreferences(audioLanguage, captionLanguage).normalized()

        private fun normalize(language: String?): String? = language
            ?.trim()
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() && it != "und" && it != "unknown" }
    }
}
