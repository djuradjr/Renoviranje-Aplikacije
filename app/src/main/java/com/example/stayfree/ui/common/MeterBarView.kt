package com.example.stayfree.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.example.stayfree.R

/**
 * A rounded horizontal meter: an empty track with a fill from the left. [fillTo]
 * grows the fill smoothly; with system animations off it lands at once.
 */
class MeterBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.skor_grid_empty)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.skor_distraction)
    }
    private var fraction = 0f
    private var animator: ValueAnimator? = null

    fun setFillColor(@ColorInt color: Int) {
        fill.color = color
        invalidate()
    }

    fun show(to: Float) {
        animator?.cancel()
        fraction = to.coerceIn(0f, 1f)
        invalidate()
    }

    fun fillTo(to: Float, durationMs: Long = 800, startDelayMs: Long = 0) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(fraction, to.coerceIn(0f, 1f)).apply {
            duration = durationMs
            startDelay = startDelayMs
            interpolator = EASE
            addUpdateListener {
                fraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.end()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val r = h / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, track)
        if (fraction > 0f) {
            // Never narrower than a dot, so a small value is still visible.
            val w = (width * fraction).coerceAtLeast(h)
            canvas.drawRoundRect(0f, 0f, w, h, r, r, fill)
        }
    }

    private companion object {
        val EASE = PathInterpolator(0.2f, 0f, 0f, 1f)
    }
}
