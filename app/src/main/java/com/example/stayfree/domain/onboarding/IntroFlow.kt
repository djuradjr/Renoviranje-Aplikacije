package com.example.stayfree.domain.onboarding

/** The intro onboarding screens, in the order they can appear. */
enum class IntroScreen { ATTEMPT, REASON, HOURS, YEAR, DONE }

/**
 * Where the intro goes next. "Da" on screen 1 asks why it didn't work (1b) before the
 * hours; "Ne" skips straight to the hours. The hours become "Your year".
 */
object IntroFlow {

    fun next(from: IntroScreen, answers: IntroAnswers): IntroScreen = when (from) {
        IntroScreen.ATTEMPT -> if (answers.triedBefore == true) IntroScreen.REASON else IntroScreen.HOURS
        IntroScreen.REASON -> IntroScreen.HOURS
        IntroScreen.HOURS -> IntroScreen.YEAR
        IntroScreen.YEAR, IntroScreen.DONE -> IntroScreen.DONE
    }

    /** Where Back from [from] lands; null = leaves the intro. Mirrors [next]. */
    fun previous(from: IntroScreen, answers: IntroAnswers): IntroScreen? = when (from) {
        IntroScreen.ATTEMPT -> null
        IntroScreen.REASON -> IntroScreen.ATTEMPT
        IntroScreen.HOURS -> if (answers.triedBefore == true) IntroScreen.REASON else IntroScreen.ATTEMPT
        IntroScreen.YEAR -> IntroScreen.HOURS
        IntroScreen.DONE -> IntroScreen.YEAR
    }
}
