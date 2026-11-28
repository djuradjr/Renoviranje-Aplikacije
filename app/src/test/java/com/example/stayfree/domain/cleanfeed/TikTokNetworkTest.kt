package com.example.stayfree.domain.cleanfeed

import com.example.stayfree.domain.cleanfeed.CleanNetwork.Nav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Path rules only: decide() needs android.net.Uri, which plain unit tests lack. */
class TikTokNetworkTest {

    private val home = Nav.Redirect(TikTokNetwork.HOME_URL)

    private fun decide(path: String, vararg query: Pair<String, String>): Nav =
        TikTokNetwork.decidePath(path) { key -> query.firstOrNull { it.first == key }?.second }

    @Test fun `TikTok counts videos 5 to 30, starting at 10`() {
        assertEquals(listOf(5, 10, 15, 20, 30), TikTokNetwork.limitSteps)
        assertEquals(10, TikTokNetwork.defaultLimit)
    }

    @Test fun `all three TikTok apps get the clean feed`() {
        for (pkg in listOf("com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go", "com.ss.android.ugc.trill")) {
            assertEquals(pkg, TikTokNetwork, CleanNetwork.forPackage(pkg))
        }
        assertEquals(TikTokNetwork, CleanNetwork.forId("tiktok"))
    }

    @Test fun `For You, Explore, LIVE, Shop and Following go to messages`() {
        for (path in listOf("", "/", "/foryou", "/explore", "/live", "/live/abc", "/shop", "/following",
                "/friends", "/shortdrama", "/discover/cats", "/tag/cats", "/music/song-123", "/@creator/live", "/FORYOU/")) {
            assertEquals(path, home, decide(path))
        }
    }

    @Test fun `video search becomes account search`() {
        assertEquals(Nav.Redirect(TikTokNetwork.SEARCH_URL + "?q=ma%C4%8Dke+sme%C5%A1ne"),
            decide("/search/video", "q" to "mačke smešne"))
        assertEquals(Nav.Redirect(TikTokNetwork.SEARCH_URL + "?q=x"), decide("/search", "q" to "x"))
        assertEquals(Nav.Redirect(TikTokNetwork.SEARCH_URL), decide("/search/live"))
    }

    @Test fun `messages, profiles, single videos, account search and sign-in stay`() {
        for (path in listOf("/messages", "/@tiktok", "/@tiktok/", "/@tiktok/video/7300000000000000001",
                "/@tiktok/photo/7300000000000000002", "/search/user", "/login", "/login/phone-or-email/email",
                "/signup", "/setting")) {
            assertEquals(path, Nav.Allow, decide(path))
        }
    }

    @Test fun `video and photo pages give their id`() {
        assertEquals("7300000000000000001", TikTokNetwork.postIdOfPath("/@tiktok/video/7300000000000000001"))
        assertEquals("7300000000000000002", TikTokNetwork.postIdOfPath("/@a.b_c/photo/7300000000000000002/"))
        assertEquals(null, TikTokNetwork.postIdOfPath("/@tiktok"))
        assertEquals(null, TikTokNetwork.postIdOfPath("/messages"))
        assertEquals(null, TikTokNetwork.postIdOfPath("/@tiktok/video/"))
    }

    @Test fun `desktop user agent keeps the WebView's Chrome version`() {
        val ua = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Build/AP; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/138.0.7204.63 Mobile Safari/537.36"
        val out = TikTokNetwork.userAgent(ua)
        assertTrue(out, out.contains("X11; Linux x86_64") && out.contains("Chrome/138.0.7204.63"))
        assertTrue(out, !out.contains("Mobile") && !out.contains("wv"))
    }
}
