package com.example.stayfree.domain.onboarding

import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.domain.cleanfeed.InstagramNetwork

/** The network the intro talks about: the one that took most of the user's last week. */
object TopNetwork {

    /** A network opened for less than this a week isn't the user's problem. */
    const val MIN_WEEK_MS = 10 * 60_000L

    /** Instagram when there is no usage to go by (access skipped, or an empty log). */
    fun of(week: UsageHistory.Report): CleanNetwork {
        val time = CleanNetwork.ALL.associateWith { n -> n.packages.sumOf { week.msByApp[it] ?: 0L } }
        return time.maxByOrNull { it.value }?.takeIf { it.value >= MIN_WEEK_MS }?.key ?: InstagramNetwork
    }
}
