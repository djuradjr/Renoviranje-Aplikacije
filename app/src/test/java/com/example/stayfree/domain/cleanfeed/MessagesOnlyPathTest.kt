package com.example.stayfree.domain.cleanfeed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Messages only": which pages may load on their own (paths only, no android.net.Uri). */
class MessagesOnlyPathTest {

    @Test fun `instagram messages and threads are allowed`() {
        assertTrue(InstagramNetwork.allowedMessagesOnlyPath("/direct/inbox/"))
        assertTrue(InstagramNetwork.allowedMessagesOnlyPath("/direct/t/123456"))
        assertTrue(InstagramNetwork.allowedMessagesOnlyPath("/Direct/Inbox"))
    }

    @Test fun `instagram sign in is allowed`() {
        assertTrue(InstagramNetwork.allowedMessagesOnlyPath("/accounts/login/"))
        assertTrue(InstagramNetwork.allowedMessagesOnlyPath("/accounts/onetap"))
        assertTrue(InstagramNetwork.allowedMessagesOnlyPath("/challenge/abc/"))
    }

    @Test fun `instagram feed, stories, profiles and notifications are not`() {
        listOf("/", "", "/stories/someone/123/", "/someone/", "/explore/search/",
            "/accounts/activity/", "/reels/", "/p/abc/").forEach {
            assertFalse(it, InstagramNetwork.allowedMessagesOnlyPath(it))
        }
    }

    @Test fun `facebook messages and sign in are allowed`() {
        assertTrue(FacebookNetwork.allowedMessagesOnlyPath("/messages/t/"))
        assertTrue(FacebookNetwork.allowedMessagesOnlyPath("/messages/t/1000123"))
        assertTrue(FacebookNetwork.allowedMessagesOnlyPath("/login.php"))
        assertTrue(FacebookNetwork.allowedMessagesOnlyPath("/checkpoint/"))
    }

    @Test fun `facebook feed, stories, groups and notifications are not`() {
        listOf("/", "/stories/123/", "/groups/x/", "/notifications/", "/watch/", "/someone").forEach {
            assertFalse(it, FacebookNetwork.allowedMessagesOnlyPath(it))
        }
    }

    @Test fun `youtube does not offer messages only`() =
        assertFalse(YouTubeNetwork.supportsMessagesOnly)
}
