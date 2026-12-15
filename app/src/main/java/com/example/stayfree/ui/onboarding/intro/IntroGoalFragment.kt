package com.example.stayfree.ui.onboarding.intro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroGoalBinding
import com.example.stayfree.databinding.ItemIntroReasonBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.IntroGoal
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Intro screen 7: what the user wants to gain. One tap saves it and moves on. */
@AndroidEntryPoint
class IntroGoalFragment : Fragment(R.layout.fragment_intro_goal) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var cards: List<Pair<IntroGoal, ItemIntroReasonBinding>> = emptyList()
    private var advancing: Job? = null
    /** The staggered entrance plays once, not again when Back returns from a later screen. */
    private var entered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        entered = savedInstanceState != null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroGoalBinding.bind(view)
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        val inflater = LayoutInflater.from(view.context)
        cards = GOALS.map { (goal, icon, label) ->
            val card = ItemIntroReasonBinding.inflate(inflater, b.goalsList, false)
            card.ivIcon.setImageResource(icon)
            card.tvAnswer.setText(label)
            card.root.setOnClickListener { onGoal(goal) }
            b.goalsList.addView(card.root)
            goal to card
        }
        select(viewModel.answers.value.goal)

        if (!entered) {
            entered = true
            enter(listOf(b.tvTitle, b.tvSubtitle) + cards.map { it.second.root })
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cards = emptyList()
    }

    private fun onGoal(goal: IntroGoal) {
        if (advancing?.isActive == true) return
        viewModel.answerGoal(goal)
        select(goal)
        cards.firstOrNull { it.first == goal }?.let { IntroChoices.pop(it.second.ivIndicator) }
        advancing = viewLifecycleOwner.lifecycleScope.launch {
            delay(IntroChoices.ADVANCE_DELAY_MS)
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.GOAL)
        }
    }

    private fun select(chosen: IntroGoal?) {
        cards.forEach { (goal, card) -> card.root.isSelected = goal == chosen }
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
        val GOALS = listOf(
            Triple(IntroGoal.MORE_SLEEP, R.drawable.ic_intro_bedtime, R.string.intro_goal_sleep),
            Triple(IntroGoal.BETTER_FOCUS, R.drawable.ic_intro_focus, R.string.intro_goal_focus),
            Triple(IntroGoal.MORE_PEOPLE, R.drawable.ic_intro_people, R.string.intro_goal_people),
            Triple(IntroGoal.CALMER_MIND, R.drawable.ic_intro_waves, R.string.intro_goal_calm),
            Triple(IntroGoal.TRAINING_HOBBY, R.drawable.ic_intro_fitness, R.string.intro_goal_training)
        )
    }
}
