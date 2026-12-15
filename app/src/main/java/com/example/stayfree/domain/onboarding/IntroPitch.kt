package com.example.stayfree.domain.onboarding

/**
 * What the intro paywall answers to "why it didn't work before": one answer per reason
 * from screen 1b, and its own line for someone trying for the first time ("Ne").
 */
enum class WhyAnswer { DELETED, LIMIT, HABIT, RELAPSE, FIRST_TRY }

object IntroPitch {

    fun whyAnswer(answers: IntroAnswers): WhyAnswer = when {
        answers.triedBefore != true -> WhyAnswer.FIRST_TRY
        else -> when (answers.reason) {
            QuitReason.DELETED_BUT_NEED_MESSAGES -> WhyAnswer.DELETED
            QuitReason.LIMIT_OFF_ONE_TAP -> WhyAnswer.LIMIT
            QuitReason.HABIT_STRONGER -> WhyAnswer.HABIT
            QuitReason.RELAPSE_AFTER_DAYS -> WhyAnswer.RELAPSE
            // "Da" without a reason can't reach the paywall; answer it like a first try.
            null -> WhyAnswer.FIRST_TRY
        }
    }

    /**
     * Minutes a day the paywall quotes back: the measured average when there is one,
     * otherwise the user's own guess.
     */
    fun minutesPerDay(answers: IntroAnswers, measuredMinutes: Int?): Int =
        measuredMinutes?.takeIf { it > 0 }
            ?: (answers.phoneHours ?: PhoneHoursEstimate.FROM_2_TO_4).minutesPerDay
}
