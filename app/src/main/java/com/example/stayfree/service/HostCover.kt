package com.example.stayfree.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import com.example.stayfree.R
import com.example.stayfree.databinding.ViewBlockAppMarkBinding
import com.example.stayfree.domain.block.HostSettle
import com.example.stayfree.ui.common.OwnScreen
import com.example.stayfree.util.AppInfoUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A plain window in the look of the block screens, held over a blocked app while it starts.
 * The app opens its next screens on top of our activity; under this window neither they nor
 * our relaunch show. Needs no permission (accessibility overlay). It never takes focus, so
 * Home and Back keep working, and [HostSettle.MAX_MS] bounds it. Main thread only.
 */
class HostCover(private val service: AccessibilityService, private val scope: CoroutineScope) {

    /** The app being covered, or null. */
    var pkg: String? = null
        private set
    private var view: View? = null
    private var coveredAt = 0L
    private var lastHostScreenAt = 0L
    private var liftJob: Job? = null

    fun show(hostPkg: String) {
        if (pkg == hostPkg) return
        hide()
        val cover = build(hostPkg)
        try {
            windowManager().addView(cover, params())
        } catch (e: Exception) {
            // The service is being unbound: the block screen alone still does the job.
            Log.w(TAG, "Cover rejected: ${e.message}")
            return
        }
        Log.d(TAG, "Cover on: $hostPkg")
        view = cover
        pkg = hostPkg
        coveredAt = SystemClock.uptimeMillis()
        lastHostScreenAt = coveredAt
        liftJob = scope.launch(Dispatchers.Main) {
            while (!HostSettle.mayLift(SystemClock.uptimeMillis(), coveredAt, lastHostScreenAt, OwnScreen.inFrontSince())) {
                delay(CHECK_MS)
            }
            hide()
        }
    }

    /** The covered app opened another screen. */
    fun onHostScreen() {
        lastHostScreenAt = SystemClock.uptimeMillis()
    }

    fun hide() {
        if (pkg != null) Log.d(TAG, "Cover off, our screen in front: ${OwnScreen.inFrontSince() != null}")
        liftJob?.cancel()
        liftJob = null
        pkg = null
        view?.let { runCatching { windowManager().removeView(it) } }
        view = null
    }

    private fun windowManager() = service.getSystemService(WindowManager::class.java)

    private fun build(hostPkg: String): View {
        val themed = ContextThemeWrapper(service, R.style.Theme_StayFree_ContentBlock)
        val root = FrameLayout(themed)
        root.setBackgroundResource(R.drawable.bg_skor_block)
        val mark = ViewBlockAppMarkBinding.inflate(LayoutInflater.from(themed), root, false)
        mark.ivAppIcon.outlineProvider = ViewOutlineProvider.BACKGROUND
        mark.ivAppIcon.clipToOutline = true
        mark.ivAppIcon.setImageDrawable(AppInfoUtils.getAppIcon(service, hostPkg))
        (mark.root.layoutParams as FrameLayout.LayoutParams).gravity = Gravity.CENTER
        root.addView(mark.root)
        return root
    }

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.OPAQUE
    )

    private companion object {
        const val TAG = "MoreMoneyA11y"
        const val CHECK_MS = 100L
    }
}
