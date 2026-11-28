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
     * The desktop page at phone width, on a single video: the left nav rail goes (Back
     * leads out), the video card narrows so like/comment/share fit beside it, and the
     * side panel (comments + "You may like") opens over the whole screen with only its
     * first tab, Comments. The panel has no data-e2e: it is found by the readable
     * component name TikTok's CSS keeps inside its class ("RightPanelContainer"), and
     * its tabs by their order, never by label, so it works in any language.
     */
    private val FIT_JS = """
        function rail(){
          var main = document.querySelector('[id^="main-content"]');
          var n = document.querySelector('[data-e2e="nav-search"]');
          while (n && main && n.parentElement && !n.parentElement.contains(main)) n = n.parentElement;
          return main && n && !n.contains(main) ? n : null;
        }
        function fit(){
          var video = onVideo();
          if (video) document.documentElement.setAttribute('data-bb-video', '1');
          else document.documentElement.removeAttribute('data-bb-video');
          var r = rail();
          if (r && !r.hasAttribute('data-bb-rail')) r.setAttribute('data-bb-rail', '1');
          if (!video) return;
          var p = document.querySelector(PANEL);
          var open = !!(p && p.offsetWidth);
          var x = document.getElementById('bb-close');
          if (open) {
            if (!p.style.backgroundColor) {
              var bg = getComputedStyle(document.body).backgroundColor;
              if (!bg || bg === 'rgba(0, 0, 0, 0)') bg = getComputedStyle(document.documentElement).backgroundColor;
              if (!bg || bg === 'rgba(0, 0, 0, 0)') bg = '#121212';
              p.style.setProperty('background-color', bg, 'important');
            }
            var bar = p.querySelector('[role="tablist"],[class*="tabbar"]');
            var own = bar ? bar.querySelectorAll('button') : [];
            for (var i = 1; i < own.length; i++) own[i].style.setProperty('display', 'none', 'important');
            if (own.length && !p.hasAttribute('data-bb-tab')) { p.setAttribute('data-bb-tab', '1'); own[0].click(); }
            // "You may like" content, should it render anyway: other videos' tiles.
            var links = p.querySelectorAll('a[href*="/video/"],a[href*="/photo/"]');
            for (var j = 0; j < links.length; j++) {
              if (links[j].closest('[data-e2e*="comment"]')) continue;
              links[j].style.setProperty('display', 'none', 'important');
            }
            if (!x) {
              x = document.createElement('button'); x.id = 'bb-close'; x.textContent = '✕';
              x.setAttribute('aria-label', 'Close');
              x.onclick = function(){
                var c = document.querySelector('[data-e2e="comment-icon"]');
                if (c) c.click();
              };
              document.body.appendChild(x);
            }
            // screen.width, not 100vw: a wide dialog (the captcha) widens the viewport.
            p.style.setProperty('width', screen.width + 'px', 'important');
            x.style.left = (screen.width - 48) + 'px';
            x.style.display = 'block';
          } else {
            if (p) p.removeAttribute('data-bb-tab');
            if (x) x.style.display = 'none';
          }
        }
    """.trimIndent()

    /**
     * TikTok's half of the page script. Targets TikTok's data-e2e attributes and link
     * targets, never its generated class names. Comments stay; ads are not touched.
     */
    private val ADAPTER = """
        var FEEDS = '/foryou,/explore,/live,/shop,/shortdrama,/following,/friends'.split(',');
        var PANEL = '[class*="RightPanelContainer"]';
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
          '[data-e2e="arrow-right"],[data-e2e="arrow-left"],[data-e2e="browse-video-nav"],[data-e2e="related-video"],' +
          'html[data-bb-video] [data-bb-rail]{display:none!important}' +
          // Fitted to the phone on a video page: see FIT_JS. Clipping the overflow keeps
          // the viewport at screen width (a long caption or the captcha widened it).
          'html[data-bb-video],html[data-bb-video] body{overflow-x:hidden!important}' +
          'html[data-bb-video] [data-e2e="feed-video"]{min-width:0!important;' +
          'width:calc(100vw - 92px)!important;max-width:calc(100vw - 92px)!important}' +
          'html[data-bb-video] ' + PANEL + '{position:fixed!important;top:0!important;left:0!important;' +
          'max-width:100vw!important;height:100vh!important;z-index:2147483646!important;' +
          'overflow-y:auto!important;padding-top:44px!important;box-sizing:border-box!important}' +
          '#bb-close{display:none;position:fixed;top:4px;z-index:2147483647;width:40px;height:40px;' +
          'border:0;border-radius:20px;background:rgba(255,255,255,.12);color:inherit;font-size:20px}';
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
          // The side panel opens by a class change, which the page observer does not see.
          window.addEventListener('click', function(){
            setTimeout(function(){ if (window.__bbClean) window.__bbClean(); }, 300);
            setTimeout(function(){ if (window.__bbClean) window.__bbClean(); }, 1200);
          }, true);
          window.addEventListener('keydown', function(e){
            if (e.key === 'ArrowDown' || e.key === 'ArrowUp' || e.key === 'PageDown' || e.key === 'PageUp') stop(e);
          }, true);
        }
        function tidy(){ fit(); }
    """.trimIndent() + "\n" + FIT_JS

    override val injectedJs: String by lazy { CleanFeedJs.build(ADAPTER) }
}
