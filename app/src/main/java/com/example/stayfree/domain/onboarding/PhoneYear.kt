package com.example.stayfree.domain.onboarding

import kotlin.math.roundToInt

/** What a daily phone habit adds up to over a year: the numbers behind "Your year". */
object PhoneYear {

    const val DAYS_IN_YEAR = 365

    /** Whole 24-hour days a year: hours × 365 / 24, rounded. */
    fun daysPerYear(hoursPerDay: Double): Int =
        (hoursPerDay * DAYS_IN_YEAR / 24.0).roundToInt().coerceIn(0, DAYS_IN_YEAR)

    /** "Every Nth day of your year" is the phone's: 24 / hours, rounded (never below 1). */
    fun everyNthDay(hoursPerDay: Double): Int =
        if (hoursPerDay <= 0.0) 0 else (24.0 / hoursPerDay).roundToInt().coerceAtLeast(1)

    fun daysPerYear(minutesPerDay: Int): Int = daysPerYear(minutesPerDay / 60.0)
}
