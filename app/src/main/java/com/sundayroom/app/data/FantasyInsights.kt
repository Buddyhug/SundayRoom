package com.sundayroom.app.data

data class FantasyNeed(
    val pointsNeeded: Double,
    val summary: String,
    val assumptions: List<String>,
    val state: MatchupState
)

object FantasyInsights {
    fun whatDoINeed(matchup: FantasyMatchup): FantasyNeed {
        val margin = matchup.myTeam.score - matchup.opponent.score
        val state = MatchupStateResolver.resolve(matchup.myTeam.score, matchup.opponent.score)
        val pointsNeeded = (-margin).coerceAtLeast(0.0)
        val summary = when (state) {
            MatchupState.LEADING -> "You are currently leading by ${"%.2f".format(margin)} points."
            MatchupState.TRAILING -> "You need at least ${"%.2f".format(pointsNeeded)} more points to take the lead."
            MatchupState.TIED -> "Tied at ${"%.2f".format(matchup.myTeam.score)} points."
        }
        return FantasyNeed(
            pointsNeeded = pointsNeeded,
            summary = summary,
            assumptions = listOf(
                "Uses the displayed sample scores.",
                "Exact receptions, yards, bonuses, and tiebreakers require league data.",
                "Yahoo/Sleeper approval is required before live scoring is shown."
            ),
            state = state
        )
    }

    fun relevantPlayRecap(
        matchup: FantasyMatchup,
        recap: FantasyRecap,
        filter: FantasyRecapFilter = FantasyRecapFilter.ALL,
        mode: FantasyRecapMode = FantasyRecapMode.LIVE
    ): List<FantasyPlayRecap> {
        val rosterNames = (matchup.myTeam.players + matchup.opponent.players)
            .map { it.name }
            .toSet()
        return recap.plays.filter { play ->
            play.linkedPlayers.any(rosterNames::contains)
        }.filter { play ->
            filter == FantasyRecapFilter.ALL || play.team.name == filter.name
        }.filter { play ->
            mode != FantasyRecapMode.DELAYED || play.state != FantasyPlayState.ACTIVE
        }
    }
}
