package com.sundayroom.app.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** Alert preferences apply only to transient score updates, not the scorecard. */
enum class FantasyScoreAlertMode(val key: String, val label: String) {
    FANTASY_ONLY("fantasy_only", "Game Day & Island"),
    ALL_BROADCASTS("all_broadcasts", "Include Cinema"),
    OFF("off", "Off");

    fun allows(viewingFantasy: Boolean, cinema: Boolean): Boolean =
        this != OFF && (viewingFantasy || (cinema && this == ALL_BROADCASTS))

    companion object {
        fun decode(value: String?): FantasyScoreAlertMode =
            entries.firstOrNull { it.key == value } ?: FANTASY_ONLY
    }
}

/** Observed total-score changes, not events, player attributions, or a live feed. */
class FantasyScoreChange private constructor(val mine: Double, val opponent: Double) {
    val marginChange: Double get() = rounded(mine - opponent)

    fun signed(points: Double): String = if (points == 0.0) "0.00" else String.format(Locale.US, "%+.2f", points)

    fun marginLabel(): String = when {
        marginChange > 0 -> "Your margin improved by ${signed(marginChange)}"
        marginChange < 0 -> "Your margin changed by ${signed(marginChange)}"
        else -> "Score gap unchanged"
    }

    companion object {
        private fun rounded(value: Double): Double =
            BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

        fun between(beforeMine: Double, afterMine: Double, beforeOpponent: Double, afterOpponent: Double): FantasyScoreChange? {
            if (listOf(beforeMine, afterMine, beforeOpponent, afterOpponent).any { !it.isFinite() }) return null
            val rawMine = rounded(afterMine) - rounded(beforeMine)
            val rawOpponent = rounded(afterOpponent) - rounded(beforeOpponent)
            if (!rawMine.isFinite() || !rawOpponent.isFinite() || !(rawMine - rawOpponent).isFinite()) return null
            val mine = rounded(rawMine)
            val opponent = rounded(rawOpponent)
            if (mine == 0.0 && opponent == 0.0) return null
            return FantasyScoreChange(mine, opponent)
        }
    }
}
