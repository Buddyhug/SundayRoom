package com.sundayroom.app.data

import java.util.Locale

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
            MatchupState.LEADING -> "You are currently leading by ${"%.2f".format(Locale.US, margin)} points."
            MatchupState.TRAILING -> "You need ${"%.2f".format(Locale.US, pointsNeeded)} points to tie, and more to take the lead if the opponent score stays unchanged."
            MatchupState.TIED -> "Tied at ${"%.2f".format(Locale.US, matchup.myTeam.score)} points."
        }
        return FantasyNeed(
            pointsNeeded = pointsNeeded,
            summary = summary,
            assumptions = listOf(
                when (matchup.status) {
                    FantasyDataStatus.SAMPLE -> "Uses the displayed sample scores."
                    FantasyDataStatus.CONNECTED -> "Uses connected matchup totals, not a live play feed."
                    FantasyDataStatus.IMPORTED -> "Uses manually imported Yahoo totals; scores may have changed."
                    FantasyDataStatus.STALE -> "Uses the last available matchup totals; scores may have changed."
                },
                "Exact receptions, yards, bonuses, and tiebreakers require league scoring rules.",
                "This is the current score gap, not a win probability or final outcome."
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
