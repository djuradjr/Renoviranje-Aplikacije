package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.graphics.drawable.Animatable
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroAttemptBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Intro screen 1: has the user tried to quit short-form content? The tap is acknowledged
 * on screen (teal fill, a check drawn in, the other answer fading; never a vibration),
 * then about a second later the next screen slides in. Coming back shows both answers
 * neutral again.
 */
@AndroidEntryPoint
class IntroAttemptFragment : Fragment(R.layout.fragment_intro_attempt) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroAttemptBinding? = null
    private var advancing: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroAttemptBinding.bind(view)
        binding = b
        b.btnYes.setOnClickListener { choose(tried = true) }
        b.btnNo.setOnClickListener { choose(tried = false) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    private fun choose(tried: Boolean) {
        if (advancing?.isActive == true) return
        val b = binding ?: return
        viewModel.answerTriedBefore(tried)

        val chosen = if (tried) Answer(b.btnYes, b.tvYes, b.ivYesCheck) else Answer(b.btnNo, b.tvNo, b.ivNoCheck)
        val other = if (tried) b.btnNo else b.btnYes
        b.btnYes.isClickable = false
        b.btnNo.isClickable = false

        chosen.button.isSelected = true
        tintLabel(chosen.label)
        drawCheck(chosen)
        other.animate().alpha(DIMMED).setDuration(300).start()
        if (tried) b.phone.stop()

        advancing = viewLifecycleOwner.lifecycleScope.launch {
            delay(ADVANCE_AFTER_MS)
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.ATTEMPT)
        }
    }

    private fun tintLabel(label: TextView) {
        val from = label.currentTextColor
        val to = ContextCompat.getColor(requireContext(), R.color.skor_on_focus)
        ValueAnimator.ofArgb(from, to).apply {
            duration = 250
            addUpdateListener { label.setTextColor(it.animatedValue as Int) }
            start()
        }
    }

    /** The label slides left so label + check stay centred together; the check draws itself. */
    private fun drawCheck(answer: Answer) {
        val gap = 10 * resources.displayMetrics.density
        val shift = (answer.check.width + gap) / 2f
        answer.label.animate().translationX(-shift).setDuration(250).start()
        answer.check.translationX = answer.label.width / 2f + gap + answer.check.width / 2f - shift
        answer.check.visibility = View.VISIBLE
        (answer.check.drawable as? Animatable)?.start()
    }

    private class Answer(val button: FrameLayout, val label: TextView, val check: ImageView)

    private companion object {
        const val ADVANCE_AFTER_MS = 1000L
        const val DIMMED = 0.4f
    }
}
