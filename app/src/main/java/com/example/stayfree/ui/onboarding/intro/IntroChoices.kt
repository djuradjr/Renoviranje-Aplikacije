package com.example.stayfree.ui.onboarding.intro

import android.view.LayoutInflater
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import androidx.annotation.StringRes
import com.example.stayfree.databinding.ItemIntroChoiceBinding

/** Answer cards of the intro screens. */
internal object IntroChoices {

    /** How long a chosen answer stays on screen before the next one slides in. */
    const val ADVANCE_DELAY_MS = 250L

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

    /** The check of a freshly chosen answer pops in. */
    fun pop(indicator: View) {
        indicator.scaleX = 0.6f
        indicator.scaleY = 0.6f
        indicator.animate().scaleX(1f).scaleY(1f)
            .setDuration(300)
            .setInterpolator(OvershootInterpolator(3f))
            .start()
    }
}
