package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionCueTimelineTest {
    @Test
    fun returnsCuesAtPositionWithEndExclusiveTiming() {
        val timeline = CaptionCueTimeline()
        val first = CaptionCue(1_000, 2_000, "First")
        val second = CaptionCue(2_000, 3_000, "Second")

        assertTrue(timeline.replace(listOf(first, second)))
        assertEquals(listOf(first), timeline.activeAt(1_500))
        assertEquals(listOf(second), timeline.activeAt(2_000))
        assertTrue(timeline.activeAt(3_000).isEmpty())
    }

    @Test
    fun rejectsUnsortedOrOversizedReplacementWithoutChangingExistingCues() {
        val timeline = CaptionCueTimeline(maxCues = 1)
        val existing = CaptionCue(1_000, 2_000, "Existing")
        val later = CaptionCue(3_000, 4_000, "Later")
        val earlier = CaptionCue(500, 900, "Earlier")

        assertTrue(timeline.replace(listOf(existing)))
        assertFalse(timeline.replace(listOf(later, existing)))
        assertFalse(timeline.replace(listOf(earlier, existing)))
        assertEquals(listOf(existing), timeline.activeAt(1_500))
    }

    @Test
    fun clearRemovesActiveCues() {
        val timeline = CaptionCueTimeline()
        timeline.replace(listOf(CaptionCue(0, 1_000, "Caption")))

        timeline.clear()

        assertFalse(timeline.hasCues)
        assertTrue(timeline.activeAt(500).isEmpty())
    }
}
