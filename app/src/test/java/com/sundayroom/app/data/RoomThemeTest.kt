package com.sundayroom.app.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomThemeTest {
    private val themes = RoomThemes.decode(File("src/main/assets/room-themes.json").readText())

    @Test
    fun legacySelectionsAndUnknownValuesHaveSafeDefaults() {
        listOf(null, "false", "unknown", "classic").forEach { id ->
            assertEquals("classic", themes.resolve(id).id)
        }
        assertEquals("league", themes.resolve("true").id)
        assertEquals("Doo Doo & Chuckles", themes.resolve("league").name)
    }

    @Test
    fun allEightDivisionsResolveDistinctThemesById() {
        val clubs = themes.entries.filterNot { it.division == "SundayRoom" }
        assertEquals(32, clubs.size)
        assertEquals(32, clubs.map { it.primary to it.secondary }.distinct().size)
        val groups = clubs.groupBy { it.division }
        assertEquals(8, groups.size)
        groups.values.forEach { assertEquals(4, it.size) }
        clubs.forEach { assertEquals(it, themes.resolve(it.id)) }
        assertEquals(0xff87bdff.toInt(), themes.resolve("NYG").accent)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidColorRejected() {
        RoomThemes.decode(File("src/main/assets/room-themes.json").readText().replace("#87BDFF", "#red"))
    }
}
