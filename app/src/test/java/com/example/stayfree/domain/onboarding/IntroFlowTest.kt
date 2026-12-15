package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntroFlowTest {

    private val yes = IntroAnswers(triedBefore = true)
    private val no = IntroAnswers(triedBefore = false)

    @Test
    fun `yes asks why before the hours`() {
        assertEquals(IntroScreen.REASON, IntroFlow.next(IntroScreen.ATTEMPT, yes))
        assertEquals(
            IntroScreen.HOURS,
            IntroFlow.next(IntroScreen.REASON, yes.copy(reason = QuitReason.HABIT_STRONGER))
        )
    }

    @Test
    fun `no skips the reasons`() {
        assertEquals(IntroScreen.HOURS, IntroFlow.next(IntroScreen.ATTEMPT, no))
    }

    @Test
    fun `the hours lead to your year, which ends the intro for now`() {
        assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.HOURS, no))
        assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.HOURS, yes))
        assertEquals(IntroScreen.DONE, IntroFlow.next(IntroScreen.YEAR, yes))
        assertEquals(IntroScreen.HOURS, IntroFlow.previous(IntroScreen.YEAR, no))
    }

    @Test
    fun `back from the hours returns to the reasons after yes, to screen 1 after no`() {
        assertEquals(IntroScreen.REASON, IntroFlow.previous(IntroScreen.HOURS, yes))
        assertEquals(IntroScreen.ATTEMPT, IntroFlow.previous(IntroScreen.HOURS, no))
    }

    @Test
    fun `back from the reasons returns to screen 1, and screen 1 has no back`() {
        assertEquals(IntroScreen.ATTEMPT, IntroFlow.previous(IntroScreen.REASON, yes))
        assertNull(IntroFlow.previous(IntroScreen.ATTEMPT, yes))
    }

    @Test
    fun `previous undoes next on every path`() {
        for (answers in listOf(yes, no)) {
            var screen = IntroScreen.ATTEMPT
            while (screen != IntroScreen.DONE) {
                val next = IntroFlow.next(screen, answers)
                if (next != IntroScreen.DONE) assertEquals(screen, IntroFlow.previous(next, answers))
                screen = next
            }
        }
    }
}
