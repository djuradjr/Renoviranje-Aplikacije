package com.example.stayfree.domain.cleanfeed

import android.net.Uri
import com.example.stayfree.domain.cleanfeed.CleanNetwork.Nav
import java.net.URLEncoder

/**
 * THE single source of rules for clean TikTok. When For You or swiping leaks back in,
 * edit ONLY this file.
 *
 * It runs the DESKTOP site (www.tiktok.com with a desktop user agent): the mobile site
 * pushes "open the app" over every page and has no messages. Home is the messages
 * page; there is no video feed at all, not even Following. Profiles and single videos
 * stay, one video at a time.
 *
 * Sign-in stays inside the WebView. Nothing is disguised to get through Google's
 * sign-in: if Google refuses it here, that is the answer. Ads are left alone.
 */
data object TikTokNetwork : CleanNetwork {

    const val ID = "tiktok"
    const val TIKTOK_PACKAGE = "com.zhiliaoapp.musically"
    const val TIKTOK_LITE_PACKAGE = "com.zhiliaoapp.musically.go"
    const val TIKTOK_ASIA_PACKAGE = "com.ss.android.ugc.trill"

    private const val BASE = "https://www.tiktok.com"
    const val HOME_URL = "$BASE/messages"
    const val SEARCH_URL = "$BASE/search/user"

    /**
     * The Following/Friends video feeds: a feed of videos even if only from followed
     * accounts. Flip to false to let them through.
     */
    private const val HIDE_FOLLOWING = true

    // Top-level pages that are endless video feeds (For You, Explore, LIVE, Shop, tags, sounds).
    private val FEED_PAGES = setOf(
        "foryou", "explore", "live", "shop", "shortdrama", "discover", "tag", "music", "channel",
        "trending", "topics", "coin", "lives"
    )
    private val FOLLOWING_PAGES = setOf("following", "friends")
    // Short links resolve to a video on www; mobile pages open on the desktop site.
    private val SHORT_HOSTS = setOf("vm.tiktok.com", "vt.tiktok.com")
    private val LOGIN_HOSTS = setOf("accounts.google.com", "appleid.apple.com")

    override val id = ID
    override val packages = setOf(TIKTOK_PACKAGE, TIKTOK_LITE_PACKAGE, TIKTOK_ASIA_PACKAGE)
    override val homeUrl = HOME_URL
    override val storiesUrl: String? = null
    override val inboxUrl = HOME_URL
    override val activityUrl = HOME_URL
    override val keepsSiteHeader = true
    override val trayJs: String? = null

    /** Videos per session: short videos, so a longer ladder than YouTube. */
    override val limitSteps = listOf(5, 10, 15, 20, 30)
    override val defaultLimit = 10

    /** Desktop Chrome on Linux, with the WebView's own Chrome version. */
    override fun userAgent(webViewDefault: String): String {
        val chrome = Regex("Chrome/([\\d.]+)").find(webViewDefault)?.groupValues?.get(1) ?: "131.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$chrome Safari/537.36"
    }

    fun isTikTokHost(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h == "tiktok.com" || h.endsWith(".tiktok.com")
    }

    override fun decide(url: String): Nav {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return Nav.Ignore
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return if (scheme == "about" || scheme == "data" || scheme == "blob") Nav.Allow else Nav.Ignore
        }
        val host = uri.host?.lowercase()
        return when {
            host in LOGIN_HOSTS || host?.startsWith("accounts.google.") == true -> Nav.Allow
            !isTikTokHost(host) -> Nav.External
            host in SHORT_HOSTS -> Nav.Allow
            host != "www.tiktok.com" ->
                Nav.Redirect(uri.buildUpon().scheme("https").authority("www.tiktok.com").build().toString())
            else -> decidePath(uri.path.orEmpty()) { uri.getQueryParameter(it) }
        }
    }

    /** Path-level rule, split out so it is testable without android.net.Uri. */
    fun decidePath(rawPath: String, param: (String) -> String?): Nav {
        val path = rawPath.lowercase().trimEnd('/')
        val first = path.removePrefix("/").substringBefore('/')
        return when {
            path.isEmpty() -> Nav.Redirect(HOME_URL)
            first in FEED_PAGES -> Nav.Redirect(HOME_URL)
            first in FOLLOWING_PAGES -> if (HIDE_FOLLOWING) Nav.Redirect(HOME_URL) else Nav.Allow
            // A creator's LIVE is an endless stream with its own swipe-on.
            first.startsWith("@") && path.endsWith("/live") -> Nav.Redirect(HOME_URL)
            // Search finds accounts only: its video, LIVE and photo tabs are feeds.
            first == "search" && path != "/search/user" -> Nav.Redirect(searchUrl(param("q")))
            else -> Nav.Allow
        }
    }

    private fun searchUrl(query: String?): String =
        if (query.isNullOrBlank()) SEARCH_URL else SEARCH_URL + "?q=" + URLEncoder.encode(query, "UTF-8")

    override fun isStoriesTray(url: String?) = false

    /** The id of a single video or photo post (/@user/video/<id>, /@user/photo/<id>), or null. */
    fun postIdOfPath(rawPath: String): String? = POST_PATH.find(rawPath)?.groupValues?.get(1)

    private val POST_PATH = Regex("^/@[^/]+/(?:video|photo)/(\\d+)", RegexOption.IGNORE_CASE)

    override fun postIdOf(url: String?): String? {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return null
        if (!isTikTokHost(uri.host)) return null
        return postIdOfPath(uri.path.orEmpty())
    }

    override fun isMessages(url: String?): Boolean {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        return isTikTokHost(uri.host) && uri.path.orEmpty().trimEnd('/') == "/messages"
    }

    /** No feed page: home is messages. */
    override fun isFeed(url: String?) = false

    /**
     * TikTok's half of the page script. Targets TikTok's data-e2e attributes and link
     * targets, never its generated class names. Comments stay; ads are not touched.
     */
    private val ADAPTER = """
        var FEEDS = '/foryou,/explore,/live,/shop,/shortdrama,/following,/friends'.split(',');
        var CSS =
          // Side nav entries and links that lead to a video feed.
          FEEDS.map(function(p){ return 'a[href^="' + p + '"],a[href^="https://www.tiktok.com' + p + '"]'; }).join(',') + ',' +
          'a[href="/"],[data-e2e="nav-foryou"],[data-e2e="nav-explore"],[data-e2e="nav-following"],' +
          '[data-e2e="nav-friends"],[data-e2e="nav-live"],[data-e2e="nav-shop"],[data-e2e="nav-short-drama"],' +
          // Suggested accounts in the side nav.
          '[data-e2e="suggest-accounts"],[data-e2e="following-accounts"],' +
          // A video link opens a one-column feed: the opened video first, recommendations
          // appended below it as the column scrolls. Only the first one stays.
          '[data-e2e="recommend-list-item-container"]~[data-e2e="recommend-list-item-container"],' +
          '[data-e2e="arrow-right"],[data-e2e="arrow-left"],[data-e2e="browse-video-nav"],[data-e2e="related-video"]' +
          '{display:none!important}';
        var INBOX = '/messages';
        function home(){ return location.pathname === '/messages'; }
        // Videos are counted one by one by URL, never by scrolling.
        function counts(){ return false; }
        function cardHost(){ return document.querySelector('main') || document.body; }
        function posts(){ return []; }
        function postId(u){ return null; }
        function onVideo(){ return /^\/@[^\/]+\/(video|photo)\//.test(location.pathname); }
        // On a single video, wheel and arrow keys would move to the next one.
        if (!window.__bbTtNav) {
          window.__bbTtNav = 1;
          var within = function(e, sel){ return e.target && e.target.closest && e.target.closest(sel); };
          var stop = function(e){
            if (onVideo() && !within(e, '[data-e2e*="comment"],textarea,input,[contenteditable]')) e.stopImmediatePropagation();
          };
          window.addEventListener('wheel', function(e){
            if (onVideo() && within(e, 'video,[data-e2e="feed-video"],[data-e2e="browse-video"]')) { stop(e); e.preventDefault(); }
          }, {capture: true, passive: false});
          window.addEventListener('keydown', function(e){
            if (e.key === 'ArrowDown' || e.key === 'ArrowUp' || e.key === 'PageDown' || e.key === 'PageUp') stop(e);
          }, true);
        }
        function tidy(){}
    """.trimIndent()

    override val injectedJs: String by lazy { CleanFeedJs.build(ADAPTER) }
}
