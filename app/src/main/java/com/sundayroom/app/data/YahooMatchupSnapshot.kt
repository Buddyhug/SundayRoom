package com.sundayroom.app.data

import org.json.JSONObject
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A private, manually imported Yahoo export; never a live feed or an OAuth token. */
class YahooMatchupSnapshot private constructor(
    val matchup: FantasyMatchup,
    val identity: List<String>,
    val capturedAtMs: Long,
    val json: String
) : FantasyDataSource {
    override fun currentMatchup() = matchup
    override fun currentRecap() = FantasyRecap(
        FantasyDataStatus.IMPORTED, "Yahoo matchup snapshot", matchup.snapshotLabel.orEmpty(), emptyList()
    )
    override fun refreshRecap() = currentRecap()

    fun isNewerThan(previous: YahooMatchupSnapshot): Boolean =
        identity != previous.identity || capturedAtMs > previous.capturedAtMs

    fun scoreChange(previous: YahooMatchupSnapshot): FantasyScoreChange? {
        if (identity != previous.identity || capturedAtMs <= previous.capturedAtMs) return null
        return FantasyScoreChange.between(previous.matchup.myTeam.score, matchup.myTeam.score,
            previous.matchup.opponent.score, matchup.opponent.score)
    }

    fun scoreChangeFrom(previous: YahooMatchupSnapshot): String? = scoreChange(previous)?.let {
        "Yahoo snapshot score change · You ${it.signed(it.mine)} / Opponent ${it.signed(it.opponent)}"
    }

    companion object {
        const val MAX_BYTES = 128 * 1024

        fun read(input: InputStream): YahooMatchupSnapshot {
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_BYTES)
                output.write(buffer, 0, count)
            }
            val bytes = output.toByteArray()
            return parse(bytes.toString(Charsets.UTF_8))
        }

        fun parse(raw: String): YahooMatchupSnapshot {
            require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BYTES)
            val root = JSONObject(raw)
            root.only("schema", "league_id", "league_name", "season", "week", "captured_at_ms", "status", "forecast", "my_team", "opponent")
            require(root.getString("schema") == "sundayroom.yahoo.matchup.v1")
            val league = root.id("league_id")
            val season = root.getInt("season").also { require(it in 2000..2100) }
            val week = root.getInt("week").also { require(it in 1..25) }
            val time = root.getLong("captured_at_ms").also { require(it in 946684800000L..4133980800000L) }
            require(root.getString("status") in setOf("in_progress", "postevent", "preevent", "final", "unknown"))
            val forecast = root.getString("forecast").also { require(it in setOf("pregame", "unavailable")) }
            val mine = root.getJSONObject("my_team")
            val theirs = root.getJSONObject("opponent")
            require(mine.id("id") != theirs.id("id"))
            val myTeam = team(mine, forecast)
            val opponent = team(theirs, forecast)
            val formatter = SimpleDateFormat("MMM d, yyyy HH:mm 'ET'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("America/New_York")
            }
            val matchup = FantasyMatchup(
                root.safeText("league_name", 100), "Football / Week $week · $season",
                FantasyDataStatus.IMPORTED, myTeam, opponent,
                snapshotLabel = "As of ${formatter.format(Date(time))}",
                forecastLabel = if (forecast == "pregame") "Pregame proj." else null,
                myWinProbability = mine.number("win_probability", 0.0, 1.0),
            )
            return YahooMatchupSnapshot(matchup, listOf(league, season.toString(), week.toString(), mine.id("id"), theirs.id("id")), time, root.toString())
        }

        private fun team(o: JSONObject, forecast: String): FantasyTeam {
            o.only("id", "name", "points", "projection", "win_probability", "players")
            o.id("id")
            o.number("win_probability", 0.0, 1.0)
            val array = o.getJSONArray("players")
            require(array.length() <= 60)
            val players = (0 until array.length()).map { i ->
                val p = array.getJSONObject(i)
                p.only("id", "name", "slot", "points")
                val slot = p.safeText("slot", 16)
                val points = p.number("points", -1000.0, 10000.0)
                FantasyPlayer(slot, p.safeText("name", 100), "Game details unavailable", "",
                    p.id("id"), FantasyPlayerGameState(
                        currentPoints = points, isActive = slot.uppercase(Locale.US) !in setOf("BN", "IR", "IR+", "NA", "BE", "BENCH")
                    ))
            }
            require(players.map { it.playerId }.toSet().size == players.size)
            return FantasyTeam(o.safeText("name", 100), requireNotNull(o.number("points", -1000.0, 10000.0)),
                o.number("projection", -1000.0, 10000.0)?.takeIf { forecast == "pregame" } ?: Double.NaN,
                players.sortedByDescending { it.gameState.isActive })
        }

        private fun JSONObject.only(vararg allowed: String) {
            require(keys().asSequence().all { it in allowed })
        }
        private fun JSONObject.id(key: String): String = getString(key).also { require(it.matches(Regex("[A-Za-z0-9._-]{1,100}"))) }
        private fun JSONObject.safeText(key: String, max: Int): String = getString(key).also {
            require(it.isNotBlank() && it.length <= max && it.none { c -> c.isISOControl() } && !it.contains("://"))
        }
        private fun JSONObject.number(key: String, min: Double, max: Double): Double? {
            if (isNull(key)) return null
            val v = get(key)
            require(v is Number)
            return v.toDouble().also { require(it.isFinite() && it in min..max) }
        }
    }
}
