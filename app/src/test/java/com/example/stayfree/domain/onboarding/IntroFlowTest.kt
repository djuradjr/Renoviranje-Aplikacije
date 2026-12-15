package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class IntroFlowTest {

    private val yes = IntroAnswers(triedBefore = true)
    private val no = IntroAnswers(triedBefore = false)
    private val noAccess = IntroFacts(usageGranted = false, hasUsageData = false)
    private val accessNoData = IntroFacts(usageGranted = true, hasUsageData = false)
    private val accessWithData = IntroFacts(usageGranted = true, hasUsageData = true)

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
    fun `the hours lead to your year`() {
        assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.HOURS, no))
        assertEquals(IntroScreen.YEAR, IntroFlow.next(IntroScreen.HOURS, yes))
    }

    @Test
    fun `your year asks for usage access only when it is missing`() {
        assertEquals(IntroScreen.USAGE, IntroFlow.next(IntroScreen.YEAR, no, noAccess))
        assertEquals(IntroScreen.REPORT, IntroFlow.next(IntroScreen.YEAR, no, accessWithData))
        assertEquals(IntroScreen.NOT_YOU, IntroFlow.next(IntroScreen.YEAR, no, accessNoData))
    }

    @Test
    fun `the real number shows only with access and data`() {
        assertEquals(IntroScreen.REPORT, IntroFlow.next(IntroScreen.USAGE, yes, accessWithData))
        assertEquals(IntroScreen.NOT_YOU, IntroFlow.next(IntroScreen.USAGE, yes, accessNoData))
        // Skipped or refused: carry on with the guess.
        assertEquals(IntroScreen.NOT_YOU, IntroFlow.next(IntroScreen.USAGE, yes, noAccess))
    }

    @Test
    fun `every path passes it's not you`() {
        assertEquals(IntroScreen.NOT_YOU, IntroFlow.next(IntroScreen.REPORT, yes, accessWithData))
        for (answers in listOf(yes, no)) for (facts in listOf(noAccess, accessNoData, accessWithData)) {
            val path = generateSequence(IntroScreen.ATTEMPT) { s ->
                if (s == IntroScreen.DONE) null else IntroFlow.next(s, answers, facts)
            }.toList()
            check(IntroScreen.NOT_YOU in path) { "no NOT_YOU for $answers $facts" }
        }
    }

    @Test
    fun `the goal comes after it's not you and leads to the clean-feed demo`() {
        assertEquals(IntroScreen.GOAL, IntroFlow.next(IntroScreen.NOT_YOU, yes, accessWithData))
        assertEquals(IntroScreen.CLEAN_DEMO, IntroFlow.next(IntroScreen.GOAL, yes, accessWithData))
        assertEquals(IntroScreen.PAYWALL, IntroFlow.next(IntroScreen.CLEAN_DEMO, yes, accessWithData))
        assertEquals(IntroScreen.ACCESSIBILITY, IntroFlow.next(IntroScreen.PAYWALL, yes, accessWithData))
        assertEquals(IntroScreen.READY, IntroFlow.next(IntroScreen.ACCESSIBILITY, yes, accessWithData))
        assertEquals(IntroScreen.DONE, IntroFlow.next(IntroScreen.READY, yes, accessWithData))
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

    @Test
    fun `every path reaches the end without repeating a screen`() {
        for (answers in listOf(yes, no)) for (facts in listOf(noAccess, accessNoData, accessWithData)) {
            val seen = mutableSetOf<IntroScreen>()
            var screen = IntroScreen.ATTEMPT
            while (screen != IntroScreen.DONE) {
                check(seen.add(screen)) { "$screen twice for $answers $facts" }
                screen = IntroFlow.next(screen, answers, facts)
            }
            check(IntroScreen.READY in seen) { "no READY for $answers $facts" }
        }
    }
}
