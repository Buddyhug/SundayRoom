package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleContractsTest {
    @Test
    fun supportsOptInSpanishToEnglishAiTranslation() {
        val request = SubtitleTranslationRequest(
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true
        )

        assertEquals("es", SubtitleLanguage.SPANISH.languageTag)
        assertTrue(SubtitlePolicy.supportsAiTranslation(request))
        assertEquals(SubtitleMode.AI_TRANSLATED, SubtitlePolicy.preferredMode(false, false, request))
    }

    @Test
    fun supportsOptInDutchToEnglishAiTranslation() {
        val request = SubtitleTranslationRequest(
            sourceLanguage = SubtitleLanguage.DUTCH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true
        )

        assertEquals("nl", SubtitleLanguage.DUTCH.languageTag)
        assertEquals(SubtitleTranslationProvider.LOCAL_WHISPER, request.provider)
        assertTrue(SubtitlePolicy.supportsAiTranslation(request))
        assertEquals(SubtitleMode.AI_TRANSLATED, SubtitlePolicy.preferredMode(false, false, request))
    }

    @Test
    fun allowsGeminiAsAnOptInAdapter() {
        val request = SubtitleTranslationRequest(
            sourceLanguage = SubtitleLanguage.DUTCH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            allowRemoteProcessing = true,
            provider = SubtitleTranslationProvider.GEMINI
        )

        assertTrue(SubtitlePolicy.supportsAiTranslation(request))
    }

    @Test
    fun remoteTranslationRequiresSeparateRemoteConsent() {
        val request = SubtitleTranslationRequest(
            sourceLanguage = SubtitleLanguage.SPANISH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = true,
            provider = SubtitleTranslationProvider.GEMINI
        )

        assertFalse(SubtitlePolicy.supportsAiTranslation(request))
    }

    @Test
    fun embeddedCaptionsAlwaysWinAndTranslationRequiresConsent() {
        val request = SubtitleTranslationRequest(
            sourceLanguage = SubtitleLanguage.DUTCH,
            targetLanguage = SubtitleLanguage.ENGLISH,
            live = true,
            userOptedIn = false
        )

        assertEquals(SubtitleMode.EMBEDDED, SubtitlePolicy.preferredMode(true, false, request))
        assertEquals(SubtitleMode.OPEN_SUBTITLES, SubtitlePolicy.preferredMode(false, true, request))
        assertFalse(SubtitlePolicy.supportsAiTranslation(request))
    }
}
