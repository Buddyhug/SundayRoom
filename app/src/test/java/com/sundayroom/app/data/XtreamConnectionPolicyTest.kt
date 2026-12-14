package com.sundayroom.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamConnectionPolicyTest {
    @Test
    fun parsesProviderConnectionCounts() {
        val status = XtreamParser.parseConnectionStatus(
            """{"user_info":{"active_cons":"2","max_connections":"2"}}"""
        )

        assertEquals(2, status.activeConnections)
        assertEquals(2, status.maxConnections)
        assertTrue(status.atCapacity)
    }

    @Test
    fun allowsUnknownOrUnlimitedCapacity() {
        assertFalse(XtreamConnectionStatus.UNKNOWN.atCapacity)
        assertEquals(
            XtreamConnectionDecision.ALLOW,
            XtreamConnectionPolicy.decide(XtreamConnectionStatus.UNKNOWN, false, false)
        )
        assertEquals(
            XtreamConnectionDecision.ALLOW,
            XtreamConnectionPolicy.decide(XtreamConnectionStatus(3, 0), false, false)
        )
    }

    @Test
    fun sameStreamDoesNotNeedAnotherConnection() {
        val status = XtreamConnectionStatus(1, 1)

        assertEquals(
            XtreamConnectionDecision.ALLOW,
            XtreamConnectionPolicy.decide(status, sameStream = true, currentAppOwnsStream = true)
        )
    }

    @Test
    fun asksBeforeInterruptingTheAppsOnlyKnownConnection() {
        val status = XtreamConnectionStatus(1, 1)

        assertEquals(
            XtreamConnectionDecision.ASK_TO_INTERRUPT,
            XtreamConnectionPolicy.decide(status, sameStream = false, currentAppOwnsStream = true)
        )
    }

    @Test
    fun skipsWhenProviderIsFullAndNoCurrentAppStreamCanBeInterrupted() {
        val status = XtreamConnectionStatus(2, 2)

        assertEquals(
            XtreamConnectionDecision.SKIP_BUSY,
            XtreamConnectionPolicy.decide(status, sameStream = false, currentAppOwnsStream = false)
        )
    }
}
