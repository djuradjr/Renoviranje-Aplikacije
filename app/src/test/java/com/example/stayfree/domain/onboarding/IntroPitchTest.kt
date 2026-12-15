package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class IntroPitchTest {

    @Test
    fun `each reason gets its own answer`() {
        val expected = mapOf(
            QuitReason.DELETED_BUT_NEED_MESSAGES to WhyAnswer.DELETED,
            QuitReason.LIMIT_OFF_ONE_TAP to WhyAnswer.LIMIT,
            QuitReason.HABIT_STRONGER to WhyAnswer.HABIT,
            QuitReason.RELAPSE_AFTER_DAYS to WhyAnswer.RELAPSE
        )
        QuitReason.entries.forEach { reason ->
            assertEquals(expected[reason], IntroPitch.whyAnswer(IntroAnswers(triedBefore = true, reason = reason)))
        }
    }

    @Test
    fun `no earlier try is a first try`() {
        assertEquals(WhyAnswer.FIRST_TRY, IntroPitch.whyAnswer(IntroAnswers(triedBefore = false)))
        assertEquals(WhyAnswer.FIRST_TRY, IntroPitch.whyAnswer(IntroAnswers()))
    }

    @Test
    fun `the measured time wins over the guess`() {
        val answers = IntroAnswers(phoneHours = PhoneHoursEstimate.FROM_4_TO_6)
        assertEquals(292, IntroPitch.minutesPerDay(answers, measuredMinutes = 292))
        assertEquals(300, IntroPitch.minutesPerDay(answers, measuredMinutes = null))
        assertEquals(300, IntroPitch.minutesPerDay(answers, measuredMinutes = 0))
    }
}
