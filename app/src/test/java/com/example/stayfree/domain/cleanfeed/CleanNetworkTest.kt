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
    fun `Instagram Lite opens the clean Instagram too`() {
        assertEquals(InstagramNetwork, CleanNetwork.forPackage("com.instagram.android"))
        assertEquals(InstagramNetwork, CleanNetwork.forPackage("com.instagram.lite"))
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
