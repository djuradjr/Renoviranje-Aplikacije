package com.example.stayfree.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.stayfree.R

/**
 * Soft teal glow rising from the top edge, centred (intro onboarding), drawn by
 * [GlowBitmap] so the long faint falloff stays free of banding. Sits behind the
 * status bar: the activity draws edge to edge.
 */
class TopGlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var glow: Bitmap? = null

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuild()

    private fun rebuild() {
        glow?.recycle()
        glow = null
        if (width == 0 || height == 0) return
        glow = GlowBitmap.render(
            w = width, h = height,
            // A wide ellipse mostly above the screen: only its blurred lower half shows,
            // brightest at the very top and gone well before the first answer.
            cx = width / 2f, cy = -50f * density,
            rx = width * 0.62f, ry = 90f * density,
            sigma = 56f * density,
            rgb = ContextCompat.getColor(context, R.color.skor_focus),
            peakAlpha = PEAK_ALPHA
        )
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        glow?.let { canvas.drawBitmap(it, 0f, 0f, paint) }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        glow?.recycle()
        glow = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (glow == null) rebuild()
    }

    private companion object {
        const val PEAK_ALPHA = 80f
    }
}
