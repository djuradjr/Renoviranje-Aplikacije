package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroYearBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import com.example.stayfree.domain.onboarding.PhoneYear
import dagger.hilt.android.AndroidEntryPoint
import java.text.NumberFormat

/**
 * Intro screen 3, "Your year": the guess from screen 2 counted up ("3 h a day"), then
 * the year fills square by square up to the days it adds up to ("= 46 days a year").
 * Plays once; coming back shows the finished picture.
 */
@AndroidEntryPoint
class IntroYearFragment : Fragment(R.layout.fragment_intro_year) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroYearBinding? = null
    private var hoursAnimator: ValueAnimator? = null
    private var played = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        played = savedInstanceState != null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroYearBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        b.btnContinue.setOnClickListener {
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.YEAR)
        }

        val hours = (viewModel.answers.value.phoneHours ?: PhoneHoursEstimate.FROM_2_TO_4).hours
        val days = PhoneYear.daysPerYear(hours)
        b.tvEvery.text = getString(R.string.intro_year_every, PhoneYear.everyNthDay(hours))

        if (played) {
            b.tvHours.text = hoursText(hours)
            b.tvDays.text = IntroText.daysLine(requireContext(), days)
            b.grid.show(days)
        } else {
            played = true
            play(b, hours, days)
            IntroSkip.onFirstTap(b.root) {
                hoursAnimator?.end()
                b.grid.show(days)
                b.tvDays.text = IntroText.daysLine(b.root.context, days)
                IntroSkip.settle(b.tvDays, b.tvEvery, b.btnContinue)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        hoursAnimator?.cancel()
        binding = null
    }

    /** ~1 s count of the hours, then ~1.5 s of the year filling, then the rest rises in. */
    private fun play(b: FragmentIntroYearBinding, hours: Double, days: Int) {
        b.tvHours.text = hoursText(0.0)
        hoursAnimator = ValueAnimator.ofFloat(0f, hours.toFloat()).apply {
            duration = HOURS_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                val v = it.animatedValue as Float
                // Whole hours while counting; the exact guess (1.5) only at the end.
                b.tvHours.text = hoursText(if (it.animatedFraction >= 1f) hours else v.toInt().toDouble())
            }
            start()
        }

        b.grid.show(0)
        b.tvDays.text = IntroText.daysLine(requireContext(), 0, finalDays = days)
        rise(b.tvDays, GRID_DELAY_MS - 150)
        b.grid.animateTo(days, GRID_MS, startDelayMs = GRID_DELAY_MS) { count ->
            binding?.let { it.tvDays.text = IntroText.daysLine(it.root.context, count, finalDays = days) }
        }
        rise(b.tvEvery, GRID_DELAY_MS + GRID_MS)
        rise(b.btnContinue, GRID_DELAY_MS + GRID_MS + 200)
    }

    private fun rise(v: View, delayMs: Long) {
        v.alpha = 0f
        v.translationY = RISE_DP * resources.displayMetrics.density
        v.animate().alpha(1f).translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(450)
            .setInterpolator(DecelerateInterpolator(2f))
            .start()
    }

    /** "3 h" big, " a day" small and muted. */
    private fun hoursText(hours: Double): CharSequence {
        val number = NumberFormat.getNumberInstance(resources.configuration.locales[0])
            .apply { maximumFractionDigits = 1 }
            .format(hours)
        val big = getString(R.string.intro_year_hours_value, number)
        return SpannableStringBuilder(big).apply {
            append(' ')
            val start = length
            append(getString(R.string.intro_year_per_day))
            setSpan(AbsoluteSizeSpan(22, true), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(color(R.color.skor_text_muted)), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun color(id: Int) = ContextCompat.getColor(requireContext(), id)

    private companion object {
        const val HOURS_MS = 1000L
        const val GRID_DELAY_MS = 900L
        const val GRID_MS = 1500L
        const val RISE_DP = 10f
    }
}
