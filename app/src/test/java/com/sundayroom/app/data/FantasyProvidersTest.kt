package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FantasyProvidersTest {
    @Test
    fun parsesReadOnlySleeperMatchupWithoutInventingPlayEvents() {
        val parser = SleeperFantasyParser(FakeSleeperTransport())

        val snapshot = parser.load("league-123", rosterId = 1)

        assertEquals(FantasyDataStatus.CONNECTED, snapshot.matchup.status)
        assertEquals("Saquon Dis", snapshot.matchup.myTeam.name)
        assertEquals(101.25, snapshot.matchup.myTeam.score, 0.001)
        assertEquals("BirdsFlyHigh", snapshot.matchup.opponent.name)
        assertEquals(98.5, snapshot.matchup.opponent.score, 0.001)
        assertTrue(snapshot.matchup.myTeam.players.any { it.name == "Joe Burrow" })
        assertTrue(snapshot.recap.sourceLabel.contains("play events unavailable"))
        assertTrue(snapshot.recap.plays.isEmpty())
    }

    @Test
    fun normalizedPlayEventSourceKeepsOnlyEligibleExplicitEvents() {
        val matchup = FantasyFixtures.currentMatchup
        val source = NormalizedFantasyPlayEventDataSource(
            matchup = matchup,
            transport = object : FantasyPlayEventTransport {
                override fun get(): String = """
                    {"events":[
                      {"event_id":"event-1","player_id":"fixture-joe-burrow","player_name":"Joe Burrow","period":"1st quarter","clock":"10:00","headline":"Burrow completes a pass","detail":"Explicit provider event.","state":"FINAL","fantasy_points":2.5},
                      {"event_id":"event-1","player_id":"fixture-joe-burrow","player_name":"Joe Burrow","period":"1st quarter","clock":"09:59","headline":"Duplicate delivery","detail":"Must be ignored.","state":"FINAL","fantasy_points":2.5},
                      {"event_id":"event-2","player_id":"not-on-roster","player_name":"Unknown","period":"1st quarter","clock":"09:00","headline":"Unlinked event","detail":"Must be ignored.","state":"FINAL","fantasy_points":99.0},
                      {"event_id":"event-3","player_id":"fixture-devonta-smith","player_name":"DeVonta Smith","period":"2nd quarter","clock":"08:00","headline":"Smith catches a pass","detail":"Active provider event.","state":"ACTIVE","fantasy_points":1.2}
                    ]}
                """.trimIndent()
            },
            sourceLabel = "Approved fixture event adapter",
            updatedLabel = { "Fixture event update" }
        )

        val recap = source.currentRecap()

        assertEquals(2, recap.plays.size)
        assertEquals(2, recap.playerAttributions.size)
        assertEquals("Joe Burrow", recap.playerAttributions.first().playerName)
        assertEquals(2.5, recap.playerAttributions.first().fantasyImpactPoints, 0.0)
    }

    @Test
    fun normalizedPlayEventParserRejectsMalformedAndOversizedValues() {
        val parser = NormalizedFantasyPlayEventParser(maxEvents = 1)

        val events = parser.parse(
            response = """
                {"events":[
                  {"event_id":"event-1","player_id":"player-1","player_name":"Player","period":"Q1","clock":"10:00","headline":"Good","detail":"Good","state":"FINAL","fantasy_points":1.0},
                  {"event_id":"event-2","player_id":"player-1","player_name":"Player","period":"Q1","clock":"09:00","headline":"Not read","detail":"Bounded","state":"FINAL","fantasy_points":1.0}
                ]}
            """.trimIndent(),
            eligiblePlayers = mapOf("player-1" to FantasyRecapTeam.MY_TEAM)
        )

        assertEquals(1, events.size)
        assertEquals("event-1", events.single().eventId)
    }

    private class FakeSleeperTransport : SleeperApiTransport {
        override fun get(path: String): String {
            if (path == "league/league-123") return """
                {"name":"Sunday Room League","season":"2026","status":"in_season"}
                """
            if (path.contains("users")) return """
                [{"user_id":"owner-1","display_name":"Owner One","metadata":{"team_name":"Saquon Dis"}},
                 {"user_id":"owner-2","display_name":"Owner Two","metadata":{"team_name":"BirdsFlyHigh"}}]
                """
            if (path.contains("rosters")) return """
                [{"roster_id":1,"owner_id":"owner-1","players":["qb-1","rb-1"]},
                 {"roster_id":2,"owner_id":"owner-2","players":["qb-2","rb-2"]}]
                """
            if (path == "state/nfl") return """{"week":14,"season":2026} """
            if (path.contains("matchups/14")) return """
                [{"roster_id":1,"matchup_id":7,"players":["qb-1","rb-1"],"points":101.25},
                 {"roster_id":2,"matchup_id":7,"players":["qb-2","rb-2"],"points":98.5}]
                """
            if (path == "players/nfl?active=true") return """
                {"qb-1":{"full_name":"Joe Burrow","position":"QB","team":"CIN"},
                 "rb-1":{"full_name":"Saquon Barkley","position":"RB","team":"PHI"},
                 "qb-2":{"full_name":"Jalen Hurts","position":"QB","team":"PHI"},
                 "rb-2":{"full_name":"A.J. Brown","position":"WR","team":"PHI"}}
                """
            error("Unexpected path: $path")
        }
    }
}
