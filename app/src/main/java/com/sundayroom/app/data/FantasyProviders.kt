package com.sundayroom.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class FantasyProvider(val label: String) {
    SLEEPER("Sleeper"),
    YAHOO("Yahoo Fantasy")
}

data class FantasyProviderSnapshot(
    val matchup: FantasyMatchup,
    val recap: FantasyRecap
)

interface SleeperApiTransport {
    fun get(path: String): String
}

class HttpSleeperApiTransport : SleeperApiTransport {
    override fun get(path: String): String {
        val connection = (URL("https://api.sleeper.app/v1/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SundayRoom/0.1")
        }
        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("Sleeper request failed: HTTP $responseCode")
            }
            connection.inputStream.bufferedReader().use { reader -> reader.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

class SleeperFantasyDataSource(
    private val leagueId: String,
    private val rosterId: Int? = null,
    private val transport: SleeperApiTransport = HttpSleeperApiTransport()
) : FantasyDataSource {
    private var snapshot: FantasyProviderSnapshot? = null

    fun load(): FantasyProviderSnapshot {
        val loaded = SleeperFantasyParser(transport).load(leagueId, rosterId)
        snapshot = loaded
        return loaded
    }

    override fun currentMatchup(): FantasyMatchup = requireSnapshot().matchup

    override fun currentRecap(): FantasyRecap = requireSnapshot().recap

    override fun refreshRecap(): FantasyRecap {
        return load().recap
    }

    private fun requireSnapshot(): FantasyProviderSnapshot = snapshot
        ?: error("Sleeper data has not been loaded")
}

class SleeperFantasyParser(
    private val transport: SleeperApiTransport
) {
    fun load(leagueId: String, rosterId: Int?): FantasyProviderSnapshot {
        val safeLeagueId = leagueId.trim()
        require(safeLeagueId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) {
            "Enter a valid Sleeper league ID"
        }

        val league = JSONObject(transport.get("league/$safeLeagueId"))
        val users = JSONArray(transport.get("league/$safeLeagueId/users"))
        val rosters = JSONArray(transport.get("league/$safeLeagueId/rosters"))
        val nflState = JSONObject(transport.get("state/nfl"))
        val week = nflState.optInt("week", nflState.optInt("display_week", 1)).coerceAtLeast(1)
        val matchups = JSONArray(transport.get("league/$safeLeagueId/matchups/$week"))
        val playerMap = JSONObject(transport.get("players/nfl?active=true"))

        val selected = selectRoster(matchups, rosterId)
        val opponent = selectOpponent(matchups, selected)
        val rosterById = (0 until rosters.length())
            .map { rosters.getJSONObject(it) }
            .associateBy { it.optInt("roster_id") }
        val userById = (0 until users.length())
            .map { users.getJSONObject(it) }
            .associateBy { it.optString("user_id") }

        val myTeam = toTeam(selected, rosterById[selected.optInt("roster_id")], userById, playerMap, week)
        val opponentTeam = toTeam(opponent, rosterById[opponent.optInt("roster_id")], userById, playerMap, week)
        val recap = FantasyRecap(
            status = FantasyDataStatus.CONNECTED,
            sourceLabel = "Sleeper read-only · play events unavailable from this API",
            updatedLabel = "Live matchup refresh · week $week",
            plays = emptyList()
        )
        return FantasyProviderSnapshot(
            matchup = FantasyMatchup(
                leagueName = league.optString("name").ifBlank { "Sleeper league" },
                weekLabel = "Football  /  Week $week",
                status = FantasyDataStatus.CONNECTED,
                myTeam = myTeam,
                opponent = opponentTeam
            ),
            recap = recap
        )
    }

    private fun selectRoster(matchups: JSONArray, rosterId: Int?): JSONObject {
        val rows = (0 until matchups.length()).map { matchups.getJSONObject(it) }
        return if (rosterId != null) {
            rows.firstOrNull { it.optInt("roster_id") == rosterId }
                ?: error("Roster ID $rosterId was not found in this week")
        } else {
            rows.firstOrNull { it.optInt("matchup_id", -1) > 0 }
                ?: error("Sleeper returned no active matchup for this week")
        }
    }

    private fun selectOpponent(matchups: JSONArray, selected: JSONObject): JSONObject {
        val matchupId = selected.optInt("matchup_id", -1)
        return (0 until matchups.length())
            .map { matchups.getJSONObject(it) }
            .firstOrNull {
                it.optInt("matchup_id", -1) == matchupId &&
                    it.optInt("roster_id") != selected.optInt("roster_id")
            }
            ?: error("Sleeper returned no opponent for this matchup")
    }

    private fun toTeam(
        matchup: JSONObject,
        roster: JSONObject?,
        users: Map<String, JSONObject>,
        players: JSONObject,
        week: Int
    ): FantasyTeam {
        val rosterId = matchup.optInt("roster_id")
        val ownerId = roster?.optString("owner_id").orEmpty()
        val owner = users[ownerId]
        val metadata = owner?.optJSONObject("metadata")
        val teamName = metadata?.optString("team_name")?.takeIf { !it.isNullOrBlank() }
            ?: owner?.optString("display_name")?.takeIf { !it.isNullOrBlank() }
            ?: "Roster $rosterId"
        val playerIds = stringList(matchup, "players").ifEmpty { stringList(roster, "players") }
        val teamPlayers = playerIds.take(24).map { playerId ->
            val player = players.optJSONObject(playerId)
            val firstName = player?.optString("first_name").orEmpty()
            val lastName = player?.optString("last_name").orEmpty()
            val displayName = player?.optString("full_name")?.takeIf { it.isNotBlank() }
                ?: listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { playerId }
            val position = player?.optString("position")?.takeIf { it.isNotBlank() } ?: "FLEX"
            val team = player?.optString("team")?.takeIf { it.isNotBlank() } ?: "NFL"
            FantasyPlayer(
                position = position,
                name = displayName,
                matchup = "$team · Week $week",
                impactLabel = "Roster player",
                playerId = playerId
            )
        }
        val score = matchup.opt("points")?.toString()?.toDoubleOrNull() ?: 0.0
        return FantasyTeam(
            name = teamName,
            score = score,
            projectedScore = score,
            players = teamPlayers
        )
    }

    private fun stringList(json: JSONObject?, key: String): List<String> {
        val array = json?.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.opt(index)?.toString()?.takeIf { it.isNotBlank() }
        }
    }
}
