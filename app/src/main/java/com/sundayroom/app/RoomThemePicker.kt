package com.sundayroom.app

import android.app.AlertDialog
import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import com.sundayroom.app.data.RoomTheme
import com.sundayroom.app.data.RoomThemes

/** Two short remote-friendly lists. Browsing or dismissing either list never saves a theme. */
internal fun showRoomThemePicker(
    context: Context,
    catalog: RoomThemes,
    active: RoomTheme,
    applyTheme: (RoomTheme) -> Unit
) {
    val groups = catalog.entries.groupBy { it.division }
    val divisions = groups.keys.toList()
    val titles = divisions.map {
        val name = if (it == "SundayRoom") "Classic & league" else it
        if (it == active.division) "✓  $name" else name
    }.toTypedArray()
    AlertDialog.Builder(context)
        .setTitle("Team themes")
        .setItems(titles) { _, group ->
            val division = divisions[group]
            val rooms = groups.getValue(division)
            val items: Array<CharSequence> = rooms.map { room ->
                SpannableString("● ● ●    ${room.name}").apply {
                    listOf(room.primary, room.secondary, room.accent).forEachIndexed { i, color ->
                        setSpan(ForegroundColorSpan(color), 2 * i, 2 * i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }.toTypedArray()
            var index = rooms.indexOf(active).coerceAtLeast(0)
            AlertDialog.Builder(context)
                .setTitle(division)
                .setSingleChoiceItems(items, index) { _, position -> index = position }
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply theme") { _, _ -> applyTheme(rooms[index]) }
                .show()
        }
        .setNegativeButton("Cancel", null)
        .show()
}
