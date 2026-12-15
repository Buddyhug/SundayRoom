package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FantasyScoringTest {
    @Test
    fun duplicateEventUpdatesCollapseToTheLatestAttribution() {
        val matchup = FantasyFixtures.currentMatchup.copy(
            myTeam = FantasyFixtures.currentMatchup.myTeam.copy(
                players = listOf(
                    FantasyPlayer("WR", "Player One", "TEST", "Roster player", "player-1")
                )
            ),
            opponent = FantasyFixtures.currentMatchup.opponent.copy(players = emptyList())
        )
        val adapter = FantasyPlayEventAdapter()
        val events = listOf(
            FantasyPlayEvent(
                eventId = "event-1",
                playerId = "player-1",
                playerName = "Player One",
                periodLabel = "1st quarter",
                clockLabel = "10:00",
                headline = "Player One catches a pass",
                detail = "Live event update.",
                stats = FantasyPlayStats(receivingYards = 5.0),
                state = FantasyPlayState.ACTIVE
            ),
            FantasyPlayEvent(
                eventId = "event-1",
                playerId = "player-1",
                playerName = "Player One",
                periodLabel = "1st quarter",
                clockLabel = "10:00",
                headline = "Player One catches a touchdown",
                detail = "The provider finalized the same event.",
                stats = FantasyPlayStats(receivingYards = 5.0, receivingTouchdowns = 1),
                state = FantasyPlayState.FINAL
            )
        )

        val recap = adapter.adapt(
            events = events,
            matchup = matchup,
            status = FantasyDataStatus.CONNECTED,
            sourceLabel = "Authorized event adapter",
            updatedLabel = "Event update"
        )

        assertEquals(1, recap.plays.size)
        assertEquals(FantasyPlayState.FINAL, recap.plays.single().state)
        assertEquals("Player One catches a touchdown", recap.plays.single().headline)
        assertEquals(6.5, recap.plays.single().fantasyImpactPoints!!, 0.001)
    }

    @Test
    fun pprRulesAttributeExplicitEventStatsToRosterPlayers() {
        val matchup = FantasyFixtures.currentMatchup.copy(
            myTeam = FantasyFixtures.currentMatchup.myTeam.copy(
                players = listOf(
                    FantasyPlayer("WR", "Player One", "TEST", "Roster player", "player-1")
                )
            ),
            opponent = FantasyFixtures.currentMatchup.opponent.copy(players = emptyList())
        )
        val recap = FantasyPlayEventAdapter().adapt(
            events = listOf(
                FantasyPlayEvent(
                    eventId = "event-1",
                    playerId = "player-1",
                    playerName = "Player One",
                    periodLabel = "1st quarter",
                    clockLabel = "10:00",
                    headline = "Player One catches a touchdown",
                    detail = "Explicit normalized event stats.",
                    stats = FantasyPlayStats(
                        receivingYards = 18.0,
                        receptions = 1,
                        receivingTouchdowns = 1
                    )
                ),
                FantasyPlayEvent(
                    eventId = "event-unrostered",
                    playerId = "not-on-roster",
                    playerName = "Unrostered Player",
                    periodLabel = "1st quarter",
                    clockLabel = "09:30",
                    headline = "This event is not attributable",
                    detail = "It must not enter the matchup recap.",
                    stats = FantasyPlayStats(rushingYards = 40.0)
                )
            ),
            matchup = matchup,
            status = FantasyDataStatus.CONNECTED,
            sourceLabel = "Authorized event adapter",
            updatedLabel = "Event update"
        )

        assertEquals(1, recap.plays.size)
        assertEquals("event-1", recap.plays.single().eventId)
        assertEquals(listOf("player-1"), recap.plays.single().linkedPlayerIds)
        assertEquals(8.8, recap.plays.single().fantasyImpactPoints!!, 0.001)
        assertEquals("+8.80 attributed points", recap.plays.single().fantasyImpactLabel)
        assertTrue(recap.plays.single().linkedPlayers.contains("Player One"))
    }

    @Test
    fun standardAndHalfPprRulesRemainExplicit() {
        val stats = FantasyPlayStats(receivingYards = 10.0, receptions = 1)

        assertEquals(1.0, FantasyScoringRules.standard.pointsFor(stats), 0.001)
        assertEquals(1.5, FantasyScoringRules.halfPpr.pointsFor(stats), 0.001)
        assertEquals(2.0, FantasyScoringRules.ppr.pointsFor(stats), 0.001)
    }

    @Test
    fun eventAdapterDoesNotInferEventsFromMatchupTotals() {
        val recap = FantasyPlayEventAdapter().adapt(
            events = emptyList(),
            matchup = FantasyFixtures.currentMatchup,
            status = FantasyDataStatus.CONNECTED,
            sourceLabel = "Authorized event adapter",
            updatedLabel = "No events"
        )

        assertTrue(recap.plays.isEmpty())
    }
}
