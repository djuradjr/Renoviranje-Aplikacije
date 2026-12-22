package com.example.stayfree.ui.premium

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import com.example.stayfree.util.NotificationUtils

/**
 * The trial reminder's button: opens Play's subscription page and takes the notification
 * away (Android only does that for a tap on the notification itself). Shows nothing.
 */
class ManageSubscriptionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSystemService(NotificationManager::class.java).cancel(NotificationUtils.NOTIFICATION_ID_TRIAL)
        runCatching { startActivity(PlaySubscriptions.manageIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finish()
    }
}
