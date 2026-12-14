package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FantasyTest {
    @Test
    fun fixtureMatchupIsClearlyLabeledAndBalanced() {
        val matchup = FixtureFantasyDataSource().currentMatchup()

        assertEquals(FantasyDataStatus.SAMPLE, matchup.status)
        assertEquals("Saquon Dis", matchup.myTeam.name)
        assertEquals("BirdsFlyHigh", matchup.opponent.name)
        assertTrue(matchup.myTeam.players.isNotEmpty())
        assertTrue(matchup.opponent.players.isNotEmpty())
    }

    @Test
    fun fixtureRecapIsClearlyLabeledAndPlayerLinked() {
        val source = FixtureFantasyDataSource()
        val matchup = source.currentMatchup()
        val recap = source.currentRecap()

        assertEquals(FantasyDataStatus.SAMPLE, recap.status)
        assertTrue(recap.sourceLabel.contains("no league connection"))
        assertTrue(FantasyInsights.relevantPlayRecap(matchup, recap).isNotEmpty())
        assertTrue(recap.plays.all { it.linkedPlayers.isNotEmpty() })
    }

    @Test
    fun fixtureRefreshKeepsSampleStatusAndUpdatesFreshnessLabel() {
        val refreshed = FixtureFantasyDataSource().refreshRecap()

        assertEquals(FantasyDataStatus.SAMPLE, refreshed.status)
        assertTrue(refreshed.updatedLabel.contains("refreshed", ignoreCase = true))
    }

    @Test
    fun eventAdapterProducesProviderNeutralPlayerLinkedRecap() {
        val recap = PlayerLinkedFantasyRecapAdapter().adapt(
            events = listOf(
                FantasyEventRecord(
                    periodLabel = "1st quarter",
                    clockLabel = "10:00",
                    headline = "Player makes a catch",
                    detail = "Normalized event fixture.",
                    playerName = "Player One",
                    team = FantasyRecapTeam.MY_TEAM,
                    fantasyImpactLabel = "+1.00 sample points",
                    state = FantasyPlayState.FINAL
                )
            ),
            status = FantasyDataStatus.CONNECTED,
            sourceLabel = "Authorized read-only adapter",
            updatedLabel = "Adapter update"
        )

        assertEquals(FantasyDataStatus.CONNECTED, recap.status)
        assertEquals("Player One", recap.plays.single().linkedPlayers.single())
        assertEquals(FantasyRecapTeam.MY_TEAM, recap.plays.single().team)
    }

    @Test
    fun fallbackUsesSampleDataWhenPrimarySourceFails() {
        val fallback = FixtureFantasyDataSource()
        val primary = object : FantasyDataSource {
            override fun currentMatchup(): FantasyMatchup = error("primary unavailable")
            override fun currentRecap(): FantasyRecap = error("primary unavailable")
            override fun refreshRecap(): FantasyRecap = error("primary unavailable")
        }

        val source = FallbackFantasyDataSource(primary, fallback)

        assertEquals(FantasyDataStatus.SAMPLE, source.currentRecap().status)
        assertEquals("Saquon Dis", source.currentMatchup().myTeam.name)
    }

    @Test
    fun fallbackKeepsMatchupAndRecapOnTheSameSourceAfterRefreshFailure() {
        val fallback = FixtureFantasyDataSource()
        val primary = object : FantasyDataSource {
            override fun currentMatchup(): FantasyMatchup = FantasyFixtures.currentMatchup.copy(
                status = FantasyDataStatus.CONNECTED,
                leagueName = "Live league"
            )

            override fun currentRecap(): FantasyRecap = FantasyFixtures.currentRecap.copy(
                status = FantasyDataStatus.CONNECTED,
                sourceLabel = "Live recap"
            )

            override fun refreshRecap(): FantasyRecap = error("provider unavailable")
        }

        val source = FallbackFantasyDataSource(primary, fallback)

        source.refreshRecap()

        assertEquals(FantasyDataStatus.SAMPLE, source.currentMatchup().status)
        assertEquals(FantasyDataStatus.SAMPLE, source.currentRecap().status)
    }
}
