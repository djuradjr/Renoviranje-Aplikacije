package com.example.stayfree.domain.onboarding

import com.example.stayfree.domain.cleanfeed.FacebookNetwork
import com.example.stayfree.domain.cleanfeed.InstagramNetwork
import com.example.stayfree.domain.cleanfeed.TikTokNetwork
import org.junit.Assert.assertEquals
import org.junit.Test

class TopNetworkTest {

    private val hour = 3_600_000L

    private fun week(vararg apps: Pair<String, Long>) = UsageHistory.Report(
        dailyTotals = emptyList(), totalMs = apps.sumOf { it.second }, topApps = emptyList(),
        measuredDays = 7, measuredMs = 0L, msByApp = apps.toMap()
    )

    @Test
    fun `the network with the most time wins, other apps don't count`() {
        val week = week(
            "com.android.chrome" to 20 * hour,
            "com.instagram.android" to 2 * hour,
            "com.zhiliaoapp.musically" to 5 * hour
        )
        assertEquals(TikTokNetwork, TopNetwork.of(week))
    }

    @Test
    fun `an app and its Lite version count together`() {
        val week = week(
            "com.zhiliaoapp.musically" to 3 * hour,
            "com.facebook.katana" to 2 * hour,
            "com.facebook.lite" to 2 * hour
        )
        assertEquals(FacebookNetwork, TopNetwork.of(week))
    }

    @Test
    fun `without usage, or with next to none, it is Instagram`() {
        assertEquals(InstagramNetwork, TopNetwork.of(week()))
        assertEquals(InstagramNetwork, TopNetwork.of(week("com.zhiliaoapp.musically" to 60_000L)))
    }
}
