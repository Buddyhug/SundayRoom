package com.sundayroom.app.data

enum class FantasyDataStatus(val label: String) {
    SAMPLE("Sample fixture data"),
    CONNECTED("Connected fantasy data"),
    STALE("Stale fantasy data"),
    IMPORTED("Yahoo snapshot · not live")
}

data class FantasyPlayer(
    val position: String,
    val name: String,
    val matchup: String,
    val impactLabel: String,
    val playerId: String? = null,
    val gameState: FantasyPlayerGameState = FantasyPlayerGameState()
)

data class FantasyTeam(
    val name: String,
    val score: Double,
    val projectedScore: Double,
    val players: List<FantasyPlayer>
)

data class FantasyMatchup(
    val leagueName: String,
    val weekLabel: String,
    val status: FantasyDataStatus,
    val myTeam: FantasyTeam,
    val opponent: FantasyTeam,
    val snapshotLabel: String? = null,
    val forecastLabel: String? = null,
    val myWinProbability: Double? = null
)

enum class FantasyRecapTeam(val label: String) {
    MY_TEAM("My players"),
    OPPONENT("Opponent")
}

enum class FantasyRecapFilter(val label: String) {
    ALL("All plays"),
    MY_TEAM("My players"),
    OPPONENT("Opponent")
}

enum class FantasyRecapMode(val label: String, val description: String) {
    LIVE("Live", "Show plays as they arrive."),
    DELAYED("Delayed", "Hold the latest active play to reduce spoilers."),
    FINAL("Final", "Show every available play.")
}

enum class FantasyPlayState {
    ACTIVE,
    FINAL
}

data class FantasyEventRecord(
    val periodLabel: String,
    val clockLabel: String,
    val headline: String,
    val detail: String,
    val playerName: String,
    val team: FantasyRecapTeam,
    val fantasyImpactLabel: String,
    val state: FantasyPlayState,
    val eventId: String? = null,
    val playerId: String? = null,
    val fantasyImpactPoints: Double? = null
)

data class FantasyPlayRecap(
    val periodLabel: String,
    val clockLabel: String,
    val headline: String,
    val detail: String,
    val fantasyImpactLabel: String,
    val linkedPlayers: List<String>,
    val team: FantasyRecapTeam = FantasyRecapTeam.MY_TEAM,
    val state: FantasyPlayState = FantasyPlayState.FINAL,
    val eventId: String? = null,
    val linkedPlayerIds: List<String> = emptyList(),
    val fantasyImpactPoints: Double? = null
)

data class FantasyRecap(
    val status: FantasyDataStatus,
    val sourceLabel: String,
    val updatedLabel: String,
    val plays: List<FantasyPlayRecap>,
    val playerAttributions: List<FantasyPlayerAttribution> = emptyList()
)

data class FantasyPlayerAttribution(
    val playerId: String,
    val playerName: String,
    val eventCount: Int,
    val fantasyImpactPoints: Double
)

// One play may credit several rostered players. Keep source order, replace
// corrections in place, and never downgrade a settled play on a late retry.
internal fun <T> Iterable<T>.settledCredits(
    id: (T) -> String?, player: (T) -> String?, state: (T) -> FantasyPlayState
): List<T> {
    val positions = mutableMapOf<Pair<String, String>, Int>()
    val result = mutableListOf<T>()
    for (event in this) {
        val playId = id(event)
        val playerId = player(event)
        if (playId.isNullOrBlank() || playerId.isNullOrBlank()) {
            result.add(event)
            continue
        }
        val index = positions.getOrPut(playId to playerId) { result.size }
        if (index == result.size) result.add(event)
        else if (state(event) == FantasyPlayState.FINAL || state(result[index]) != FantasyPlayState.FINAL) {
            result[index] = event
        }
    }
    return result
}

internal fun List<FantasyEventRecord>.settledRecords() =
    settledCredits({ it.eventId }, { it.playerId }, { it.state })

object FantasyPlayEventAttribution {
    /**
     * Summarizes only explicit event records. Matchup totals are deliberately
     * never used to infer a play or a player's event-level score.
     */
    fun summarize(events: List<FantasyEventRecord>): List<FantasyPlayerAttribution> {
        return events
            .asSequence()
            .filter { event ->
                val eventId = event.eventId
                val playerId = event.playerId
                eventId != null && eventId.isNotBlank() &&
                    playerId != null && playerId.isNotBlank() &&
                    event.fantasyImpactPoints?.isFinite() == true
            }
            .toList().settledRecords()
            .groupBy { event -> event.playerId!! }
            .map { (playerId, playerEvents) ->
                FantasyPlayerAttribution(
                    playerId = playerId,
                    playerName = playerEvents.first().playerName,
                    eventCount = playerEvents.size,
                    fantasyImpactPoints = playerEvents.sumOf { it.fantasyImpactPoints!! }
                )
            }
            .sortedWith(compareByDescending<FantasyPlayerAttribution> { it.fantasyImpactPoints }.thenBy { it.playerName })
            .toList()
    }
}

interface FantasyRecapAdapter {
    fun adapt(
        events: List<FantasyEventRecord>,
        status: FantasyDataStatus,
        sourceLabel: String,
        updatedLabel: String
    ): FantasyRecap
}

class PlayerLinkedFantasyRecapAdapter : FantasyRecapAdapter {
    override fun adapt(
        events: List<FantasyEventRecord>,
        status: FantasyDataStatus,
        sourceLabel: String,
        updatedLabel: String
    ): FantasyRecap = FantasyRecap(
        status = status,
        sourceLabel = sourceLabel,
        updatedLabel = updatedLabel,
        playerAttributions = FantasyPlayEventAttribution.summarize(events),
        plays = events.settledRecords().map { event ->
            FantasyPlayRecap(
                periodLabel = event.periodLabel,
                clockLabel = event.clockLabel,
                headline = event.headline,
                detail = event.detail,
                fantasyImpactLabel = event.fantasyImpactLabel,
                linkedPlayers = listOf(event.playerName),
                team = event.team,
                state = event.state,
                eventId = event.eventId,
                linkedPlayerIds = listOfNotNull(event.playerId),
                fantasyImpactPoints = event.fantasyImpactPoints
            )
        }
    )
}

interface FantasyDataSource {
    fun currentMatchup(): FantasyMatchup
    fun currentRecap(): FantasyRecap
    fun refreshRecap(): FantasyRecap
}

class FixtureFantasyDataSource : FantasyDataSource {
    private var recap = FantasyFixtures.currentRecap

    override fun currentMatchup(): FantasyMatchup = FantasyFixtures.currentMatchup
    override fun currentRecap(): FantasyRecap = recap
    override fun refreshRecap(): FantasyRecap {
        recap = recap.copy(updatedLabel = "Fixture refreshed · sample data")
        return recap
    }
}

class FallbackFantasyDataSource(
    private val primary: FantasyDataSource,
    private val fallback: FantasyDataSource
) : FantasyDataSource {
    private var fallbackActive = false

    override fun currentMatchup(): FantasyMatchup = if (fallbackActive) {
        fallback.currentMatchup()
    } else {
        try {
            primary.currentMatchup()
        } catch (_: Exception) {
            fallbackActive = true
            fallback.currentMatchup()
        }
    }

    override fun currentRecap(): FantasyRecap = if (fallbackActive) {
        fallback.currentRecap()
    } else {
        try {
            primary.currentRecap()
        } catch (_: Exception) {
            fallbackActive = true
            fallback.currentRecap()
        }
    }

    override fun refreshRecap(): FantasyRecap = try {
        val recap = primary.refreshRecap()
        fallbackActive = false
        recap
    } catch (_: Exception) {
        fallbackActive = true
        fallback.refreshRecap()
    }
}

object FantasyFixtures {
    val currentMatchup = FantasyMatchup(
        leagueName = "Sunday Room League",
        weekLabel = "Football  /  Week 14",
        status = FantasyDataStatus.SAMPLE,
        myTeam = FantasyTeam(
            name = "Saquon Dis",
            score = 96.42,
            projectedScore = 118.70,
            players = listOf(
                FantasyPlayer(
                    position = "QB",
                    name = "Joe Burrow",
                    matchup = "CIN vs PIT",
                    impactLabel = "+18.20",
                    playerId = "fixture-joe-burrow",
                    gameState = FantasyPlayerGameState(
                        gameId = "cin-pit",
                        nflTeam = "CIN",
                        status = FantasyGameStatus.LIVE,
                        currentPoints = 18.20,
                        projectedPoints = 24.60,
                        isOnScreen = true,
                        authorizedChannelId = "redzone",
                        authorizedChannelName = "RedZone"
                    )
                ),
                FantasyPlayer(
                    position = "WR",
                    name = "DeVonta Smith",
                    matchup = "PHI vs NYG",
                    impactLabel = "+14.80",
                    playerId = "fixture-devonta-smith",
                    gameState = FantasyPlayerGameState(
                        gameId = "phi-nyg",
                        nflTeam = "PHI",
                        status = FantasyGameStatus.LIVE,
                        currentPoints = 14.80,
                        projectedPoints = 19.40,
                        authorizedChannelId = "redzone",
                        authorizedChannelName = "RedZone"
                    )
                ),
                FantasyPlayer(
                    position = "TE",
                    name = "Brock Bowers",
                    matchup = "LV vs DEN",
                    impactLabel = "+12.40",
                    playerId = "fixture-brock-bowers",
                    gameState = FantasyPlayerGameState(
                        gameId = "lv-den",
                        nflTeam = "LV",
                        status = FantasyGameStatus.UPCOMING,
                        projectedPoints = 16.80
                    )
                )
            )
        ),
        opponent = FantasyTeam(
            name = "BirdsFlyHigh",
            score = 88.76,
            projectedScore = 111.30,
            players = listOf(
                FantasyPlayer(
                    position = "QB",
                    name = "Jalen Hurts",
                    matchup = "PHI vs NYG",
                    impactLabel = "+21.10",
                    playerId = "fixture-jalen-hurts",
                    gameState = FantasyPlayerGameState(
                        gameId = "phi-nyg",
                        nflTeam = "PHI",
                        status = FantasyGameStatus.LIVE,
                        currentPoints = 21.10,
                        projectedPoints = 27.20,
                        authorizedChannelId = "redzone",
                        authorizedChannelName = "RedZone"
                    )
                ),
                FantasyPlayer(
                    position = "RB",
                    name = "Saquon Barkley",
                    matchup = "PHI vs NYG",
                    impactLabel = "+17.40",
                    playerId = "fixture-saquon-barkley",
                    gameState = FantasyPlayerGameState(
                        gameId = "phi-nyg",
                        nflTeam = "PHI",
                        status = FantasyGameStatus.LIVE,
                        currentPoints = 17.40,
                        projectedPoints = 22.30,
                        authorizedChannelId = "redzone",
                        authorizedChannelName = "RedZone"
                    )
                ),
                FantasyPlayer(
                    position = "WR",
                    name = "A.J. Brown",
                    matchup = "PHI vs NYG",
                    impactLabel = "+11.20",
                    playerId = "fixture-aj-brown",
                    gameState = FantasyPlayerGameState(
                        gameId = "phi-nyg",
                        nflTeam = "PHI",
                        status = FantasyGameStatus.LIVE,
                        currentPoints = 11.20,
                        projectedPoints = 18.10,
                        authorizedChannelId = "redzone",
                        authorizedChannelName = "RedZone"
                    )
                )
            )
        )
    )

    private val recapAdapter = PlayerLinkedFantasyRecapAdapter()

    val currentRecap = recapAdapter.adapt(
        status = FantasyDataStatus.SAMPLE,
        sourceLabel = "Sample play feed · no league connection",
        updatedLabel = "Fixture update · 12:14 PM",
        events = listOf(
            FantasyEventRecord(
                eventId = "fixture-event-devonta-touchdown",
                playerId = "fixture-devonta-smith",
                periodLabel = "1st quarter",
                clockLabel = "08:42",
                headline = "DeVonta Smith catches an 18-yard touchdown",
                detail = "Philadelphia converts a red-zone target against New York.",
                playerName = "DeVonta Smith",
                team = FantasyRecapTeam.MY_TEAM,
                fantasyImpactLabel = "+8.80 sample points",
                state = FantasyPlayState.FINAL,
                fantasyImpactPoints = 8.80
            ),
            FantasyEventRecord(
                eventId = "fixture-event-saquon-run",
                playerId = "fixture-saquon-barkley",
                periodLabel = "2nd quarter",
                clockLabel = "02:11",
                headline = "Saquon Barkley breaks a 22-yard run",
                detail = "A chunk play moves the drive into scoring range.",
                playerName = "Saquon Barkley",
                team = FantasyRecapTeam.OPPONENT,
                fantasyImpactLabel = "+2.20 sample points",
                state = FantasyPlayState.FINAL,
                fantasyImpactPoints = 2.20
            ),
            FantasyEventRecord(
                eventId = "fixture-event-joe-interception",
                playerId = "fixture-joe-burrow",
                periodLabel = "3rd quarter",
                clockLabel = "11:36",
                headline = "Joe Burrow throws an interception",
                detail = "The turnover ends the drive and lowers the sample projection.",
                playerName = "Joe Burrow",
                team = FantasyRecapTeam.MY_TEAM,
                fantasyImpactLabel = "-2.00 sample points",
                state = FantasyPlayState.FINAL,
                fantasyImpactPoints = -2.00
            ),
            FantasyEventRecord(
                eventId = "fixture-event-jalen-scramble",
                playerId = "fixture-jalen-hurts",
                periodLabel = "4th quarter",
                clockLabel = "04:18",
                headline = "Jalen Hurts scrambles for 9 yards",
                detail = "A rushing conversion extends the Philadelphia possession.",
                playerName = "Jalen Hurts",
                team = FantasyRecapTeam.OPPONENT,
                fantasyImpactLabel = "+0.90 sample points",
                state = FantasyPlayState.ACTIVE,
                fantasyImpactPoints = 0.90
            )
        )
    )
}
