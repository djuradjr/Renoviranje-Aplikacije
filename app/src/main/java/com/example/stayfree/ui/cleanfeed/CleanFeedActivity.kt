package com.example.stayfree.ui.cleanfeed

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebResourceError
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.stayfree.R
import com.example.stayfree.data.billing.PremiumRepository
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.databinding.ActivityCleanFeedBinding
import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.domain.cleanfeed.CleanNetwork.Nav
import com.example.stayfree.domain.cleanfeed.EmptyFeedWatch
import com.example.stayfree.domain.cleanfeed.FacebookNetwork
import com.example.stayfree.domain.cleanfeed.InstagramNetwork
import com.example.stayfree.domain.cleanfeed.ScrollBudget
import com.example.stayfree.domain.cleanfeed.ScrollSession
import com.example.stayfree.domain.cleanfeed.TikTokNetwork
import com.example.stayfree.domain.cleanfeed.YouTubeNetwork
import com.example.stayfree.ui.premium.PaywallActivity
import com.example.stayfree.ui.premium.TrialReminderDialog
import com.example.stayfree.util.TimeUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * A clean feed (premium): the network's site in our own WebViews, the stories tray on
 * top and a feed of followed accounts below. Reels and algorithmic feeds are
 * redirected away ([CleanNetwork.decide]); posts are capped per session
 * ([ScrollBudget]) and the feed ends in a "caught up" card when the cap is spent.
 * One subclass per network, so each keeps its own single instance (singleTask).
 *
 * Privacy: the page talks to the network directly. We expose no JavaScript interface,
 * never read page content, and only read back a count of posts seen. Of the cookies we
 * read one, the site's user id ([CleanNetwork.sessionCookie]), to tell logged in from
 * logged out; it never leaves this screen.
 */
abstract class CleanFeedActivity : AppCompatActivity() {

    @Inject lateinit var prefs: AppPreferences
    @Inject lateinit var premium: PremiumRepository

    protected abstract val network: CleanNetwork
    private val texts by lazy { CleanFeedTexts.of(network) }

    private lateinit var binding: ActivityCleanFeedBinding
    private var rules = ScrollBudget.Rules()
    private var resetMinutes = 0
    private var session = ScrollSession()
    private var unlockJob: Job? = null
    private var webReady = false
    private var trayReady = false
    private var trayWanted = true
    private var trayShown = false
    private var trayHeightDp = 0
    // Bumped on every tray page load: a measuring loop of an older page stops.
    private var trayFitGen = 0
    // The account the tray page was loaded for; null while logged out.
    private var trayUser: String? = null
    // The tray WebView holds a blank page, not the site.
    private var trayParked = false
    // The site showed the tray page logged out although the cookie names a user: the tray
    // stays parked until the cookie changes, never reloaded in the middle of a login.
    private var trayLoggedOut = false
    private var traySetUp = false
    private var trayStale = false
    // Feed time not yet written to the session, and when it was last counted.
    private var pendingFeedMs = 0L
    private var lastTickAt = 0L
    private var timeUpShown = false
    private var lastFeedUrl: String? = null
    // The post (by id) the user opened from messages: shown even past the limit.
    private var postFromMessages: String? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    // Main-frame loads that failed, by URL: retried a couple of times, then left.
    private val failedLoads = mutableMapOf<String, Int>()
    // The feed's current main-frame load failed (its onPageFinished is the error page).
    private var feedLoadFailed = false
    // The page behind the offline cover, loaded again once the network is back.
    private var offlineUrl: String? = null
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val networkBack = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(net: Network) {
            runOnUiThread { if (!isDestroyed && offlineUrl != null) reloadOffline() }
        }
    }
    private val emptyFeed = EmptyFeedWatch()

    /** Photos for DMs and posts: the page's file input opens the system picker. */
    private val pickFile = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        fileCallback = null
    }

    companion object {
        private const val POLL_MS = 1_000L
        private const val FLUSH_MS = 5_000L
        private const val TRAY_SCROLL_SLOP = 12
        private const val TRAY_FIT_ATTEMPTS = 20
        private const val TRAY_SLIDE_MS = 180L
        private const val BLANK_URL = "about:blank"
        private const val LOAD_RETRIES = 2
        private const val TAKE_JS = "window.__bbTake ? window.__bbTake() : []"
        private const val SHOWN_JS = "window.__bbShown ? window.__bbShown() : -1"
        private const val CLOSE_LAYER_JS = "window.__bbCloseLayer ? window.__bbCloseLayer() : 0"
        private const val EXTRA_HOME_ON_CLOSE = "home_on_close"
        private const val PAUSE_MEDIA_JS =
            "document.querySelectorAll('video,audio').forEach(function(m){if(!m.paused)m.pause();})"

        /**
         * [homeOnClose]: opened in place of the real app. Closing must then go to the
         * launcher: falling back to the app would trigger the block, which sends the
         * user here again.
         */
        fun newIntent(context: Context, network: CleanNetwork, homeOnClose: Boolean = false): Intent {
            val screen = when (network) {
                InstagramNetwork -> CleanInstagramActivity::class.java
                FacebookNetwork -> CleanFacebookActivity::class.java
                YouTubeNetwork -> CleanYouTubeActivity::class.java
                TikTokNetwork -> CleanTikTokActivity::class.java
            }
            return Intent(context, screen)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_HOME_ON_CLOSE, homeOnClose)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCleanFeedBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.tvTitle.setText(texts.title)
        binding.btnPostLimitMessages.setText(texts.toLink)
        binding.btnActivity.isVisible = !network.keepsSiteHeader

        binding.btnClose.setOnClickListener { close() }
        binding.btnActivity.setOnClickListener {
            if (webReady) binding.webView.loadUrl(network.activityUrl)
        }
        binding.btnPostLimitMessages.setOnClickListener {
            showPostLimit(false)
            binding.webView.loadUrl(network.inboxUrl)
        }
        binding.btnPostLimitBack.setOnClickListener { leavePost() }
        binding.btnOfflineReload.setOnClickListener { reloadOffline() }
        binding.btnEmptyFeedReload.setOnClickListener {
            emptyFeed.reset()
            binding.emptyFeed.isVisible = false
            binding.webView.loadUrl(network.homeUrl)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val web = binding.webView
                if (binding.postLimit.isVisible) leavePost()
                else if (!webReady) close()
                // An overlay the page opened without a history entry closes first.
                else web.evaluateJavascript(CLOSE_LAYER_JS) { closed ->
                    if (closed != "1") { if (web.canGoBack()) web.goBack() else close() }
                }
            }
        })

        lifecycleScope.launch {
            // Same gate as every block: the clean feed is a premium feature.
            if (!prefs.premiumActive.first()) {
                startActivity(PaywallActivity.newIntent(this@CleanFeedActivity))
                finish()
                return@launch
            }
            launch {
                TrialReminderDialog.showIfDue(this@CleanFeedActivity, premium)
                premium.showPaymentProblem(this@CleanFeedActivity)
            }
            loadRules()
            setUpWebView()
            connectivity?.registerDefaultNetworkCallback(networkBack)
            // Rotation or a process restore keeps the page the user was on.
            if (savedInstanceState?.let { binding.webView.restoreState(it) } == null) {
                binding.webView.loadUrl(startUrl())
                // Offline WebView takes ~10 s to give up on the page: say so at once.
                if (!online()) showOffline(startUrl())
            }
            render()
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(POLL_MS)
                    if (!messagesOnly) pollSeenPosts()
                    checkEmptyFeed()
                    tickFeedTime()
                    updateCountdown()
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(web: WebView, thirdPartyCookies: Boolean) {
        web.settings.apply {
            javaScriptEnabled = true          // neither site renders without it
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = network.userAgent(userAgentString)
        }
        // Instagram's login reCAPTCHA keeps its state in a google.com cookie inside the page.
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, thirdPartyCookies)
    }

    private fun setUpWebView() {
        val web = binding.webView
        configure(web, thirdPartyCookies = true)
        CookieManager.getInstance().setAcceptCookie(true)
        // Messages only: no stories tray at all.
        if (!messagesOnly) setUpStories()

        web.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            // Like the app: the tray slides away while reading down, returns on the way up.
            val dy = scrollY - oldScrollY
            if (dy > TRAY_SCROLL_SLOP && scrollY > binding.webStories.height) showTray(false)
            else if (dy < -TRAY_SCROLL_SLOP || scrollY == 0) showTray(true)
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val url = request.url.toString()
                logNav("feed load $url -> ${decide(url)}")
                return handle(view, url)
            }

            // In-site navigation (pushState) never reaches shouldOverrideUrlLoading.
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (leavesMessages(url, previous = lastFeedUrl)) {
                    view.loadUrl(network.inboxUrl)
                    return
                }
                val nav = decide(url)
                logNav("feed at $url -> $nav")
                if (nav is Nav.Redirect && nav.url != url) view.loadUrl(nav.url)
                injectPageJs(view)
                gatePost(url, previous = lastFeedUrl)
                // Back from a story or a profile: the tray's rings are stale. Not on the
                // first page: setUpStories has just loaded the tray.
                syncTray(refresh = lastFeedUrl != null && network.isFeed(url) && !network.isFeed(lastFeedUrl))
                lastFeedUrl = url
                updateTray()
                render()
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                feedLoadFailed = false
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!feedLoadFailed) {
                    failedLoads.clear()
                    showOffline(null)
                }
                // A login can finish on the very URL it started on (Instagram's "Continue
                // as" page is the feed URL), so the URL change alone does not catch it.
                syncTray()
                injectPageJs(view)
                updateTray()
                render()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!request.isForMainFrame) return
                feedLoadFailed = true
                val url = request.url.toString()
                // Offline a retry only fails again: the cover waits for the network instead.
                if (!online()) showOffline(url) else retryLoad(view, url) { showOffline(url) }
            }

            @RequiresApi(Build.VERSION_CODES.O)
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                // The renderer died (memory pressure); this WebView is unusable now.
                finish()
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                binding.progress.isVisible = newProgress < 100
                binding.progress.setProgressCompat(newProgress, true)
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    pickFile.launch(params.createIntent())
                    true
                } catch (e: ActivityNotFoundException) {
                    fileCallback = null
                    false
                }
            }
        }
        webReady = true
    }

    /**
     * The tray WebView only ever shows the bare home page, cut down to the stories
     * tray by [CleanNetwork.trayJs]. Tapping a story (or anything else) opens it in
     * the feed WebView, full screen, and the tray steps back to the home page.
     */
    private fun setUpStories() {
        val storiesUrl = network.storiesUrl ?: return
        if (traySetUp) return
        traySetUp = true
        val tray = binding.webStories
        configure(tray, thirdPartyCookies = false)
        tray.isVerticalScrollBarEnabled = false
        tray.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val url = request.url.toString()
                logNav("tray load $url")
                if (network.isStoriesTray(url)) return false
                // Logged out (or the session just changed): the tray page heads for login.
                // Handing that to the feed yanked the user out of the login they were doing.
                if (!network.isAuth(url)) openInFeed(url)
                return true
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (url == BLANK_URL) return
                logNav("tray at $url")
                if (network.isStoriesTray(url) || network.isAuth(url)) return
                openInFeed(url)
                if (view.canGoBack()) view.goBack() else view.loadUrl(storiesUrl)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (url != BLANK_URL) fitTray(++trayFitGen)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) retryLoad(view, request.url.toString())
            }

            @RequiresApi(Build.VERSION_CODES.O)
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                finish()
                return true
            }
        }
        syncTray()
    }

    /** The user id in the site's session cookie; null while logged out or on a network without one. */
    private fun sessionUser(): String? {
        val name = network.sessionCookie ?: return null
        return CleanNetwork.cookieValue(CookieManager.getInstance().getCookie(network.homeUrl), name)
    }

    /** Logged out on a network whose login must be left alone (it has a [CleanNetwork.sessionCookie]). */
    private fun loggedOut() = network.sessionCookie != null && sessionUser() == null

    /**
     * [CleanNetwork.decide], except that while logged out the site's home loads exactly as
     * the site asks: Instagram finishes a login or logout on home with its state in the
     * query, and redirecting that load to the Following feed lost the login.
     */
    private fun decide(url: String): Nav {
        val nav = network.decide(url)
        return if (nav is Nav.Redirect && network.isFeed(url) && loggedOut()) Nav.Allow else nav
    }

    /** Our page script stays off the site's login pages. */
    private fun injectPageJs(view: WebView) {
        if (!loggedOut()) view.evaluateJavascript(network.injectedJs, null)
    }

    /**
     * The tray follows the feed's session cookie: loaded once per account (again on
     * [refresh]) and parked on a blank page while logged out. It never loads the site
     * during a login: a second page on the same cookies broke Instagram's last login step.
     */
    private fun syncTray(refresh: Boolean = false) {
        // "Messages only" never sets the tray up.
        if (!traySetUp) return
        val user = sessionUser()
        when {
            user == null -> {
                trayUser = null
                trayLoggedOut = false
                parkTray()
            }
            user != trayUser -> reloadTray(user)
            refresh && !trayLoggedOut -> reloadTray(user)
        }
    }

    private fun reloadTray(user: String) {
        val storiesUrl = network.storiesUrl ?: return
        // Messages only (setting or the day's time spent): the hidden tray stays idle.
        if (messagesOnly) {
            trayStale = true
            return
        }
        trayStale = false
        trayUser = user
        trayLoggedOut = false
        trayParked = false
        logNav("tray reload")
        binding.webStories.loadUrl(storiesUrl)
    }

    private fun parkTray() {
        trayReady = false
        updateTray()
        if (trayParked) return
        trayParked = true
        trayFitGen++
        logNav("tray parked")
        binding.webStories.loadUrl(BLANK_URL)
    }

    private fun logNav(message: String) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) Log.d("BBNav", message)
    }

    /** The tray renders a moment after the page loads: measure until it is there. */
    private fun fitTray(gen: Int, attempt: Int = 0) {
        val trayJs = network.trayJs ?: return
        binding.webStories.evaluateJavascript(trayJs) { result ->
            if (gen != trayFitGen) return@evaluateJavascript
            val heightDp = result?.toIntOrNull() ?: 0
            if (heightDp < 0) {
                logNav("tray logged out")
                trayLoggedOut = true
                parkTray()
                return@evaluateJavascript
            }
            if (heightDp == 0) {
                if (attempt < TRAY_FIT_ATTEMPTS) {
                    binding.webStories.postDelayed({ fitTray(gen, attempt + 1) }, 500L)
                    return@evaluateJavascript
                }
                // Never rendered (a sign-in page the script does not recognise, or a
                // redesign): no tray rather than a frame of the wrong page.
                logNav("tray missing")
                parkTray()
                return@evaluateJavascript
            }
            val px = (heightDp * resources.displayMetrics.density).toInt()
            binding.webStories.updateLayoutParams { height = px }
            trayHeightDp = heightDp
            trayReady = true
            updateTray()
        }
    }

    /**
     * Instagram sometimes refuses a load once (seen on a story opened by URL) and
     * WebView would show its bare error page. Try again shortly, a couple of times.
     */
    private fun retryLoad(view: WebView, url: String, giveUp: () -> Unit = {}) {
        val attempt = (failedLoads[url] ?: 0) + 1
        if (attempt > LOAD_RETRIES) {
            giveUp()
            return
        }
        failedLoads[url] = attempt
        view.postDelayed({ if (!isDestroyed) view.loadUrl(url) }, 1_000L * attempt)
    }

    private fun online(): Boolean {
        val active = connectivity?.activeNetwork ?: return false
        return connectivity?.getNetworkCapabilities(active)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    /** The offline cover over a page that failed to load ([url]); null lifts it. */
    private fun showOffline(url: String?) {
        offlineUrl = url
        binding.offline.isVisible = url != null
    }

    private fun reloadOffline() {
        val url = offlineUrl ?: return
        failedLoads.clear()
        binding.webView.loadUrl(url)
        // The tray failed with the feed and was put away as missing.
        syncTray(refresh = true)
    }

    private fun close() {
        if (intent.getBooleanExtra(EXTRA_HOME_ON_CLOSE, false)) {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    private fun openInFeed(url: String) {
        if (!handle(binding.webView, url)) binding.webView.loadUrl(url)
    }

    private fun showTray(show: Boolean) {
        if (trayWanted == show) return
        trayWanted = show
        updateTray()
    }

    /**
     * Above the feed only: a story, messages or a profile get the whole screen. The
     * tray floats over the feed and slides; the feed itself never changes size, since
     * resizing it mid-scroll moved every post and the move read as more scrolling,
     * which toggled the tray again. The feed page keeps an empty band on top as tall
     * as the tray, so the first post starts below it; a site header that stays
     * (Facebook's) slides down under the tray with it.
     */
    private fun updateTray() {
        val onFeed = trayReady && !messagesOnly && network.isFeed(binding.webView.url)
        val show = onFeed && trayWanted
        if (!loggedOut()) binding.webView.evaluateJavascript(
            insetJs(if (onFeed) trayHeightDp else 0, if (show) trayHeightDp else 0), null
        )
        if (trayShown == show) return
        trayShown = show
        val tray = binding.webStories
        tray.animate().cancel()
        if (show) {
            tray.isVisible = true
            tray.animate().translationY(0f).setDuration(TRAY_SLIDE_MS).start()
        } else {
            tray.animate().translationY(-tray.height.toFloat()).setDuration(TRAY_SLIDE_MS)
                .withEndAction { if (!trayShown) tray.isInvisible = true }
                .start()
        }
    }

    /**
     * The feed page's empty top band under the floating tray ([bandDp], 0 removes it),
     * and how far the site's own fixed header sits below the top ([barDp]: the tray's
     * height while the tray shows, 0 while it is away).
     */
    private fun insetJs(bandDp: Int, barDp: Int): String {
        val css = if (bandDp <= 0) "" else "body{padding-top:${bandDp}px!important}" +
            "[data-bb-bar]{top:${barDp}px!important;transition:top ${TRAY_SLIDE_MS}ms}"
        return "(function(){var b=document.querySelector('[role=\"banner\"]');" +
            "for(var n=b;n&&n!==document.body;n=n.parentElement){" +
            "if(getComputedStyle(n).position==='fixed'){n.setAttribute('data-bb-bar','1');break;}}" +
            "var s=document.getElementById('bb-inset');" +
            "if(!s){s=document.createElement('style');s.id='bb-inset';" +
            "(document.head||document.documentElement).appendChild(s);}" +
            "if(s.textContent!=='$css')s.textContent='$css';})()"
    }

    /** The page [startUrl] opens on: messages in "messages only" mode, else the feed. */
    private fun startUrl() = if (messagesOnly) network.inboxUrl else network.homeUrl

    /**
     * "Messages only": anything but messages and sign-in goes back to the inbox. A post
     * or reel someone sent (opened straight from messages) may still be watched.
     */
    private fun leavesMessages(url: String, previous: String?): Boolean {
        // Logged out there is no feed to keep away from, only a login to leave alone.
        if (!messagesOnly || loggedOut() || network.allowedMessagesOnly(url)) return false
        val id = network.postIdOf(url)
        if (id != null && (network.isMessages(previous) || id == postFromMessages)) {
            postFromMessages = id
            return false
        }
        return true
    }

    /** Returns true when the WebView must NOT load [url] itself. */
    private fun handle(view: WebView, url: String): Boolean {
        if (leavesMessages(url, previous = view.url)) {
            if (!network.isMessages(view.url)) view.loadUrl(network.inboxUrl)
            return true
        }
        return decideAndHandle(view, url)
    }

    private fun decideAndHandle(view: WebView, url: String): Boolean = when (val nav = decide(url)) {
        Nav.Allow -> false
        is Nav.Redirect -> { view.loadUrl(nav.url); true }
        Nav.Ignore -> true
        Nav.External -> {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: ActivityNotFoundException) { /* no browser: drop the link */ }
            true
        }
    }

    /**
     * A post or reel opened outside the feed (search, a profile, notifications) uses
     * the same budget: counted once before the limit, covered after it. One opened
     * from messages is always shown and never counted; where the user goes from it
     * follows the normal rule.
     */
    private fun gatePost(url: String, previous: String?) {
        if (messagesOnly) {
            if (!timeUpShown) showPostLimit(false)
            return
        }
        val id = network.postIdOf(url)
        if (id == null) {
            postFromMessages = null
            showPostLimit(false)
            return
        }
        if (network.isMessages(previous)) postFromMessages = id
        // Already counted (opened this session, or seen in the feed; also the one that spent
        // the limit): free to finish, its comments included.
        if (id == postFromMessages || id in session.opened || id in session.seen) {
            showPostLimit(false)
            return
        }
        if (session.isLocked(now())) {
            showPostLimit(true)
            return
        }
        showPostLimit(false)
        lifecycleScope.launch {
            session = prefs.updateCleanFeedSession(network.id) { ScrollBudget.openPost(it, id, rules, day(), now()) }
            render()
        }
    }

    private fun showPostLimit(show: Boolean) {
        // The "time is up" cover stays until the user leaves it.
        if (timeUpShown && show) return
        if (!show) timeUpShown = false
        binding.postLimit.isVisible = show
        if (!show) return
        binding.tvPostLimitSession.isVisible = true
        binding.tvPostLimitTitle.setText(texts.limitTitle)
        binding.tvPostLimitMessage.text = limitMessage()
        binding.tvPostLimitSession.text = if (rules.sessionsPerDay > 0)
            getString(R.string.clean_feed_session_of, session.sessionsToday, rules.sessionsPerDay)
        else getString(R.string.clean_feed_session_n, session.sessionsToday)
        binding.tvPostLimitCountdownLabel.setText(R.string.clean_feed_countdown)
        updateCountdown()
    }

    /** The pause ticking down on the limit cover; a day lock has no countdown. */
    private fun updateCountdown() {
        val left = session.lockedUntil - now()
        // The page under the cover keeps loading: its player must not play on unseen.
        if (binding.postLimit.isVisible) binding.webView.evaluateJavascript(PAUSE_MEDIA_JS, null)
        val show = binding.postLimit.isVisible && !timeUpShown && !session.dayLocked && left > 0
        binding.tvPostLimitCountdown.isVisible = show
        binding.tvPostLimitCountdownLabel.isVisible = show
        if (!show) return
        val s = (left + 999) / 1000
        binding.tvPostLimitCountdown.text =
            if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
            else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }

    private fun leavePost() {
        showPostLimit(false)
        val web = binding.webView
        if (web.canGoBack()) web.goBack() else web.loadUrl(startUrl())
    }

    /** "More posts at 15:22.", or that the day's sessions are used up. */
    private fun limitMessage(): String =
        if (session.dayLocked) resources.getQuantityString(
            R.plurals.clean_feed_end_day, session.sessionsToday, session.sessionsToday)
        else getString(texts.endMessage,
            DateFormat.getTimeFormat(this).format(Date(session.lockedUntil)))

    /** The page reports friends' posts (by id) as they scroll into view; we persist them. */
    private fun pollSeenPosts() {
        binding.webView.evaluateJavascript(TAKE_JS) { result ->
            val array = runCatching { JSONArray(result) }.getOrNull() ?: return@evaluateJavascript
            val ids = (0 until array.length()).mapNotNull { array.optString(it).ifEmpty { null } }
            if (ids.isEmpty()) return@evaluateJavascript
            lifecycleScope.launch {
                session = prefs.updateCleanFeedSession(network.id) { ScrollBudget.seePosts(it, ids, rules, day(), now()) }
                render()
            }
        }
    }

    private fun checkEmptyFeed() {
        if (!network.watchesEmptyFeed) return
        val now = now()
        val watched = webReady && !messagesOnly && !loggedOut() && network.isFeed(binding.webView.url) &&
            !binding.progress.isVisible && !binding.postLimit.isVisible && !binding.offline.isVisible &&
            !session.isLocked(now) &&
            ScrollBudget.remaining(session, rules, day(now), now) > 0
        if (!watched) {
            showEmptyFeed(emptyFeed.update(false, -1, now))
            return
        }
        binding.webView.evaluateJavascript(SHOWN_JS) { result ->
            showEmptyFeed(emptyFeed.update(true, result?.toIntOrNull() ?: -1, now()))
        }
    }

    private fun showEmptyFeed(show: Boolean) {
        if (binding.emptyFeed.isVisible != show) binding.emptyFeed.isVisible = show
    }

    override fun onResume() {
        super.onResume()
        if (!webReady) return
        binding.webView.onResume()
        binding.webStories.onResume()
        lifecycleScope.launch {
            loadRules()
            applyMode()
            render()
        }
    }

    /**
     * The mode can change while this screen sits in the background: "messages only"
     * takes the user back to messages, leaving it brings the stories tray back.
     */
    private fun applyMode() {
        val web = binding.webView
        if (messagesOnly) {
            val url = web.url
            if (url != null && !loggedOut() && !network.allowedMessagesOnly(url) && network.postIdOf(url) == null) {
                web.loadUrl(network.inboxUrl)
            }
        } else if (!traySetUp) {
            setUpStories()
        } else if (trayStale) {
            syncTray(refresh = true)
        }
        updateTray()
    }

    override fun onPause() {
        super.onPause()
        lastTickAt = 0L
        if (pendingFeedMs > 0L) lifecycleScope.launch { flushFeedTime() }
        if (webReady) {
            binding.webView.onPause()
            binding.webStories.onPause()
        }
        CookieManager.getInstance().flush()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (webReady) binding.webView.saveState(outState)
    }

    override fun onDestroy() {
        unlockJob?.cancel()
        // Never registered when the paywall closed the screen first.
        runCatching { connectivity?.unregisterNetworkCallback(networkBack) }
        fileCallback?.onReceiveValue(null)
        binding.webView.apply {
            stopLoading()
            webChromeClient = null
            destroy()
        }
        binding.webStories.apply {
            stopLoading()
            destroy()
        }
        super.onDestroy()
    }

    private fun render() {
        // Logged out the site shows only its login: no budget or notifications to show.
        val out = loggedOut()
        binding.btnActivity.isVisible = !network.keepsSiteHeader && !messagesOnly && !out
        binding.tvCounter.isVisible = !out
        if (messagesOnly) {
            // No budget here: the counter becomes a "Messages only" label.
            binding.tvCounter.setText(R.string.clean_feed_messages_only)
            binding.tvCounter.contentDescription = getString(R.string.clean_feed_messages_only)
            binding.tvCounter.setTextColor(ContextCompat.getColor(this, R.color.skor_text_dim))
            if (binding.postLimit.isVisible && !timeUpShown) showPostLimit(false)
            renderTimeLeft()
            return
        }
        renderTimeLeft()
        val now = now()
        val locked = session.isLocked(now)
        val remaining = ScrollBudget.remaining(session, rules, day(now), now)
        val limit = rules.limit

        binding.tvCounter.text = getString(R.string.clean_feed_counter, limit - remaining, limit)
        binding.tvCounter.contentDescription =
            getString(texts.counterCd, limit - remaining, limit)
        binding.tvCounter.setTextColor(
            ContextCompat.getColor(this, if (remaining <= 3) R.color.skor_warn else R.color.skor_text_dim)
        )

        // Spent: the feed ends in a "caught up" card; stories and messages stay usable.
        val card = JSONObject()
            .put("title", getString(R.string.clean_feed_end_title))
            .put("message", if (locked) limitMessage() else "")
            .put("messages", getString(texts.cardLink))
            .put("stories", getString(texts.cardTop))
            .put("accent", String.format("#%06X", 0xFFFFFF and ContextCompat.getColor(this, R.color.skor_focus)))
            .put("seen", JSONArray(session.seen + session.opened))
        binding.webView.evaluateJavascript("window.__bbSet && window.__bbSet($remaining, $card)", null)
        if (locked) scheduleUnlock(session.lockedUntil - now)
        else if (binding.postLimit.isVisible) showPostLimit(false)
    }

    /** The pause can end while the screen is open: lift the cover on time. */
    private fun scheduleUnlock(inMs: Long) {
        unlockJob?.cancel()
        unlockJob = lifecycleScope.launch {
            delay(inMs.coerceAtLeast(0L) + 500L)
            session = prefs.updateCleanFeedSession(network.id) { ScrollBudget.current(it, rules, day(), now()) }
            render()
        }
    }

    private suspend fun loadRules() {
        rules = prefs.cleanFeedRules(network.id).first()
        resetMinutes = prefs.dailyResetTimeMinutes.first()
        session = prefs.updateCleanFeedSession(network.id) { ScrollBudget.current(it, rules, day(), now()) }
    }

    private fun day(now: Long = now()) = ScrollBudget.Day(
        TimeUtils.getEffectiveDate(resetMinutes, now), TimeUtils.nextEffectiveDayStartMs(resetMinutes, now))

    private fun now() = System.currentTimeMillis()

    /**
     * "Messages only": the user's setting, or today's feed time is used up. No feed,
     * no stories, no post budget.
     */
    private val messagesOnly: Boolean
        get() = rules.messagesOnly || ScrollBudget.timeSpent(session, rules)

    /**
     * Counts feed time while this screen is in front (the poll loop runs only when
     * resumed). Messages never count. Written every few seconds, and at the limit.
     */
    private fun tickFeedTime() {
        val now = now()
        val counting = rules.dailyMinutes > 0 && !messagesOnly && !binding.postLimit.isVisible &&
            !binding.offline.isVisible && !network.isMessages(binding.webView.url) && !loggedOut()
        if (counting && lastTickAt > 0L) pendingFeedMs += (now - lastTickAt).coerceIn(0L, ScrollBudget.MAX_TICK_MS)
        lastTickAt = now
        val left = (ScrollBudget.timeLeftMs(session, rules) ?: Long.MAX_VALUE) - pendingFeedMs
        if (pendingFeedMs >= FLUSH_MS || (pendingFeedMs > 0L && left <= 0L)) {
            lifecycleScope.launch {
                val wasSpent = messagesOnly
                flushFeedTime()
                if (!wasSpent && messagesOnly) onFeedTimeUp()
            }
        }
        renderTimeLeft(left)
    }

    private suspend fun flushFeedTime() {
        val ms = pendingFeedMs
        if (ms <= 0L) return
        pendingFeedMs = 0L
        session = prefs.updateCleanFeedSession(network.id) { ScrollBudget.addTime(it, ms, rules, day(), now()) }
    }

    /** The timer chip: time left on the feed today. Hidden without a limit or in "messages only". */
    private fun renderTimeLeft(leftMs: Long = (ScrollBudget.timeLeftMs(session, rules) ?: Long.MAX_VALUE) - pendingFeedMs) {
        val show = rules.dailyMinutes > 0 && !messagesOnly && !loggedOut()
        binding.tvTimeLeft.isVisible = show
        if (!show) return
        val s = (leftMs.coerceAtLeast(0L) + 999) / 1000
        val time = String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
        binding.tvTimeLeft.text = getString(R.string.clean_feed_time_left, time)
        binding.tvTimeLeft.contentDescription = getString(R.string.clean_feed_time_left_cd, ((s + 59) / 60).toInt())
        binding.tvTimeLeft.setTextColor(ContextCompat.getColor(this,
            if (s <= 60) R.color.skor_warn else R.color.skor_text_dim))
    }

    /** Today's time just ran out: a cover says so, and the feed turns into messages only. */
    private fun onFeedTimeUp() {
        applyMode()
        render()
        showTimeUp()
    }

    private fun showTimeUp() {
        timeUpShown = true
        binding.postLimit.isVisible = true
        binding.tvPostLimitTitle.text = getString(R.string.clean_feed_time_up_title, rules.dailyMinutes)
        binding.tvPostLimitMessage.setText(R.string.clean_feed_time_up_message)
        binding.tvPostLimitSession.isVisible = false
        binding.tvPostLimitCountdown.isVisible = false
        binding.tvPostLimitCountdownLabel.isVisible = false
    }
}

@AndroidEntryPoint
class CleanInstagramActivity : CleanFeedActivity() {
    override val network = InstagramNetwork
}

@AndroidEntryPoint
class CleanFacebookActivity : CleanFeedActivity() {
    override val network = FacebookNetwork
}

@AndroidEntryPoint
class CleanYouTubeActivity : CleanFeedActivity() {
    override val network = YouTubeNetwork
}

@AndroidEntryPoint
class CleanTikTokActivity : CleanFeedActivity() {
    override val network = TikTokNetwork
}
