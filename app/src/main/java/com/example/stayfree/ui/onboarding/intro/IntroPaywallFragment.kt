package com.example.stayfree.ui.onboarding.intro

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.stayfree.R
import com.example.stayfree.data.billing.PremiumPlan
import com.example.stayfree.data.billing.PremiumRepository
import com.example.stayfree.data.billing.Trial
import com.example.stayfree.databinding.FragmentIntroPaywallBinding
import com.example.stayfree.databinding.ItemIntroPlanBinding
import com.example.stayfree.domain.cleanfeed.InstagramNetwork
import com.example.stayfree.domain.onboarding.IntroGoal
import com.example.stayfree.domain.onboarding.IntroPitch
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PaywallCta
import com.example.stayfree.domain.onboarding.PhoneYear
import com.example.stayfree.domain.onboarding.QuitReason
import com.example.stayfree.domain.onboarding.WhyAnswer
import com.example.stayfree.ui.premium.PaywallViewModel
import com.example.stayfree.ui.premium.PlaySubscriptions
import com.example.stayfree.ui.premium.messageRes
import com.example.stayfree.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Currency
import javax.inject.Inject

/**
 * Intro screen 9, the paywall (skipped with premium). It speaks to this user: the title
 * is their goal, the number is theirs (measured, or their guess), and the reason they
 * gave on screen 1b gets a straight answer. The purchase itself is the app's one Play
 * Billing path ([PremiumRepository], prices from Play, the same plan order and
 * pre-selection as [com.example.stayfree.ui.premium.PaywallActivity]). Continuing for
 * free is always on screen; premium turning on (bought or restored) moves on by itself.
 */
@AndroidEntryPoint
class IntroPaywallFragment : Fragment(R.layout.fragment_intro_paywall) {

    @Inject lateinit var premium: PremiumRepository
    private val intro: IntroOnboardingViewModel by activityViewModels()
    private val paywall: PaywallViewModel by viewModels()
    private var binding: FragmentIntroPaywallBinding? = null
    private var entered = false
    /** Trial days of the plan this screen sent to Play; -1 until a purchase starts here. */
    private var startedTrialDays = -1
    private var askedNotifications = false
    /** Granted or not, the user goes on: without it the app itself shows the reminder. */
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { moveOn() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entered = savedInstanceState != null
        askedNotifications = savedInstanceState?.getBoolean(KEY_ASKED) ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ASKED, askedNotifications)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroPaywallBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        b.btnFree.setOnClickListener { moveOn() }
        b.btnRestore.setOnClickListener { restore() }
        b.btnRetry.setOnClickListener { paywall.loadPlans() }
        b.btnSubscribe.setOnClickListener { subscribe() }

        bindPitch(b)
        if (!entered) {
            entered = true
            enter(listOf(b.tvPill, b.tvTitle, b.cardNumber, b.cardWhy, b.plans))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(paywall.plans, paywall.selected, ::Pair)
                        .collect { (plans, selected) -> bindPlans(plans, selected) }
                }
                launch { paywall.purchasePending.collect { binding?.tvPending?.isVisible = it } }
                launch {
                    paywall.premiumActive.first { it }
                    if (startedTrialDays > 0) intro.noteTrialStarted(startedTrialDays)
                    Toast.makeText(requireContext(), R.string.paywall_welcome, Toast.LENGTH_SHORT).show()
                    if (!askForReminder()) moveOn()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // A pending payment may have cleared, or a promo been redeemed, while away.
        premium.refresh()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    /** A trial just started: its reminder needs notifications. True when Android is asking. */
    private fun askForReminder(): Boolean {
        if (askedNotifications || Trial.reminderDay(startedTrialDays) == null ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            PermissionUtils.hasNotificationPermission(requireContext())
        ) return false
        askedNotifications = true
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        return true
    }

    private fun moveOn() {
        (activity as? IntroOnboardingActivity)?.advance(IntroScreen.PAYWALL)
    }

    private fun subscribe() {
        val plan = paywall.selectedPlan() ?: return
        startedTrialDays = plan.trialDays
        if (!premium.launchPurchase(requireActivity(), plan)) {
            Toast.makeText(requireContext(), R.string.paywall_error_launch, Toast.LENGTH_SHORT).show()
        }
    }

    private fun restore() {
        val b = binding ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            b.btnRestore.isEnabled = false
            // An owned subscription moves on through the premiumActive collector.
            paywall.restore().messageRes?.let {
                Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
            }
            binding?.btnRestore?.isEnabled = true
        }
    }

    // ---- The pitch: goal, number, reason ------------------------------------------

    private fun bindPitch(b: FragmentIntroPaywallBinding) {
        val answers = intro.answers.value
        b.tvTitle.setText(GOAL_TITLES[answers.goal] ?: R.string.intro_paywall_goal_none)

        val why = IntroPitch.whyAnswer(answers)
        b.tvWhyLabel.setText(if (why == WhyAnswer.FIRST_TRY) R.string.intro_paywall_first_label else R.string.intro_paywall_why_label)
        val reason = REASON_LABELS[answers.reason]?.takeIf { why != WhyAnswer.FIRST_TRY }
        b.tvQuote.isVisible = reason != null
        if (reason != null) b.tvQuote.text = getString(R.string.intro_paywall_quote, getString(reason))
        // Kept invisible, not empty: the card must not grow when the answer comes in.
        b.tvWhyAnswer.text = IntroNetworkTexts.of(InstagramNetwork).why(requireContext(), why)
        b.tvWhyAnswer.alpha = 0f
        viewLifecycleOwner.lifecycleScope.launch {
            val texts = IntroNetworkTexts.of(intro.network())
            b.tvWhyAnswer.text = texts.why(requireContext(), why)
            b.tvWhyAnswer.alpha = 1f
        }

        // The guess first; the measured week replaces it as soon as it is read.
        bindNumber(b, IntroPitch.minutesPerDay(answers, null))
        if (PermissionUtils.hasUsageStatsPermission(requireContext())) {
            viewLifecycleOwner.lifecycleScope.launch {
                val week = intro.weekReport()
                if (week.hasData) {
                    binding?.let { bindNumber(it, IntroPitch.minutesPerDay(answers, (week.dailyAverageMs / 60_000L).toInt())) }
                }
            }
        }
    }

    /** "4 h 52 min a day · 74 days a year", both numbers in the distraction orange. */
    private fun bindNumber(b: FragmentIntroPaywallBinding, minutes: Int) {
        val ctx = b.root.context
        val days = PhoneYear.daysPerYear(minutes)
        val duration = IntroText.duration(ctx, minutes)
        val year = resources.getQuantityString(R.plurals.intro_year_days, days, days)
        val text = getString(R.string.intro_paywall_number, duration, year)
        val orange = ContextCompat.getColor(ctx, R.color.skor_distraction)
        b.tvNumber.text = SpannableStringBuilder(text).apply {
            text.indexOf(duration).takeIf { it >= 0 }?.let {
                setSpan(ForegroundColorSpan(orange), it, it + duration.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val number = days.toString()
            val yearAt = text.indexOf(year)
            val at = if (yearAt >= 0) text.indexOf(number, yearAt) else -1
            if (at >= 0) {
                setSpan(ForegroundColorSpan(orange), at, at + number.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    // ---- Plans ----------------------------------------------------------------------

    private fun bindPlans(state: PaywallViewModel.Plans, selected: Int) {
        val b = binding ?: return
        b.progress.isVisible = state is PaywallViewModel.Plans.Loading
        b.groupUnavailable.isVisible = state is PaywallViewModel.Plans.Unavailable
        val ready = state as? PaywallViewModel.Plans.Ready
        b.btnSubscribe.isVisible = ready != null
        b.tvTerms.isVisible = ready != null
        b.plans.removeAllViews()
        b.timeline.root.isVisible = false
        if (ready == null) return

        val plans = ready.plans
        val monthly = plans.firstOrNull { it.months == 1 }
        val best = plans.takeIf { it.size > 1 }?.minByOrNull { it.perMonthMicros }
        val inflater = LayoutInflater.from(b.root.context)
        plans.forEachIndexed { index, plan ->
            val row = ItemIntroPlanBinding.inflate(inflater, b.plans, true)
            row.root.isSelected = index == selected
            row.root.setOnClickListener { paywall.select(index) }
            row.tvPlanTitle.text = planTitle(plan)
            val discount = monthly?.let { PremiumPlan.discountPercent(plan, it) } ?: 0
            val perMonth = if (plan.months == 1) null else perMonth(plan)
            row.tvPlanPrice.text = when {
                plan.months == 1 -> getString(R.string.intro_paywall_price_line, plan.price, period(plan))
                perMonth != null && discount > 0 ->
                    getString(R.string.intro_paywall_price_save, plan.price, period(plan), perMonth, discount)
                else -> getString(R.string.intro_paywall_price_line, plan.price, period(plan))
            }
            row.tvPlanBadge.isVisible = plan == best && discount > 0
            row.tvPlanBadge.setText(R.string.intro_paywall_badge_best)
        }

        val plan = plans.getOrNull(selected) ?: return
        bindTimeline(b, plan.trialDays)
        when (val cta = PaywallCta.of(plan)) {
            is PaywallCta.Trial -> {
                b.btnSubscribe.text = resources.getQuantityString(R.plurals.intro_paywall_cta_trial, cta.days, cta.days)
                b.tvTerms.text = getString(R.string.paywall_terms_trial, cta.days, plan.price, period(plan))
            }
            PaywallCta.Subscribe -> {
                b.btnSubscribe.setText(R.string.paywall_cta_subscribe)
                b.tvTerms.text = getString(R.string.paywall_terms, plan.price, period(plan))
            }
        }
    }

    /** Today, the reminder, the first charge. Not shown for a trial too short to remind of. */
    private fun bindTimeline(b: FragmentIntroPaywallBinding, trialDays: Int) {
        val reminderDay = Trial.reminderDay(trialDays)
        b.timeline.root.isVisible = reminderDay != null
        if (reminderDay == null) return
        b.timeline.tvReminderDay.text = getString(R.string.trial_timeline_day, reminderDay)
        b.timeline.tvChargeDay.text = getString(R.string.trial_timeline_day, trialDays)
    }

    private fun planTitle(plan: PremiumPlan): String = when (plan.months) {
        1 -> getString(R.string.intro_paywall_plan_monthly)
        12 -> getString(R.string.intro_paywall_plan_yearly)
        else -> resources.getQuantityString(R.plurals.paywall_plan_months, plan.months, plan.months)
    }

    private fun period(plan: PremiumPlan) = PlaySubscriptions.period(requireContext(), plan.months)

    // An ISO code this Android version doesn't know throws; the line then drops the
    // per-month figure rather than taking the screen down with it.
    private fun perMonth(plan: PremiumPlan): String? = runCatching {
        NumberFormat.getCurrencyInstance().apply {
            currency = Currency.getInstance(plan.currencyCode)
        }.format(plan.perMonthMicros / 1_000_000.0)
    }.getOrNull()

    /** Pill, title, cards and plans rise in one after another. */
    private fun enter(views: List<View>) {
        val rise = 12 * resources.displayMetrics.density
        val ease = DecelerateInterpolator(2f)
        views.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = rise
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * 90L)
                .setDuration(420)
                .setInterpolator(ease)
                .start()
        }
    }

    private companion object {
        val GOAL_TITLES = mapOf(
            IntroGoal.MORE_SLEEP to R.string.intro_paywall_goal_sleep,
            IntroGoal.BETTER_FOCUS to R.string.intro_paywall_goal_focus,
            IntroGoal.MORE_PEOPLE to R.string.intro_paywall_goal_people,
            IntroGoal.CALMER_MIND to R.string.intro_paywall_goal_calm,
            IntroGoal.TRAINING_HOBBY to R.string.intro_paywall_goal_training
        )
        val REASON_LABELS = mapOf(
            QuitReason.DELETED_BUT_NEED_MESSAGES to R.string.intro_reason_deleted,
            QuitReason.LIMIT_OFF_ONE_TAP to R.string.intro_reason_limit,
            QuitReason.HABIT_STRONGER to R.string.intro_reason_habit,
            QuitReason.RELAPSE_AFTER_DAYS to R.string.intro_reason_relapse
        )
        const val KEY_ASKED = "asked_notifications"
    }
}
