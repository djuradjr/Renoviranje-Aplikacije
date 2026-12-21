package com.example.stayfree.domain.cleanfeed

/**
 * Tells when the feed stays empty: the site sometimes answers with no posts at all and
 * the page is left blank. Fed once a second; true once a watched feed has shown zero
 * posts for [graceMs] in a row, false again the moment a post shows up.
 */
class EmptyFeedWatch(private val graceMs: Long = GRACE_MS) {

    private var emptySince = 0L

    /**
     * [watched]: logged in, on the feed, page loaded, no limit cover or end card.
     * [posts]: posts shown on the page, negative when the page script cannot tell.
     */
    fun update(watched: Boolean, posts: Int, now: Long): Boolean {
        if (!watched || posts != 0) {
            emptySince = 0L
            return false
        }
        if (emptySince == 0L) emptySince = now
        return now - emptySince >= graceMs
    }

    fun reset() {
        emptySince = 0L
    }

    companion object {
        const val GRACE_MS = 10_000L
    }
}
