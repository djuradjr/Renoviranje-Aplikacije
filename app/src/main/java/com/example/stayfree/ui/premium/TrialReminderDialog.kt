package com.example.stayfree.ui.premium

import android.app.Activity
import com.example.stayfree.R
import com.example.stayfree.data.billing.PremiumRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The trial reminder for someone who refused notifications: shown once, when they open the
 * app (or a clean feed) in the last two days of the trial.
 */
object TrialReminderDialog {

    suspend fun showIfDue(activity: Activity, premium: PremiumRepository) {
        val trial = premium.trialToRemind() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val days = trial.daysLeft(System.currentTimeMillis())
        MaterialAlertDialogBuilder(activity)
            .setTitle(activity.resources.getQuantityString(R.plurals.trial_ending_title, days, days))
            .setMessage(
                activity.getString(R.string.trial_ending_text, trial.price, PlaySubscriptions.period(activity, trial.months))
            )
            .setPositiveButton(R.string.trial_ending_ok, null)
            .setNeutralButton(R.string.trial_ending_manage) { _, _ -> PlaySubscriptions.openManage(activity) }
            .show()
        premium.markTrialReminded()
    }
}
