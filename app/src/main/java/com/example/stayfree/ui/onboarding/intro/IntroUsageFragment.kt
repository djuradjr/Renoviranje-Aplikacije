package com.example.stayfree.ui.onboarding.intro

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.R
import com.example.stayfree.databinding.FragmentIntroUsageBinding
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.onboarding.PhoneHoursEstimate
import com.example.stayfree.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Intro screen 4: usage access. "Check" opens the system setting; coming back with it
 * granted unlocks the lock and moves on by itself. Skipping (or refusing) carries on
 * with the guess from screen 2. Never shown when access is already granted.
 */
@AndroidEntryPoint
class IntroUsageFragment : Fragment(R.layout.fragment_intro_usage) {

    private val viewModel: IntroOnboardingViewModel by activityViewModels()
    private var binding: FragmentIntroUsageBinding? = null
    private var glow: ObjectAnimator? = null
    private var poll: Job? = null
    private var leaving: Job? = null
    /** Set while the user is in the system setting, so a grant there moves on by itself. */
    private var awaitingGrant = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        awaitingGrant = savedInstanceState?.getBoolean(KEY_AWAITING) ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AWAITING, awaitingGrant)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val b = FragmentIntroUsageBinding.bind(view)
        binding = b
        b.header.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        val guess = viewModel.answers.value.phoneHours ?: PhoneHoursEstimate.FROM_2_TO_4
        val label = getString(guessLabel(guess))
            .replaceFirstChar { it.lowercase(resources.configuration.locales[0]) }
        b.tvSubtitle.text = getString(R.string.intro_usage_subtitle, label)

        b.btnCheck.setOnClickListener {
            if (granted()) moveOn() else openSetting()
        }
        b.btnSkip.setOnClickListener { moveOn() }

        if (savedInstanceState == null) popLock(b)
        breathe(b)
    }

    override fun onResume() {
        super.onResume()
        render()
        // The toggle can land a moment after we are back in front: look a few times.
        poll?.cancel()
        poll = viewLifecycleOwner.lifecycleScope.launch {
            repeat(POLL_ATTEMPTS) {
                if (render()) return@launch
                delay(POLL_MS)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        poll?.cancel()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        glow?.cancel()
        binding = null
    }

    /** Returns whether access is granted; a grant made in the setting moves on by itself. */
    private fun render(): Boolean {
        val b = binding ?: return false
        val ok = granted()
        b.btnCheck.setText(if (ok) R.string.intro_usage_cta_granted else R.string.intro_usage_cta)
        b.ivLock.setImageResource(if (ok) R.drawable.ic_lock_open else R.drawable.ic_lock)
        if (ok && awaitingGrant) {
            awaitingGrant = false
            unlockThenMoveOn(b)
        }
        return ok
    }

    private fun openSetting() {
        awaitingGrant = true
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            // No such screen on this device: carry on with the guess.
            awaitingGrant = false
            moveOn()
        }
    }

    /** The lock opens with a small bounce, then the next screen comes. */
    private fun unlockThenMoveOn(b: FragmentIntroUsageBinding) {
        b.lockBadge.scaleX = 0.85f
        b.lockBadge.scaleY = 0.85f
        b.lockBadge.animate().scaleX(1f).scaleY(1f)
            .setDuration(420)
            .setInterpolator(OvershootInterpolator(3f))
            .start()
        leaving?.cancel()
        leaving = viewLifecycleOwner.lifecycleScope.launch {
            delay(UNLOCK_PAUSE_MS)
            moveOn()
        }
    }

    private fun moveOn() {
        (activity as? IntroOnboardingActivity)?.advance(IntroScreen.USAGE)
    }

    private fun popLock(b: FragmentIntroUsageBinding) {
        b.lockBadge.scaleX = 0f
        b.lockBadge.scaleY = 0f
        b.lockBadge.animate().scaleX(1f).scaleY(1f)
            .setStartDelay(220)
            .setDuration(480)
            .setInterpolator(OvershootInterpolator(2.2f))
            .start()
    }

    /** The glow behind the lock breathes; a still glow with animations off. */
    private fun breathe(b: FragmentIntroUsageBinding) {
        glow = ObjectAnimator.ofPropertyValuesHolder(
            b.lockGlow,
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.55f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.9f, 1.06f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f, 1.06f)
        ).apply {
            duration = 2200
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    private fun granted() = PermissionUtils.hasUsageStatsPermission(requireContext())

    private companion object {
        const val KEY_AWAITING = "awaiting_grant"
        const val POLL_ATTEMPTS = 12
        const val POLL_MS = 500L
        const val UNLOCK_PAUSE_MS = 650L

        fun guessLabel(guess: PhoneHoursEstimate) = when (guess) {
            PhoneHoursEstimate.UNDER_2 -> R.string.intro_hours_under_2
            PhoneHoursEstimate.FROM_2_TO_4 -> R.string.intro_hours_2_4
            PhoneHoursEstimate.FROM_4_TO_6 -> R.string.intro_hours_4_6
            PhoneHoursEstimate.FROM_6_TO_8 -> R.string.intro_hours_6_8
            PhoneHoursEstimate.OVER_8 -> R.string.intro_hours_over_8
        }
    }
}
