package com.example.stayfree.domain.cleanfeed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptyFeedWatchTest {

    private val grace = EmptyFeedWatch.GRACE_MS

    @Test
    fun `an empty feed is reported only after the grace period`() {
        val w = EmptyFeedWatch()
        assertFalse(w.update(true, 0, 1_000L))
        assertFalse(w.update(true, 0, 1_000L + grace - 1))
        assertTrue(w.update(true, 0, 1_000L + grace))
    }

    @Test
    fun `a post showing up clears it at once and restarts the wait`() {
        val w = EmptyFeedWatch()
        w.update(true, 0, 1_000L)
        assertTrue(w.update(true, 0, 1_000L + grace))
        assertFalse(w.update(true, 3, 1_000L + grace + 1))
        assertFalse(w.update(true, 0, 1_000L + grace + 2))
        assertTrue(w.update(true, 0, 1_000L + 2 * grace + 2))
    }

    @Test
    fun `nothing is reported off the watched feed or while the script cannot tell`() {
        val w = EmptyFeedWatch()
        w.update(true, 0, 1_000L)
        assertFalse(w.update(false, 0, 1_000L + grace))
        // Leaving the feed restarts the wait.
        assertFalse(w.update(true, 0, 1_000L + grace + 1))
        assertFalse(w.update(true, -1, 1_000L + 3 * grace))
        assertFalse(w.update(true, 0, 1_000L + 3 * grace + 1))
    }

    @Test
    fun `a reload restarts the wait`() {
        val w = EmptyFeedWatch()
        w.update(true, 0, 1_000L)
        w.reset()
        assertFalse(w.update(true, 0, 1_000L + grace))
        assertTrue(w.update(true, 0, 1_000L + 2 * grace))
    }
}
