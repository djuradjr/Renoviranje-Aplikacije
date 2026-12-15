package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.databinding.FragmentIntroAccessibilityBinding
import com.example.stayfree.databinding.ItemIntroCheckRowBinding
import com.example.stayfree.domain.onboarding.IntroGoal
import com.example.stayfree.domain.onboarding.IntroPitch
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PhoneYear
import com.example.stayfree.service.StayFreeAccessibilityService
import com.example.stayfree.util.PermissionUtils
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Intro screen 10, accessibility (skipped when it is already on). The days the user
 * gets back, then plainly what the service sees and what it doesn't. The button shows
 * the prominent disclosure (the Play declaration's own text) unless it was accepted
 * before, then opens Android's settings; coming back with the service on moves on by
 * itself, coming back without it shows where exactly to tap. "Later" always moves on.
 */
@AndroidEntryPoint
class IntroAccessibilityFragment : Fragment(R.layout.fragment_intro_accessibility) {

    @Inject lateinit var prefs: AppPreferences
    private val intro: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroAccessibilityBinding? = null
    private var entered = false
    private var awaitingGrant = false
    private var returnedWithout = false
    private var poll: Job? = null
    private var daysAnimator: ValueAnimator? = null
    private var days = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entered = savedInstanceState != null
        awaitingGrant = savedInstanceState?.getBoolean(KEY_AWAITING) ?: false
        returnedWithout = savedInstanceState?.getBoolean(KEY_RETURNED) ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AWAITING, awaitingGrant)
        outState.putBoolean(KEY_RETURNED, returnedWithout)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroAccessibilityBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        b.btnEnable.setOnClickListener { enable() }
        b.btnLater.setOnClickListener { moveOn() }

        addRows(b.rowsSees, R.drawable.ic_check, R.color.skor_focus, SEES)
        addRows(b.rowsNot, R.drawable.ic_close, R.color.skor_text_muted, NOT_SEES)
        bindDays(b)
        b.groupGuide.isVisible = returnedWithout
        viewLifecycleOwner.lifecycleScope.launch {
            val premium = intro.premiumActive()
            binding?.tvFree?.isVisible = !premium
        }

        if (!entered) {
            entered = true
            enter(b)
            IntroSkip.onFirstTap(b.root, b.scroll) { settle(b) }
        } else {
            showDays(b, days)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!awaitingGrant) return
        // The system switch can flip a moment after we are back, so check for a while.
        poll?.cancel()
        poll = viewLifecycleOwner.lifecycleScope.launch {
            repeat(POLL_ATTEMPTS) {
                if (PermissionUtils.hasAccessibilityServiceEnabled(requireContext())) {
                    awaitingGrant = false
                    moveOn()
                    return@launch
                }
                delay(POLL_INTERVAL_MS)
            }
            awaitingGrant = false
            showGuide()
        }
    }

    override fun onPause() {
        super.onPause()
        poll?.cancel()
    }

    override fun onDestroyView() {
        daysAnimator?.cancel()
        super.onDestroyView()
        binding = null
    }

    private fun moveOn() {
        (activity as? IntroOnboardingActivity)?.advance(IntroScreen.ACCESSIBILITY)
    }

    // ---- Turning it on ------------------------------------------------------------

    private fun enable() {
        viewLifecycleOwner.lifecycleScope.launch {
            if (prefs.accessibilityDisclosureAccepted.first()) openSettings() else showDisclosure()
        }
    }

    /**
     * Play policy: the prominent disclosure (same text as the Console declaration)
     * is accepted before Android's settings ever open.
     */
    private fun showDisclosure() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_message)
            .setPositiveButton(R.string.disclosure_accept) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    prefs.setAccessibilityDisclosureAccepted(true)
                    openSettings()
                }
            }
            .setNegativeButton(R.string.disclosure_decline, null)
            .show()
    }

    /**
     * The details page isn't public API, so this opens the public list with the Settings
     * extras that scroll to and highlight our row; ROMs that ignore them show the list.
     */
    private fun openSettings() {
        val component = ComponentName(requireContext(), StayFreeAccessibilityService::class.java)
            .flattenToString()
        val args = Bundle().apply { putString(SETTINGS_ARGS_KEY, component) }
        awaitingGrant = true
        startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(SETTINGS_ARGS_KEY, component)
                .putExtra(":settings:show_fragment_args", args)
        )
    }

    private fun showGuide() {
        val b = binding ?: return
        if (returnedWithout) return
        returnedWithout = true
        b.groupGuide.alpha = 0f
        b.groupGuide.isVisible = true
        b.groupGuide.animate().alpha(1f).setDuration(300).start()
        b.scroll.post { b.scroll.smoothScrollTo(0, b.groupGuide.bottom) }
    }

    // ---- Content ----------------------------------------------------------------------

    private fun addRows(host: LinearLayout, icon: Int, tint: Int, texts: List<Int>) {
        val inflater = LayoutInflater.from(host.context)
        texts.forEach { text ->
            val row = ItemIntroCheckRowBinding.inflate(inflater, host, true)
            row.ivMark.setImageResource(icon)
            row.ivMark.imageTintList = ContextCompat.getColorStateList(host.context, tint)
            row.tvText.setText(text)
        }
    }

    private fun bindDays(b: FragmentIntroAccessibilityBinding) {
        val answers = intro.answers.value
        days = PhoneYear.daysPerYear(IntroPitch.minutesPerDay(answers, null))
        val goal = GOALS[answers.goal]
        b.tvDaysGoal.isVisible = goal != null
        if (goal != null) b.tvDaysGoal.setText(goal)
        showDays(b, days)
        // The measured week, when there is one, is the number the paywall showed too.
        if (PermissionUtils.hasUsageStatsPermission(requireContext())) {
            viewLifecycleOwner.lifecycleScope.launch {
                val week = intro.weekReport()
                if (!week.hasData) return@launch
                days = PhoneYear.daysPerYear(
                    IntroPitch.minutesPerDay(answers, (week.dailyAverageMs / 60_000L).toInt())
                )
                binding?.let { if (daysAnimator?.isRunning != true) showDays(it, days) }
            }
        }
    }

    private fun showDays(b: FragmentIntroAccessibilityBinding, value: Int) {
        // Wide enough for the final figure, so the label doesn't shift while it counts.
        b.tvDays.minWidth = b.tvDays.paint.measureText(days.toString()).toInt() + 1
        b.tvDays.text = value.toString()
        b.tvDaysLabel.text = resources.getQuantityString(R.plurals.intro_a11y_days, days)
    }

    // ---- Motion -------------------------------------------------------------------

    /** Title, then the days card counting up, then each line of the card, then the actions. */
    private fun enter(b: FragmentIntroAccessibilityBinding) {
        val rise = 12 * resources.displayMetrics.density
        val ease = DecelerateInterpolator(2f)
        val rows = (0 until b.rows.childCount).map { b.rows.getChildAt(it) }.flatMap { child ->
            if (child is LinearLayout && (child == b.rowsSees || child == b.rowsNot)) {
                (0 until child.childCount).map { child.getChildAt(it) }
            } else listOf(child)
        }
        val sequence = listOf(b.tvTitle, b.cardDays, b.cardSees) + rows +
            listOf(b.tvFree, b.tvPath, b.btnEnable, b.btnLater)
        var delay = 0L
        sequence.forEach { v ->
            v.alpha = 0f
            v.translationY = rise
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(delay).setDuration(420).setInterpolator(ease).start()
            delay += when (v) {
                b.tvTitle, b.cardDays -> 160L
                b.cardSees -> 120L
                else -> 70L
            }
        }
        b.tvDays.text = "0"
        // Counts toward the current figure, so a measured week landing mid-count still wins.
        daysAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 260
            duration = 1100
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { binding?.tvDays?.text = (days * it.animatedFraction).roundToInt().toString() }
            doOnEnd { binding?.let { showDays(it, days) } }
            start()
        }
    }

    private fun settle(b: FragmentIntroAccessibilityBinding) {
        daysAnimator?.cancel()
        showDays(b, days)
        val all = mutableListOf<View>(b.tvTitle, b.cardDays, b.cardSees, b.tvFree, b.tvPath, b.btnEnable, b.btnLater)
        for (i in 0 until b.rows.childCount) all += b.rows.getChildAt(i)
        for (i in 0 until b.rowsSees.childCount) all += b.rowsSees.getChildAt(i)
        for (i in 0 until b.rowsNot.childCount) all += b.rowsNot.getChildAt(i)
        IntroSkip.settle(*all.toTypedArray())
    }

    private companion object {
        const val KEY_AWAITING = "a11y_awaiting"
        const val KEY_RETURNED = "a11y_returned"
        const val POLL_ATTEMPTS = 12
        const val POLL_INTERVAL_MS = 500L
        const val SETTINGS_ARGS_KEY = ":settings:fragment_args_key"

        val SEES = listOf(
            R.string.intro_a11y_sees_app,
            R.string.intro_a11y_sees_reels,
            R.string.intro_a11y_sees_url
        )
        val NOT_SEES = listOf(
            R.string.intro_a11y_not_messages,
            R.string.intro_a11y_not_passwords,
            R.string.intro_a11y_not_send
        )
        val GOALS: Map<IntroGoal, Int> = mapOf(
            IntroGoal.MORE_SLEEP to R.string.intro_a11y_for_sleep,
            IntroGoal.BETTER_FOCUS to R.string.intro_a11y_for_focus,
            IntroGoal.MORE_PEOPLE to R.string.intro_a11y_for_people,
            IntroGoal.CALMER_MIND to R.string.intro_a11y_for_calm,
            IntroGoal.TRAINING_HOBBY to R.string.intro_a11y_for_training
        )
    }
}
