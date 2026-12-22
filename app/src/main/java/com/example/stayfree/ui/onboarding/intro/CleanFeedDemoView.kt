package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.example.stayfree.R
import kotlin.math.min

/**
 * The clean feed, acted out in an abstract phone of our own design (grey bars for text,
 * gradients for pictures, nothing of any real app's UI). One 8 s loop:
 *  1. the following-only feed scrolls down to its end card ("That's it for now"),
 *  2. it crossfades into a chat where bubbles arrive, one of them a sent Reel,
 *  3. a toast says only that Reel plays, then it all starts over.
 * A network without a feed or without messages plays only its own [scene].
 * [onCaption] reports which of the three captions belongs under the phone. Taps don't
 * stop it. With system animations off it shows one still frame.
 */
class CleanFeedDemoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Scene(val from: Float, val to: Float, val still: Float) {
        FEED_THEN_CHAT(0f, 8000f, 3000f),
        FEED(0f, 5000f, 3000f),
        /** From the crossfade into the chat to the one out of it. */
        CHAT(3400f, 8000f, 7000f)
    }

    /** What the loop acts out; changing it starts the loop over. */
    var scene = Scene.FEED_THEN_CHAT
        set(value) {
            if (field == value) return
            field = value
            if (isAttachedToWindow) play()
        }

    /** 0 = only people you follow, 1 = the feed ends, 2 = messages work. */
    var onCaption: ((Int) -> Unit)? = null
    private var caption = -1

    var endTitle = ""
    var endSubtitle = ""
    var chatName = ""
    var toast = ""

    private val dp = resources.displayMetrics.density
    private var t = 0f
    private var animator: ValueAnimator? = null

    private val teal = ContextCompat.getColor(context, R.color.skor_focus)
    private val textColor = ContextCompat.getColor(context, R.color.skor_text)
    private val muted = ContextCompat.getColor(context, R.color.skor_text_muted)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val regular = ResourcesCompat.getFont(context, R.font.archivo_400) ?: Typeface.DEFAULT
    private val bold = ResourcesCompat.getFont(context, R.font.archivo_700) ?: Typeface.DEFAULT_BOLD
    // Linear + subpixel keep the letter spacing true on the scaled canvas.
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
    private val rect = RectF()
    private val path = Path()

    /** Picture gradients: calm, never orange (orange is for distraction only). */
    private val pictures = listOf(
        intArrayOf(0xFF1F6F64.toInt(), 0xFF14304A.toInt()),
        intArrayOf(0xFF4B3B8C.toInt(), 0xFF1A1F3D.toInt()),
        intArrayOf(0xFF2D5B7A.toInt(), 0xFF22183A.toInt())
    )
    private val shaders = HashMap<Int, Shader>()

    // Layout in design dp: the phone is 210 x 450, the screen inset 7.
    private var scale = 1f
    private var originX = 0f
    private var originY = 0f

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        play()
    }

    private fun play() {
        animator?.cancel()
        animator = null
        t = scene.from
        if (!ValueAnimator.areAnimatorsEnabled()) {
            t = scene.still
            report(captionAt(t))
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(scene.from, scene.to).apply {
            duration = (scene.to - scene.from).toLong()
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                t = it.animatedValue as Float
                report(captionAt(t))
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        scale = min(1f, min(w / (PHONE_W * dp), h / (PHONE_H * dp)))
        originX = (w - PHONE_W * dp * scale) / 2f
        originY = (h - PHONE_H * dp * scale) / 2f
    }

    private fun report(index: Int) {
        if (index != caption) {
            caption = index
            onCaption?.invoke(index)
        }
    }

    private fun captionAt(t: Float) = when {
        scene == Scene.CHAT -> 2
        t < 1900f -> 0
        t < 3600f || scene == Scene.FEED -> 1
        t < 7600f -> 2
        else -> 0
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(originX, originY)
        canvas.scale(scale * dp, scale * dp)

        // Body and screen.
        fill.color = 0xFF101010.toInt()
        rect.set(0f, 0f, PHONE_W, PHONE_H)
        canvas.drawRoundRect(rect, 32f, 32f, fill)
        stroke.color = 0xFF2C2C2C.toInt()
        stroke.strokeWidth = 1.5f
        canvas.drawRoundRect(rect, 32f, 32f, stroke)
        rect.set(INSET, INSET, PHONE_W - INSET, PHONE_H - INSET)
        path.reset()
        path.addRoundRect(rect, 26f, 26f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)
        fill.color = 0xFF050505.toInt()
        canvas.drawRect(rect, fill)

        val feedAlpha = when {
            t < 3400f -> 1f
            t < 3800f -> 1f - (t - 3400f) / 400f
            t < 7400f -> 0f
            else -> (t - 7400f) / 600f
        }
        when (scene) {
            Scene.FEED_THEN_CHAT -> {
                if (feedAlpha > 0f) drawFeed(canvas, feedAlpha)
                if (feedAlpha < 1f) drawChat(canvas, 1f - feedAlpha)
            }
            // Alone, each fades in and out where the crossfades would be.
            Scene.FEED -> drawFeed(canvas, min(1f, min(t, scene.to - t) / 400f))
            Scene.CHAT -> drawChat(canvas, 1f - feedAlpha)
        }

        canvas.restore()
        // Camera pill over everything.
        fill.color = 0xFF000000.toInt()
        rect.set(PHONE_W / 2 - 22f, INSET + 6f, PHONE_W / 2 + 22f, INSET + 15f)
        canvas.drawRoundRect(rect, 5f, 5f, fill)
        canvas.restore()
    }

    // ---- Feed -------------------------------------------------------------------

    private fun drawFeed(canvas: Canvas, alpha: Float) {
        val scroll = if (t >= 7400f) 0f else ease(((t - 500f) / 2200f).coerceIn(0f, 1f)) * (FEED_SCROLL - if (scene == Scene.FEED) 48f else 0f)
        canvas.save()
        canvas.translate(INSET, INSET - scroll)
        val w = SCREEN_W

        // Top bar: a title placeholder.
        bar(canvas, 14f, 30f, 56f, 7f, 0xFF3A3A3A.toInt(), alpha)

        // Stories: neutral rings, the first two teal. The feed on its own (YouTube) has none.
        val stories = if (scene == Scene.FEED) 0 else 5
        for (i in 0 until stories) {
            val cx = 26f + i * 37f
            val cy = 66f
            stroke.strokeWidth = 2f
            stroke.color = withAlpha(if (i < 2) teal else 0xFF3A3A3A.toInt(), alpha)
            canvas.drawCircle(cx, cy, 15f, stroke)
            fill.color = withAlpha(0xFF262626.toInt(), alpha)
            canvas.drawCircle(cx, cy, 12f, fill)
        }

        var y = if (stories > 0) 96f else 48f
        for (p in 0 until POSTS) {
            fill.color = withAlpha(0xFF2E2E2E.toInt(), alpha)
            canvas.drawCircle(18f, y + 12f, 8f, fill)
            bar(canvas, 32f, y + 9f, 58f, 6f, 0xFF3A3A3A.toInt(), alpha)
            // The picture.
            rect.set(0f, y + 26f, w, y + 26f + PICTURE_H)
            fill.shader = shaders.getOrPut(p) {
                val c = pictures[p % pictures.size]
                LinearGradient(0f, 0f, w, PICTURE_H, c[0], c[1], Shader.TileMode.CLAMP)
            }
            canvas.save()
            canvas.translate(0f, y + 26f)
            fill.alpha = (alpha * 255).toInt()
            canvas.drawRect(0f, 0f, w, PICTURE_H, fill)
            canvas.restore()
            fill.shader = null
            // Actions and caption lines.
            val iy = y + 26f + PICTURE_H + 12f
            for (i in 0 until 3) {
                stroke.strokeWidth = 1.6f
                stroke.color = withAlpha(0xFF4A4A4A.toInt(), alpha)
                canvas.drawCircle(16f + i * 18f, iy, 5f, stroke)
            }
            bar(canvas, 10f, iy + 13f, 130f, 5f, 0xFF2E2E2E.toInt(), alpha)
            bar(canvas, 10f, iy + 23f, 86f, 5f, 0xFF2E2E2E.toInt(), alpha)
            y += POST_H
        }

        // The end of the feed.
        val top = y + 12f
        rect.set(10f, top, w - 10f, top + END_H)
        fill.color = withAlpha(ColorUtils.setAlphaComponent(teal, 0x1A), alpha)
        canvas.drawRoundRect(rect, 14f, 14f, fill)
        stroke.strokeWidth = 1.4f
        stroke.color = withAlpha(teal, alpha)
        canvas.drawRoundRect(rect, 14f, 14f, stroke)
        check(canvas, w / 2f, top + 20f, 9f, alpha)
        drawCentered(canvas, endTitle, w / 2f, top + 45f, 11.5f, textColor, bold = true, alpha = alpha, maxWidth = w - 36f)
        drawCentered(canvas, endSubtitle, w / 2f, top + 60f, 9.5f, muted, bold = false, alpha = alpha, maxWidth = w - 36f)
        canvas.restore()
    }

    // ---- Chat -------------------------------------------------------------------

    private fun drawChat(canvas: Canvas, alpha: Float) {
        canvas.save()
        canvas.translate(INSET, INSET)
        val w = SCREEN_W

        // Header: back chevron, avatar, name.
        stroke.strokeWidth = 1.8f
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.color = withAlpha(textColor, alpha)
        canvas.drawLine(18f, 40f, 13f, 35f, stroke)
        canvas.drawLine(13f, 35f, 18f, 30f, stroke)
        fill.color = withAlpha(0xFF2E2E2E.toInt(), alpha)
        canvas.drawCircle(38f, 35f, 11f, fill)
        drawLeft(canvas, chatName, 56f, 34f, 11f, textColor, true, alpha)
        bar(canvas, 56f, 39f, 40f, 4.5f, 0xFF2E2E2E.toInt(), alpha)
        fill.color = withAlpha(0xFF1A1A1A.toInt(), alpha)
        canvas.drawRect(0f, 56f, w, 57f, fill)

        // Bubbles, one after another.
        bubble(canvas, appear(4000f), left = true, top = 74f, width = 118f, lines = 2, alpha = alpha)
        bubble(canvas, appear(4450f), left = false, top = 116f, width = 96f, lines = 1, alpha = alpha)
        reel(canvas, appear(4900f), top = 146f, alpha = alpha, ring = t in 6000f..7400f)
        bubble(canvas, appear(5500f), left = false, top = 300f, width = 70f, lines = 1, alpha = alpha)

        composer(canvas, w, alpha)

        // The toast.
        val toastIn = when {
            t < 6000f || t > 7400f -> 0f
            t < 6250f -> (t - 6000f) / 250f
            t > 7150f -> (7400f - t) / 250f
            else -> 1f
        }
        if (toastIn > 0f) drawToast(canvas, w, toastIn * alpha)
        canvas.restore()
    }

    private fun appear(at: Float): Float = ((t - at) / 300f).coerceIn(0f, 1f)

    private fun bubble(canvas: Canvas, p: Float, left: Boolean, top: Float, width: Float, lines: Int, alpha: Float) {
        if (p <= 0f) return
        val a = alpha * p
        val dy = (1f - ease(p)) * 8f
        val h = 14f + lines * 9f
        val x = if (left) 12f else SCREEN_W - 12f - width
        rect.set(x, top + dy, x + width, top + dy + h)
        fill.color = withAlpha(if (left) 0xFF1C1C1C.toInt() else ColorUtils.setAlphaComponent(teal, 0x55), a)
        canvas.drawRoundRect(rect, 12f, 12f, fill)
        for (i in 0 until lines) {
            val lw = if (i == lines - 1 && lines > 1) width * 0.5f else width - 22f
            bar(canvas, x + 11f, top + dy + 9f + i * 9f, lw, 4.5f,
                if (left) 0xFF3A3A3A.toInt() else 0xFFBFE9DF.toInt(), a * if (left) 1f else 0.55f)
        }
    }

    /** A Reel someone sent: a tall picture with a play button. */
    private fun reel(canvas: Canvas, p: Float, top: Float, alpha: Float, ring: Boolean) {
        if (p <= 0f) return
        val a = alpha * p
        val dy = (1f - ease(p)) * 8f
        val x = 12f
        val wR = 86f
        val hR = 140f
        rect.set(x, top + dy, x + wR, top + dy + hR)
        fill.shader = shaders.getOrPut(-1) {
            LinearGradient(0f, 0f, 0f, hR, 0xFF3B2F6E.toInt(), 0xFF173C45.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.save()
        canvas.translate(x, top + dy)
        fill.alpha = (a * 255).toInt()
        canvas.drawRoundRect(0f, 0f, wR, hR, 12f, 12f, fill)
        canvas.restore()
        fill.shader = null
        if (ring) {
            stroke.strokeWidth = 1.6f
            stroke.color = withAlpha(teal, a)
            canvas.drawRoundRect(rect, 12f, 12f, stroke)
        }
        // Play.
        val cx = x + wR / 2
        val cy = top + dy + hR / 2
        fill.color = withAlpha(0x66000000, a)
        canvas.drawCircle(cx, cy, 14f, fill)
        path.reset()
        path.moveTo(cx - 4f, cy - 6.5f)
        path.lineTo(cx + 7f, cy)
        path.lineTo(cx - 4f, cy + 6.5f)
        path.close()
        fill.color = withAlpha(0xFFFFFFFF.toInt(), a)
        canvas.drawPath(path, fill)
        bar(canvas, x + 8f, top + dy + hR - 16f, 44f, 4.5f, 0xFFFFFFFF.toInt(), a * 0.5f)
    }

    private fun drawToast(canvas: Canvas, w: Float, a: Float) {
        val top = SCREEN_H - 96f + (1f - a) * 6f
        rect.set(8f, top, w - 8f, top + 36f)
        fill.color = withAlpha(0xF0202020.toInt(), a)
        canvas.drawRoundRect(rect, 18f, 18f, fill)
        stroke.strokeWidth = 1f
        stroke.color = withAlpha(0xFF333333.toInt(), a)
        canvas.drawRoundRect(rect, 18f, 18f, stroke)
        check(canvas, 26f, top + 18f, 7f, a)
        drawLeft(canvas, toast, 40f, top + 21.5f, 9.5f, textColor, false, a, maxWidth = w - 56f)
    }

    /** The message field at the bottom of the chat. */
    private fun composer(canvas: Canvas, w: Float, alpha: Float) {
        val top = SCREEN_H - 48f
        rect.set(10f, top, w - 10f, top + 32f)
        fill.color = withAlpha(0xFF151515.toInt(), alpha)
        canvas.drawRoundRect(rect, 16f, 16f, fill)
        stroke.strokeWidth = 1f
        stroke.color = withAlpha(0xFF262626.toInt(), alpha)
        canvas.drawRoundRect(rect, 16f, 16f, stroke)
        bar(canvas, 24f, top + 13.5f, 64f, 5f, 0xFF2E2E2E.toInt(), alpha)
        fill.color = withAlpha(ColorUtils.setAlphaComponent(teal, 0xB3), alpha)
        canvas.drawCircle(w - 26f, top + 16f, 10f, fill)
        path.reset()
        path.moveTo(w - 30f, top + 11.5f)
        path.lineTo(w - 21f, top + 16f)
        path.lineTo(w - 30f, top + 20.5f)
        path.close()
        fill.color = withAlpha(0xFF000000.toInt(), alpha)
        canvas.drawPath(path, fill)
    }

    // ---- Pieces -----------------------------------------------------------------

    private fun check(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        fill.color = withAlpha(teal, alpha)
        canvas.drawCircle(cx, cy, r, fill)
        stroke.strokeWidth = r * 0.26f
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        stroke.color = withAlpha(0xFF000000.toInt(), alpha)
        path.reset()
        path.moveTo(cx - r * 0.42f, cy + r * 0.02f)
        path.lineTo(cx - r * 0.1f, cy + r * 0.34f)
        path.lineTo(cx + r * 0.45f, cy - r * 0.3f)
        canvas.drawPath(path, stroke)
    }

    private fun bar(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, alpha: Float) {
        fill.color = withAlpha(color, alpha)
        rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, h / 2, h / 2, fill)
    }

    private fun drawCentered(
        canvas: Canvas, s: String, cx: Float, baseline: Float, size: Float,
        color: Int, bold: Boolean, alpha: Float, maxWidth: Float
    ) {
        styleText(s, size, color, bold, alpha, maxWidth)
        canvas.drawText(s, cx - text.measureText(s) / 2, baseline, text)
    }

    private fun drawLeft(
        canvas: Canvas, s: String, x: Float, baseline: Float, size: Float,
        color: Int, bold: Boolean, alpha: Float, maxWidth: Float = Float.MAX_VALUE
    ) {
        styleText(s, size, color, bold, alpha, maxWidth)
        canvas.drawText(s, x, baseline, text)
    }

    /** Shrinks the text until it fits [maxWidth], so a longer translation never clips. */
    private fun styleText(s: String, size: Float, color: Int, bold: Boolean, alpha: Float, maxWidth: Float) {
        text.typeface = if (bold) this.bold else regular
        text.color = withAlpha(color, alpha)
        text.textSize = size
        val width = text.measureText(s)
        if (width > maxWidth) text.textSize = size * maxWidth / width
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        ColorUtils.setAlphaComponent(color, (android.graphics.Color.alpha(color) * alpha.coerceIn(0f, 1f)).toInt())

    private fun ease(x: Float): Float =
        if (x < 0.5f) 4 * x * x * x else 1 - (-2 * x + 2).let { it * it * it } / 2

    private companion object {
        const val PHONE_W = 210f
        const val PHONE_H = 450f
        const val INSET = 7f
        const val SCREEN_W = PHONE_W - 2 * INSET
        const val SCREEN_H = PHONE_H - 2 * INSET
        const val POSTS = 3
        const val PICTURE_H = 150f
        const val POST_H = 222f
        const val END_H = 74f
        /** Scrolls until the end card sits a little above the middle of the screen. */
        const val FEED_SCROLL = 96f + POSTS * POST_H + 12f + END_H / 2 - SCREEN_H * 0.6f
    }
}
