package com.example.stayfree.domain.onboarding

import kotlin.math.abs

/** How the measured daily average compares with the guess from screen 2. */
object RealVsGuess {

    enum class Verdict { LESS, ABOUT, MORE }

    /** Within this many minutes a guess counts as right. */
    const val CLOSE_ENOUGH_MIN = 20

    fun verdict(guessMinutes: Int, realMinutes: Int): Verdict = when {
        abs(realMinutes - guessMinutes) <= CLOSE_ENOUGH_MIN -> Verdict.ABOUT
        realMinutes < guessMinutes -> Verdict.LESS
        else -> Verdict.MORE
    }

    /** How far apart the two are, rounded to 5 minutes for the "about … more" line. */
    fun gapMinutes(guessMinutes: Int, realMinutes: Int): Int =
        ((abs(realMinutes - guessMinutes) + 2) / 5) * 5
}
