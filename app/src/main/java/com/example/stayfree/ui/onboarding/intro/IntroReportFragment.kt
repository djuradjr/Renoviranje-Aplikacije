package com.example.stayfree.ui.onboarding.intro

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroReportBinding
import com.example.stayfree.databinding.ItemIntroTopAppBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import com.example.stayfree.domain.onboarding.PhoneYear
import com.example.stayfree.domain.onboarding.RealVsGuess
import com.example.stayfree.domain.onboarding.UsageHistory
import com.example.stayfree.util.AppInfoUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Intro screen 5, "The real number" (only with usage access and a week of data): the
 * guess against the measured daily average as two meters, the year grid moving from the
 * guessed days to the real ones, and the three apps that took the most. Never scolds:
 * less than guessed is "a good start". Plays once; coming back shows the result.
 */
@AndroidEntryPoint
class IntroReportFragment : Fragment(R.layout.fragment_intro_report) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroReportBinding? = null
    private var played = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        played = savedInstanceState != null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroReportBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        b.btnContinue.setOnClickListener {
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.REPORT)
        }
        // Hidden until the week is read (already cached by the step that led here).
        b.content.alpha = 0f
        viewLifecycleOwner.lifecycleScope.launch {
            val report = viewModel.weekReport()
            val bound = binding ?: return@launch
            bound.content.alpha = 1f
            render(bound, report, animate = !played)
            fitGrid(bound)
            played = true
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    private fun render(b: FragmentIntroReportBinding, report: UsageHistory.Report, animate: Boolean) {
        val ctx = requireContext()
        val guessHours = (viewModel.answers.value.phoneHours ?: PhoneHoursEstimate.FROM_2_TO_4).hours
        val guessMin = (guessHours * 60).roundToInt()
        val realMin = (report.dailyAverageMs / 60_000L).toInt()
        val scale = maxOf(guessMin, realMin, 1).toFloat()

        // The guess is grey, the measured time orange: it is the distraction.
        b.meterGuess.setFillColor(ColorUtils.setAlphaComponent(color(R.color.skor_text_muted), 0x8C))
        b.tvGuessValue.text = IntroText.duration(ctx, guessMin)
        val days = report.measuredDays.coerceAtLeast(1)
        b.tvRealLabel.text = resources.getQuantityString(R.plurals.intro_report_real, days, days)
        b.tvRealValue.text = IntroText.duration(ctx, realMin)
        b.tvVerdict.text = when (RealVsGuess.verdict(guessMin, realMin)) {
            RealVsGuess.Verdict.LESS -> getString(R.string.intro_report_less)
            RealVsGuess.Verdict.ABOUT -> getString(R.string.intro_report_about)
            RealVsGuess.Verdict.MORE -> getString(
                R.string.intro_report_more, IntroText.duration(ctx, RealVsGuess.gapMinutes(guessMin, realMin))
            )
        }

        val guessDays = PhoneYear.daysPerYear(guessHours)
        val realDays = PhoneYear.daysPerYear(realMin)
        val apps = bindApps(b, report)

        if (!animate) {
            b.meterGuess.show(guessMin / scale)
            b.meterReal.show(realMin / scale)
            b.grid.show(realDays)
            b.tvDays.text = IntroText.daysLine(ctx, realDays, numberSp = DAYS_SP)
            apps.forEach { (meter, fraction) -> meter.show(fraction) }
            return
        }

        b.meterGuess.fillTo(guessMin / scale, durationMs = 800, startDelayMs = 250)
        b.meterReal.fillTo(realMin / scale, durationMs = 1000, startDelayMs = 650)
        rise(b.tvVerdict, 1500)

        // The year starts from the guess, then grows (or shrinks) to the real days.
        b.grid.show(guessDays)
        b.tvDays.text = IntroText.daysLine(ctx, guessDays, finalDays = realDays, numberSp = DAYS_SP)
        b.grid.animateTo(realDays, durationMs = 1400, startDelayMs = 1700) { count ->
            binding?.let { it.tvDays.text = IntroText.daysLine(it.root.context, count, finalDays = realDays, numberSp = DAYS_SP) }
        }

        rise(b.cardApps, 2600)
        apps.forEachIndexed { i, (meter, fraction) ->
            meter.fillTo(fraction, durationMs = 700, startDelayMs = 2900L + i * 160)
        }

        IntroSkip.onFirstTap(b.root, b.scroll) {
            b.meterGuess.show(guessMin / scale)
            b.meterReal.show(realMin / scale)
            b.grid.show(realDays)
            b.tvDays.text = IntroText.daysLine(ctx, realDays, numberSp = DAYS_SP)
            apps.forEach { (meter, fraction) -> meter.show(fraction) }
            IntroSkip.settle(b.tvVerdict, b.cardApps)
        }
    }

    /** The top three apps, as per-day averages; returns each meter with its fill. */
    private fun bindApps(b: FragmentIntroReportBinding, report: UsageHistory.Report) =
        report.topApps.take(TOP_APPS).let { top ->
            b.appsList.removeAllViews()
            b.cardApps.isVisible = top.isNotEmpty()
            val days = report.measuredDays.coerceAtLeast(1)
            val most = top.firstOrNull()?.totalMs?.coerceAtLeast(1L) ?: 1L
            val inflater = LayoutInflater.from(b.root.context)
            top.map { app ->
                val row = ItemIntroTopAppBinding.inflate(inflater, b.appsList, false)
                row.tvName.text = app.label
                row.tvTime.text = IntroText.duration(b.root.context, (app.totalMs / days / 60_000L).toInt())
                AppInfoUtils.getAppIcon(b.root.context, app.packageName)?.let(row.ivIcon::setImageDrawable)
                b.appsList.addView(row.root)
                row.meter to (app.totalMs.toFloat() / most)
            }
        }

    /**
     * On a short screen the year grid gives up height first, so the top apps still fit
     * above the button without scrolling; below [MIN_GRID_DP] the page scrolls instead.
     */
    private fun fitGrid(b: FragmentIntroReportBinding) {
        b.content.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View, l: Int, t: Int, r: Int, bottom: Int, ol: Int, ot: Int, or: Int, ob: Int
            ) {
                v.removeOnLayoutChangeListener(this)
                val overflow = b.content.height - b.scroll.height
                if (overflow <= 0) return
                val min = (MIN_GRID_DP * resources.displayMetrics.density).toInt()
                val lp = b.grid.layoutParams
                lp.height = (b.grid.height - overflow).coerceAtLeast(min)
                b.grid.layoutParams = lp
            }
        })
    }

    private fun rise(v: View, delayMs: Long) {
        v.alpha = 0f
        v.translationY = 10 * resources.displayMetrics.density
        v.animate().alpha(1f).translationY(0f)
            .setStartDelay(delayMs)
            .setDuration(450)
            .setInterpolator(DecelerateInterpolator(2f))
            .start()
    }

    private fun color(id: Int) = ContextCompat.getColor(requireContext(), id)

    private companion object {
        const val TOP_APPS = 3
        const val DAYS_SP = 40
        const val MIN_GRID_DP = 64
    }
}
