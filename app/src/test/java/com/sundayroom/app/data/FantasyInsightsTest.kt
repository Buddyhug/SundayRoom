package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FantasyInsightsTest {
    @Test
    fun reportsTheSampleDeficitWithoutPretendingItIsLiveData() {
        val need = FantasyInsights.whatDoINeed(FantasyFixtures.currentMatchup)

        assertEquals(0.0, need.pointsNeeded, 0.001)
        assertTrue(need.summary.contains("leading"))
        assertTrue(need.assumptions.any { it.contains("sample", ignoreCase = true) })
    }

    @Test
    fun connectedDeficitDistinguishesTieFromLeadAndDoesNotClaimSampleData() {
        val base = FantasyFixtures.currentMatchup
        val connected = base.copy(status = FantasyDataStatus.CONNECTED,
            myTeam = base.myTeam.copy(score = 100.0), opponent = base.opponent.copy(score = 103.25))
        val need = FantasyInsights.whatDoINeed(connected)
        assertEquals(3.25, need.pointsNeeded, 0.001)
        assertTrue(need.summary.contains("3.25 points to tie"))
        assertTrue(need.summary.contains("more to take the lead"))
        assertTrue(need.assumptions.first().contains("connected"))
        assertTrue(FantasyInsights.whatDoINeed(connected.copy(status = FantasyDataStatus.STALE))
            .assumptions.first().contains("may have changed"))
    }

    @Test
    fun recapKeepsOnlyPlayersFromTheCurrentMatchup() {
        val matchup = FantasyFixtures.currentMatchup
        val recap = FantasyFixtures.currentRecap.copy(
            plays = FantasyFixtures.currentRecap.plays + FantasyPlayRecap(
                periodLabel = "4th quarter",
                clockLabel = "00:20",
                headline = "Unrostered player makes a catch",
                detail = "This play should not appear in the matchup recap.",
                fantasyImpactLabel = "+1.00 sample points",
                linkedPlayers = listOf("Unrostered player")
            )
        )

        val relevant = FantasyInsights.relevantPlayRecap(matchup, recap)

        assertEquals(FantasyFixtures.currentRecap.plays.size, relevant.size)
        assertTrue(relevant.none { it.linkedPlayers.contains("Unrostered player") })
    }

    @Test
    fun recapModesAndFiltersControlVisiblePlays() {
        val matchup = FantasyFixtures.currentMatchup
        val recap = FantasyFixtures.currentRecap

        assertEquals(
            2,
            FantasyInsights.relevantPlayRecap(matchup, recap, FantasyRecapFilter.MY_TEAM, FantasyRecapMode.FINAL).size
        )
        assertEquals(
            2,
            FantasyInsights.relevantPlayRecap(matchup, recap, FantasyRecapFilter.OPPONENT, FantasyRecapMode.FINAL).size
        )
        assertEquals(
            3,
            FantasyInsights.relevantPlayRecap(matchup, recap, FantasyRecapFilter.ALL, FantasyRecapMode.DELAYED).size
        )
        assertEquals(
            4,
            FantasyInsights.relevantPlayRecap(matchup, recap, FantasyRecapFilter.ALL, FantasyRecapMode.FINAL).size
        )
    }
}
