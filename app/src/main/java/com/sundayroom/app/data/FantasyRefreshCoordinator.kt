package com.sundayroom.app.data

/** Scheduling and ordering only. The caller owns transport, storage, authentication and lifecycle. */
class FantasyRefreshCoordinator(
    private val intervalMs: Long = 60_000L,
    private val maxBackoffMs: Long = 15 * 60_000L
) {
    init {
        require(intervalMs in 1_000L..3_600_000L)
        require(maxBackoffMs in intervalMs..3_600_000L)
    }

    class Ticket internal constructor(val generation: Long, val request: Long)
    enum class Outcome { SUCCESS, TEMPORARY_FAILURE, AUTH_REQUIRED }

    private var generation = 0L
    private var request = 0L
    private var active: Ticket? = null
    private var enabled = false
    private var failures = 0
    private var nextAt = 0L
    private var lastTime = 0L

    /** Call when a provider, selected league, or foreground lifecycle changes. */
    fun start(nowMs: Long) {
        require(nowMs >= 0)
        generation++
        active = null
        enabled = true
        failures = 0
        lastTime = nowMs
        nextAt = nowMs
    }

    fun stop() {
        generation++
        active = null
        enabled = false
    }

    fun begin(nowMs: Long): Ticket? {
        if (!enabled || active != null || nowMs < lastTime || nowMs < nextAt) return null
        lastTime = nowMs
        return Ticket(generation, ++request).also { active = it }
    }

    /** Returns false for stale/cancelled callbacks; callers must discard their results. */
    fun complete(ticket: Ticket, outcome: Outcome, nowMs: Long): Boolean {
        if (!enabled || active != ticket || ticket.generation != generation || nowMs < lastTime) return false
        active = null
        lastTime = nowMs
        when (outcome) {
            Outcome.AUTH_REQUIRED -> enabled = false
            Outcome.SUCCESS -> {
                failures = 0
                nextAt = safeAdd(nowMs, intervalMs)
            }
            Outcome.TEMPORARY_FAILURE -> {
                failures = (failures + 1).coerceAtMost(30)
                var delay = intervalMs
                repeat(failures.coerceAtMost(20)) { delay = if (delay > maxBackoffMs / 2) maxBackoffMs else delay * 2 }
                nextAt = safeAdd(nowMs, delay.coerceAtMost(maxBackoffMs))
            }
        }
        return true
    }

    private fun safeAdd(nowMs: Long, delayMs: Long): Long =
        if (Long.MAX_VALUE - nowMs < delayMs) Long.MAX_VALUE else nowMs + delayMs
}
