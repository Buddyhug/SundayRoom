package com.sundayroom.app.data

import org.json.JSONArray

/** Offline palettes. The colors are opaque ARGB values, independent of the video renderer. */
data class RoomTheme(
    val id: String,
    val name: String,
    val division: String,
    val primary: Int,
    val secondary: Int,
    val accent: Int,
    val background: Int,
    val surface: Int,
    val raised: Int
)

class RoomThemes private constructor(val entries: List<RoomTheme>) {
    private val byId = entries.associateBy { it.id }

    init {
        require(byId.size == entries.size && "classic" in byId)
    }

    fun resolve(saved: String?): RoomTheme {
        // The original Android theme preference was a Boolean serialized as text.
        val id = when (val value = saved?.trim()) {
            null, "false" -> "classic"
            "true" -> "league"
            else -> value
        }
        return byId[id] ?: byId.getValue("classic")
    }

    companion object {
        private val rgb = Regex("#[0-9a-fA-F]{6}")

        fun decode(json: String): RoomThemes {
            val rows = JSONArray(json)
            return RoomThemes(List(rows.length()) { index ->
                val item = rows.getJSONObject(index)
                fun color(key: String): Int {
                    val hex = item.getString(key)
                    require(rgb.matches(hex))
                    return 0xff000000.toInt() or hex.drop(1).toInt(16)
                }
                RoomTheme(
                    item.getString("id"), item.getString("name"), item.getString("division"),
                    color("primary"), color("secondary"), color("accent"),
                    color("background"), color("surface"), color("raised")
                )
            })
        }
    }
}
