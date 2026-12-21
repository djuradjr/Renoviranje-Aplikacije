package com.example.stayfree.domain.block

import com.example.stayfree.domain.block.HostSettle.MAX_MS
import com.example.stayfree.domain.block.HostSettle.QUIET_MS
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostSettleTest {

    @Test
    fun staysWhileOurScreenIsNotInFront() {
        assertFalse(HostSettle.mayLift(now = MAX_MS - 1, coveredAt = 0, lastHostScreenAt = 0, ownScreenSince = null))
    }

    @Test
    fun liftsOnceTheAppIsQuietUnderOurScreen() {
        assertFalse(HostSettle.mayLift(200 + QUIET_MS - 1, 0, 0, 200))
        assertTrue(HostSettle.mayLift(200 + QUIET_MS, 0, 0, 200))
    }

    @Test
    fun aNewScreenOfTheAppRestartsTheWait() {
        assertFalse(HostSettle.mayLift(200 + QUIET_MS, 0, 800, 200))
        assertTrue(HostSettle.mayLift(800 + QUIET_MS, 0, 800, 200))
    }

    @Test
    fun neverOutlivesTheLimit() {
        assertTrue(HostSettle.mayLift(MAX_MS, 0, MAX_MS - 1, null))
    }
}
