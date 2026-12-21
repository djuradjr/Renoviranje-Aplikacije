package com.example.stayfree.ui.common

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock

/**
 * Whether one of our own screens is what the user is looking at. The service ignores our
 * window events, so this is how it knows a blocked app is already covered. Main thread only.
 */
object OwnScreen : Application.ActivityLifecycleCallbacks {

    private var resumed: Activity? = null
    private var resumedAt = 0L

    /**
     * Uptime at which our screen came to the front, or null. In split screen the other app
     * stays visible next to us, so that does not count.
     */
    fun inFrontSince(): Long? =
        resumed?.takeIf { !it.isFinishing && !it.isInMultiWindowMode }?.let { resumedAt }

    override fun onActivityResumed(activity: Activity) {
        resumed = activity
        resumedAt = SystemClock.uptimeMillis()
    }

    override fun onActivityPaused(activity: Activity) {
        if (resumed === activity) resumed = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
