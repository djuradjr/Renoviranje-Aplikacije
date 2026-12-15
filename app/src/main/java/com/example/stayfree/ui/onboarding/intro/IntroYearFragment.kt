package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroYearBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import com.example.stayfree.domain.onboarding.RealVsGuess
import com.example.stayfree.domain.onboarding.YearFigures
import com.example.stayfree.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.NumberFormat

/**
 * Intro "Your year", right after usage access: the real daily time counted up ("4 h 52 min
 * a day", with "You guessed 4–6 h." small below), then the year fills square by square up
 * to the days it adds up to ("= 74 days a year"). Without access or data it shows the
 * guess from the hours screen instead. Plays once; coming back shows the finished picture.
 */
@AndroidEntryPoint
class IntroYearFragment : Fragment(R.layout.fragment_intro_year) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroYearBinding? = null
    private var countAnimator: ValueAnimator? = null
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

        val guess = viewModel.answers.value.phoneHours ?: PhoneHoursEstimate.FROM_2_TO_4
        // Hidden until the week is read, so the guess never flashes before the real time.
        b.root.alpha = 0f
        viewLifecycleOwner.lifecycleScope.launch {
            val real = if (PermissionUtils.hasUsageStatsPermission(requireContext())) {
                viewModel.weekReport().takeIf { it.hasData }?.let { (it.dailyAverageMs / 60_000L).toInt() }
            } else null
            val bound = binding ?: return@launch
            render(bound, guess, YearFigures.of(guess.hours, real))
            bound.root.alpha = 1f
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        countAnimator?.cancel()
        binding = null
    }

    private fun render(b: FragmentIntroYearBinding, guess: PhoneHoursEstimate, f: YearFigures) {
        b.tvLabel.setText(if (f.measured) R.string.intro_year_label_real else R.string.intro_year_label)
        b.tvGuess.isVisible = f.measured
        if (f.measured) b.tvGuess.text = guessLine(guess, f.verdict)
        b.tvEvery.isVisible = f.everyNthDay > 0
        if (f.everyNthDay > 0) b.tvEvery.text = getString(R.string.intro_year_every, f.everyNthDay)
        val days = f.daysPerYear

        if (played) {
            b.tvHours.text = timeText(f, f.minutesPerDay)
            b.tvDays.text = IntroText.daysLine(requireContext(), days)
            b.grid.show(days)
            return
        }
        played = true
        play(b, f, days)
        IntroSkip.onFirstTap(b.root) {
            countAnimator?.end()
            b.grid.show(days)
            b.tvDays.text = IntroText.daysLine(b.root.context, days)
            IntroSkip.settle(b.tvGuess, b.tvDays, b.tvEvery, b.btnContinue)
        }
    }

    /** ~1 s count of the time, then ~1.5 s of the year filling, then the rest rises in. */
    private fun play(b: FragmentIntroYearBinding, f: YearFigures, days: Int) {
        b.tvHours.text = timeText(f, 0)
        countAnimator = ValueAnimator.ofInt(0, f.minutesPerDay).apply {
            duration = COUNT_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                // Whole hours while counting a guess; the exact value (1.5 h) only at the end.
                val v = if (it.animatedFraction >= 1f) f.minutesPerDay
                else if (f.measured) it.animatedValue as Int
                else (it.animatedValue as Int) / 60 * 60
                binding?.tvHours?.text = timeText(f, v)
            }
            start()
        }
        if (f.measured) rise(b.tvGuess, COUNT_MS - 100)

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

    /**
     * The real time as "4 h 52 min" (units smaller than the numbers); the guess as "3 h"
     * (it can be 1.5); then " a day", small and muted.
     */
    private fun timeText(f: YearFigures, minutes: Int): CharSequence {
        val text = SpannableStringBuilder()
        if (f.measured) {
            val h = minutes / 60
            val m = minutes % 60
            if (h > 0) number(text, h.toString(), getString(R.string.intro_unit_h))
            if (h > 0 && m > 0) text.append(' ')
            if (m > 0 || h == 0) number(text, m.toString(), getString(R.string.intro_unit_min))
        } else {
            val hours = NumberFormat.getNumberInstance(resources.configuration.locales[0])
                .apply { maximumFractionDigits = 1 }
                .format(minutes / 60.0)
            text.append(getString(R.string.intro_year_hours_value, hours))
        }
        text.append(' ')
        val start = text.length
        text.append(getString(R.string.intro_year_per_day))
        text.setSpan(RelativeSizeSpan(PER_DAY_SCALE), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(ForegroundColorSpan(color(R.color.skor_text_muted)), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    private fun number(text: SpannableStringBuilder, value: String, unit: String) {
        text.append(value).append(NARROW_SPACE)
        val start = text.length
        text.append(unit)
        text.setSpan(RelativeSizeSpan(UNIT_SCALE), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** "You guessed 4–6 h." — kinder when the real time came out lower or about right. */
    private fun guessLine(guess: PhoneHoursEstimate, verdict: RealVsGuess.Verdict?): String {
        val label = getString(IntroText.guessLabel(guess))
            .replaceFirstChar { it.lowercase(resources.configuration.locales[0]) }
        return getString(
            when (verdict) {
                RealVsGuess.Verdict.LESS -> R.string.intro_year_guess_less
                RealVsGuess.Verdict.ABOUT -> R.string.intro_year_guess_about
                else -> R.string.intro_year_guess_more
            },
            label
        )
    }

    private fun color(id: Int) = ContextCompat.getColor(requireContext(), id)

    private companion object {
        const val COUNT_MS = 1000L
        const val GRID_DELAY_MS = 900L
        const val GRID_MS = 1500L
        const val RISE_DP = 10f
        /** " a day" at 22sp beside 64sp numbers. */
        const val PER_DAY_SCALE = 22f / 64f
        const val UNIT_SCALE = 0.62f
        const val NARROW_SPACE = ' '
    }
}
