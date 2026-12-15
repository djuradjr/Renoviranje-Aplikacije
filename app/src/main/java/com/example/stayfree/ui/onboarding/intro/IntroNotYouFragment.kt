package com.example.stayfree.ui.onboarding.intro

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.fragment.app.Fragment
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroNotYouBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Intro screen 6, "It's not you": the brain floats (±8 dp, ±1.5°, 4 s) in a teal glow
 * that breathes, while the three lines arrive one at a time. Plays the entrance once;
 * coming back shows it settled. With animations off everything simply stands still.
 */
class IntroNotYouFragment : Fragment(R.layout.fragment_intro_not_you) {

    private var binding: FragmentIntroNotYouBinding? = null
    private var float: ValueAnimator? = null
    private var breath: ObjectAnimator? = null
    private var played = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        played = savedInstanceState != null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroNotYouBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        b.btnContinue.setOnClickListener {
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.NOT_YOU)
        }
        if (!played) {
            played = true
            // The stage enters; the brain inside it floats, so the two never fight.
            enter(b.stage, 0, fromScale = 0.94f)
            enter(b.tvTitle, 350)
            enter(b.tvLineAlgorithm, 950)
            enter(b.tvLineTogether, 1550)
            enter(b.btnContinue, 2150)
            IntroSkip.onFirstTap(b.root) {
                IntroSkip.settle(b.stage, b.tvTitle, b.tvLineAlgorithm, b.tvLineTogether, b.btnContinue)
            }
        }
        float(b)
        breathe(b)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        float?.cancel()
        breath?.cancel()
        binding = null
    }

    /** One slow sine loop: up and down 8 dp, tilting ±1.5° a quarter-turn behind. */
    private fun float(b: FragmentIntroNotYouBinding) {
        val lift = 8 * resources.displayMetrics.density
        float = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val a = 2 * PI * (it.animatedValue as Float)
                b.ivBrain.translationY = (-lift * sin(a)).toFloat()
                b.ivBrain.rotation = (1.5 * cos(a)).toFloat()
            }
            start()
        }
    }

    private fun breathe(b: FragmentIntroNotYouBinding) {
        breath = ObjectAnimator.ofPropertyValuesHolder(
            b.glow,
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.55f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.06f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.06f)
        ).apply {
            duration = 2000
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    /** Fade + 10 dp rise; the brain also grows in slightly. */
    private fun enter(v: View, delayMs: Long, fromScale: Float = 1f) {
        v.alpha = 0f
        v.translationY = 10 * resources.displayMetrics.density
        v.scaleX = fromScale
        v.scaleY = fromScale
        v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setStartDelay(delayMs)
            .setDuration(if (v.id == R.id.stage) 700 else 550)
            .setInterpolator(DecelerateInterpolator(2f))
            .start()
    }
}
