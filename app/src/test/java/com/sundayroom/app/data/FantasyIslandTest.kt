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

    @Test fun oldSizesKeepOriginalKeysAndDefault() {
        assertEquals(IslandSize.COMPACT, FantasyIslandSettings.decode("top_right:compact").size)
        assertEquals(IslandSize.EXPANDED, FantasyIslandSettings.decode("top_right:expanded").size)
        assertEquals(IslandSize.MINI, FantasyIslandSettings.decode("bottom_left:mini").size)
        assertEquals(IslandSize.COMPACT, FantasyIslandSettings().size)
        assertEquals(3, IslandSize.entries.size)
    }

    @Test fun miniLabelsAreShortAndDoNotConfuseMatchingNames() {
        assertEquals("SAQ" to "BIR", MiniIslandLabels.forTeams("Saquon Dis", "BirdsFlyHigh"))
        assertEquals("YOU" to "OPP", MiniIslandLabels.forTeams("Big Pimpin", "Big Guy"))
        assertEquals("YOU" to "OPP", MiniIslandLabels.forTeams("!!!", "Other"))
        assertEquals("Yahoo · not live", MiniIslandLabels.source(FantasyDataStatus.IMPORTED))
        assertEquals("Sample data", MiniIslandLabels.source(FantasyDataStatus.SAMPLE))
        assertEquals("Stale data", MiniIslandLabels.source(FantasyDataStatus.STALE))
        assertEquals("Connected totals", MiniIslandLabels.source(FantasyDataStatus.CONNECTED))
    }
}
