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

    /** Everyone is asked for accessibility (free users get strict mode's social block). */
    private fun protection(facts: IntroFacts): IntroScreen =
        if (facts.accessibilityOn) IntroScreen.READY else IntroScreen.ACCESSIBILITY
}
