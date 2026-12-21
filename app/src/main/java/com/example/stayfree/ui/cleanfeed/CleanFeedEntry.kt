package com.example.stayfree.ui.cleanfeed

import android.app.Activity
import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleCoroutineScope
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.databinding.ViewCleanFeedButtonBinding
import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.ui.premium.PaywallActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** "Open clean <network>" on a block screen: premium opens it, free sees PRO and the paywall. */
object CleanFeedEntry {

    /**
     * The clean feed offered in place of a blocked app, or null. Focus, Sleep and schedules
     * mean "not this app at all", so there it is not offered; every other block of an app
     * with one (strict mode included) offers it.
     */
    fun standIn(packageName: String, blockReason: String): CleanNetwork? =
        CleanNetwork.forPackage(packageName)?.takeIf { blockReason !in setOf("FOCUS", "SLEEP", "SCHEDULED") }

    fun bind(
        activity: Activity,
        entry: ViewCleanFeedButtonBinding,
        network: CleanNetwork,
        scope: LifecycleCoroutineScope,
        prefs: AppPreferences
    ) {
        entry.tvCleanOpen.setText(CleanFeedTexts.of(network).open)
        scope.launch {
            val premium = prefs.premiumActive.first()
            entry.chipCleanPro.isVisible = !premium
            entry.root.setOnClickListener {
                activity.startActivity(
                    if (premium) CleanFeedActivity.newIntent(activity, network) else PaywallActivity.newIntent(activity)
                )
                activity.finish()
            }
        }
    }
}
