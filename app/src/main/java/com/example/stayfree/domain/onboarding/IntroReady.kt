package com.example.stayfree.domain.onboarding

/** What the last intro screen ("It works") says about the clean Instagram. */
enum class CleanStatus {
    /** Premium started with a free trial during this intro. */
    TRIAL,
    /** Premium is on (bought earlier, restored, or bought now without a trial). */
    ACTIVE,
    /** Free: the clean Instagram comes with premium. */
    LOCKED
}

object IntroReady {

    fun cleanStatus(premium: Boolean, trialDaysStarted: Int): CleanStatus = when {
        !premium -> CleanStatus.LOCKED
        trialDaysStarted > 0 -> CleanStatus.TRIAL
        else -> CleanStatus.ACTIVE
    }

    /** The last screen's main button. */
    enum class Primary { OPEN_CLEAN, ENABLE_PROTECTION, HOME }

    /**
     * A payer always gets the clean Instagram first: it is what they just bought, and it
     * works without accessibility (protection then moves to its own link).
     */
    fun primary(premium: Boolean, protectionOn: Boolean): Primary = when {
        premium -> Primary.OPEN_CLEAN
        !protectionOn -> Primary.ENABLE_PROTECTION
        else -> Primary.HOME
    }
}
