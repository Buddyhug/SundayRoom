package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test

class PlayCreditTest {
    @Test fun sharedPlayRetainsBothSidesAndSettlesCorrections() {
        fun credit(player: String, points: String, state: String) =
            """{"event_id":"drive.8","player_id":"$player","player_name":"Name","period":"Q2","clock":"1:30","headline":"Catch","detail":"Replay","state":"$state","fantasy_points":$points}"""
        val input = listOf(credit("qb","900","ACTIVE"), credit("wr","7","ACTIVE"),
            credit("qb","4.4","FINAL"), credit("wr","8","FINAL"),
            credit("wr","7.9","FINAL"), credit("wr","2","ACTIVE"))
        val events = NormalizedFantasyPlayEventParser().parse(
            """{"events":[${input.joinToString()}]}""",
            mapOf("qb" to FantasyRecapTeam.MY_TEAM, "wr" to FantasyRecapTeam.OPPONENT))
        assertEquals(listOf("wr","qb"), events.map { it.playerId })
        assertEquals(listOf(7.9,4.4), events.map { it.fantasyImpactPoints })
        val totals = FantasyPlayEventAttribution.summarize(events + events)
        assertEquals(listOf(1,1), totals.map { it.eventCount })
        assertEquals(listOf(7.9,4.4), totals.map { it.fantasyImpactPoints })
    }

    @Test fun backwardsPassAndLostYardageReconcileByLeague() {
        val stats = FantasyPlayStats(receptions = 1, receivingYards = -3.0)
        assertEquals(-0.3, FantasyScoringRules.standard.pointsFor(stats), 0.0001)
        assertEquals(0.7, FantasyScoringRules.ppr.pointsFor(stats), 0.0001)
        assertTrue(runCatching { FantasyPlayStats(rushingYards = Double.POSITIVE_INFINITY) }.isFailure)
    }
}
