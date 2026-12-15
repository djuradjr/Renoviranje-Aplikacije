package com.example.stayfree.ui.onboarding.intro

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View

/** A tap anywhere skips an intro screen's entrance straight to its finished state. */
internal object IntroSkip {

    /**
     * The first touch on any of [areas] that no button takes runs [skip], once. The touch
     * itself carries on (a scroll still scrolls), and loops such as a glow keep going.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun onFirstTap(vararg areas: View, skip: () -> Unit) {
        var done = false
        val listener = View.OnTouchListener { _, event ->
            if (!done && event.actionMasked == MotionEvent.ACTION_DOWN) {
                done = true
                areas.forEach { it.setOnTouchListener(null) }
                skip()
            }
            false
        }
        areas.forEach { it.setOnTouchListener(listener) }
    }

    /** Ends any entrance on [views]: fully shown and in place. */
    fun settle(vararg views: View) {
        views.forEach {
            it.animate().cancel()
            it.alpha = 1f
            it.translationY = 0f
            it.scaleX = 1f
            it.scaleY = 1f
        }
    }
}
