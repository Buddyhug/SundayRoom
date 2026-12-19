package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FantasyIslandTest {
    @Test fun allPlacementsAndSizesRoundTrip() {
        IslandCorner.entries.forEach { corner ->
            IslandSize.entries.forEach { size ->
                val settings = FantasyIslandSettings(corner, size)
                assertEquals(settings, FantasyIslandSettings.decode(settings.encode()))
            }
        }
    }

    @Test fun missingOrInvalidPreferencesRecoverSafely() {
        assertEquals(FantasyIslandSettings(), FantasyIslandSettings.decode(null))
        assertEquals(FantasyIslandSettings(), FantasyIslandSettings.decode("invalid:invalid"))
        assertEquals(FantasyIslandSettings(IslandCorner.BOTTOM_LEFT), FantasyIslandSettings.decode("bottom_left:invalid"))
    }

    @Test fun toggleReturnsToCompact() {
        assertEquals(IslandSize.EXPANDED, IslandSize.COMPACT.toggle())
        assertEquals(IslandSize.COMPACT, IslandSize.COMPACT.toggle().toggle())
    }
}
