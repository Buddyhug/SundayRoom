package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test

class CommissionerTest {
    @Test fun preservesPageOrderAndSharedAwards() {
        val pages = Commissioner.parse("""{"pages":[{"title":"Week 4","lines":["Tie · A & B"]},{"title":"Table","lines":["1. B"]}]}""")
        assertEquals("Tie · A & B", pages.first().lines.single())
        assertEquals("Table", pages.last().title)
    }

    @Test fun invalidImportsCannotReplaceTheBoard() {
        for (bad in listOf("{}", """{"pages":[]}""", """{"pages":[{"title":"","lines":[]}]}""", "x".repeat(Commissioner.LIMIT + 1))) {
            assertTrue(runCatching { Commissioner.parse(bad) }.isFailure)
        }
    }
}
