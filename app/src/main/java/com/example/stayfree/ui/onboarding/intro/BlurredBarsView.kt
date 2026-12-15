package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * Seven soft, out-of-focus bars: a week of usage nobody has measured yet. They breathe
 * slowly, each a little out of step, so the card reads as "hidden" rather than empty.
 * Still with system animations off.
 */
class BlurredBarsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 255, 255, 255)
        maskFilter = BlurMaskFilter(5 * dp, BlurMaskFilter.Blur.NORMAL)
    }
    private var startedAt = 0L
    private var running = false

    init {
        // BlurMaskFilter draws only in software.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = ValueAnimator.areAnimatorsEnabled()
        startedAt = SystemClock.uptimeMillis()
        if (running) postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
    }

    override fun onDraw(canvas: Canvas) {
        val pad = 6 * dp
        val slot = (width - 2 * pad) / HEIGHTS.size
        val barW = slot * 0.52f
        val bottom = height - pad
        val maxH = height - 2 * pad
        val t = if (running) (SystemClock.uptimeMillis() - startedAt) / 1000.0 else 0.0
        HEIGHTS.forEachIndexed { i, base ->
            val breathe = 1f + 0.09f * sin(2 * PI * (t / BREATH_S) + i * 0.9).toFloat()
            val h = maxH * base * breathe
            val x = pad + i * slot + (slot - barW) / 2f
            canvas.drawRoundRect(x, bottom - h, x + barW, bottom, barW / 2.5f, barW / 2.5f, paint)
        }
        if (running) postInvalidateOnAnimation()
    }

    private companion object {
        val HEIGHTS = floatArrayOf(0.55f, 0.8f, 0.45f, 0.95f, 0.65f, 0.85f, 0.5f)
        const val BREATH_S = 3.2
    }
}
