package com.example.stayfree.ui.onboarding.intro

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroReadyBinding
import com.example.stayfree.databinding.ItemIntroReadyRowBinding
import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.domain.cleanfeed.InstagramNetwork
import com.example.stayfree.domain.onboarding.CleanStatus
import com.example.stayfree.domain.onboarding.IntroGoal
import com.example.stayfree.domain.onboarding.IntroReady
import com.example.stayfree.ui.cleanfeed.CleanFeedTexts
import com.example.stayfree.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Intro's last screen, "It works". Showing it completes the onboarding. Premium is always
 * offered the clean version of the network they use most, with protection as a second link
 * while it is off; free users go home, where their rules are set. Free with protection off
 * gets the "Almost" variant, whose button goes back to the accessibility step; switching it
 * on from Settings while here turns this into "It works".
 * Back goes home: the questions are answered and stored.
 */
@AndroidEntryPoint
class IntroReadyFragment : Fragment(R.layout.fragment_intro_ready) {

    private val intro: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroReadyBinding? = null
    private var entered = false
    private var shownProtection: Boolean? = null
    private var premium = false
    private var network: CleanNetwork = InstagramNetwork

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entered = savedInstanceState != null
        (activity as? IntroOnboardingActivity)?.completeOnboarding()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroReadyBinding.bind(view)
        binding = b
        b.btnHome.setOnClickListener { host()?.finishIntro() }
        b.btnProtect.setOnClickListener { host()?.backToProtection() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                host()?.finishIntro()
            }
        })
        // Hidden until premium is known, so nothing flashes from one state to the other.
        b.root.alpha = 0f
        viewLifecycleOwner.lifecycleScope.launch {
            premium = intro.premiumActive()
            network = intro.network()
            val first = !entered
            entered = true
            bind(b, protectionOn(), animate = first)
            b.root.alpha = 1f
        }
    }

    override fun onResume() {
        super.onResume()
        // Accessibility switched on from Settings while this screen was up.
        val b = binding ?: return
        val now = protectionOn()
        if (shownProtection != null && shownProtection != now) bind(b, now, animate = true)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    private fun host() = activity as? IntroOnboardingActivity

    private fun protectionOn() = PermissionUtils.hasAccessibilityServiceEnabled(requireContext())

    private fun bind(b: FragmentIntroReadyBinding, protection: Boolean, animate: Boolean) {
        shownProtection = protection
        val works = protection || premium
        b.tvTitle.setText(if (works) R.string.intro_ready_title else R.string.intro_ready_almost_title)
        val name = getString(IntroNetworkTexts.of(network).name)
        b.tvSubtitle.text = when {
            !works -> getString(R.string.intro_ready_almost_sub)
            premium && !protection -> getString(R.string.intro_ready_sub_unprotected, name)
            premium -> getString(R.string.intro_ready_sub, name)
            else -> getString(R.string.intro_ready_sub_free)
        }

        val primary = IntroReady.primary(premium, protection)
        when (primary) {
            IntroReady.Primary.ENABLE_PROTECTION -> {
                b.btnPrimary.setText(R.string.intro_ready_enable)
                b.btnPrimary.setOnClickListener { host()?.backToProtection() }
            }
            IntroReady.Primary.OPEN_CLEAN -> {
                b.btnPrimary.setText(CleanFeedTexts.of(network).open)
                b.btnPrimary.setOnClickListener { host()?.openClean(network) }
            }
            IntroReady.Primary.HOME -> {
                b.btnPrimary.setText(R.string.intro_ready_home)
                b.btnPrimary.setOnClickListener { host()?.finishIntro() }
            }
        }
        // The link would repeat the main button when that already goes home.
        b.btnHome.isVisible = primary != IntroReady.Primary.HOME
        b.btnProtect.isVisible = primary == IntroReady.Primary.OPEN_CLEAN && !protection

        bindRows(b, protection)
        if (animate) enter(b, works) else settle(b, works)
    }

    private fun bindRows(b: FragmentIntroReadyBinding, protection: Boolean) {
        val ctx = b.root.context
        b.rows.removeAllViews()
        val inflater = LayoutInflater.from(ctx)

        fun row(label: Int, value: CharSequence, valueColor: Int, dot: Int? = null) {
            val r = ItemIntroReadyRowBinding.inflate(inflater, b.rows, true)
            r.tvLabel.setText(label)
            r.tvValue.text = value
            r.tvValue.setTextColor(ContextCompat.getColor(ctx, valueColor))
            r.dot.isVisible = dot != null
            if (dot != null) r.dot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, dot))
        }

        val clean = CleanFeedTexts.of(network).title
        when (IntroReady.cleanStatus(premium, intro.trialDaysStarted)) {
            CleanStatus.TRIAL -> row(
                clean,
                resources.getQuantityString(R.plurals.intro_ready_trial, intro.trialDaysStarted, intro.trialDaysStarted),
                R.color.skor_text
            )
            CleanStatus.ACTIVE -> row(clean, getString(R.string.intro_ready_active), R.color.skor_text)
            CleanStatus.LOCKED -> row(clean, getString(R.string.intro_ready_locked), R.color.skor_text_muted)
        }
        val goal = GOALS[intro.answers.value.goal]
        row(R.string.intro_ready_row_goal, getString(goal ?: R.string.intro_ready_no_goal), R.color.skor_text)
        if (protection) {
            row(R.string.intro_ready_row_protection, getString(R.string.intro_ready_on), R.color.skor_focus, R.color.skor_focus)
        } else {
            row(R.string.intro_ready_row_protection, getString(R.string.intro_ready_off), R.color.skor_text_muted, R.color.skor_text_muted)
        }
    }

    // ---- Motion -------------------------------------------------------------------

    /** Ring first; the words land with the check; the rows come in one by one. */
    private fun enter(b: FragmentIntroReadyBinding, works: Boolean) {
        if (works) b.ring.play() else b.ring.playAlmost()
        val rise = 14 * resources.displayMetrics.density
        val ease = DecelerateInterpolator(2f)
        val rows = (0 until b.rows.childCount).map { b.rows.getChildAt(it) }
        val steps = listOf(b.tvTitle to 1050L, b.tvSubtitle to 1200L, b.card to 1380L) +
            rows.mapIndexed { i, r -> r to 1460L + i * 160L } +
            listOf(b.btnPrimary to 1460L + rows.size * 160L + 80L, b.btnProtect to 1460L + rows.size * 160L + 120L, b.btnHome to 1460L + rows.size * 160L + 160L)
        steps.forEach { (v, delay) ->
            v.animate().cancel()
            v.alpha = 0f
            v.translationY = rise
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(delay).setDuration(450).setInterpolator(ease).start()
        }
        IntroSkip.onFirstTap(b.root, b.scroll) { settle(b, works) }
    }

    private fun settle(b: FragmentIntroReadyBinding, works: Boolean) {
        b.ring.settle(wasAlmost = !works)
        val views = mutableListOf<View>(b.tvTitle, b.tvSubtitle, b.card, b.btnPrimary, b.btnProtect, b.btnHome)
        for (i in 0 until b.rows.childCount) views += b.rows.getChildAt(i)
        IntroSkip.settle(*views.toTypedArray())
    }

    private companion object {
        val GOALS = mapOf(
            IntroGoal.MORE_SLEEP to R.string.intro_goal_sleep,
            IntroGoal.BETTER_FOCUS to R.string.intro_goal_focus,
            IntroGoal.MORE_PEOPLE to R.string.intro_goal_people,
            IntroGoal.CALMER_MIND to R.string.intro_goal_calm,
            IntroGoal.TRAINING_HOBBY to R.string.intro_goal_training
        )
    }
}
