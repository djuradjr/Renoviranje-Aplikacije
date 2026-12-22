package com.example.stayfree.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.stayfree.data.billing.PremiumRepository
import com.example.stayfree.data.billing.Trial
import com.example.stayfree.util.NotificationUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * The reminder the paywall promises: two days before the trial turns into a paid plan.
 * Without the notification permission it stays unmarked, and the app says it itself when
 * opened (TrialReminderDialog).
 */
@HiltWorker
class TrialReminderWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val premium: PremiumRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val trial = premium.trial() ?: return Result.success()
        val now = System.currentTimeMillis()
        // The clock was set back while we waited.
        if (!trial.reminded && now < trial.remindAt) return Result.retry()
        if (premium.trialToRemind() == null) return Result.success()
        if (NotificationUtils.sendTrialEnding(context, trial, now)) premium.markTrialReminded()
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "trial_reminder_worker"

        fun schedule(context: Context, trial: Trial) {
            val delay = (trial.remindAt - System.currentTimeMillis()).coerceAtLeast(0)
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<TrialReminderWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .build()
            )
        }
    }
}
