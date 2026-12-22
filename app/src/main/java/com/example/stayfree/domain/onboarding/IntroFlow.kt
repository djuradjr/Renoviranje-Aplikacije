package com.example.stayfree.domain.onboarding

/** The intro onboarding screens, in the order they can appear. */
enum class IntroScreen { ATTEMPT, REASON, HOURS, USAGE, YEAR, NOT_YOU, GOAL, CLEAN_DEMO, PAYWALL, ACCESSIBILITY, READY, DONE }

/** What the device says, as opposed to what the user answered. */
data class IntroFacts(
    val usageGranted: Boolean = false,
    /** Premium already active: the paywall is skipped. */
    val premium: Boolean = false,
    /** The accessibility service is already on: its screen is skipped. */
    val accessibilityOn: Boolean = false
)

/**
 * Where the intro goes next. "Da" on screen 1 asks why it didn't work (1b) before the
 * hours; "Ne" skips straight to the hours. Usage access is asked right after the guess
 * (unless already granted), so "Your year" can show the real daily time; skipped,
 * refused or with no data yet, it shows the guess.
 * Back always retraces the screens actually shown (the fragment back stack).
 */
object IntroFlow {

    fun next(from: IntroScreen, answers: IntroAnswers, facts: IntroFacts = IntroFacts()): IntroScreen =
        when (from) {
            IntroScreen.ATTEMPT -> if (answers.triedBefore == true) IntroScreen.REASON else IntroScreen.HOURS
            IntroScreen.REASON -> IntroScreen.HOURS
            IntroScreen.HOURS -> if (facts.usageGranted) IntroScreen.YEAR else IntroScreen.USAGE
            IntroScreen.USAGE -> IntroScreen.YEAR
            IntroScreen.YEAR -> IntroScreen.NOT_YOU
            IntroScreen.NOT_YOU -> IntroScreen.GOAL
            IntroScreen.GOAL -> IntroScreen.CLEAN_DEMO
            IntroScreen.CLEAN_DEMO -> if (facts.premium) protection(facts) else IntroScreen.PAYWALL
            IntroScreen.PAYWALL -> protection(facts)
            IntroScreen.ACCESSIBILITY -> IntroScreen.READY
            IntroScreen.READY, IntroScreen.DONE -> IntroScreen.DONE
        }

    /**
     * The screens to rebuild when the app was closed mid-intro, first to current: the path
     * the answers give, up to [reached] (or the next one, when it no longer applies, such as
     * the paywall after buying). A screen whose answer is missing is where the user resumes.
     */
    fun resumePath(reached: IntroScreen?, answers: IntroAnswers, facts: IntroFacts): List<IntroScreen> {
        val path = mutableListOf(IntroScreen.ATTEMPT)
        while (reached != null && path.last() < reached && isAnswered(path.last(), answers)) {
            val next = next(path.last(), answers, facts)
            if (next == IntroScreen.DONE) break
            path += next
        }
        return path
    }

    private fun isAnswered(screen: IntroScreen, answers: IntroAnswers): Boolean = when (screen) {
        IntroScreen.ATTEMPT -> answers.triedBefore != null
        IntroScreen.REASON -> answers.reason != null
        IntroScreen.HOURS -> answers.phoneHours != null
        IntroScreen.GOAL -> answers.goal != null
        else -> true
    }

    /** Everyone is asked for accessibility (free users get strict mode's social block). */
    private fun protection(facts: IntroFacts): IntroScreen =
        if (facts.accessibilityOn) IntroScreen.READY else IntroScreen.ACCESSIBILITY
}
