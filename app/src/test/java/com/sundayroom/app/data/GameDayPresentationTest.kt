package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameDayPresentationTest {
    @Test fun scoreShareUsesScoresNotWinOdds() {
        assertEquals(.75f, GameDayPresentation.scoreShare(75.0, 25.0)!!, .001f)
        assertEquals(.5f, GameDayPresentation.scoreShare(10.0, 10.0)!!, .001f)
        assertEquals(1f, GameDayPresentation.scoreShare(1.0, 0.0)!!, .001f)
        assertEquals(0f, GameDayPresentation.scoreShare(0.0, 1.0)!!, .001f)
    }

    @Test fun unknownOrNegativeScoresDoNotProduceMisleadingBar() {
        listOf(0.0 to 0.0, -1.0 to 1.0, Double.NaN to 10.0,
            10.0 to Double.POSITIVE_INFINITY, Double.MAX_VALUE to Double.MAX_VALUE).forEach {
            assertNull(GameDayPresentation.scoreShare(it.first, it.second))
        }
    }
}
