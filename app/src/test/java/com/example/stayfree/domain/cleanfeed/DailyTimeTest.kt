package com.example.stayfree.domain.cleanfeed

import com.example.stayfree.domain.cleanfeed.ScrollBudget.Day
import com.example.stayfree.domain.cleanfeed.ScrollBudget.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Daily time limit: feed time adds up per day; when spent, the feed is messages only. */
class DailyTimeTest {

    private val t0 = 1_000_000_000L
    private val min = 60_000L
    private val rules = Rules(dailyMinutes = 20)
    private val today = Day("2026-12-03", t0 + 12 * 60 * min)
    private val tomorrow = Day("2026-12-04", t0 + 36 * 60 * min)
    private val start = ScrollSession(day = today.key)

    @Test fun `no daily limit means no timer and never spent`() {
        val s = ScrollBudget.addTime(start, 5_000L, Rules(), today, t0)
        assertEquals(0L, s.usedMs)
        assertNull(ScrollBudget.timeLeftMs(s, Rules()))
        assertFalse(ScrollBudget.timeSpent(s, Rules()))
    }

    @Test fun `time adds up and counts down`() {
        var s = start
        repeat(3) { s = ScrollBudget.addTime(s, 5_000L, rules, today, t0) }
        assertEquals(15_000L, s.usedMs)
        assertEquals(20 * min - 15_000L, ScrollBudget.timeLeftMs(s, rules))
        assertFalse(ScrollBudget.timeSpent(s, rules))
    }

    @Test fun `one tick never counts more than the cap`() {
        val s = ScrollBudget.addTime(start, 10 * min, rules, today, t0)
        assertEquals(ScrollBudget.MAX_TICK_MS, s.usedMs)
    }

    @Test fun `reaching the limit spends the day`() {
        val s = ScrollBudget.addTime(start.copy(usedMs = 20 * min - 2_000L), 5_000L, rules, today, t0)
        assertEquals(20 * min, s.usedMs)
        assertEquals(0L, ScrollBudget.timeLeftMs(s, rules))
        assertTrue(ScrollBudget.timeSpent(s, rules))
    }

    @Test fun `a new day starts the time over`() {
        val spent = start.copy(usedMs = 20 * min)
        val s = ScrollBudget.current(spent, rules, tomorrow, t0 + 24 * 60 * min)
        assertEquals(0L, s.usedMs)
        assertFalse(ScrollBudget.timeSpent(s, rules))
    }

    @Test fun `a raised limit opens the feed again`() {
        val spent = start.copy(usedMs = 20 * min)
        assertFalse(ScrollBudget.timeSpent(spent, Rules(dailyMinutes = 30)))
        assertFalse(ScrollBudget.timeSpent(spent, Rules(dailyMinutes = 0)))
    }

    @Test fun `a new session keeps the day's time`() {
        // The pause ends and a fresh session starts: the time spent today stays.
        val r = Rules(limit = 20, pauseMinutes = 30, dailyMinutes = 20)
        val s = ScrollSession(posts = 20, lockedUntil = t0 - 1, day = today.key, sessionsToday = 1, usedMs = 7 * min)
        val c = ScrollBudget.current(s, r, today, t0)
        assertEquals(0, c.posts)
        assertEquals(7 * min, c.usedMs)
    }
}
