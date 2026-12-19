package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test

class YahooMatchupSnapshotTest {
    private fun snapshot(time: Long = 1800000000000L, score: Double = 12.0) = """
        {"schema":"sundayroom.yahoo.matchup.v1","league_id":"demo.1","league_name":"Test league","season":2026,"week":15,"captured_at_ms":$time,"status":"in_progress","forecast":"pregame",
        "my_team":{"id":"1","name":"Home","points":$score,"projection":100,"win_probability":0.44,"players":[{"id":"11","name":"Test QB","slot":"QB","points":12},{"id":"12","name":"Bench","slot":"BN"}]},
        "opponent":{"id":"2","name":"Away","points":10,"projection":110,"win_probability":0.56,"players":[]}}
    """.trimIndent()

    @Test fun importsWithoutInventingLiveEventsOrChannels() {
        val source = YahooMatchupSnapshot.parse(snapshot())
        val m = source.currentMatchup()
        assertEquals(FantasyDataStatus.IMPORTED, m.status)
        assertEquals(12.0, m.myTeam.score, 0.0)
        assertEquals(100.0, m.myTeam.projectedScore, 0.0)
        assertEquals("Pregame proj.", m.forecastLabel)
        assertEquals(0.44, m.myWinProbability!!, 0.0)
        assertNotNull(m.snapshotLabel)
        assertFalse(m.myTeam.players.last().gameState.isActive)
        assertNull(m.myTeam.players.last().gameState.currentPoints)
        assertTrue(source.refreshRecap().plays.isEmpty())
        assertTrue(FantasyWatchTargetBuilder.fromMatchup(m).isEmpty())
        assertEquals(source.currentMatchup(), YahooMatchupSnapshot.read(source.json.byteInputStream()).currentMatchup())
    }

    @Test fun onlyNewerSameMatchupChangesProduceScoreNotices() {
        val old = YahooMatchupSnapshot.parse(snapshot())
        val newer = YahooMatchupSnapshot.parse(snapshot(1800000000001L, 9.0))
        assertTrue(newer.isNewerThan(old))
        assertFalse(old.isNewerThan(newer))
        assertFalse(old.isNewerThan(old))
        assertTrue(newer.scoreChangeFrom(old)!!.contains("You -3.00"))
        assertNull(old.scoreChangeFrom(newer))
        assertNull(YahooMatchupSnapshot.parse(snapshot(1800000000001L)).scoreChangeFrom(old))
        assertNull(YahooMatchupSnapshot.parse(snapshot(1800000000001L, 9.0).replace("demo.1","demo.2")).scoreChangeFrom(old))
    }

    @Test fun rejectsMalformedOversizedOrCredentialFields() {
        listOf(snapshot().replace("\"week\":15", "\"week\":99"),
            snapshot().replace("\"points\":12.0", "\"points\":null"),
            snapshot().replace("\"league_name\":", "\"password\":\"secret\",\"league_name\":"),
            snapshot().replace("0.44", "1.5"),
            snapshot().replace("Test QB", "https://test.invalid"),
            " ".repeat(YahooMatchupSnapshot.MAX_BYTES+1)
        ).forEach { invalid -> assertTrue(runCatching { YahooMatchupSnapshot.parse(invalid) }.isFailure) }
        assertTrue(runCatching { YahooMatchupSnapshot.read(ByteArray(YahooMatchupSnapshot.MAX_BYTES+1).inputStream()) }.isFailure)
    }
}
