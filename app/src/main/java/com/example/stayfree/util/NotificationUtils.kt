package com.example.stayfree.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.stayfree.R
import com.example.stayfree.data.billing.Trial
import com.example.stayfree.ui.MainActivity
import com.example.stayfree.ui.onboarding.OnboardingActivity
import com.example.stayfree.ui.premium.ManageSubscriptionActivity
import com.example.stayfree.ui.premium.PlaySubscriptions

object NotificationUtils {

    const val CHANNEL_FOREGROUND = "channel_foreground_service"
    const val CHANNEL_USAGE_ALERTS = "channel_usage_alerts"
    const val CHANNEL_DAILY_SUMMARY = "channel_daily_summary"
    const val CHANNEL_STRICT = "channel_strict"
    const val CHANNEL_UNLOCK = "channel_short_unlock"
    const val CHANNEL_SUBSCRIPTION = "channel_subscription"

    const val NOTIFICATION_ID_FOREGROUND = 1
    const val NOTIFICATION_ID_USAGE_ALERT = 2
    const val NOTIFICATION_ID_DAILY_SUMMARY = 3
    const val NOTIFICATION_ID_STRICT = 4
    const val NOTIFICATION_ID_TRIAL = 5

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannels(
                listOf(
                    NotificationChannel(
                        CHANNEL_FOREGROUND,
                        context.getString(R.string.notif_channel_foreground_name),
                        NotificationManager.IMPORTANCE_MIN
                    ).apply { description = context.getString(R.string.notif_channel_foreground_desc) },
                    NotificationChannel(
                        CHANNEL_USAGE_ALERTS,
                        context.getString(R.string.notif_channel_alerts_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply { description = context.getString(R.string.notif_channel_alerts_desc) },
                    NotificationChannel(
                        CHANNEL_DAILY_SUMMARY,
                        context.getString(R.string.notif_channel_summary_name),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { description = context.getString(R.string.notif_channel_summary_desc) },
                    NotificationChannel(
                        CHANNEL_STRICT,
                        context.getString(R.string.notif_channel_strict_name),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply { description = context.getString(R.string.notif_channel_strict_desc) },
                    NotificationChannel(
                        CHANNEL_UNLOCK,
                        context.getString(R.string.notif_channel_unlock_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply { description = context.getString(R.string.notif_channel_unlock_desc) },
                    NotificationChannel(
                        CHANNEL_SUBSCRIPTION,
                        context.getString(R.string.notif_channel_subscription_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply { description = context.getString(R.string.notif_channel_subscription_desc) }
                )
            )
        }
    }

    fun buildForegroundNotification(context: Context): Notification {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_FOREGROUND)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notif_foreground_text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    /** One notification per app (id = package hash) so alerts don't overwrite each other. */
    fun sendBeforeTimeoutAlert(context: Context, packageName: String, appName: String, minutesLeft: Int) {
        if (!PermissionUtils.hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_USAGE_ALERTS)
            .setContentTitle(context.getString(R.string.notif_before_timeout_title, appName, minutesLeft))
            .setContentText(context.getString(R.string.notif_before_timeout_text))
            .setSmallIcon(R.drawable.ic_notification)
            .setAutoCancel(true)
            .build()
        nm.notify(packageName.hashCode(), notification)
    }

    /**
     * Strict mode is running but the accessibility service is off, so nothing is blocked.
     * Not tied to the in-app notification switches: it is part of what strict mode is.
     */
    fun showStrictProtectionOff(context: Context) {
        if (!PermissionUtils.hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pendingIntent = PendingIntent.getActivity(
            context, NOTIFICATION_ID_STRICT, OnboardingActivity.protectionIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = context.getString(R.string.notif_strict_off_text)
        val notification = NotificationCompat.Builder(context, CHANNEL_STRICT)
            .setContentTitle(context.getString(R.string.notif_strict_off_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            // Own group: the system would otherwise bundle it with our other notifications,
            // and a tap on that bundle opens the launcher activity instead of this intent.
            .setGroup(CHANNEL_STRICT)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        nm.notify(NOTIFICATION_ID_STRICT, notification)
    }

    /**
     * Countdown while a short unlock runs. The system chronometer counts down to
     * [untilWallMs], and [remainingMs] drops the notification even if our process dies.
     * [warning] re-posts it audibly once, a minute before the end.
     */
    fun showShortUnlock(context: Context, key: String, label: String, untilWallMs: Long, remainingMs: Long, warning: Boolean) {
        if (!PermissionUtils.hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val title = if (warning) R.string.notif_unlock_warning_title else R.string.notif_unlock_title
        val notification = NotificationCompat.Builder(context, CHANNEL_UNLOCK)
            .setContentTitle(context.getString(title, label))
            .setContentText(context.getString(R.string.notif_unlock_text))
            .setSmallIcon(R.drawable.ic_notification)
            .setWhen(untilWallMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(remainingMs)
            .setGroup(CHANNEL_UNLOCK)
            .setOngoing(true)
            .setSilent(!warning)
            .build()
        nm.notify(unlockNotificationId(key), notification)
    }

    fun cancelShortUnlock(context: Context, key: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(unlockNotificationId(key))
    }

    private fun unlockNotificationId(key: String) = CHANNEL_UNLOCK.hashCode() xor key.hashCode()

    fun clearStrictProtectionOff(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_STRICT)
    }

    /**
     * The free trial is about to turn into a paid plan; promised on the paywall, so it
     * ignores the in-app notification switches. False when it could not be shown.
     */
    fun sendTrialEnding(context: Context, trial: Trial, now: Long): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!PermissionUtils.hasNotificationPermission(context) || !nm.areNotificationsEnabled()) return false
        val days = trial.daysLeft(now)
        val text = context.getString(
            R.string.trial_ending_text, trial.price, PlaySubscriptions.period(context, trial.months)
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID_TRIAL, Intent(context, MainActivity::class.java), flags
        )
        val manage = PendingIntent.getActivity(
            context, NOTIFICATION_ID_TRIAL, Intent(context, ManageSubscriptionActivity::class.java), flags
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SUBSCRIPTION)
            .setContentTitle(context.resources.getQuantityString(R.plurals.trial_ending_title, days, days))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.trial_ending_manage), manage)
            // Own group, like strict mode's: bundled with others, a tap would lose its intent.
            .setGroup(CHANNEL_SUBSCRIPTION)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION_ID_TRIAL, notification)
        return true
    }

    fun sendDailySummary(context: Context, totalScreenTime: String) {
        if (!PermissionUtils.hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY_SUMMARY)
            .setContentTitle(context.getString(R.string.notif_daily_summary_title))
            .setContentText(context.getString(R.string.notif_daily_summary_text, totalScreenTime))
            .setSmallIcon(R.drawable.ic_notification)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION_ID_DAILY_SUMMARY, notification)
    }
}
