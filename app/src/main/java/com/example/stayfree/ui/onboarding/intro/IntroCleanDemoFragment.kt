package com.example.stayfree.ui.onboarding.intro

import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroCleanDemoBinding
import com.example.stayfree.domain.onboarding.IntroScreen

/**
 * Intro screen 8: the clean Instagram, shown rather than told. The phone loops by
 * itself ([CleanFeedDemoView]); the caption under it follows the loop; below, what is
 * gone: Reels, Explore and ads, struck out in the distraction orange.
 */
class IntroCleanDemoFragment : Fragment(R.layout.fragment_intro_clean_demo) {

    private var binding: FragmentIntroCleanDemoBinding? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroCleanDemoBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        b.btnContinue.setOnClickListener {
            (activity as? IntroOnboardingActivity)?.advance(IntroScreen.CLEAN_DEMO)
        }
        listOf(b.chipReels, b.chipExplore, b.chipAds).forEach(::strikeOut)

        b.demo.endTitle = getString(R.string.intro_demo_end_title)
        b.demo.endSubtitle = getString(R.string.intro_demo_end_subtitle)
        b.demo.chatName = getString(R.string.intro_demo_chat_name)
        b.demo.toast = getString(R.string.intro_demo_toast)
        b.demo.onCaption = { showCaption(it) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding?.demo?.onCaption = null
        binding = null
    }

    /** The caption fades out, changes, and fades back in. */
    private fun showCaption(index: Int) {
        val tv = binding?.tvCaption ?: return
        val text = getString(CAPTIONS[index])
        if (tv.text == text) return
        tv.animate().cancel()
        tv.animate().alpha(0f).setDuration(150).withEndAction {
            tv.text = text
            tv.animate().alpha(1f).setDuration(220).start()
        }.start()
    }

    private fun strikeOut(chip: TextView) {
        chip.paintFlags = chip.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
    }

    private companion object {
        val CAPTIONS = listOf(
            R.string.intro_demo_caption_people,
            R.string.intro_demo_caption_end,
            R.string.intro_demo_caption_messages
        )
    }
}
