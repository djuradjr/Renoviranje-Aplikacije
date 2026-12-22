package com.example.stayfree.data.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrialTest {

    private val day = Trial.DAY_MS
    private val offer = TrialOffer(days = 7, price = "3,99 €", months = 1, launchedAt = 100 * day)

    @Test
    fun `a seven day trial is reminded on day 5 and charged on day 7`() {
        val trial = offer.boughtAt(100 * day + 60_000)!!
        assertEquals(107 * day + 60_000, trial.endsAt)
        assertEquals(105 * day + 60_000, trial.remindAt)
        assertEquals(5, Trial.reminderDay(7))
    }

    @Test
    fun `the reminder is due once, only between its day and the charge`() {
        val trial = offer.boughtAt(100 * day)!!
        assertFalse(trial.isReminderDue(105 * day - 1))
        assertTrue(trial.isReminderDue(105 * day))
        assertTrue(trial.isReminderDue(107 * day - 1))
        assertFalse(trial.isReminderDue(107 * day))
        assertFalse(trial.copy(reminded = true).isReminderDue(106 * day))
    }

    @Test
    fun `days left count a started day`() {
        val trial = offer.boughtAt(100 * day)!!
        assertEquals(2, trial.daysLeft(105 * day))
        assertEquals(2, trial.daysLeft(105 * day + 60_000))
        assertEquals(1, trial.daysLeft(106 * day))
        assertEquals(1, trial.daysLeft(107 * day - 1))
    }

    @Test
    fun `an older purchase is not taken for the one just started`() {
        assertNull(offer.boughtAt(60 * day))
        // Play's clock a little behind the phone's still counts.
        assertEquals(107 * day - 60_000, offer.boughtAt(100 * day - 60_000)!!.endsAt)
    }

    @Test
    fun `a trial of two days or less promises no reminder`() {
        assertNull(Trial.reminderDay(2))
        assertNull(Trial.reminderDay(0))
        assertEquals(1, Trial.reminderDay(3))
    }
}
