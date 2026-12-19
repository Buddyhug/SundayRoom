package com.sundayroom.app.data

enum class GameDayTab {
    MATCHUP,
    GUIDE,
    PARTY
}

enum class FantasyGameStatus {
    LIVE,
    UPCOMING,
    FINAL,
    UNKNOWN
}

enum class MatchupState {
    LEADING,
    TRAILING,
    TIED
}

data class FantasyPlayerGameState(
    val gameId: String? = null,
    val nflTeam: String? = null,
    val status: FantasyGameStatus = FantasyGameStatus.UNKNOWN,
    val currentPoints: Double? = null,
    val projectedPoints: Double? = null,
    val isActive: Boolean = true,
    val isOnScreen: Boolean = false,
    val authorizedChannelId: String? = null,
    val authorizedChannelName: String? = null
)

data class FantasyWatchTarget(
    val gameId: String,
    val title: String,
    val playerName: String,
    val team: FantasyRecapTeam,
    val gameStatus: FantasyGameStatus,
    val reason: String,
    val authorizedChannelId: String? = null,
    val authorizedChannelName: String? = null,
    val priority: Int = 0
) {
    val hasAuthorizedFeed: Boolean
        get() = !authorizedChannelId.isNullOrBlank()
}

data class FantasyImpactSummary(
    val myTeamPoints: Double,
    val opponentPoints: Double,
    val netMatchupImpact: Double,
    val beforeMargin: Double? = null,
    val afterMargin: Double? = null,
    val explanation: String,
    val sourceStatus: FantasyDataStatus
)

object FantasyWatchNextSelector {
    fun select(
        targets: List<FantasyWatchTarget>,
        currentGameId: String? = null,
        limit: Int = 3
    ): List<FantasyWatchTarget> = targets
        .asSequence()
        .filter { it.gameId.isNotBlank() && it.gameId != currentGameId }
        .sortedWith(
            compareByDescending<FantasyWatchTarget> { it.hasAuthorizedFeed }
                .thenByDescending { statusRank(it.gameStatus) }
                .thenByDescending { it.priority }
                .thenBy { it.title }
        )
        .distinctBy { it.gameId }
        .take(limit.coerceAtLeast(0))
        .toList()

    private fun statusRank(status: FantasyGameStatus): Int = when (status) {
        FantasyGameStatus.LIVE -> 3
        FantasyGameStatus.UPCOMING -> 2
        FantasyGameStatus.FINAL -> 1
        FantasyGameStatus.UNKNOWN -> 0
    }
}

object FantasyWatchTargetBuilder {
    fun fromMatchup(matchup: FantasyMatchup): List<FantasyWatchTarget> =
        listOf(
            FantasyRecapTeam.MY_TEAM to matchup.myTeam.players,
            FantasyRecapTeam.OPPONENT to matchup.opponent.players
        ).flatMap { (team, players) ->
            players.mapNotNull { player ->
                val state = player.gameState
                val gameId = state.gameId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                FantasyWatchTarget(
                    gameId = gameId,
                    title = player.matchup,
                    playerName = player.name,
                    team = team,
                    gameStatus = state.status,
                    reason = when {
                        state.isOnScreen -> "On screen now"
                        state.status == FantasyGameStatus.LIVE && state.isActive ->
                            if (team == FantasyRecapTeam.MY_TEAM) "Your active player is live" else "Opponent active player is live"
                        state.status == FantasyGameStatus.LIVE ->
                            if (team == FantasyRecapTeam.MY_TEAM) "Your bench player's game is live" else "Opponent bench player's game is live"
                        state.status == FantasyGameStatus.UPCOMING -> "Upcoming player game"
                        state.status == FantasyGameStatus.FINAL -> "Player game finished"
                        else -> "Player game status unavailable"
                    },
                    authorizedChannelId = state.authorizedChannelId,
                    authorizedChannelName = state.authorizedChannelName,
                    priority = when {
                        state.isOnScreen -> 100
                        state.isActive && state.status == FantasyGameStatus.LIVE -> 80
                        state.status == FantasyGameStatus.LIVE -> 60
                        state.status == FantasyGameStatus.UPCOMING -> 40
                        else -> 0
                    }
                )
            }
        }
}

object MatchupStateResolver {
    fun resolve(myScore: Double, opponentScore: Double): MatchupState = when {
        myScore > opponentScore -> MatchupState.LEADING
        myScore < opponentScore -> MatchupState.TRAILING
        else -> MatchupState.TIED
    }
}
