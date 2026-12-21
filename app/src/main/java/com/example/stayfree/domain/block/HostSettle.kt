package com.example.stayfree.domain.block

/**
 * When the cover over a blocked app may be lifted. While it starts, the app keeps opening
 * its own next screens on top of ours; lifting between two of them shows as flicker.
 */
object HostSettle {
    /** Longest gap seen between two start-up screens of Instagram (about 2 s on a slow emulator). */
    const val QUIET_MS = 2_000L
    /** Never cover the phone longer than this, whatever the app does. */
    const val MAX_MS = 5_000L

    /** [ownScreenSince]: when our screen came to the front, null while it is not there. */
    fun mayLift(now: Long, coveredAt: Long, lastHostScreenAt: Long, ownScreenSince: Long?): Boolean {
        if (now - coveredAt >= MAX_MS) return true
        return ownScreenSince != null && now - maxOf(ownScreenSince, lastHostScreenAt) >= QUIET_MS
    }
}
