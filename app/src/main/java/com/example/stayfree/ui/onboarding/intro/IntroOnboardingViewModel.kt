package com.example.stayfree.ui.onboarding.intro

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.domain.onboarding.IntroAnswers
import com.example.stayfree.domain.onboarding.IntroGoal
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import com.example.stayfree.domain.onboarding.QuitReason
import com.example.stayfree.domain.onboarding.TopNetwork
import com.example.stayfree.domain.onboarding.UsageHistory
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
            phoneHours = PhoneHoursEstimate.fromKey(handle[KEY_HOURS]),
            goal = IntroGoal.fromKey(handle[KEY_GOAL])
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

    fun answerGoal(goal: IntroGoal): Job {
        update(_answers.value.copy(goal = goal))
        return viewModelScope.launch { prefs.setIntroGoal(goal) }
    }

    /** Loads the stored answers of an intro that was closed midway; returns the screen it reached. */
    suspend fun resume(): IntroScreen? {
        update(prefs.introAnswers.first())
        return prefs.introScreen.first()
    }

    fun noteScreen(screen: IntroScreen): Job = viewModelScope.launch { prefs.setIntroScreen(screen) }

    private val reportLock = Mutex()
    private var report: UsageHistory.Report? = null

    /**
     * The last week of real usage, read once and kept. An empty week is not kept, so a
     * grant made after the first look is seen on the next one.
     */
    suspend fun weekReport(): UsageHistory.Report = reportLock.withLock {
        report ?: usageHistory.lastWeek().also { if (it.hasData) report = it }
    }

    /** The network the demo, the paywall and the last screen talk about. */
    suspend fun network(): CleanNetwork = TopNetwork.of(weekReport())

    /** Premium is already on (bought earlier, or restored): the paywall is skipped. */
    suspend fun premiumActive(): Boolean = prefs.premiumActive.first()

    /** Trial days of a subscription started on the intro paywall; 0 when none was. */
    val trialDaysStarted: Int get() = handle[KEY_TRIAL] ?: 0

    fun noteTrialStarted(days: Int) {
        handle[KEY_TRIAL] = days
    }

    /**
     * The intro is done: the app opens on its home screen from now on. Returns the
     * daily reset time the tracking work is scheduled with.
     */
    suspend fun markComplete(): Int {
        prefs.setOnboardingComplete(true)
        return prefs.dailyResetTimeMinutes.first()
    }

    /** Debug builds only: replaces the real week (see DebugDemoWeek). */
    fun useDemoWeek(week: UsageHistory.Report) {
        report = week
    }

    private fun update(answers: IntroAnswers) {
        _answers.value = answers
        handle[KEY_TRIED] = answers.triedBefore
        handle[KEY_REASON] = answers.reason?.key
        handle[KEY_HOURS] = answers.phoneHours?.key
        handle[KEY_GOAL] = answers.goal?.key
    }

    private companion object {
        const val KEY_TRIED = "intro_tried"
        const val KEY_REASON = "intro_reason"
        const val KEY_HOURS = "intro_hours"
        const val KEY_GOAL = "intro_goal"
        const val KEY_TRIAL = "intro_trial_days"
    }
}
