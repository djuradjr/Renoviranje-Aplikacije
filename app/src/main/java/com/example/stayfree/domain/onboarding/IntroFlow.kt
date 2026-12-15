package com.example.stayfree.domain.onboarding

/** The intro onboarding screens, in the order they can appear. */
enum class IntroScreen { ATTEMPT, REASON, HOURS, YEAR, USAGE, REPORT, NOT_YOU, GOAL, CLEAN_DEMO, PAYWALL, DONE }

/** What the device says, as opposed to what the user answered. */
data class IntroFacts(
    val usageGranted: Boolean = false,
    /** Usage access granted and the last week actually has usage in it. */
    val hasUsageData: Boolean = false,
    /** Premium already active: the paywall is skipped. */
    val premium: Boolean = false
)

/**
 * Where the intro goes next. "Da" on screen 1 asks why it didn't work (1b) before the
 * hours; "Ne" skips straight to the hours. The hours become "Your year", which asks
 * for usage access unless it is already granted. "The real number" shows only with
 * access and data; otherwise everything after it works from the guess.
 * Back always retraces the screens actually shown (the fragment back stack).
 */
object IntroFlow {

    fun next(from: IntroScreen, answers: IntroAnswers, facts: IntroFacts = IntroFacts()): IntroScreen =
        when (from) {
            IntroScreen.ATTEMPT -> if (answers.triedBefore == true) IntroScreen.REASON else IntroScreen.HOURS
            IntroScreen.REASON -> IntroScreen.HOURS
            IntroScreen.HOURS -> IntroScreen.YEAR
            IntroScreen.YEAR -> when {
                !facts.usageGranted -> IntroScreen.USAGE
                facts.hasUsageData -> IntroScreen.REPORT
                else -> IntroScreen.NOT_YOU
            }
            IntroScreen.USAGE -> if (facts.usageGranted && facts.hasUsageData) IntroScreen.REPORT else IntroScreen.NOT_YOU
            IntroScreen.REPORT -> IntroScreen.NOT_YOU
            IntroScreen.NOT_YOU -> IntroScreen.GOAL
            IntroScreen.GOAL -> IntroScreen.CLEAN_DEMO
            IntroScreen.CLEAN_DEMO -> if (facts.premium) IntroScreen.DONE else IntroScreen.PAYWALL
            IntroScreen.PAYWALL, IntroScreen.DONE -> IntroScreen.DONE
        }
}
