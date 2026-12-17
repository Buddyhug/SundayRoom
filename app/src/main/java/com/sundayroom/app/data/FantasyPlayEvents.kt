package com.sundayroom.app.data

import org.json.JSONObject

interface FantasyPlayEventTransport {
    /** Returns a provider response containing explicit play events only. */
    fun get(): String
}

class NormalizedFantasyPlayEventParser(
    private val maxEvents: Int = DEFAULT_MAX_EVENTS
) {
    init {
        require(maxEvents in 1..MAX_ALLOWED_EVENTS) { "maxEvents is out of range" }
    }

    /**
     * Parses a normalized provider response without deriving events from
     * matchup totals. Only players already present on the selected matchup
     * can enter the recap.
     */
    fun parse(
        response: String,
        eligiblePlayers: Map<String, FantasyRecapTeam>
    ): List<FantasyEventRecord> {
        require(eligiblePlayers.isNotEmpty()) { "eligiblePlayers must not be empty" }
        val events = JSONObject(response).optJSONArray("events") ?: return emptyList()
        val seenIds = mutableSetOf<String>()
        return (0 until minOf(events.length(), maxEvents))
            .mapNotNull { index -> parseEvent(events.optJSONObject(index), eligiblePlayers, seenIds) }
    }

    private fun parseEvent(
        item: JSONObject?,
        eligiblePlayers: Map<String, FantasyRecapTeam>,
        seenIds: MutableSet<String>
    ): FantasyEventRecord? {
        val event = item ?: return null
        val eventId = event.optString("event_id").trim().takeIf { it.isSafeIdentifier() } ?: return null
        if (!seenIds.add(eventId)) return null
        val playerId = event.optString("player_id").trim().takeIf { it.isSafeIdentifier() } ?: return null
        val team = eligiblePlayers[playerId] ?: return null
        val playerName = event.optString("player_name").trim().takeIf { it.isSafeText() } ?: return null
        val points = event.optDouble("fantasy_points", Double.NaN)
            .takeIf { it.isFinite() && it in MIN_POINTS..MAX_POINTS } ?: return null
        val state = when (event.optString("state").trim().uppercase()) {
            "ACTIVE" -> FantasyPlayState.ACTIVE
            "FINAL" -> FantasyPlayState.FINAL
            else -> return null
        }
        val period = event.optString("period").trim().takeIf { it.isSafeText() } ?: return null
        val clock = event.optString("clock").trim().takeIf { it.isSafeText() } ?: return null
        val headline = event.optString("headline").trim().takeIf { it.isSafeText() } ?: return null
        val detail = event.optString("detail").trim().takeIf { it.isSafeText() } ?: return null
        return FantasyEventRecord(
            eventId = eventId,
            playerId = playerId,
            periodLabel = period,
            clockLabel = clock,
            headline = headline,
            detail = detail,
            playerName = playerName,
            team = team,
            fantasyImpactLabel = "${if (points >= 0) "+" else ""}${"%.2f".format(points)} provider points",
            state = state,
            fantasyImpactPoints = points
        )
    }

    private fun String.isSafeIdentifier(): Boolean =
        length in 1..MAX_IDENTIFIER_LENGTH && matches(SAFE_IDENTIFIER)

    private fun String.isSafeText(): Boolean =
        length in 1..MAX_TEXT_LENGTH && !contains('\r') && !contains('\n')

    private companion object {
        const val DEFAULT_MAX_EVENTS = 100
        const val MAX_ALLOWED_EVENTS = 500
        const val MAX_IDENTIFIER_LENGTH = 160
        const val MAX_TEXT_LENGTH = 256
        const val MIN_POINTS = -100.0
        const val MAX_POINTS = 100.0
        val SAFE_IDENTIFIER = Regex("[A-Za-z0-9._:-]+")
    }
}

class NormalizedFantasyPlayEventDataSource(
    private val matchup: FantasyMatchup,
    private val transport: FantasyPlayEventTransport,
    private val sourceLabel: String,
    private val updatedLabel: () -> String
) : FantasyDataSource {
    private val parser = NormalizedFantasyPlayEventParser()
    private var recap: FantasyRecap = loadRecap()

    override fun currentMatchup(): FantasyMatchup = matchup

    override fun currentRecap(): FantasyRecap = recap

    override fun refreshRecap(): FantasyRecap {
        recap = loadRecap()
        return recap
    }

    private fun loadRecap(): FantasyRecap {
        val eligiblePlayers = buildMap {
            matchup.myTeam.players.mapNotNull { it.playerId }.forEach { put(it, FantasyRecapTeam.MY_TEAM) }
            matchup.opponent.players.mapNotNull { it.playerId }.forEach { put(it, FantasyRecapTeam.OPPONENT) }
        }
        val events = parser.parse(transport.get(), eligiblePlayers)
        return PlayerLinkedFantasyRecapAdapter().adapt(
            events = events,
            status = FantasyDataStatus.CONNECTED,
            sourceLabel = sourceLabel,
            updatedLabel = updatedLabel()
        )
    }
}
