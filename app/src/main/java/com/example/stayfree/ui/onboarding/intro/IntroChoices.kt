package com.example.stayfree.ui.onboarding.intro

import android.animation.ValueAnimator
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.animation.doOnEnd
import androidx.core.view.isVisible
import com.example.stayfree.databinding.ItemIntroChoiceBinding

/** Answer cards of the intro screens, and the reveal of the follow-up question. */
internal object IntroChoices {

    /** How long a chosen answer stays on screen before the next one slides in. */
    const val ADVANCE_DELAY_MS = 250L

    private val EASE = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    private const val EXPAND_MS = 320L

    /** Inflates one card per option into [container]; a tap reports the option. */
    fun <T> inflate(
        container: LinearLayout,
        options: List<Pair<T, Int>>,
        onPick: (T) -> Unit
    ): List<Pair<T, ItemIntroChoiceBinding>> {
        val inflater = LayoutInflater.from(container.context)
        container.removeAllViews()
        return options.map { (option, @StringRes label) ->
            val card = ItemIntroChoiceBinding.inflate(inflater, container, false)
            card.tvAnswer.setText(label)
            card.root.setOnClickListener { onPick(option) }
            container.addView(card.root)
            option to card
        }
    }

    /** Selection is the view's selected state: the background and the ring follow it. */
    fun <T> select(cards: List<Pair<T, ItemIntroChoiceBinding>>, chosen: T?) {
        cards.forEach { (option, card) -> card.root.isSelected = option == chosen }
    }

    /**
     * Opens a GONE [group]: its height grows from 0 while it fades in, and the cards in
     * [staggered] rise into place one after another.
     */
    fun expand(group: View, staggered: List<View>) {
        val parent = group.parent as View
        val width = parent.width - parent.paddingLeft - parent.paddingRight
        group.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val target = group.measuredHeight
        group.layoutParams.height = 0
        group.alpha = 0f
        group.isVisible = true
        group.requestLayout()

        ValueAnimator.ofInt(0, target).apply {
            duration = EXPAND_MS
            interpolator = EASE
            addUpdateListener {
                group.layoutParams.height = it.animatedValue as Int
                group.requestLayout()
            }
            doOnEnd {
                group.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
                group.requestLayout()
            }
            start()
        }
        group.animate().alpha(1f).setDuration(EXPAND_MS).setInterpolator(EASE).start()

        val rise = 14f * group.resources.displayMetrics.density
        staggered.forEachIndexed { i, view ->
            view.alpha = 0f
            view.translationY = rise
            view.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(80L + i * 45L)
                .setDuration(280L)
                .setInterpolator(EASE)
                .start()
        }
    }

    /** Shows or hides [group] at once (restoring state, no animation). */
    fun show(group: View, visible: Boolean) {
        group.animate().cancel()
        group.alpha = 1f
        group.layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
        group.isVisible = visible
    }
}
