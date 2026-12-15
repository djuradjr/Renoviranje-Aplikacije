package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YearFiguresTest {

    @Test
    fun `without real data the guess is shown`() {
        for (real in listOf(null, 0)) {
            val f = YearFigures.of(guessHours = 5.0, realMinutesPerDay = real)
            assertFalse(f.measured)
            assertEquals(300, f.minutesPerDay)
            assertEquals(76, f.daysPerYear)
            assertEquals(5, f.everyNthDay)
            assertNull(f.verdict)
        }
    }

    @Test
    fun `real data replaces the guess`() {
        // 4 h 52 min a day: 292 × 365 / 1440 = 74.0 days; 24 / 4.87 = every 5th day.
        val f = YearFigures.of(guessHours = 5.0, realMinutesPerDay = 292)
        assertTrue(f.measured)
        assertEquals(292, f.minutesPerDay)
        assertEquals(300, f.guessMinutes)
        assertEquals(74, f.daysPerYear)
        assertEquals(5, f.everyNthDay)
    }

    @Test
    fun `the verdict compares real with the guess`() {
        assertEquals(RealVsGuess.Verdict.ABOUT, YearFigures.of(5.0, 292).verdict)
        assertEquals(RealVsGuess.Verdict.LESS, YearFigures.of(5.0, 180).verdict)
        assertEquals(RealVsGuess.Verdict.MORE, YearFigures.of(1.5, 300).verdict)
    }

    @Test
    fun `a few minutes a day is not one day in every 720`() {
        val f = YearFigures.of(3.0, 2)
        assertEquals(0, f.everyNthDay)
        assertEquals(1, YearFigures.of(3.0, 24 * 60).everyNthDay)
    }
}
