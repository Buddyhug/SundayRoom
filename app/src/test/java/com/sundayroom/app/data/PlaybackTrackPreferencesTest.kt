package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTrackPreferencesTest {
    @Test
    fun storedLanguageTagsAreTrimmedAndNormalized() {
        val preferences = PlaybackTrackPreferences.fromStored(" EN-US ", " NL ")

        assertEquals("en-us", preferences.audioLanguage)
        assertEquals("nl", preferences.captionLanguage)
    }

    @Test
    fun undeterminedAndBlankLanguagesBecomeAutomaticOrOff() {
        val preferences = PlaybackTrackPreferences.fromStored("und", "  ")

        assertEquals(null, preferences.audioLanguage)
        assertEquals(null, preferences.captionLanguage)
    }
}
