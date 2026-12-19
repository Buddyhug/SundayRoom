package com.sundayroom.app.data

/** Local presentation only; no player, connection, or provider actions. */
enum class IslandCorner(val key: String, val label: String) {
    TOP_RIGHT("top_right", "Top right"),
    TOP_LEFT("top_left", "Top left"),
    BOTTOM_RIGHT("bottom_right", "Bottom right"),
    BOTTOM_LEFT("bottom_left", "Bottom left")
}

enum class IslandSize(val key: String, val label: String) {
    MINI("mini", "Mini · scores only"),
    COMPACT("compact", "Compact"),
    EXPANDED("expanded", "Expanded")

}

data class FantasyIslandSettings(
    val corner: IslandCorner = IslandCorner.TOP_RIGHT,
    val size: IslandSize = IslandSize.COMPACT
) {
    fun encode(): String = "${corner.key}:${size.key}"

    companion object {
        fun decode(value: String?): FantasyIslandSettings {
            val fields = value.orEmpty().split(":")
            return FantasyIslandSettings(
                IslandCorner.entries.firstOrNull { it.key == fields.getOrNull(0) } ?: IslandCorner.TOP_RIGHT,
                IslandSize.entries.firstOrNull { it.key == fields.getOrNull(1) } ?: IslandSize.COMPACT
            )
        }
    }
}

/** Short labels for the smallest score-only overlay. Full names stay in accessibility text. */
object MiniIslandLabels {
    fun forTeams(mine: String, opponent: String): Pair<String, String> {
        fun short(name: String): String = name.filter { it.isLetterOrDigit() }
            .uppercase(java.util.Locale.ROOT).take(3)
        val a = short(mine)
        val b = short(opponent)
        return if (a.isEmpty() || b.isEmpty() || a == b) "YOU" to "OPP" else a to b
    }

    fun source(status: FantasyDataStatus): String = when (status) {
        FantasyDataStatus.SAMPLE -> "Sample data"
        FantasyDataStatus.CONNECTED -> "Connected totals"
        FantasyDataStatus.STALE -> "Stale data"
        FantasyDataStatus.IMPORTED -> "Yahoo · not live"
    }
}
