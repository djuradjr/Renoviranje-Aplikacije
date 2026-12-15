package com.example.stayfree.ui.onboarding.intro

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.domain.onboarding.IntroAnswers
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import com.example.stayfree.domain.onboarding.QuitReason
import com.example.stayfree.domain.onboarding.UsageHistory
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Answers of the intro screens. The screen state lives here (and in [SavedStateHandle],
 * so going back or a process death keeps it); every answer is also written to
 * [AppPreferences] for the later screens. Each answer returns the save's [Job], so a
 * screen that leaves the activity can wait for it.
 */
@HiltViewModel
class IntroOnboardingViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val usageHistory: UsageHistory,
    private val handle: SavedStateHandle
) : ViewModel() {

    private val _answers = MutableStateFlow(
        IntroAnswers(
            triedBefore = handle[KEY_TRIED],
            reason = QuitReason.fromKey(handle[KEY_REASON]),
            phoneHours = PhoneHoursEstimate.fromKey(handle[KEY_HOURS])
        )
    )
    val answers: StateFlow<IntroAnswers> = _answers.asStateFlow()

    /** "Yes" opens the reasons with none chosen yet; "No" drops any earlier reason. */
    fun answerTriedBefore(tried: Boolean): Job {
        update(_answers.value.copy(triedBefore = tried, reason = null))
        return viewModelScope.launch { prefs.setIntroAttempt(tried, null) }
    }

    fun answerReason(reason: QuitReason): Job {
        update(_answers.value.copy(triedBefore = true, reason = reason))
        return viewModelScope.launch { prefs.setIntroAttempt(true, reason) }
    }

    fun answerPhoneHours(hours: PhoneHoursEstimate): Job {
        update(_answers.value.copy(phoneHours = hours))
        return viewModelScope.launch { prefs.setIntroPhoneHours(hours) }
    }

    private val reportLock = Mutex()
    private var report: UsageHistory.Report? = null

    /**
     * The last week of real usage, read once and kept. An empty week is not kept, so a
     * grant made after the first look is seen on the next one.
     */
    suspend fun weekReport(): UsageHistory.Report = reportLock.withLock {
        report ?: usageHistory.lastWeek().also { if (it.hasData) report = it }
    }

    /**
     * Debug builds only (see [IntroOnboardingActivity.EXTRA_DEMO_WEEK]): a made-up week of
     * [minutesPerDay], so "The real number" can be checked on an emulator with no history.
     */
    fun useDemoWeek(minutesPerDay: Int) {
        val day = minutesPerDay * 60_000L
        val days = listOf(0.8, 1.1, 0.9, 1.25, 0.95, 1.05, 0.95).map { (day * it).toLong() }
        val total = day * days.size
        report = UsageHistory.Report(
            dailyTotals = days,
            totalMs = total,
            topApps = listOf(
                UsageHistory.AppTotal("com.google.android.youtube", "YouTube", total * 45 / 100),
                UsageHistory.AppTotal("com.android.chrome", "Chrome", total * 24 / 100),
                UsageHistory.AppTotal("com.google.android.apps.youtube.music", "YouTube Music", total * 11 / 100)
            ),
            measuredDays = days.size,
            measuredMs = total
        )
    }

    private fun update(answers: IntroAnswers) {
        _answers.value = answers
        handle[KEY_TRIED] = answers.triedBefore
        handle[KEY_REASON] = answers.reason?.key
        handle[KEY_HOURS] = answers.phoneHours?.key
    }

    private companion object {
        const val KEY_TRIED = "intro_tried"
        const val KEY_REASON = "intro_reason"
        const val KEY_HOURS = "intro_hours"
    }
}
