package com.example.stayfree.ui.onboarding.intro

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.core.content.ContextCompat
import com.example.stayfree.R
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate

/** Text pieces the intro screens share. */
internal object IntroText {

    /** The hours answer as the user picked it: "2–4 h". */
    fun guessLabel(guess: PhoneHoursEstimate) = when (guess) {
        PhoneHoursEstimate.UNDER_2 -> R.string.intro_hours_under_2
        PhoneHoursEstimate.FROM_2_TO_4 -> R.string.intro_hours_2_4
        PhoneHoursEstimate.FROM_4_TO_6 -> R.string.intro_hours_4_6
        PhoneHoursEstimate.FROM_6_TO_8 -> R.string.intro_hours_6_8
        PhoneHoursEstimate.OVER_8 -> R.string.intro_hours_over_8
    }

    /** "4 h 52 min", "3 h" or "45 min". */
    fun duration(context: Context, minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> context.getString(R.string.intro_duration_hm, h, m)
            h > 0 -> context.getString(R.string.intro_duration_h, h)
            else -> context.getString(R.string.intro_duration_m, m)
        }
    }

    /**
     * "= 46 days a year", the number big and orange. The words follow [finalDays] so they
     * don't flip between singular and plural while [count] runs.
     */
    fun daysLine(context: Context, count: Int, finalDays: Int = count, numberSp: Int = 48): CharSequence {
        val res = context.resources
        val phrase = res.getQuantityString(R.plurals.intro_year_days, finalDays, finalDays)
        val target = finalDays.toString()
        val at = phrase.indexOf(target)
        val shown = if (at >= 0) phrase.replaceRange(at, at + target.length, count.toString()) else phrase
        return SpannableStringBuilder("= ").apply {
            setSpan(
                ForegroundColorSpan(ContextCompat.getColor(context, R.color.skor_text_muted)),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            val base = length
            append(shown)
            if (at >= 0) {
                val start = base + at
                val end = start + count.toString().length
                setSpan(
                    ForegroundColorSpan(ContextCompat.getColor(context, R.color.skor_distraction)),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                setSpan(AbsoluteSizeSpan(numberSp, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }
}
