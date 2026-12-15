package com.example.stayfree.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.stayfree.R
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A year as 365 small squares, row by row; the first [days] of them lit in the
 * distraction colour. [animateTo] moves the lit edge as a soft wave (cells ahead of
 * the front fade and grow in, or fade out when the count drops), reporting the count
 * it has reached so a number beside it can follow.
 *
 * Squares are [CELL_DP] with [GAP_DP] gaps and shrink to fit a smaller box. With
 * system animations off the change lands at once.
 */
class YearGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val emptyColor = ContextCompat.getColor(context, R.color.skor_grid_empty)
    private val litColor = ContextCompat.getColor(context, R.color.skor_distraction)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var cell = CELL_DP * dp
    private var gap = GAP_DP * dp

    /** Where the last change started and ends; [progress] runs 0 → 1 between them. */
    private var fromDays = 0
    private var toDays = 0
    private var progress = 1f
    private var animator: ValueAnimator? = null

    /** The lit count the grid shows, or is heading to. */
    val days: Int get() = toDays

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wantW = (COLUMNS * CELL_DP + (COLUMNS - 1) * GAP_DP) * dp
        val wantH = (ROWS * CELL_DP + (ROWS - 1) * GAP_DP) * dp
        val w = resolveSize(wantW.roundToInt() + paddingLeft + paddingRight, widthMeasureSpec)
        val h = resolveSize(wantH.roundToInt() + paddingTop + paddingBottom, heightMeasureSpec)
        // One scale for both axes, so squares stay square.
        val scale = min(
            1f,
            min((w - paddingLeft - paddingRight) / wantW, (h - paddingTop - paddingBottom) / wantH)
        ).coerceAtLeast(0.2f)
        cell = CELL_DP * dp * scale
        gap = GAP_DP * dp * scale
        val gridW = COLUMNS * cell + (COLUMNS - 1) * gap
        val gridH = ROWS * cell + (ROWS - 1) * gap
        setMeasuredDimension(
            resolveSize((gridW + paddingLeft + paddingRight).roundToInt(), widthMeasureSpec),
            resolveSize((gridH + paddingTop + paddingBottom).roundToInt(), heightMeasureSpec)
        )
    }

    /** Shows [days] lit at once. */
    fun show(days: Int) {
        animator?.cancel()
        fromDays = days.coerceIn(0, TOTAL)
        toDays = fromDays
        progress = 1f
        invalidate()
    }

    /**
     * Moves the lit edge from what is shown now to [days] over [durationMs];
     * [onCount] gets the count reached on every frame and finally [days] itself.
     */
    fun animateTo(days: Int, durationMs: Long, startDelayMs: Long = 0, onCount: ((Int) -> Unit)? = null) {
        val target = days.coerceIn(0, TOTAL)
        val start = shownNow()
        animator?.cancel()
        fromDays = start
        toDays = target
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            startDelay = startDelayMs
            interpolator = WAVE_EASE
            addUpdateListener {
                progress = it.animatedValue as Float
                onCount?.invoke(countAt(progress))
                invalidate()
            }
            start()
        }
        if (start == target) onCount?.invoke(target)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        // Never leave a half-drawn year behind: land on the target.
        animator?.cancel()
        progress = 1f
    }

    override fun onDraw(canvas: Canvas) {
        val left = paddingLeft + (width - paddingLeft - paddingRight - (COLUMNS * cell + (COLUMNS - 1) * gap)) / 2f
        val top = paddingTop + (height - paddingTop - paddingBottom - (ROWS * cell + (ROWS - 1) * gap)) / 2f
        val radius = RADIUS_DP * dp * (cell / (CELL_DP * dp))
        for (i in 0 until TOTAL) {
            val lit = litAmount(i)
            val col = i % COLUMNS
            val row = i / COLUMNS
            val cx = left + col * (cell + gap) + cell / 2f
            val cy = top + row * (cell + gap) + cell / 2f
            // A lighting cell grows in from 70%; a settled one is full size.
            val half = cell / 2f * (if (lit in 0.001f..0.999f) 0.7f + 0.3f * lit else 1f)
            paint.color = ColorUtils.blendARGB(emptyColor, litColor, lit)
            canvas.drawRoundRect(cx - half, cy - half, cx + half, cy + half, radius, radius, paint)
        }
    }

    /** 0 = empty, 1 = lit, in between while the wave passes cell [i]. */
    private fun litAmount(i: Int): Float {
        val low = min(fromDays, toDays)
        val high = maxOf(fromDays, toDays)
        if (i < low) return 1f
        if (i >= high) return 0f
        val span = high - low
        val front = progress * (span + EDGE)
        return if (toDays >= fromDays) {
            ((front - (i - low)) / EDGE).coerceIn(0f, 1f)
        } else {
            1f - ((front - (high - 1 - i)) / EDGE).coerceIn(0f, 1f)
        }
    }

    private fun countAt(p: Float): Int {
        if (p >= 1f) return toDays
        val moved = (p * (kotlin.math.abs(toDays - fromDays) + EDGE)).coerceAtMost(kotlin.math.abs(toDays - fromDays).toFloat())
        return if (toDays >= fromDays) fromDays + moved.toInt() else fromDays - moved.toInt()
    }

    /** Where the edge is right now, so a new change starts from what is on screen. */
    private fun shownNow(): Int = if (progress >= 1f) toDays else countAt(progress)

    companion object {
        const val COLUMNS = 19
        const val TOTAL = 365
        val ROWS = ceil(TOTAL / COLUMNS.toFloat()).toInt()
        const val CELL_DP = 10f
        const val GAP_DP = 3f
        const val RADIUS_DP = 2f
        /** How many cells the soft front spans. */
        private const val EDGE = 8f
        private val WAVE_EASE = PathInterpolator(0.45f, 0f, 0.2f, 1f)
    }
}
