package com.example.stayfree.domain.onboarding

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.example.stayfree.data.local.preferences.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroAnswersTest {

    @Test
    fun `nothing saved reads as unanswered`() {
        val answers = AppPreferences.readIntroAnswers(emptyPreferences())
        assertEquals(IntroAnswers(), answers)
        assertFalse(answers.isComplete)
    }

    @Test
    fun `yes with a reason and the hours round-trip`() {
        val prefs = mutablePreferencesOf()
        AppPreferences.writeIntroAttempt(prefs, triedBefore = true, reason = QuitReason.HABIT_STRONGER)
        AppPreferences.writeIntroPhoneHours(prefs, PhoneHoursEstimate.FROM_2_TO_4)

        val answers = AppPreferences.readIntroAnswers(prefs)
        assertEquals(true, answers.triedBefore)
        assertEquals(QuitReason.HABIT_STRONGER, answers.reason)
        assertEquals(PhoneHoursEstimate.FROM_2_TO_4, answers.phoneHours)
        assertTrue(answers.isComplete)
    }

    @Test
    fun `every reason and every hours answer survives storage`() {
        QuitReason.entries.forEach { reason ->
            val prefs = mutablePreferencesOf()
            AppPreferences.writeIntroAttempt(prefs, true, reason)
            assertEquals(reason, AppPreferences.readIntroAnswers(prefs).reason)
        }
        PhoneHoursEstimate.entries.forEach { hours ->
            val prefs = mutablePreferencesOf()
            AppPreferences.writeIntroPhoneHours(prefs, hours)
            assertEquals(hours, AppPreferences.readIntroAnswers(prefs).phoneHours)
        }
    }

    @Test
    fun `every goal survives storage under its own key`() {
        IntroGoal.entries.forEach { goal ->
            val prefs = mutablePreferencesOf()
            AppPreferences.writeIntroGoal(prefs, goal)
            assertEquals(goal, AppPreferences.readIntroAnswers(prefs).goal)
        }
        assertEquals(IntroGoal.entries.size, IntroGoal.entries.map { it.key }.toSet().size)
        assertNull(IntroGoal.fromKey("no_such_goal"))
    }

    @Test
    fun `no clears an earlier reason`() {
        val prefs = mutablePreferencesOf()
        AppPreferences.writeIntroAttempt(prefs, true, QuitReason.LIMIT_OFF_ONE_TAP)
        AppPreferences.writeIntroAttempt(prefs, false, null)

        val answers = AppPreferences.readIntroAnswers(prefs)
        assertEquals(false, answers.triedBefore)
        assertNull(answers.reason)
        assertNull(prefs[AppPreferences.INTRO_QUIT_REASON])
    }

    @Test
    fun `a reason is never stored next to no`() {
        val prefs = mutablePreferencesOf()
        AppPreferences.writeIntroAttempt(prefs, false, QuitReason.RELAPSE_AFTER_DAYS)
        assertNull(prefs[AppPreferences.INTRO_QUIT_REASON])
        assertNull(AppPreferences.readIntroAnswers(prefs).reason)
    }

    @Test
    fun `a stray reason next to no reads as null`() {
        val prefs = mutablePreferencesOf(
            AppPreferences.INTRO_TRIED_BEFORE to false,
            AppPreferences.INTRO_QUIT_REASON to QuitReason.HABIT_STRONGER.key
        )
        assertNull(AppPreferences.readIntroAnswers(prefs).reason)
    }

    @Test
    fun `unknown stored keys read as unanswered, not a crash`() {
        val prefs = mutablePreferencesOf(
            AppPreferences.INTRO_TRIED_BEFORE to true,
            AppPreferences.INTRO_QUIT_REASON to "renamed_reason",
            AppPreferences.INTRO_PHONE_HOURS to "10_plus"
        )
        val answers = AppPreferences.readIntroAnswers(prefs)
        assertNull(answers.reason)
        assertNull(answers.phoneHours)
    }

    @Test
    fun `stored keys are stable strings, not enum names`() {
        val prefs = mutablePreferencesOf()
        AppPreferences.writeIntroAttempt(prefs, true, QuitReason.DELETED_BUT_NEED_MESSAGES)
        AppPreferences.writeIntroPhoneHours(prefs, PhoneHoursEstimate.OVER_8)
        assertEquals("deleted_need_messages", prefs[AppPreferences.INTRO_QUIT_REASON])
        assertEquals("over_8", prefs[AppPreferences.INTRO_PHONE_HOURS])
    }

    @Test
    fun `hours map to 1,5 3 5 7 9 in screen order`() {
        assertEquals(
            listOf(1.5, 3.0, 5.0, 7.0, 9.0),
            PhoneHoursEstimate.entries.map { it.hours }
        )
        assertEquals(
            listOf(90, 180, 300, 420, 540),
            PhoneHoursEstimate.entries.map { it.minutesPerDay }
        )
    }

    @Test
    fun `complete needs a reason after yes but not after no`() {
        assertFalse(IntroAnswers(triedBefore = true, phoneHours = PhoneHoursEstimate.UNDER_2).isComplete)
        assertTrue(IntroAnswers(triedBefore = false, phoneHours = PhoneHoursEstimate.UNDER_2).isComplete)
        assertFalse(IntroAnswers(triedBefore = false).isComplete)
        assertTrue(
            IntroAnswers(true, QuitReason.LIMIT_OFF_ONE_TAP, PhoneHoursEstimate.OVER_8).isComplete
        )
    }
}
