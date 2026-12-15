package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.example.stayfree.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Intro screen 1 illustration: a phone endlessly swiping through short videos, with a
 * teal glow behind it. Drawn by hand and driven by the frame clock, so it needs no
 * library. [stop] plays a failed swipe (the card lifts and falls back) and freezes it.
 *
 * With system animations turned off the phone is a still frame and [stop] is instant.
 */
class ShortsPhoneView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val dp = resources.displayMetrics.density

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFF0D0D0D.toInt(); strokeWidth = 5 * dp
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF070707.toInt() }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFF343434.toInt(); strokeWidth = 2 * dp
    }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 10 * resources.displayMetrics.scaledDensity
        color = Color.argb(217, 255, 255, 255)
        typeface = ResourcesCompat.getFont(context, R.font.archivo)?.let { Typeface.create(it, Typeface.BOLD) }
            ?: Typeface.DEFAULT_BOLD
    }
    private val label = context.getString(R.string.intro_art_for_you)

    private val phone = RectF()
    private val screen = RectF()
    private val screenClip = Path()
    private val heart = Path()
    private var cardShaders: List<Shader> = emptyList()

    /** Animation clock; null = a still frame. */
    private var startedAt = 0L
    private var running = false
    /** Set by [stop]: the time it was called and where the feed was then. */
    private var stoppedAt = 0L
    private var stopFrom = 0f
    private var stopGlow = 1f
    private var stopDot = 0f
    private var stopProgress = 0f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val wanted = (DESIGN_HEIGHT_DP * dp).roundToInt()
        val h = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            MeasureSpec.AT_MOST -> min(wanted, MeasureSpec.getSize(heightMeasureSpec))
            else -> wanted
        }
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // The phone keeps its 166×330 proportions, drawn 15% larger; it shrinks only on short screens.
        val scale = min(MAX_SCALE, (h - 10 * dp) / (PHONE_H_DP * dp)).coerceAtLeast(0.3f)
        labelPaint.textSize = 10 * resources.displayMetrics.scaledDensity * scale
        val pw = PHONE_W_DP * dp * scale
        val ph = PHONE_H_DP * dp * scale
        val left = (w - pw) / 2f
        val top = (h - ph) / 2f
        phone.set(left, top, left + pw, top + ph)
        val inset = edgePaint.strokeWidth
        screen.set(phone.left + inset, phone.top + inset, phone.right - inset, phone.bottom - inset)
        screenClip.reset()
        val r = RADIUS_DP * dp * scale
        screenClip.addRoundRect(screen, r - inset, r - inset, Path.Direction.CW)

        val glowR = GLOW_DIAMETER_DP * dp * scale / 2f
        glowPaint.shader = RadialGradient(
            w / 2f, h / 2f, glowR,
            intArrayOf(teal(0.55f), teal(0.12f), teal(0f)),
            floatArrayOf(0f, 0.45f, 0.70f),
            Shader.TileMode.CLAMP
        )
        cardShaders = CARD_COLORS.map { (from, to) -> gradient165(screen.width(), screen.height(), from, to) }
        buildHeart(9 * dp * scale)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (stoppedAt == 0L && animationsEnabled()) {
            running = true
            startedAt = SystemClock.uptimeMillis()
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
    }

    /** Ends the loop: the current card lifts ~22% and falls back, the dot fades, the glow settles at full. */
    fun stop() {
        if (stoppedAt != 0L) return
        val now = SystemClock.uptimeMillis()
        val frame = if (running) frameAt(now - startedAt) else STILL
        stopFrom = frame.position
        stopGlow = frame.glow
        stopDot = frame.dotAlpha
        stopProgress = frame.progress
        stoppedAt = now
        if (!animationsEnabled()) stoppedAt = now - STOP_MS
        running = true
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val frame = when {
            stoppedAt != 0L -> stopFrameAt(now - stoppedAt)
            running -> frameAt(now - startedAt)
            else -> STILL
        }

        glowPaint.alpha = (frame.glow * 255).roundToInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)

        val r = RADIUS_DP * dp * (phone.height() / (PHONE_H_DP * dp))
        canvas.drawRoundRect(phone, r, r, bodyPaint)
        canvas.drawRoundRect(
            phone.left - 3.5f * dp, phone.top - 3.5f * dp, phone.right + 3.5f * dp, phone.bottom + 3.5f * dp,
            r + 3.5f * dp, r + 3.5f * dp, ringPaint
        )

        canvas.save()
        canvas.clipPath(screenClip)
        val base = floor(frame.position).toInt()
        val offset = frame.position - base
        for (k in 0..1) {
            val y = screen.top + (k - offset) * screen.height()
            drawCard(canvas, base + k, y, if (k == 0) frame.progress else 0f)
        }
        if (frame.dotAlpha > 0f) drawDot(canvas, frame)
        canvas.restore()
        canvas.drawRoundRect(phone, r, r, edgePaint)

        if (running) {
            if (stoppedAt != 0L && now - stoppedAt >= STOP_MS) running = false
            postInvalidateOnAnimation()
        }
    }

    private fun drawCard(canvas: Canvas, index: Int, top: Float, progress: Float) {
        val w = screen.width()
        val h = screen.height()
        val s = h / (PHONE_H_DP * dp)
        canvas.save()
        canvas.translate(screen.left, top)
        cardPaint.shader = cardShaders[Math.floorMod(index, cardShaders.size)]
        canvas.drawRect(0f, 0f, w, h, cardPaint)

        canvas.drawText(label, w / 2f, 24 * dp * s, labelPaint)

        // Right column: liked heart, then two empty buttons.
        val cx = w - 20 * dp * s
        val cy = h * 0.52f
        canvas.save()
        canvas.translate(cx, cy)
        fill.color = HEART
        canvas.drawPath(heart, fill)
        canvas.restore()
        stroke.color = Color.argb(191, 255, 255, 255)
        stroke.strokeWidth = 1.6f * dp * s
        canvas.drawCircle(cx, cy + 34 * dp * s, 9 * dp * s, stroke)
        canvas.drawCircle(cx, cy + 68 * dp * s, 9 * dp * s, stroke)

        // Bottom left: avatar and two caption lines.
        val left = 14 * dp * s
        fill.color = Color.argb(140, 255, 255, 255)
        canvas.drawCircle(left + 11 * dp * s, h - 66 * dp * s, 11 * dp * s, fill)
        fill.color = Color.argb(115, 255, 255, 255)
        bar(canvas, left, h - 44 * dp * s, 96 * dp * s)
        fill.color = Color.argb(77, 255, 255, 255)
        bar(canvas, left, h - 32 * dp * s, 64 * dp * s)

        // Playback progress along the bottom edge.
        val barH = 2 * dp
        fill.color = Color.argb(51, 255, 255, 255)
        canvas.drawRect(0f, h - barH, w, h, fill)
        if (progress > 0f) {
            fill.color = Color.WHITE
            canvas.drawRect(0f, h - barH, w * progress, h, fill)
        }
        canvas.restore()
    }

    private fun bar(canvas: Canvas, x: Float, y: Float, w: Float) {
        val h = 6 * dp * (screen.height() / (PHONE_H_DP * dp))
        canvas.drawRoundRect(x, y, x + w, y + h, h / 2, h / 2, fill)
    }

    private fun drawDot(canvas: Canvas, frame: Frame) {
        val s = screen.height() / (PHONE_H_DP * dp)
        val x = screen.left + screen.width() * 0.56f
        val y = screen.bottom - 54 * dp * s - frame.dotRise * 160 * dp * s
        val radius = 13 * dp * s
        fill.color = Color.argb((frame.dotAlpha * 89).roundToInt(), 255, 255, 255)
        canvas.drawCircle(x, y, radius, fill)
        stroke.color = Color.argb((frame.dotAlpha * 153).roundToInt(), 255, 255, 255)
        stroke.strokeWidth = 1.5f * dp
        canvas.drawCircle(x, y, radius, stroke)
    }

    private fun buildHeart(size: Float) {
        heart.reset()
        // Two lobes and a point, centred on the origin.
        heart.moveTo(0f, size * 0.9f)
        heart.cubicTo(-size * 1.3f, size * 0.05f, -size * 1.05f, -size * 1.05f, 0f, -size * 0.45f)
        heart.cubicTo(size * 1.05f, -size * 1.05f, size * 1.3f, size * 0.05f, 0f, size * 0.9f)
        heart.close()
    }

    private fun gradient165(w: Float, h: Float, from: Int, to: Int): Shader {
        // CSS linear-gradient(165deg): runs down and slightly to the right.
        val a = Math.toRadians(165.0)
        val dx = sin(a).toFloat()
        val dy = (-cos(a)).toFloat()
        val half = (kotlin.math.abs(w * dx) + kotlin.math.abs(h * dy)) / 2f
        val cx = w / 2f
        val cy = h / 2f
        return LinearGradient(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half, from, to, Shader.TileMode.CLAMP)
    }

    private fun animationsEnabled(): Boolean {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
    }

    private data class Frame(
        val position: Float,
        val progress: Float,
        val glow: Float,
        val dotAlpha: Float,
        val dotRise: Float
    )

    /** The endless loop: hold a card, then swipe to the next with a touch dot rising. */
    private fun frameAt(elapsed: Long): Frame {
        val cycle = elapsed / PERIOD_MS
        val t = (elapsed % PERIOD_MS).toFloat()
        val swipe = ((t - HOLD_MS) / SWIPE_MS).coerceIn(0f, 1f)
        val position = cycle + easeInOut(swipe)
        val progress = (t / HOLD_MS).coerceAtMost(1f)
        val dotIn = ((t - (HOLD_MS - 150)) / 150f).coerceIn(0f, 1f)
        val dotOut = 1f - ((swipe - 0.6f) / 0.4f).coerceIn(0f, 1f)
        val glow = 0.9f + 0.1f * sin(2 * PI * elapsed / GLOW_MS).toFloat()
        return Frame(position, progress, glow, dotIn * dotOut, easeInOut(swipe))
    }

    /** After [stop]: settle on the nearest card, lift it ~22% and drop it back. */
    private fun stopFrameAt(sinceStop: Long): Frame {
        val t = (sinceStop.toFloat() / STOP_MS).coerceIn(0f, 1f)
        val target = stopFrom.roundToInt().toFloat()
        val settle = (stopFrom - target) * (1f - easeInOut(t))
        val lift = 0.22f * sin(PI * t).toFloat()
        val glowT = (sinceStop / 300f).coerceIn(0f, 1f)
        val dot = stopDot * (1f - (sinceStop / 150f).coerceIn(0f, 1f))
        return Frame(target + settle + lift, stopProgress, stopGlow + (1f - stopGlow) * glowT, dot, 1f)
    }

    private fun easeInOut(x: Float): Float =
        if (x < 0.5f) 4 * x * x * x else 1 - ((-2 * x + 2).let { it * it * it }) / 2

    private fun teal(alpha: Float) = Color.argb((alpha * 255).roundToInt(), 0x3F, 0xBF, 0xA3)

    private companion object {
        const val DESIGN_HEIGHT_DP = 390f
        /** The phone is drawn 15% larger than its 166×330 design (≈190×378dp). */
        const val MAX_SCALE = 1.15f
        const val PHONE_W_DP = 166f
        const val PHONE_H_DP = 330f
        const val RADIUS_DP = 30f
        const val GLOW_DIAMETER_DP = 330f
        const val HOLD_MS = 750L
        const val SWIPE_MS = 450f
        const val PERIOD_MS = 1200L
        const val GLOW_MS = 2400.0
        const val STOP_MS = 600L
        val HEART = 0xFFFF6B35.toInt()
        val STILL = Frame(position = 0f, progress = 0.4f, glow = 1f, dotAlpha = 0f, dotRise = 0f)
        val CARD_COLORS = listOf(
            0xFF3B4F63.toInt() to 0xFF141C24.toInt(),
            0xFF5A3F63.toInt() to 0xFF1D1424.toInt(),
            0xFF63503B.toInt() to 0xFF241C14.toInt(),
            0xFF3B6356.toInt() to 0xFF14241F.toInt(),
            0xFF633B45.toInt() to 0xFF241418.toInt()
        )
    }
}
