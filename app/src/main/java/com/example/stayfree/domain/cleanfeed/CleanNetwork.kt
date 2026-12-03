package com.example.stayfree.domain.cleanfeed

/**
 * One social network's clean feed: where its pages live, which navigations are
 * redirected and its page script. The screen, the post limit ([ScrollBudget]) and
 * the end card ([CleanFeedJs]) are shared by every network.
 */
sealed interface CleanNetwork {
    /** Key of this network's stored settings and session. */
    val id: String
    /** The real app(s) this clean feed stands in for. */
    val packages: Set<String>
    val homeUrl: String
    /** The page the stories tray is cut from; null = no tray. */
    val storiesUrl: String?
    val inboxUrl: String
    val activityUrl: String
    /** Run on every page and in-site navigation: [CleanFeedJs] around this network's rules. */
    val injectedJs: String
    /**
     * The site's own header stays on the feed (it carries search, messages and
     * notifications), so the screen adds no notifications button of its own.
     */
    val keepsSiteHeader: Boolean
    /** Cuts [storiesUrl] down to the tray; evaluates to its height in dp, 0 until it renders, -1 logged out. */
    val trayJs: String?
    /**
     * The cookie holding the logged-in user's id, or null. With one, the site's login is
     * left alone while it is missing (no redirect, no page script) and the tray follows
     * it; a network with a tray must have one.
     */
    val sessionCookie: String? get() = null
    /**
     * The client hints name Chrome, not "Android WebView" ([chromeBrand]): Instagram never
     * lets a new login finish in a WebView it recognises. YouTube and TikTok keep theirs,
     * their layouts depend on it.
     */
    val passesAsChrome: Boolean get() = false

    /** Offers the "messages only" mode ([ScrollBudget.Rules.messagesOnly]). */
    val supportsMessagesOnly: Boolean get() = false

    /**
     * In "messages only" mode: may [url] load on its own, with no post opened from
     * messages involved? Messages and the sign-in flow only; everything else goes
     * back to [inboxUrl].
     */
    fun allowedMessagesOnly(url: String): Boolean = isMessages(url)

    /** Limit choices offered in the app (per session) and the starting one. */
    val limitSteps: List<Int> get() = ScrollBudget.LIMIT_STEPS
    val defaultLimit: Int get() = ScrollBudget.DEFAULT_LIMIT

    fun userAgent(webViewDefault: String): String
    fun decide(url: String): Nav
    /** The tray WebView keeps only this page; anything else opens in the feed. */
    fun isStoriesTray(url: String?): Boolean
    /** The id of a single post page, or null for any other page. */
    fun postIdOf(url: String?): String?
    /** Messages: a post opened from here is always allowed and never counted. */
    fun isMessages(url: String?): Boolean
    /** The feed page, where the stories tray belongs above the posts. */
    fun isFeed(url: String?): Boolean
    /** A login / account-switch page: the tray never hands one to the feed. */
    fun isAuth(url: String?): Boolean = false

    companion object {
        val ALL: List<CleanNetwork> get() = listOf(InstagramNetwork, FacebookNetwork, YouTubeNetwork, TikTokNetwork)

        /** The clean feed that stands in for [packageName], or null if it has none. */
        fun forPackage(packageName: String?): CleanNetwork? = ALL.firstOrNull { packageName in it.packages }

        fun forId(id: String): CleanNetwork? = ALL.firstOrNull { it.id == id }

        /** A client-hint brand as Chrome on the same engine reports it. */
        fun chromeBrand(brand: String): String = if (brand == "Android WebView") "Google Chrome" else brand

        /** The value of cookie [name] in a `Cookie` header ("a=1; b=2"), or null if absent or empty. */
        fun cookieValue(cookieHeader: String?, name: String): String? =
            cookieHeader.orEmpty().split(';').firstNotNullOfOrNull { part ->
                val pair = part.trim()
                if (pair.substringBefore('=') == name) pair.substringAfter('=', "").ifEmpty { null } else null
            }
    }

    sealed interface Nav {
        /** Let the WebView load it. */
        data object Allow : Nav
        /** Load [url] instead (Reels, Explore, the algorithmic home feed). */
        data class Redirect(val url: String) : Nav
        /** A normal link out of the network — hand it to the browser. */
        data object External : Nav
        /** Drop it: app deep links (intent:, instagram://, fb://) would open the real app. */
        data object Ignore : Nav
    }
}
