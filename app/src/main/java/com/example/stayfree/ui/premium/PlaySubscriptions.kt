package com.example.stayfree.ui.premium

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.stayfree.R
import com.example.stayfree.data.billing.PremiumRepository

object PlaySubscriptions {

    /** Play's page for our subscription. Cancelling or switching plans happens there only. */
    fun manageIntent(context: Context): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse(
            "https://play.google.com/store/account/subscriptions" +
                "?sku=${PremiumRepository.PREMIUM_PRODUCT_ID}&package=${context.packageName}"
        )
    )

    /** False when neither Play Store nor a browser can open it. */
    fun openManage(context: Context): Boolean = runCatching { context.startActivity(manageIntent(context)) }.isSuccess

    /** "every month", "a year", or "every 3 months". */
    fun period(context: Context, months: Int): String =
        if (months == 12) context.getString(R.string.intro_paywall_every_year)
        else context.resources.getQuantityString(R.plurals.paywall_every_months, months, months)
}
