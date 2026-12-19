package com.sundayroom.app.data

import org.junit.Assert.*
import org.junit.Test

class FantasyRefreshCoordinatorTest {
    @Test fun enforcesOneRequestAndRefreshInterval() {
        val c = FantasyRefreshCoordinator(1000, 8000)
        assertNull(c.begin(0))
        c.start(100)
        val first = c.begin(100)!!
        assertNull(c.begin(1000))
        assertTrue(c.complete(first, FantasyRefreshCoordinator.Outcome.SUCCESS, 200))
        assertFalse(c.complete(first, FantasyRefreshCoordinator.Outcome.SUCCESS, 201))
        assertNull(c.begin(1199))
        assertNotNull(c.begin(1200))
    }

    @Test fun oldRequestsCannotOverwriteNewProviderOrStoppedSession() {
        val c = FantasyRefreshCoordinator(1000, 8000)
        c.start(0)
        val old = c.begin(0)!!
        c.start(1)
        val current = c.begin(1)!!
        assertFalse(c.complete(old, FantasyRefreshCoordinator.Outcome.SUCCESS, 2))
        assertTrue(c.complete(current, FantasyRefreshCoordinator.Outcome.SUCCESS, 2))
        val later = c.begin(1002)!!
        c.stop()
        assertFalse(c.complete(later, FantasyRefreshCoordinator.Outcome.SUCCESS, 1003))
        assertNull(c.begin(10000))
    }

    @Test fun retriesBackOffResetAfterSuccessAndStopOnAuthFailure() {
        val c = FantasyRefreshCoordinator(1000, 4000)
        c.start(0)
        assertTrue(c.complete(c.begin(0)!!, FantasyRefreshCoordinator.Outcome.TEMPORARY_FAILURE, 0))
        assertNull(c.begin(1999))
        assertTrue(c.complete(c.begin(2000)!!, FantasyRefreshCoordinator.Outcome.TEMPORARY_FAILURE, 2000))
        assertNull(c.begin(5999))
        assertTrue(c.complete(c.begin(6000)!!, FantasyRefreshCoordinator.Outcome.SUCCESS, 6000))
        assertNull(c.begin(6999))
        assertTrue(c.complete(c.begin(7000)!!, FantasyRefreshCoordinator.Outcome.AUTH_REQUIRED, 7000))
        assertNull(c.begin(50000))
        c.start(50000)
        assertNotNull(c.begin(50000))
    }

    @Test fun rejectsClockReversalAndSafelySaturatesTime() {
        val c = FantasyRefreshCoordinator(1000, 4000)
        c.start(100)
        assertNull(c.begin(99))
        val ticket = c.begin(100)!!
        assertFalse(c.complete(ticket, FantasyRefreshCoordinator.Outcome.SUCCESS, 99))
        assertTrue(c.complete(ticket, FantasyRefreshCoordinator.Outcome.SUCCESS, Long.MAX_VALUE - 500))
        assertNull(c.begin(Long.MAX_VALUE - 1))
        assertNotNull(c.begin(Long.MAX_VALUE))
    }
}
