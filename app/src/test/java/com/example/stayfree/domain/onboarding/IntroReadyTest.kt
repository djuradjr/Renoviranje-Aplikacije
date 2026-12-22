package com.example.stayfree.domain.onboarding

import org.junit.Assert.assertEquals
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
    fun `a payer always gets the clean Instagram, protection or not`() {
        assertEquals(IntroReady.Primary.OPEN_CLEAN, IntroReady.primary(premium = true, protectionOn = true))
        assertEquals(IntroReady.Primary.OPEN_CLEAN, IntroReady.primary(premium = true, protectionOn = false))
    }

    @Test
    fun `free users are sent to protection first, then home`() {
        assertEquals(IntroReady.Primary.ENABLE_PROTECTION, IntroReady.primary(premium = false, protectionOn = false))
        assertEquals(IntroReady.Primary.HOME, IntroReady.primary(premium = false, protectionOn = true))
    }
}
