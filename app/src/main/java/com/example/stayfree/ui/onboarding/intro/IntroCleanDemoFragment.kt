package com.example.stayfree.ui.onboarding.intro

import android.graphics.Paint
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroCleanDemoBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * Intro screen 8: the clean version of the network the user spends most time on, shown
 * rather than told. The phone loops by itself ([CleanFeedDemoView]); the caption under it
 * follows the loop; below, what is gone, struck out in the distraction orange.
 */
@AndroidEntryPoint
class IntroCleanDemoFragment : Fragment(R.layout.fragment_intro_clean_demo) {

    private val intro: IntroOnboardingViewModel by activityViewModels()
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
        // Hidden until the network is known, so one never flashes into another.
        b.root.alpha = 0f
        viewLifecycleOwner.lifecycleScope.launch {
            bind(b, IntroNetworkTexts.of(intro.network()))
            b.root.alpha = 1f
        }
    }

    private fun bind(b: FragmentIntroCleanDemoBinding, texts: IntroNetworkTexts) {
        b.tvTitle.text = getString(R.string.intro_demo_title, getString(texts.name))
        b.tvSubtitle.setText(texts.demoSubtitle)
        listOf(b.chipGone1, b.chipGone2, b.chipGone3).forEachIndexed { i, chip ->
            val gone = texts.demoGone.getOrNull(i)
            chip.isVisible = gone != null
            if (gone != null) chip.setText(gone)
            chip.paintFlags = chip.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        }

        b.demo.endTitle = getString(R.string.intro_demo_end_title)
        b.demo.endSubtitle = getString(texts.demoEnd)
        b.demo.chatName = getString(R.string.intro_demo_chat_name)
        b.demo.toast = getString(texts.demoToast)
        b.tvCaption.setText(texts.captions.first())
        b.demo.onCaption = { showCaption(texts.captions[it]) }
        b.demo.scene = texts.scene
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding?.demo?.onCaption = null
        binding = null
    }

    /** The caption fades out, changes, and fades back in. */
    private fun showCaption(caption: Int) {
        val tv = binding?.tvCaption ?: return
        val text = getString(caption)
        if (tv.text == text) return
        tv.animate().cancel()
        tv.animate().alpha(0f).setDuration(150).withEndAction {
            tv.text = text
            tv.animate().alpha(1f).setDuration(220).start()
        }.start()
    }
}
