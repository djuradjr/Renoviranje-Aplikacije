package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.stayfree.R
import kotlin.math.min
import kotlin.math.sin

/**
 * The "It works" mark: a teal ring draws itself (~1.2 s), a check strokes in, then a soft
 * glow breathes behind it for as long as the screen is up. [playAlmost] is the variant for
 * protection still off: a grey ring that stops short, no check, no glow.
 * With system animations off it shows the finished frame.
 */
class ReadyRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val teal = ContextCompat.getColor(context, R.color.skor_focus)
    private val idle = ContextCompat.getColor(context, R.color.skor_text_muted)

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE_DP * density
        color = ContextCompat.getColor(context, R.color.skor_line)
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE_DP * density
        strokeCap = Paint.Cap.ROUND
        color = teal
    }
    private val check = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = CHECK_DP * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = teal
    }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = CHECK_DP * density
        strokeCap = Paint.Cap.ROUND
        color = idle
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = idle }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)

    private val oval = RectF()
    private val checkPath = Path()
    private val checkPart = Path()
    private val measure = PathMeasure()

    private var ring = 0f        // 0..1 of the circle drawn
    private var checkDrawn = 0f  // 0..1 of the check stroked
    private var glowLevel = 0f   // 0..1, breathing
    private var almost = false
    private val animators = mutableListOf<ValueAnimator>()

    /** Ring, then check, then the glow starts breathing. */
    fun play() {
        stop()
        almost = false
        arc.color = teal
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ring = 1f; checkDrawn = 1f; glowLevel = 0.7f
            invalidate()
            return
        }
        ring = 0f; checkDrawn = 0f; glowLevel = 0f
        val ease = PathInterpolator(0.4f, 0f, 0.2f, 1f)
        animate(0f, 1f, RING_MS, 0, ease) { ring = it }
        animate(0f, 1f, CHECK_MS, RING_MS - 80, PathInterpolator(0.3f, 0f, 0.2f, 1f)) { checkDrawn = it }
        // Breathes from where the check lands, forever (cancelled on detach).
        breathe(RING_MS + CHECK_MS - 120)
    }

    private fun breathe(delay: Long) {
        animators += ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = delay
            duration = BREATH_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            var t = 0f
            addUpdateListener {
                t = it.animatedFraction
                // Fades in over the first breath, then 0.45..1.
                val wave = 0.725f + 0.275f * sin((t * 2 * Math.PI) - Math.PI / 2).toFloat()
                glowLevel = if (it.currentPlayTime < BREATH_MS) min(wave, t * 2f) else wave
                invalidate()
            }
            start()
        }
    }

    /** Protection still off: the ring stops at three quarters, grey, no check. */
    fun playAlmost() {
        stop()
        almost = true
        arc.color = idle
        checkDrawn = 0f
        glowLevel = 0f
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ring = ALMOST
            invalidate()
            return
        }
        ring = 0f
        animate(0f, ALMOST, RING_MS, 0, PathInterpolator(0.4f, 0f, 0.2f, 1f)) { ring = it }
    }

    /** Jump to the finished frame (a tap skips the entrance, or the view is recreated). */
    fun settle(wasAlmost: Boolean) {
        almost = wasAlmost
        arc.color = if (wasAlmost) idle else teal
        stop()
        ring = if (wasAlmost) ALMOST else 1f
        checkDrawn = if (wasAlmost) 0f else 1f
        if (!wasAlmost && ValueAnimator.areAnimatorsEnabled()) breathe(0) else if (!wasAlmost) glowLevel = 0.7f
        invalidate()
    }

    private fun animate(from: Float, to: Float, ms: Long, delay: Long, ease: android.animation.TimeInterpolator, set: (Float) -> Unit) {
        animators += ValueAnimator.ofFloat(from, to).apply {
            duration = ms
            startDelay = delay
            interpolator = ease
            addUpdateListener { set(it.animatedValue as Float); invalidate() }
            start()
        }
    }

    private fun stop() {
        animators.forEach { it.cancel() }
        animators.clear()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) / 2f * RING_SCALE
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val s = radius * 0.9f
        checkPath.reset()
        checkPath.moveTo(cx - s * 0.42f, cy + s * 0.02f)
        checkPath.lineTo(cx - s * 0.12f, cy + s * 0.32f)
        checkPath.lineTo(cx + s * 0.46f, cy - s * 0.30f)
        glow.shader = RadialGradient(
            cx, cy, min(w, h) / 2f,
            intArrayOf(ColorUtils.setAlphaComponent(teal, 0x66), ColorUtils.setAlphaComponent(teal, 0x22), 0),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (glowLevel > 0f) {
            glow.alpha = (255 * glowLevel).toInt()
            val cx = width / 2f
            val cy = height / 2f
            val scale = 0.92f + 0.08f * glowLevel
            canvas.save()
            canvas.scale(scale, scale, cx, cy)
            canvas.drawCircle(cx, cy, min(width, height) / 2f, glow)
            canvas.restore()
        }
        canvas.drawOval(oval, track)
        if (ring > 0f) canvas.drawArc(oval, -90f, 360f * ring, false, arc)
        if (almost && ring > 0f) drawAttention(canvas, ring / ALMOST)
        if (checkDrawn > 0f) {
            measure.setPath(checkPath, false)
            checkPart.reset()
            measure.getSegment(0f, measure.length * checkDrawn, checkPart, true)
            canvas.drawPath(checkPart, check)
        }
    }

    /** "!" in the middle of the unfinished ring: something is still to do. */
    private fun drawAttention(canvas: Canvas, level: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val s = oval.width() / 2f
        val alpha = (255 * level.coerceIn(0f, 1f)).toInt()
        mark.alpha = alpha
        canvas.drawLine(cx, cy - s * 0.36f, cx, cy + s * 0.10f, mark)
        dot.alpha = alpha
        canvas.drawCircle(cx, cy + s * 0.32f, CHECK_DP * density * 0.62f, dot)
    }

    private companion object {
        const val STROKE_DP = 6f
        const val CHECK_DP = 7f
        const val RING_SCALE = 0.62f
        const val ALMOST = 0.75f
        const val RING_MS = 1200L
        const val CHECK_MS = 420L
        const val BREATH_MS = 2600L
    }
}
