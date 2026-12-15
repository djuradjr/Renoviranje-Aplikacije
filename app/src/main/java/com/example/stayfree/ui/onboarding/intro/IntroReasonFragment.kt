package com.example.stayfree.ui.onboarding.intro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroReasonBinding
import com.example.stayfree.databinding.ItemIntroReasonBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.QuitReason
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Intro screen 1b, after "Da": why the earlier attempt to quit didn't work. */
@AndroidEntryPoint
class IntroReasonFragment : Fragment(R.layout.fragment_intro_reason) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var cards: List<Pair<QuitReason, ItemIntroReasonBinding>> = emptyList()
    private var advancing: Job? = null
    /** The staggered entrance plays once, not again when Back returns from screen 2. */
    private var entered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entered = savedInstanceState != null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroReasonBinding.bind(view)
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        val inflater = LayoutInflater.from(view.context)
        cards = REASONS.map { (reason, icon, label) ->
            val card = ItemIntroReasonBinding.inflate(inflater, b.reasonsList, false)
            card.ivIcon.setImageResource(icon)
            card.tvAnswer.setText(label)
            card.root.setOnClickListener { onReason(reason) }
            b.reasonsList.addView(card.root)
            reason to card
        }
        select(viewModel.answers.value.reason)

        if (!entered) {
            entered = true
            enter(listOf(b.tvTitle, b.tvSubtitle) + cards.map { it.second.root })
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cards = emptyList()
    }

    private fun onReason(reason: QuitReason) {
        if (advancing?.isActive == true) return
        viewModel.answerReason(reason)
        select(reason)
        cards.firstOrNull { it.first == reason }?.let { IntroChoices.pop(it.second.ivIndicator) }
        advancing = viewLifecycleOwner.lifecycleScope.launch {
            delay(IntroChoices.ADVANCE_DELAY_MS)
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.REASON)
        }
    }

    private fun select(chosen: QuitReason?) {
        cards.forEach { (reason, card) -> card.root.isSelected = reason == chosen }
    }

    /** Title, subtitle and cards rise in one after another (fade + 14dp, 400 ms, 80 ms apart). */
    private fun enter(views: List<View>) {
        val rise = 14 * resources.displayMetrics.density
        val ease = DecelerateInterpolator(2f)
        views.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = rise
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * 80L)
                .setDuration(400)
                .setInterpolator(ease)
                .start()
        }
    }

    private companion object {
        val REASONS = listOf(
            Triple(QuitReason.DELETED_BUT_NEED_MESSAGES, R.drawable.ic_intro_delete, R.string.intro_reason_deleted),
            Triple(QuitReason.LIMIT_OFF_ONE_TAP, R.drawable.ic_intro_toggle_off, R.string.intro_reason_limit),
            Triple(QuitReason.HABIT_STRONGER, R.drawable.ic_intro_touch_app, R.string.intro_reason_habit),
            Triple(QuitReason.RELAPSE_AFTER_DAYS, R.drawable.ic_intro_repeat, R.string.intro_reason_relapse)
        )
    }
}
