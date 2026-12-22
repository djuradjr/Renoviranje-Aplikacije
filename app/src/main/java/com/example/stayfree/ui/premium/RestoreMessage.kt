package com.example.stayfree.ui.premium

import com.example.stayfree.R
import com.example.stayfree.data.billing.RestoreResult

/** What to tell the user after "Restore purchase"; null when premium turning on says it all. */
val RestoreResult.messageRes: Int?
    get() = when (this) {
        RestoreResult.OWNED -> null
        RestoreResult.NONE -> R.string.paywall_restore_none
        RestoreResult.UNAVAILABLE -> R.string.paywall_restore_unavailable
    }
