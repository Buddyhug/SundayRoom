package com.sundayroom.app.data

/** Local presentation only; no player, connection, or provider actions. */
enum class IslandCorner(val key: String, val label: String) {
    TOP_RIGHT("top_right", "Top right"),
    TOP_LEFT("top_left", "Top left"),
    BOTTOM_RIGHT("bottom_right", "Bottom right"),
    BOTTOM_LEFT("bottom_left", "Bottom left")
}

enum class IslandSize(val key: String, val label: String) {
    COMPACT("compact", "Compact"),
    EXPANDED("expanded", "Expanded");

    fun toggle(): IslandSize = if (this == COMPACT) EXPANDED else COMPACT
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
