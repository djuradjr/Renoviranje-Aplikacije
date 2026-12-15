package com.example.stayfree.domain.onboarding

import kotlin.math.abs

/** How the measured daily average compares with the guess ("Your year"'s small line). */
object RealVsGuess {

    enum class Verdict { LESS, ABOUT, MORE }

    /** Within this many minutes a guess counts as right. */
    const val CLOSE_ENOUGH_MIN = 20

    fun verdict(guessMinutes: Int, realMinutes: Int): Verdict = when {
        abs(realMinutes - guessMinutes) <= CLOSE_ENOUGH_MIN -> Verdict.ABOUT
        realMinutes < guessMinutes -> Verdict.LESS
        else -> Verdict.MORE
    }
}
