package com.example.stayfree.ui.onboarding.intro

import android.content.Context
import androidx.annotation.StringRes
import com.example.stayfree.R
import com.example.stayfree.domain.cleanfeed.CleanNetwork
import com.example.stayfree.domain.cleanfeed.FacebookNetwork
import com.example.stayfree.domain.cleanfeed.InstagramNetwork
import com.example.stayfree.domain.cleanfeed.TikTokNetwork
import com.example.stayfree.domain.cleanfeed.YouTubeNetwork
import com.example.stayfree.domain.onboarding.WhyAnswer

/**
 * What the intro says about each network. Every line has to be true of that clean feed:
 * TikTok has no feed at all, YouTube has no messages, and neither hides ads.
 */
data class IntroNetworkTexts(
    @StringRes val name: Int,
    /** The name after "without" (a separate form in Serbian). */
    @StringRes val nameWithout: Int,
    /** What the clean version takes away, as the object, and after "without". */
    @StringRes val gone: Int,
    @StringRes val goneWithout: Int,
    @StringRes val demoSubtitle: Int,
    /** Struck out under the demo; at most three. */
    val demoGone: List<Int>,
    @StringRes val whyDeleted: Int,
    val scene: CleanFeedDemoView.Scene = CleanFeedDemoView.Scene.FEED_THEN_CHAT,
    /** By [CleanFeedDemoView.onCaption] index: who is in the feed, its end, messages. */
    val captions: List<Int> = listOf(
        R.string.intro_demo_caption_people, R.string.intro_demo_caption_end, R.string.intro_demo_caption_messages
    ),
    @StringRes val demoEnd: Int = R.string.intro_demo_end_subtitle,
    @StringRes val demoToast: Int = R.string.intro_demo_toast
) {
    /** The paywall's answer to why it didn't work before. */
    fun why(context: Context, answer: WhyAnswer): String = with(context) {
        when (answer) {
            WhyAnswer.DELETED -> getString(whyDeleted)
            WhyAnswer.LIMIT -> getString(R.string.intro_paywall_why_limit, getString(name), getString(gone))
            WhyAnswer.HABIT -> getString(R.string.intro_paywall_why_habit, getString(name), getString(goneWithout))
            WhyAnswer.RELAPSE -> getString(R.string.intro_paywall_why_relapse, getString(nameWithout))
            WhyAnswer.FIRST_TRY -> getString(R.string.intro_paywall_why_first)
        }
    }

    companion object {
        fun of(network: CleanNetwork): IntroNetworkTexts = when (network) {
            InstagramNetwork -> IntroNetworkTexts(
                name = R.string.network_instagram, nameWithout = R.string.network_instagram_without,
                gone = R.string.intro_gone_reels, goneWithout = R.string.intro_gone_reels_without,
                demoSubtitle = R.string.intro_demo_subtitle,
                demoGone = listOf(R.string.intro_demo_no_reels, R.string.intro_demo_no_explore, R.string.intro_demo_no_ads),
                whyDeleted = R.string.intro_paywall_why_deleted
            )
            FacebookNetwork -> IntroNetworkTexts(
                name = R.string.network_facebook, nameWithout = R.string.network_facebook_without,
                gone = R.string.intro_gone_reels, goneWithout = R.string.intro_gone_reels_without,
                demoSubtitle = R.string.intro_demo_subtitle,
                demoGone = listOf(R.string.intro_demo_no_reels, R.string.intro_demo_no_watch, R.string.intro_demo_no_ads),
                whyDeleted = R.string.intro_paywall_why_deleted
            )
            YouTubeNetwork -> IntroNetworkTexts(
                name = R.string.network_youtube, nameWithout = R.string.network_youtube_without,
                gone = R.string.intro_gone_shorts, goneWithout = R.string.intro_gone_shorts_without,
                demoSubtitle = R.string.intro_demo_subtitle_youtube,
                demoGone = listOf(R.string.intro_demo_no_shorts, R.string.intro_demo_no_recommendations),
                whyDeleted = R.string.intro_paywall_why_deleted_youtube,
                scene = CleanFeedDemoView.Scene.FEED,
                captions = listOf(R.string.intro_demo_caption_channels, R.string.intro_demo_caption_videos),
                demoEnd = R.string.intro_demo_end_subtitle_youtube
            )
            TikTokNetwork -> IntroNetworkTexts(
                name = R.string.network_tiktok, nameWithout = R.string.network_tiktok_without,
                gone = R.string.intro_gone_for_you, goneWithout = R.string.intro_gone_for_you,
                demoSubtitle = R.string.intro_demo_subtitle_tiktok,
                demoGone = listOf(R.string.intro_demo_no_for_you, R.string.intro_demo_no_explore, R.string.intro_demo_no_live),
                whyDeleted = R.string.intro_paywall_why_deleted_tiktok,
                scene = CleanFeedDemoView.Scene.CHAT,
                captions = List(3) { R.string.intro_demo_caption_messages_tiktok },
                demoToast = R.string.intro_demo_toast_tiktok
            )
        }
    }
}
