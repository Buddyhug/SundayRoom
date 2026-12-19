package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test

class FantasyScoreAlertTest {
    @Test fun positiveAndNegativeMovementsHaveCorrectMargin() {
        val change = FantasyScoreChange.between(100.0, 106.0, 98.0, 100.0)!!
        assertEquals(6.0, change.mine, 0.0)
        assertEquals(2.0, change.opponent, 0.0)
        assertEquals(4.0, change.marginChange, 0.0)
        assertEquals("+6.00", change.signed(change.mine))
        assertEquals("Your margin improved by +4.00", change.marginLabel())
        val correction = FantasyScoreChange.between(100.0, 99.0, 98.0, 100.0)!!
        assertEquals(-3.0, correction.marginChange, 0.0)
        assertEquals("-1.00", correction.signed(correction.mine))
        assertEquals("Your margin changed by -3.00", correction.marginLabel())
    }

    @Test fun equalChangesStillReportScoresButNotMargin() {
        val change = FantasyScoreChange.between(1.0, 2.0, 0.0, 1.0)!!
        assertEquals(0.0, change.marginChange, 0.0)
        assertEquals("Score gap unchanged", change.marginLabel())
        assertNull(FantasyScoreChange.between(12.001, 12.002, 8.0, 8.0))
        assertNull(FantasyScoreChange.between(12.0, Double.NaN, 8.0, 8.0))
        assertNull(FantasyScoreChange.between(-Double.MAX_VALUE, Double.MAX_VALUE, 8.0, 8.0))
    }

    @Test fun cinemaIsOptInAndNonBroadcastViewsNeverAlert() {
        val default = FantasyScoreAlertMode.decode(null)
        assertEquals(FantasyScoreAlertMode.FANTASY_ONLY, default)
        assertEquals(default, FantasyScoreAlertMode.decode("unknown"))
        assertTrue(default.allows(true, false))
        assertFalse(default.allows(false, true))
        assertFalse(default.allows(false, false))
        assertTrue(FantasyScoreAlertMode.ALL_BROADCASTS.allows(false, true))
        assertFalse(FantasyScoreAlertMode.ALL_BROADCASTS.allows(false, false))
        assertFalse(FantasyScoreAlertMode.OFF.allows(true, false))
        assertFalse(FantasyScoreAlertMode.OFF.allows(false, true))
        FantasyScoreAlertMode.entries.forEach { assertEquals(it, FantasyScoreAlertMode.decode(it.key)) }
    }
}
