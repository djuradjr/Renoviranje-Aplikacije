package com.example.stayfree.domain.cleanfeed

import com.example.stayfree.domain.cleanfeed.CleanNetwork.Nav
import org.junit.Assert.assertEquals
import org.junit.Test

/** Path rules only: decide() needs android.net.Uri, which plain unit tests lack. */
class InstagramNetworkTest {

    private val home = Nav.Redirect(InstagramNetwork.HOME_URL)

    @Test fun `following feed is allowed`() =
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/", "following"))

    @Test fun `favorites feed is allowed`() =
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/", "favorites"))

    @Test fun `algorithmic home goes to following`() {
        assertEquals(home, InstagramNetwork.decidePath("/", null))
        assertEquals(home, InstagramNetwork.decidePath("", null))
    }

    @Test fun `home redirect keeps instagram's login state`() {
        val following = InstagramNetwork.HOME_URL
        assertEquals("$following&e=1348020", InstagramNetwork.homeKeeping("e=1348020"))
        assertEquals("$following&flo=true", InstagramNetwork.homeKeeping("variant=foryou&flo=true"))
        assertEquals("$following&deoia=1&a=b%20c", InstagramNetwork.homeKeeping("deoia=1&&a=b%20c"))
        assertEquals(following, InstagramNetwork.homeKeeping(null))
        assertEquals(following, InstagramNetwork.homeKeeping("variant=foryou"))
    }

    @Test fun `reels feed goes to following`() {
        assertEquals(home, InstagramNetwork.decidePath("/reels/", null))
        assertEquals(home, InstagramNetwork.decidePath("/reels/C123abc/", null))
        assertEquals(home, InstagramNetwork.decidePath("/Reels", null))
    }

    @Test fun `a single reel from a followed account stays`() =
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/reel/C123abc/", null))

    @Test fun `the explore grid goes to search`() {
        val search = Nav.Redirect(InstagramNetwork.SEARCH_URL)
        assertEquals(search, InstagramNetwork.decidePath("/explore/", null))
        assertEquals(search, InstagramNetwork.decidePath("/explore", null))
        assertEquals(search, InstagramNetwork.decidePath("/explore/grid/", null))
    }

    @Test fun `search, its results, hashtags and places stay`() {
        for (path in listOf("/explore/search/", "/explore/search/keyword/", "/explore/tags/cats/",
                "/explore/tags/beograd", "/explore/locations/", "/explore/locations/RS/serbia/",
                "/explore/locations/123456/belgrade-serbia/", "/EXPLORE/TAGS/Cats/")) {
            assertEquals(path, Nav.Allow, InstagramNetwork.decidePath(path, null))
        }
    }

    @Test fun `search grids open, the search key leads to them, the reels feed stays shut`() {
        for (prefix in InstagramNetwork.GRID_PATHS) {
            assertEquals(prefix, Nav.Allow, InstagramNetwork.decidePath(prefix + "x/", null))
        }
        assert(InstagramNetwork.injectedJs.contains(InstagramNetwork.KEYWORD_PATH))
        // A reel opened from a grid is one page; scrolling on to the next is the Reels feed.
        assertEquals("C9x", InstagramNetwork.postIdOfPath("/p/C9x/"))
        assertEquals("C9x", InstagramNetwork.postIdOfPath("/reel/C9x/"))
        assertEquals(Nav.Redirect(InstagramNetwork.HOME_URL), InstagramNetwork.decidePath("/reels/C9y/", null))
    }

    @Test fun `post and reel pages give their id, case kept`() {
        assertEquals("C123abC", InstagramNetwork.postIdOfPath("/p/C123abC/"))
        assertEquals("DgM1-D_x", InstagramNetwork.postIdOfPath("/reel/DgM1-D_x/"))
        assertEquals("C1", InstagramNetwork.postIdOfPath("/some.friend/p/C1/"))
        assertEquals(null, InstagramNetwork.postIdOfPath("/some.friend/"))
        assertEquals(null, InstagramNetwork.postIdOfPath("/reels/"))
        assertEquals(null, InstagramNetwork.postIdOfPath("/direct/inbox/"))
    }

    @Test fun `login and account pages are auth, feed and notifications are not`() {
        listOf("/accounts/login/", "/accounts/onetap/", "/accounts/password/reset/",
            "/challenge/action/", "/auth_platform/codeentry/", "/Accounts/Login/")
            .forEach { assertEquals(it, true, InstagramNetwork.isAuthPath(it)) }
        listOf("/", "", "/accounts/activity/", "/direct/inbox/", "/some.friend/", "/p/C1/")
            .forEach { assertEquals(it, false, InstagramNetwork.isAuthPath(it)) }
    }

    @Test fun `profiles, posts and messages stay`() {
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/some.friend/", null))
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/p/C123abc/", null))
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/direct/inbox/", null))
        assertEquals(Nav.Allow, InstagramNetwork.decidePath("/accounts/login/", null))
    }
}
