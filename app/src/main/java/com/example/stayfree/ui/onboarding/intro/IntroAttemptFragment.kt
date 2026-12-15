package com.example.stayfree.ui.onboarding.intro

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroAttemptBinding
import com.example.stayfree.databinding.ItemIntroChoiceBinding
import com.example.stayfree.domain.onboarding.QuitReason
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Intro screen 1: tried to quit short-form content before, and if so, why it failed. */
@AndroidEntryPoint
class IntroAttemptFragment : Fragment(R.layout.fragment_intro_attempt) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroAttemptBinding? = null
    private var reasonCards: List<Pair<QuitReason, ItemIntroChoiceBinding>> = emptyList()
    private var advancing: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroAttemptBinding.bind(view)
        binding = b
        reasonCards = IntroChoices.inflate(b.reasonsList, REASONS, ::onReason)
        b.pillYes.setOnClickListener { onTried(true) }
        b.pillNo.setOnClickListener { onTried(false) }
        render(animateReveal = false)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
        reasonCards = emptyList()
    }

    private fun onTried(tried: Boolean) {
        if (advancing?.isActive == true) return
        val b = binding ?: return
        if (tried) {
            if (viewModel.answers.value.triedBefore == true) return
            viewModel.answerTriedBefore(true)
            render(animateReveal = true)
            // The reasons open below the fold on short screens.
            b.scroll.post { b.scroll.smoothScrollTo(0, b.reasonsGroup.top) }
        } else {
            viewModel.answerTriedBefore(false)
            render(animateReveal = false)
            (activity as? IntroOnboardingActivity)?.showHours()
        }
    }

    private fun onReason(reason: QuitReason) {
        if (advancing?.isActive == true) return
        viewModel.answerReason(reason)
        render(animateReveal = false)
        advancing = viewLifecycleOwner.lifecycleScope.launch {
            delay(IntroChoices.ADVANCE_DELAY_MS)
            (activity as? IntroOnboardingActivity)?.showHours()
        }
    }

    private fun render(animateReveal: Boolean) {
        val b = binding ?: return
        val answers = viewModel.answers.value
        b.pillYes.isSelected = answers.triedBefore == true
        b.pillNo.isSelected = answers.triedBefore == false
        b.ivYesCheck.isVisible = answers.triedBefore == true
        b.ivNoCheck.isVisible = answers.triedBefore == false
        IntroChoices.select(reasonCards, answers.reason)

        val open = answers.triedBefore == true
        if (open && animateReveal && !b.reasonsGroup.isVisible) {
            IntroChoices.expand(b.reasonsGroup, reasonCards.map { it.second.root })
        } else if (!animateReveal) {
            IntroChoices.show(b.reasonsGroup, open)
        }
    }

    private companion object {
        val REASONS = listOf(
            QuitReason.DELETED_BUT_NEED_MESSAGES to R.string.intro_reason_deleted,
            QuitReason.LIMIT_OFF_ONE_TAP to R.string.intro_reason_limit,
            QuitReason.HABIT_STRONGER to R.string.intro_reason_habit,
            QuitReason.RELAPSE_AFTER_DAYS to R.string.intro_reason_relapse
        )
    }
}
