package com.example.stayfree.data.billing

/**
 * The free trial running on this phone, noted when it is bought here: Billing never tells
 * the app that a purchase is in its trial. [price] and [months] are what comes after it.
 */
data class Trial(
    val endsAt: Long,
    val price: String,
    val months: Int,
    val reminded: Boolean = false
) {
    val remindAt: Long get() = endsAt - REMIND_DAYS_BEFORE * DAY_MS

    /** Between the promised day and the first charge, once. */
    fun isReminderDue(now: Long): Boolean = !reminded && now in remindAt until endsAt

    /** Whole days until the charge, for the reminder's title; a started day counts. */
    fun daysLeft(now: Long): Int = ((endsAt - now + DAY_MS - 1) / DAY_MS).toInt().coerceAtLeast(1)

    companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val REMIND_DAYS_BEFORE = 2

        /** The day of the trial the reminder comes on; null when the trial is too short for one. */
        fun reminderDay(trialDays: Int): Int? = (trialDays - REMIND_DAYS_BEFORE).takeIf { it > 0 }
    }
}

/** A trial plan sent to Play's purchase sheet; it becomes a [Trial] if it is bought. */
data class TrialOffer(val days: Int, val price: String, val months: Int, val launchedAt: Long) {

    /** Null when the purchase is an older one: the sheet was closed and that one was found instead. */
    fun boughtAt(purchaseTime: Long): Trial? =
        // A day of slack: purchase times are Play's clock, launchedAt is the phone's.
        if (purchaseTime < launchedAt - Trial.DAY_MS) null
        else Trial(endsAt = purchaseTime + days * Trial.DAY_MS, price = price, months = months)
}
