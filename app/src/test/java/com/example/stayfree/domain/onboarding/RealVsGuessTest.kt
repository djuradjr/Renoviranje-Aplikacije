package com.example.stayfree.domain.onboarding

import com.example.stayfree.domain.onboarding.RealVsGuess.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

class RealVsGuessTest {

    @Test
    fun `more, less and about right`() {
        assertEquals(Verdict.MORE, RealVsGuess.verdict(guessMinutes = 180, realMinutes = 292))
        assertEquals(Verdict.LESS, RealVsGuess.verdict(guessMinutes = 300, realMinutes = 200))
        assertEquals(Verdict.ABOUT, RealVsGuess.verdict(guessMinutes = 180, realMinutes = 195))
        assertEquals(Verdict.ABOUT, RealVsGuess.verdict(guessMinutes = 180, realMinutes = 160))
    }

    @Test
    fun `the edge of about right`() {
        assertEquals(Verdict.ABOUT, RealVsGuess.verdict(180, 200))
        assertEquals(Verdict.MORE, RealVsGuess.verdict(180, 201))
        assertEquals(Verdict.LESS, RealVsGuess.verdict(180, 159))
    }

    @Test
    fun `gap rounds to five minutes`() {
        assertEquals(110, RealVsGuess.gapMinutes(180, 292))
        assertEquals(100, RealVsGuess.gapMinutes(300, 200))
        assertEquals(25, RealVsGuess.gapMinutes(180, 203))
    }
}
