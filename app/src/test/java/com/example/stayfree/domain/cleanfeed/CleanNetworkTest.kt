package com.example.stayfree.domain.cleanfeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CleanNetworkTest {

    @Test
    fun `cookie value is read from a cookie header`() {
        val header = "csrftoken=abc; ds_user_id=123456; mid=xyz"
        assertEquals("123456", CleanNetwork.cookieValue(header, "ds_user_id"))
        assertEquals("abc", CleanNetwork.cookieValue("csrftoken=abc", "csrftoken"))
    }

    @Test
    fun `missing, empty or only similarly named cookie is null`() {
        assertNull(CleanNetwork.cookieValue(null, "ds_user_id"))
        assertNull(CleanNetwork.cookieValue("", "ds_user_id"))
        assertNull(CleanNetwork.cookieValue("csrftoken=abc; mid=xyz", "ds_user_id"))
        assertNull(CleanNetwork.cookieValue("ds_user_id=; mid=xyz", "ds_user_id"))
        assertNull(CleanNetwork.cookieValue("ds_user_id_old=1", "ds_user_id"))
        assertNull(CleanNetwork.cookieValue("ds_user_id", "ds_user_id"))
    }

    @Test
    fun `only the webview brand becomes chrome`() {
        assertEquals("Google Chrome", CleanNetwork.chromeBrand("Android WebView"))
        assertEquals("Chromium", CleanNetwork.chromeBrand("Chromium"))
        assertEquals("Not.A/Brand", CleanNetwork.chromeBrand("Not.A/Brand"))
    }

    @Test
    fun `instagram and facebook pass as chrome, youtube and tiktok keep their client hints`() {
        assert(InstagramNetwork.passesAsChrome)
        assert(FacebookNetwork.passesAsChrome)
        assert(!YouTubeNetwork.passesAsChrome)
        assert(!TikTokNetwork.passesAsChrome)
    }

    @Test
    fun `instagram user agent drops both webview marks and keeps the real chrome version`() {
        val webView = "Mozilla/5.0 (Linux; Android 17; sdk_gphone16k_x86_64 Build/CP21.260306.017.A1; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/158.0.8127.92 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (Linux; Android 17; sdk_gphone16k_x86_64 Build/CP21.260306.017.A1) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.8127.92 Mobile Safari/537.36",
            InstagramNetwork.userAgent(webView)
        )
    }

    @Test
    fun `networks with a stories tray name their session cookie`() {
        assertEquals("ds_user_id", InstagramNetwork.sessionCookie)
        assertEquals("c_user", FacebookNetwork.sessionCookie)
        for (network in CleanNetwork.ALL) {
            if (network.storiesUrl != null) assert(network.sessionCookie != null) { network.id }
        }
        // Logged out there must still get Shorts hidden: their logins are not special-cased.
        assertNull(YouTubeNetwork.sessionCookie)
        assertNull(TikTokNetwork.sessionCookie)
    }
}
