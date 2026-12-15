package com.example.stayfree.domain.onboarding

import kotlin.math.roundToInt

/**
 * The numbers on "Your year". With usage access and a measured week they come from the
 * real daily average, and the guess is kept only for the small "You guessed …" line;
 * otherwise they come from the guess.
 */
data class YearFigures(
    val minutesPerDay: Int,
    /** From the phone's own usage data, not from the guess. */
    val measured: Boolean,
    val guessMinutes: Int
) {
    val daysPerYear: Int get() = PhoneYear.daysPerYear(minutesPerDay)

    /** "One day in every N" of the year; 0 when too little for that to mean anything. */
    val everyNthDay: Int
        get() = PhoneYear.everyNthDay(minutesPerDay / 60.0).takeIf { it in 1..PhoneYear.DAYS_IN_YEAR } ?: 0

    /** How the real time compares with the guess; null when there is only the guess. */
    val verdict: RealVsGuess.Verdict?
        get() = if (measured) RealVsGuess.verdict(guessMinutes, minutesPerDay) else null

    companion object {
        /** [realMinutesPerDay] is null (or 0) without access or without data. */
        fun of(guessHours: Double, realMinutesPerDay: Int?): YearFigures {
            val guess = (guessHours * 60).roundToInt()
            return if (realMinutesPerDay != null && realMinutesPerDay > 0) {
                YearFigures(realMinutesPerDay, measured = true, guessMinutes = guess)
            } else {
                YearFigures(guess, measured = false, guessMinutes = guess)
            }
        }
    }
}
