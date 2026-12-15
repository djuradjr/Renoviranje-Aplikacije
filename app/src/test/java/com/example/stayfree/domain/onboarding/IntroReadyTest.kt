package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroReadyTest {

    @Test
    fun `free users see the clean Instagram as a premium feature`() {
        assertEquals(CleanStatus.LOCKED, IntroReady.cleanStatus(premium = false, trialDaysStarted = 0))
        assertEquals(CleanStatus.LOCKED, IntroReady.cleanStatus(premium = false, trialDaysStarted = 7))
    }

    @Test
    fun `a trial started in the intro shows as a trial`() {
        assertEquals(CleanStatus.TRIAL, IntroReady.cleanStatus(premium = true, trialDaysStarted = 7))
    }

    @Test
    fun `premium without a fresh trial is active`() {
        assertEquals(CleanStatus.ACTIVE, IntroReady.cleanStatus(premium = true, trialDaysStarted = 0))
    }

    @Test
    fun `the clean Instagram is offered only when it will work`() {
        assertTrue(IntroReady.offersCleanInstagram(premium = true, protectionOn = true))
        assertFalse(IntroReady.offersCleanInstagram(premium = true, protectionOn = false))
        assertFalse(IntroReady.offersCleanInstagram(premium = false, protectionOn = true))
    }
}
