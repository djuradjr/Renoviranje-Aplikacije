package com.example.stayfree.ui.onboarding.intro

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroHoursBinding
import com.example.stayfree.databinding.ItemIntroChoiceBinding
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Intro screen 2: how many hours a day the user thinks they spend on the phone. */
@AndroidEntryPoint
class IntroHoursFragment : Fragment(R.layout.fragment_intro_hours) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var cards: List<Pair<PhoneHoursEstimate, ItemIntroChoiceBinding>> = emptyList()
    private var advancing: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroHoursBinding.bind(view)
        // Same as the system Back: pops to screen 1, answers kept.
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        cards = IntroChoices.inflate(b.hoursList, HOURS, ::onHours)
        IntroChoices.select(cards, viewModel.answers.value.phoneHours)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cards = emptyList()
    }

    private fun onHours(hours: PhoneHoursEstimate) {
        if (advancing?.isActive == true) return
        val saved = viewModel.answerPhoneHours(hours)
        IntroChoices.select(cards, hours)
        advancing = viewLifecycleOwner.lifecycleScope.launch {
            delay(IntroChoices.ADVANCE_DELAY_MS)
            // The next screen is another activity: the answer must be on disk first.
            saved.join()
            (activity as? IntroOnboardingActivity)?.finishIntro()
        }
    }

    private companion object {
        val HOURS = listOf(
            PhoneHoursEstimate.UNDER_2 to R.string.intro_hours_under_2,
            PhoneHoursEstimate.FROM_2_TO_4 to R.string.intro_hours_2_4,
            PhoneHoursEstimate.FROM_4_TO_6 to R.string.intro_hours_4_6,
            PhoneHoursEstimate.FROM_6_TO_8 to R.string.intro_hours_6_8,
            PhoneHoursEstimate.OVER_8 to R.string.intro_hours_over_8
        )
    }
}
