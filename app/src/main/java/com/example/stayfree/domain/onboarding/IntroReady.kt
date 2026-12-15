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

    /**
     * The main button opens the clean Instagram only when it will actually work there:
     * premium (the clean feed is a premium feature) and protection on.
     */
    fun offersCleanInstagram(premium: Boolean, protectionOn: Boolean): Boolean = premium && protectionOn
}
