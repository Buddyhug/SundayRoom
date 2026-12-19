package com.sundayroom.app.data

enum class FantasyPlayKind {
    PASSING,
    RUSHING,
    RECEIVING,
    DEFENSE
}

data class FantasyPlayStats(
    val passingYards: Double = 0.0,
    val rushingYards: Double = 0.0,
    val receivingYards: Double = 0.0,
    val receptions: Int = 0,
    val passingTouchdowns: Int = 0,
    val rushingTouchdowns: Int = 0,
    val receivingTouchdowns: Int = 0,
    val interceptions: Int = 0,
    val fumblesLost: Int = 0
) {
    init {
        require(passingYards.isFinite()) { "passingYards must be finite" }
        require(rushingYards.isFinite()) { "rushingYards must be finite" }
        require(receivingYards.isFinite()) { "receivingYards must be finite" }
        require(receptions >= 0) { "receptions must not be negative" }
        require(passingTouchdowns >= 0) { "passingTouchdowns must not be negative" }
        require(rushingTouchdowns >= 0) { "rushingTouchdowns must not be negative" }
        require(receivingTouchdowns >= 0) { "receivingTouchdowns must not be negative" }
        require(interceptions >= 0) { "interceptions must not be negative" }
        require(fumblesLost >= 0) { "fumblesLost must not be negative" }
    }
}

data class FantasyScoringRules(
    val passingPointsPerYard: Double = 0.04,
    val rushingPointsPerYard: Double = 0.1,
    val receivingPointsPerYard: Double = 0.1,
    val pointsPerReception: Double = 1.0,
    val passingTouchdownPoints: Double = 4.0,
    val rushingTouchdownPoints: Double = 6.0,
    val receivingTouchdownPoints: Double = 6.0,
    val interceptionPoints: Double = -2.0,
    val fumbleLostPoints: Double = -2.0
) {
    init {
        require(passingPointsPerYard >= 0.0) { "passingPointsPerYard must not be negative" }
        require(rushingPointsPerYard >= 0.0) { "rushingPointsPerYard must not be negative" }
        require(receivingPointsPerYard >= 0.0) { "receivingPointsPerYard must not be negative" }
        require(pointsPerReception >= 0.0) { "pointsPerReception must not be negative" }
        require(passingTouchdownPoints >= 0.0) { "passingTouchdownPoints must not be negative" }
        require(rushingTouchdownPoints >= 0.0) { "rushingTouchdownPoints must not be negative" }
        require(receivingTouchdownPoints >= 0.0) { "receivingTouchdownPoints must not be negative" }
        require(interceptionPoints <= 0.0) { "interceptionPoints must not be positive" }
        require(fumbleLostPoints <= 0.0) { "fumbleLostPoints must not be positive" }
    }

    fun pointsFor(stats: FantasyPlayStats): Double =
        stats.passingYards * passingPointsPerYard +
            stats.rushingYards * rushingPointsPerYard +
            stats.receivingYards * receivingPointsPerYard +
            stats.receptions * pointsPerReception +
            stats.passingTouchdowns * passingTouchdownPoints +
            stats.rushingTouchdowns * rushingTouchdownPoints +
            stats.receivingTouchdowns * receivingTouchdownPoints +
            stats.interceptions * interceptionPoints +
            stats.fumblesLost * fumbleLostPoints

    companion object {
        val standard = FantasyScoringRules(pointsPerReception = 0.0)
        val halfPpr = FantasyScoringRules(pointsPerReception = 0.5)
        val ppr = FantasyScoringRules()
    }
}

data class FantasyPlayEvent(
    val eventId: String,
    val playerId: String,
    val playerName: String,
    val periodLabel: String,
    val clockLabel: String,
    val headline: String,
    val detail: String,
    val stats: FantasyPlayStats,
    val state: FantasyPlayState = FantasyPlayState.FINAL
) {
    init {
        require(eventId.isNotBlank()) { "eventId must not be blank" }
        require(playerId.isNotBlank()) { "playerId must not be blank" }
        require(playerName.isNotBlank()) { "playerName must not be blank" }
        require(periodLabel.isNotBlank()) { "periodLabel must not be blank" }
        require(clockLabel.isNotBlank()) { "clockLabel must not be blank" }
        require(headline.isNotBlank()) { "headline must not be blank" }
    }
}

class FantasyPlayEventAdapter(
    private val rules: FantasyScoringRules = FantasyScoringRules.ppr
) {
    fun adapt(
        events: List<FantasyPlayEvent>,
        matchup: FantasyMatchup,
        status: FantasyDataStatus,
        sourceLabel: String,
        updatedLabel: String
    ): FantasyRecap {
        val roster = buildMap {
            matchup.myTeam.players.forEach { player ->
                player.playerId?.let { put(it, FantasyRecapTeam.MY_TEAM to player) }
            }
            matchup.opponent.players.forEach { player ->
                player.playerId?.let { put(it, FantasyRecapTeam.OPPONENT to player) }
            }
        }
        return FantasyRecap(
            status = status,
            sourceLabel = sourceLabel,
            updatedLabel = updatedLabel,
            plays = events.settledCredits({ it.eventId }, { it.playerId }, { it.state }).mapNotNull { event ->
                val attribution = roster[event.playerId] ?: return@mapNotNull null
                val points = rules.pointsFor(event.stats)
                FantasyPlayRecap(
                    periodLabel = event.periodLabel,
                    clockLabel = event.clockLabel,
                    headline = event.headline,
                    detail = event.detail,
                    fantasyImpactLabel = pointsLabel(points),
                    linkedPlayers = listOf(attribution.second.name),
                    team = attribution.first,
                    state = event.state,
                    eventId = event.eventId,
                    linkedPlayerIds = listOf(event.playerId),
                    fantasyImpactPoints = points
                )
            }
        )
    }

    private fun pointsLabel(points: Double): String =
        "${if (points >= 0.0) "+" else ""}${"%.2f".format(points)} attributed points"
}
