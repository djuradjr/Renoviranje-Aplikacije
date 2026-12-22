package com.example.stayfree.domain.cleanfeed

import android.net.Uri
import com.example.stayfree.domain.cleanfeed.CleanNetwork.Nav

/**
 * THE single source of rules for the clean Instagram feed (instagram.com in our own
 * WebView). Instagram changes its site often — when Reels or suggestions leak back
 * in, edit ONLY this file.
 *
 * Two layers, so a site redesign degrades gracefully instead of breaking:
 * - navigation ([decide]): paths, checked on every page and in-site (pushState)
 *   navigation. Survives redesigns because URLs rarely change.
 * - cosmetics ([ADAPTER] inside [CleanFeedJs]): hides the Reels tab and "Suggested"
 *   blocks, tells posts apart by id. Targets link targets and visible labels only,
 *   never Instagram's generated class names.
 *
 * The stories tray lives only on the algorithmic home page, so it is shown from a
 * second, tray-sized WebView ([STORIES_URL], [trayJs]); the feed itself is the
 * Following page. Hiding non-friend posts inside the home feed instead breaks
 * Instagram's virtual list (the feed jumps by screens while scrolling).
 */
data object InstagramNetwork : CleanNetwork {

    const val ID = "instagram"
    const val INSTAGRAM_PACKAGE = "com.instagram.android"

    /** The chronological feed of followed accounts only: no suggestions, no ads. */
    const val HOME_URL = "https://www.instagram.com/?variant=following"
    /** The algorithmic home page, loaded only for its stories tray. */
    const val STORIES_URL = "https://www.instagram.com/"
    /** Search without the Explore grid underneath it. */
    const val SEARCH_URL = "https://www.instagram.com/explore/search/"
    const val INBOX_URL = "https://www.instagram.com/direct/inbox/"
    const val ACTIVITY_URL = "https://www.instagram.com/accounts/activity/"
    /** All results for a search (`?q=`): opened by the keyboard's search key. */
    const val KEYWORD_PATH = "/explore/search/keyword/"
    /** Post grids reached from search, reels included: each one opened counts. */
    val GRID_PATHS = listOf(KEYWORD_PATH, "/explore/tags/", "/explore/locations/")

    override val id = ID
    override val packages = setOf(INSTAGRAM_PACKAGE, "com.instagram.lite")
    override val homeUrl = HOME_URL
    override val storiesUrl = STORIES_URL
    override val inboxUrl = INBOX_URL
    override val activityUrl = ACTIVITY_URL
    override val keepsSiteHeader = false
    override val sessionCookie = "ds_user_id"
    override val supportsMessagesOnly = true
    // The Following feed can come back with no post at all, only suggestions (hidden).
    override val watchesEmptyFeed = true

    // Instagram serves a degraded page to anything marked as an embedded WebView.
    override fun userAgent(webViewDefault: String) = webViewDefault.replace("; wv", "")

    // Login can bounce through Facebook ("Log in with Facebook", some checkpoints).
    private val LOGIN_HOSTS = setOf("facebook.com", "www.facebook.com", "m.facebook.com")

    fun isInstagramHost(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h == "instagram.com" || h.endsWith(".instagram.com")
    }

    override fun decide(url: String): Nav {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return Nav.Ignore
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return if (scheme == "about" || scheme == "data" || scheme == "blob") Nav.Allow else Nav.Ignore
        }
        val host = uri.host?.lowercase()
        if (!isInstagramHost(host)) {
            return if (host in LOGIN_HOSTS) Nav.Allow else Nav.External
        }
        val nav = decidePath(uri.path.orEmpty(), uri.getQueryParameter("variant"))
        // Instagram ends a login, logout or account switch on home with its state in the
        // query (/?e=…, /?flo=…, /?deoia=…): dropping it cut the login short.
        return if (nav == Nav.Redirect(HOME_URL) && isFeed(url)) Nav.Redirect(homeKeeping(uri.encodedQuery)) else nav
    }

    /** [HOME_URL] with every other parameter of [encodedQuery] kept; path-free so it is unit-testable. */
    fun homeKeeping(encodedQuery: String?): String {
        val rest = encodedQuery.orEmpty().split('&')
            .filter { it.isNotEmpty() && it.substringBefore('=') != "variant" }
        return if (rest.isEmpty()) HOME_URL else HOME_URL + "&" + rest.joinToString("&")
    }

    /** Path-level rule, split out so it is testable without android.net.Uri. */
    fun decidePath(rawPath: String, variant: String?): Nav {
        val path = rawPath.lowercase().let { if (it.endsWith("/")) it else "$it/" }
        return when {
            // Home: only the Following (or Favorites) feed, never "For you".
            path == "/" ->
                if (variant == "following" || variant == "favorites") Nav.Allow
                else Nav.Redirect(HOME_URL)
            // The endless Reels feed. A single friend's reel (/reel/<id>/) stays.
            path.startsWith("/reels/") -> Nav.Redirect(HOME_URL)
            // Search, its results, hashtags and places stay, like in the app (every post
            // or reel opened from them counts); the Explore grid doesn't.
            path.startsWith("/explore/search/") || GRID_PATHS.any { path.startsWith(it) } -> Nav.Allow
            path.startsWith("/explore/") -> Nav.Redirect(SEARCH_URL)
            else -> Nav.Allow
        }
    }

    /**
     * Visible labels of suggestion blocks, in the languages we ship (EN + SR). With
     * the app in Serbian the WebView asks for "sr" and Instagram answers in Cyrillic,
     * so both scripts are listed.
     */
    val SUGGESTED_LABELS = listOf(
        "Suggested for you",
        "Suggested posts",
        "Suggested reels",
        "Predlažemo za vas",
        "Predloženo za vas",
        "Predloženo za tebe",
        "Predložene objave",
        "Предлажемо за вас",
        "Предложено за вас",
        "Предложено за тебе",
        "Предложене објаве"
    )

    /** Labels on a sponsored post: a second signal beside the missing post link. */
    val AD_LABELS = listOf("Sponsored", "Ad", "Sponzorisano", "Спонзорисано")

    override fun isStoriesTray(url: String?): Boolean {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        return isInstagramHost(uri.host) && uri.path.orEmpty().let { it == "" || it == "/" } &&
            uri.query.isNullOrEmpty()
    }

    /**
     * The id of a single post or reel page (/p/<id>/, /reel/<id>/, also under a
     * username), or null for any other page. Path-only so it is unit-testable.
     */
    fun postIdOfPath(rawPath: String): String? =
        POST_PATH.find(rawPath)?.groupValues?.get(2)

    // Ids are case-sensitive: only the /p/ part is matched without case.
    private val POST_PATH = Regex("/(p|reel|tv)/([^/?#]+)", RegexOption.IGNORE_CASE)

    override fun postIdOf(url: String?): String? {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return null
        if (!isInstagramHost(uri.host)) return null
        return postIdOfPath(uri.path.orEmpty())
    }

    override fun isMessages(url: String?): Boolean {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        return isInstagramHost(uri.host) && uri.path.orEmpty().startsWith("/direct/")
    }

    override fun isAuth(url: String?): Boolean {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        val host = uri.host?.lowercase()
        if (host in LOGIN_HOSTS) return true
        return isInstagramHost(host) && isAuthPath(uri.path.orEmpty())
    }

    /** Login, one-tap "Continue as", password and checkpoint pages; notifications are not. */
    fun isAuthPath(rawPath: String): Boolean {
        val path = rawPath.lowercase()
        if (path.startsWith("/accounts/activity")) return false
        return path.startsWith("/accounts/") || path.startsWith("/challenge/") ||
            path.startsWith("/auth_platform/")
    }

    override fun allowedMessagesOnly(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase()
        if (scheme == "about" || scheme == "data" || scheme == "blob") return true
        val host = uri.host?.lowercase()
        // Login can bounce through Facebook.
        if (host in LOGIN_HOSTS) return true
        return isInstagramHost(host) && allowedMessagesOnlyPath(uri.path.orEmpty())
    }

    /** Messages and the sign-in pages; path-only so it is unit-testable. */
    fun allowedMessagesOnlyPath(rawPath: String): Boolean {
        val path = rawPath.lowercase().let { if (it.endsWith("/")) it else "$it/" }
        if (path.startsWith("/direct/")) return true
        return MESSAGES_ONLY_AUTH_PATHS.any { path.startsWith(it) }
    }

    // Sign-in, two-factor and checkpoint pages: never feed content.
    private val MESSAGES_ONLY_AUTH_PATHS = listOf(
        "/accounts/login/", "/accounts/onetap/", "/accounts/two_factor/",
        "/accounts/password/", "/accounts/suspended/", "/accounts/logout/",
        "/challenge/", "/auth_platform/", "/two_factor/"
    )

    override fun isFeed(url: String?): Boolean {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        return isInstagramHost(uri.host) && uri.path.orEmpty().let { it == "" || it == "/" }
    }

    /**
     * Instagram's half of the page script. Posts are <article>s, told apart by their
     * /p/ or /reel/ link, so ads and hidden posts never count.
     */
    private val ADAPTER: String by lazy {
        val labels = SUGGESTED_LABELS.joinToString(",") { "\"" + it.lowercase() + "\"" }
        val adLabels = AD_LABELS.joinToString(",") { "\"" + it.lowercase() + "\"" }
        """
        // The Explore tab stays: it is the only way to search, and the grid it would
        // open is redirected to plain search by decide().
        // The header is fixed; the nav around it holds its place with a 45px spacer.
        // Its own rule: an engine without :has() drops only this one.
        var CSS = 'a[href="/reels/"],a[href^="/reels/"]{display:none!important}' +
          '[data-bb-home] header{display:none!important}' +
          '[data-bb-home] nav:has(header){display:none!important}';
        var INBOX = '/direct/inbox/';
        var KEYWORD = '$KEYWORD_PATH';
        var labels = [$labels];
        var adLabels = [$adLabels];
        function home(){ return location.pathname === '/'; }
        // The mobile site does nothing on the search key; the app shows all results.
        document.addEventListener('keydown', function(e){
          var t = e.target;
          if (e.keyCode !== 13 || !t || t.tagName !== 'INPUT') return;
          if (location.pathname.indexOf('/explore/search') !== 0) return;
          var q = (t.value || '').trim();
          if (!q) return;
          e.preventDefault();
          location.assign(KEYWORD + '?q=' + encodeURIComponent(q));
        }, true);
        // A profile shows a grid; a post opened from it is counted by its URL.
        function counts(){ return home(); }
        function posts(){ return document.querySelectorAll('article'); }
        function cardHost(){ return document.querySelector('main'); }
        function postId(a){
          var links = a.querySelectorAll('a[href]');
          for (var i = 0; i < links.length; i++) {
            var m = links[i].getAttribute('href').match(/\/(p|reel)\/([^\/?]+)/);
            if (m) return m[2];
          }
          return null;
        }
        function block(el){
          var art = el.closest('article');
          if (art) return art;
          var best = null, node = el.parentElement, max = window.innerHeight * 1.5;
          for (var i = 0; node && i < 8; i++, node = node.parentElement) {
            if (node.tagName === 'MAIN' || node === document.body) break;
            if (node.offsetHeight > max) break;
            best = node;
          }
          return best;
        }
        function tidy(){
          var spans = document.querySelectorAll('span,h2,h3,div[role="heading"]');
          for (var i = 0; i < spans.length; i++) {
            var t = (spans[i].textContent || '').trim().toLowerCase();
            if (t.length > 40 || labels.indexOf(t) < 0) continue;
            var b = block(spans[i]);
            if (b) off(b);
          }
          // On the feed the stories tray sits above, so Instagram's own header goes.
          if (home()) document.documentElement.setAttribute('data-bb-home', '1');
          else document.documentElement.removeAttribute('data-bb-home');
          if (home()) hideAds();
          pinReels();
        }
        // A reel opened from messages plays in a swiper (scroll-snap, same URL) that goes
        // on to suggested reels: the swiper is pinned to the reel it opened on.
        function pinReels(){
          var vs = document.querySelectorAll('video');
          for (var i = 0; i < vs.length; i++) {
            for (var n = vs[i].parentElement; n && n !== document.body; n = n.parentElement) {
              if (n.hasAttribute('data-bb-pin')) break;
              var cs = getComputedStyle(n);
              if (cs.overflowY !== 'auto' && cs.overflowY !== 'scroll') continue;
              var snap = cs.scrollSnapType || '';
              if (snap.indexOf('y') >= 0 && snap.indexOf('mandatory') >= 0) pin(n);
              break;
            }
          }
        }
        // A reel opened in a conversation plays in an overlay with no history entry, so
        // Back went past the conversation to the inbox. Back closes the overlay first,
        // through its own close button: the small top-left button with an icon that is
        // not covered (the conversation's own one lies underneath). Position, not label.
        window.__bbCloseLayer = function(){
          if (location.pathname.indexOf('/direct/') !== 0) return 0;
          var open = false, vs = document.querySelectorAll('video');
          for (var i = 0; i < vs.length && !open; i++) {
            var v = vs[i].getBoundingClientRect();
            open = v.width >= innerWidth * 0.9 && v.height >= innerHeight * 0.6 && v.top < innerHeight && v.bottom > 0;
          }
          if (!open) return 0;
          var best = null, score = 0, bs = document.querySelectorAll('[role="button"],button');
          for (var j = 0; j < bs.length; j++) {
            var r = bs[j].getBoundingClientRect();
            if (!r.width || r.width > 80 || r.height > 80 || r.left > innerWidth / 4 ||
              r.top < 0 || r.top > innerHeight / 6 || !bs[j].querySelector('svg')) continue;
            var hit = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);
            if (!hit || !bs[j].contains(hit)) continue;
            if (!best || r.left + r.top < score) { best = bs[j]; score = r.left + r.top; }
          }
          if (!best) return 0;
          best.click();
          return 1;
        };
        function pin(s){
          s.setAttribute('data-bb-pin', String(s.scrollTop));
          s.style.setProperty('overflow-y', 'hidden', 'important');
          s.addEventListener('scroll', function(){
            var top = +s.getAttribute('data-bb-pin');
            if (s.scrollTop !== top) s.scrollTop = top;
          });
        }
        // The Following feed carries no ads today; this is the net if that changes.
        // An ad is a post with media but no link to a post (/p/ or /reel/): true in
        // every language. The "Sponsored" label is only a second signal. A post still
        // loading has no link yet either: collapsing it then and opening it again once
        // its link shows up made the feed jump up and down while images loaded. So a
        // post without a link counts as an ad only after AD_SETTLE ms; a labelled one
        // goes at once.
        var AD_SETTLE = 3000;
        function hideAds(){
          var arts = document.querySelectorAll('article');
          for (var i = 0; i < arts.length; i++) {
            var a = arts[i], ad = a.hasAttribute('data-bb-ad');
            if (postId(a)) {
              if (ad && !hasAdLabel(a)) {
                a.removeAttribute('data-bb-ad');
                if (ended) a.setAttribute('data-bb-end', '1'); else on(a);
              }
              continue;
            }
            if (ad) continue;
            if (hasAdLabel(a)) { a.setAttribute('data-bb-ad', '1'); off(a); continue; }
            if (!a.querySelector('img,video')) continue;
            var since = +a.getAttribute('data-bb-since');
            if (!since) {
              a.setAttribute('data-bb-since', String(Date.now()));
              setTimeout(function(){ window.__bbClean && window.__bbClean(); }, AD_SETTLE + 100);
            } else if (Date.now() - since >= AD_SETTLE) {
              a.setAttribute('data-bb-ad', '1'); off(a);
            }
          }
        }
        function hasAdLabel(a){
          var spans = a.querySelectorAll('span,a');
          for (var i = 0; i < spans.length; i++) {
            if (spans[i].childElementCount) continue;
            if (adLabels.indexOf((spans[i].textContent || '').trim().toLowerCase()) >= 0) return true;
          }
          return false;
        }
        """.trimIndent()
    }

    override val injectedJs: String by lazy { CleanFeedJs.build(ADAPTER) }

    /**
     * For the stories WebView: page scrolling off, every fixed or sticky bar (header,
     * tab bar, "Use the app") and everything else beside the tray hidden, the tray
     * pinned to the top. The tray
     * is found as the horizontal scroller around a story ring (a canvas inside a
     * button), or around "Your story" when no ring is there, never by label, so it
     * works in any language. Evaluates to the tray
     * height in CSS px (= dp), 0 while the tray has not rendered yet, -1 logged out.
     */
    override val trayJs = """
        (function(){
          function scroller(el){
            for (var n = el; n && n !== document.body; n = n.parentElement) {
              var ox = getComputedStyle(n).overflowX;
              if (ox === 'auto' || ox === 'scroll') return n;
            }
            return null;
          }
          function tray(){
            // Posts carry rings too: only rings outside an article are stories.
            var rings = document.querySelectorAll('[role="button"] canvas');
            for (var i = 0; i < rings.length; i++) {
              if (rings[i].closest('article')) continue;
              var s = scroller(rings[i]);
              if (s) return s;
            }
            // No unseen story: the tray holds only "Your story", a picture without a
            // ring. It is then the topmost visible horizontal scroller around a picture,
            // one row high (the tray WebView is only as tall as the tray, so no viewport
            // fraction works here).
            var best = null, top = 0, imgs = document.querySelectorAll('img');
            for (var j = 0; j < imgs.length; j++) {
              if (imgs[j].closest('article')) continue;
              var c = scroller(imgs[j]);
              if (!c) continue;
              var r = c.getBoundingClientRect();
              if (r.height <= 0 || r.height > 300) continue;
              if (!best || r.top < top) { best = c; top = r.top; }
            }
            return best;
          }
          function fit(){
            if (!document.getElementById('bb-tray')) {
              var s = document.createElement('style'); s.id = 'bb-tray';
              s.textContent = 'html,body{overflow:hidden!important}';
              (document.head || document.documentElement).appendChild(s);
            }
            // Logged out: no tray will come, and the one shown before is stale.
            if (document.querySelector('input[type="password"]')) return -1;
            // The "Continue as" page has no form either, only buttons and not a single
            // link; a home page that is still loading can look like that for a moment.
            var bare = document.readyState === 'complete' && !document.querySelector('a[href]') &&
              document.querySelector('[role="button"]');
            if (!bare) window.__bbBareSince = 0;
            else if (!window.__bbBareSince) window.__bbBareSince = Date.now();
            else if (Date.now() - window.__bbBareSince > 1500) return -1;
            var t = tray();
            var all = document.body ? document.body.getElementsByTagName('*') : [];
            for (var i = 0; i < all.length; i++) {
              if (t && (all[i] === t || all[i].contains(t))) continue;
              var p = getComputedStyle(all[i]).position;
              if (p === 'fixed' || p === 'sticky') all[i].style.setProperty('display', 'none', 'important');
            }
            if (!t) return 0;
            // Only the tray: every branch beside its own line of ancestors goes, so a
            // prompt Instagram opens on its home page ("Save your login info?",
            // notifications) can never sit over the rings, wherever it is rendered.
            for (var n = t; n.parentElement && n !== document.body; n = n.parentElement) {
              for (var c = n.parentElement.firstElementChild; c; c = c.nextElementSibling) {
                if (c !== n && c.style.display !== 'none') c.style.setProperty('display', 'none', 'important');
              }
            }
            // The page does not scroll (its layout is one viewport tall), so the tray is
            // pinned to the top of the viewport instead.
            if (!t.hasAttribute('data-bb-pinned')) {
              t.setAttribute('data-bb-pinned', '1');
              var bg = getComputedStyle(document.body).backgroundColor;
              if (!bg || bg === 'rgba(0, 0, 0, 0)') bg = getComputedStyle(document.documentElement).backgroundColor;
              t.style.cssText += ';position:fixed!important;top:0!important;left:0!important;right:0!important;' +
                'z-index:2147483647!important;background-color:' + bg + '!important;';
            }
            return Math.ceil(t.getBoundingClientRect().height);
          }
          if (!window.__bbTray) {
            var queued = false;
            window.__bbTray = fit;
            new MutationObserver(function(){
              if (queued) return; queued = true;
              setTimeout(function(){ queued = false; fit(); }, 300);
            }).observe(document, {childList: true, subtree: true});
          }
          return fit();
        })()
    """.trimIndent()
}
