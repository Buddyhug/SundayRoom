package com.sundayroom.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

interface FantasyPlayEventTransport {
    /** Returns a provider response containing explicit play events only. */
    fun get(): String
}

enum class FantasyEventAuthHeader(val headerName: String, val prefix: String) {
    BEARER("Authorization", "Bearer "),
    API_KEY("X-API-Key", "")
}

class FantasyEventTransportException(
    message: String,
    val retryable: Boolean = false,
    cause: Throwable? = null
) : RuntimeException(message, cause)

/** Runtime-only transport for an approved provider's normalized event endpoint. */
class HttpFantasyPlayEventTransport(
    endpoint: URL,
    accessToken: CharArray,
    private val authHeader: FantasyEventAuthHeader = FantasyEventAuthHeader.BEARER,
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val connectionFactory: (URL) -> HttpURLConnection = { url ->
        url.openConnection() as HttpURLConnection
    }
) : FantasyPlayEventTransport {
    private val endpoint = validateEndpoint(endpoint)
    private var privateToken = accessToken.copyOf()
    private var cleared = false

    init {
        requireToken(privateToken)
        require(connectTimeoutMs > 0) { "connectTimeoutMs must be positive" }
        require(readTimeoutMs > 0) { "readTimeoutMs must be positive" }
    }

    @Synchronized
    override fun get(): String {
        check(!cleared) { "fantasy event authorization is unavailable" }
        val token = privateToken.copyOf()
        val connection = try {
            connectionFactory(endpoint).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SundayRoom/0.1")
                setRequestProperty(authHeader.headerName, authHeader.prefix + String(token))
            }
        } catch (error: IOException) {
            throw FantasyEventTransportException("fantasy event provider is unavailable", true, error)
        } finally {
            token.fill('\u0000')
        }

        return try {
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw FantasyEventTransportException(
                    "fantasy event provider request failed",
                    statusCode == 408 || statusCode == 429 || statusCode >= 500
                )
            }
            connection.inputStream.use { input -> readBounded(input) }
        } catch (error: FantasyEventTransportException) {
            throw error
        } catch (error: IOException) {
            throw FantasyEventTransportException("fantasy event provider request failed", true, error)
        } finally {
            connection.disconnect()
        }
    }

    @Synchronized
    fun clear() {
        if (!cleared) {
            cleared = true
            privateToken.fill('\u0000')
        }
    }

    override fun toString(): String = "HttpFantasyPlayEventTransport(redacted=true)"

    private fun readBounded(input: java.io.InputStream): String {
        val buffer = ByteArray(16 * 1024)
        val output = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_RESPONSE_BYTES) {
                throw FantasyEventTransportException("fantasy event response was too large")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 3_000
        const val DEFAULT_READ_TIMEOUT_MS = 8_000
        const val MAX_RESPONSE_BYTES = 256 * 1024

        fun validateEndpoint(value: URL): URL {
            require(value.protocol.lowercase() == "https") { "fantasy event endpoint must use HTTPS" }
            require(value.userInfo == null && value.query == null && value.ref == null) {
                "fantasy event endpoint must not contain credentials or query data"
            }
            return value
        }

        fun requireToken(value: CharArray) {
            require(value.isNotEmpty() && value.size <= 512) { "fantasy event authorization must be bounded" }
            require(value.none(Char::isWhitespace) && value.all { it.code in 0..127 }) {
                "fantasy event authorization must be ASCII without whitespace"
            }
        }
    }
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
