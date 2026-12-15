package com.example.stayfree.domain.onboarding

import com.example.stayfree.data.billing.PremiumPlan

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

/** What the paywall's button offers for the selected plan. */
sealed interface PaywallCta {
    /** Play offers this user a free trial on the plan: "Try N days free". */
    data class Trial(val days: Int) : PaywallCta
    /** No trial on offer: a plain "Subscribe". */
    data object Subscribe : PaywallCta

    companion object {
        /** Play leaves out offers the user can't get, so a plan's trial days decide it. */
        fun of(plan: PremiumPlan): PaywallCta =
            if (plan.trialDays > 0) Trial(plan.trialDays) else Subscribe
    }
}
