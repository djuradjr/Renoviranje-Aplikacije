package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class IntroFlowTest {

    private val yes = IntroAnswers(triedBefore = true)
    private val no = IntroAnswers(triedBefore = false)
    private val noAccess = IntroFacts(usageGranted = false)
    private val access = IntroFacts(usageGranted = true)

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
    fun `usage access is asked right after the guess, only when missing`() {
        assertEquals(IntroScreen.USAGE, IntroFlow.next(IntroScreen.HOURS, no, noAccess))
        assertEquals(IntroScreen.USAGE, IntroFlow.next(IntroScreen.HOURS, yes, noAccess))
        assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.HOURS, no, access))
        assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.HOURS, yes, access))
    }

    @Test
    fun `usage access always leads to your year`() {
        // Granted, skipped or refused: "Your year" shows the real time or the guess.
        for (facts in listOf(noAccess, access)) {
            assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.USAGE, yes, facts))
        }
    }

    @Test
    fun `your year leads straight to it's not you`() {
        assertEquals(IntroScreen.NOT_YOU, IntroFlow.next(IntroScreen.YEAR, no, access))
        assertEquals(IntroScreen.NOT_YOU, IntroFlow.next(IntroScreen.YEAR, no, noAccess))
    }

    @Test
    fun `every path passes it's not you`() {
        for (answers in listOf(yes, no)) for (facts in listOf(noAccess, access)) {
            val path = generateSequence(IntroScreen.ATTEMPT) { s ->
                if (s == IntroScreen.DONE) null else IntroFlow.next(s, answers, facts)
            }.toList()
            check(IntroScreen.NOT_YOU in path) { "no NOT_YOU for $answers $facts" }
        }
    }

    @Test
    fun `the goal comes after it's not you and leads to the clean-feed demo`() {
        assertEquals(IntroScreen.GOAL, IntroFlow.next(IntroScreen.NOT_YOU, yes, access))
        assertEquals(IntroScreen.CLEAN_DEMO, IntroFlow.next(IntroScreen.GOAL, yes, access))
        assertEquals(IntroScreen.PAYWALL, IntroFlow.next(IntroScreen.CLEAN_DEMO, yes, access))
        assertEquals(IntroScreen.ACCESSIBILITY, IntroFlow.next(IntroScreen.PAYWALL, yes, access))
        assertEquals(IntroScreen.READY, IntroFlow.next(IntroScreen.ACCESSIBILITY, yes, access))
        assertEquals(IntroScreen.DONE, IntroFlow.next(IntroScreen.READY, yes, access))
    }

    @Test
    fun `premium skips the paywall`() {
        assertEquals(IntroScreen.ACCESSIBILITY, IntroFlow.next(IntroScreen.CLEAN_DEMO, no, IntroFacts(premium = true)))
        assertEquals(IntroScreen.PAYWALL, IntroFlow.next(IntroScreen.CLEAN_DEMO, no, IntroFacts(premium = false)))
    }

    @Test
    fun `accessibility already on skips its screen`() {
        val on = IntroFacts(accessibilityOn = true)
        assertEquals(IntroScreen.READY, IntroFlow.next(IntroScreen.PAYWALL, no, on))
        assertEquals(IntroScreen.READY, IntroFlow.next(IntroScreen.CLEAN_DEMO, no, on.copy(premium = true)))
        assertEquals(IntroScreen.ACCESSIBILITY, IntroFlow.next(IntroScreen.PAYWALL, no, IntroFacts()))
    }

    private val answered = IntroAnswers(true, QuitReason.HABIT_STRONGER, PhoneHoursEstimate.FROM_4_TO_6, IntroGoal.MORE_SLEEP)

    @Test
    fun `a first start opens on the first question`() {
        assertEquals(listOf(IntroScreen.ATTEMPT), IntroFlow.resumePath(null, IntroAnswers(), access))
    }

    @Test
    fun `a closed app resumes on the screen it reached, with the way back rebuilt`() {
        assertEquals(
            listOf(
                IntroScreen.ATTEMPT, IntroScreen.REASON, IntroScreen.HOURS, IntroScreen.USAGE,
                IntroScreen.YEAR, IntroScreen.NOT_YOU, IntroScreen.GOAL
            ),
            IntroFlow.resumePath(IntroScreen.GOAL, answered.copy(goal = null), noAccess)
        )
    }

    @Test
    fun `resuming after buying goes past the paywall to protection`() {
        val path = IntroFlow.resumePath(IntroScreen.PAYWALL, answered, IntroFacts(usageGranted = true, premium = true))
        assertEquals(IntroScreen.ACCESSIBILITY, path.last())
        check(IntroScreen.PAYWALL !in path)
    }

    @Test
    fun `resuming never passes a question without its answer`() {
        assertEquals(IntroScreen.HOURS, IntroFlow.resumePath(IntroScreen.PAYWALL, no, access).last())
        assertEquals(IntroScreen.REASON, IntroFlow.resumePath(IntroScreen.PAYWALL, yes, access).last())
    }

    @Test
    fun `every path reaches the end without repeating a screen`() {
        for (answers in listOf(yes, no)) for (facts in listOf(noAccess, access)) {
            val seen = mutableSetOf<IntroScreen>()
            var screen = IntroScreen.ATTEMPT
            while (screen != IntroScreen.DONE) {
                check(seen.add(screen)) { "$screen twice for $answers $facts" }
                screen = IntroFlow.next(screen, answers, facts)
            }
            check(IntroScreen.READY in seen) { "no READY for $answers $facts" }
            check((IntroScreen.USAGE in seen) == !facts.usageGranted) { "usage step wrong for $facts" }
            check(IntroScreen.YEAR in seen) { "no YEAR for $answers $facts" }
        }
    }
}
