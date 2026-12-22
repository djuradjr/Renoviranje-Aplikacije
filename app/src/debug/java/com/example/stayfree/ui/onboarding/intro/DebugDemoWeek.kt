package com.example.stayfree.ui.onboarding.intro

import android.content.Intent
import com.example.stayfree.domain.onboarding.UsageHistory

/**
 * Debug builds only: a made-up usage week, so "The real number" can be checked on an
 * emulator with no history. `adb shell am start -n …/…IntroOnboardingActivity
 * --ei demo_week_minutes 292`. Add `--es demo_week_app com.zhiliaoapp.musically` to
 * choose the app that leads the week (YouTube otherwise). The release copy of this object always returns null.
 */
internal object DebugDemoWeek {
    private const val EXTRA = "demo_week_minutes"
    private const val EXTRA_APP = "demo_week_app"

    fun from(intent: Intent?): UsageHistory.Report? {
        val minutesPerDay = intent?.getIntExtra(EXTRA, 0) ?: 0
        if (minutesPerDay <= 0) return null
        val day = minutesPerDay * 60_000L
        val days = listOf(0.8, 1.1, 0.9, 1.25, 0.95, 1.05, 0.95).map { (day * it).toLong() }
        val total = day * days.size
        val lead = intent?.getStringExtra(EXTRA_APP) ?: "com.google.android.youtube"
        return UsageHistory.Report(
            dailyTotals = days,
            totalMs = total,
            topApps = listOf(
                UsageHistory.AppTotal(lead, lead.substringAfterLast('.'), total * 45 / 100),
                UsageHistory.AppTotal("com.android.chrome", "Chrome", total * 24 / 100),
                UsageHistory.AppTotal("com.google.android.apps.youtube.music", "YouTube Music", total * 11 / 100)
            ),
            measuredDays = days.size,
            measuredMs = total,
            msByApp = mapOf(lead to total * 45 / 100)
        )
    }
}
