package com.example.stayfree.ui.onboarding.intro

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import com.example.stayfree.R
import com.example.stayfree.databinding.ActivityIntroOnboardingBinding
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import com.example.stayfree.domain.onboarding.IntroFacts
import com.example.stayfree.domain.onboarding.IntroFlow
import com.example.stayfree.domain.onboarding.IntroScreen
import com.example.stayfree.domain.cleanfeed.InstagramNetwork
import com.example.stayfree.service.TrackingScheduler
import com.example.stayfree.ui.MainActivity
import com.example.stayfree.ui.cleanfeed.CleanFeedActivity
import com.example.stayfree.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The questions that open onboarding, one per screen, before the permission steps of
 * [OnboardingActivity]: 1 (tried to quit?) → 1b (why it failed, only after "Da") → 2
 * (hours). No step counter and no progress bar, by design. Every step is a back-stack
 * entry, so Back (system or arrow) walks the same path in reverse with answers kept.
 */
@AndroidEntryPoint
class IntroOnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityIntroOnboardingBinding
    private val viewModel: IntroOnboardingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // The teal glow runs up behind the status bar.
        val bars = if (resources.getBoolean(R.bool.light_status_bar)) {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        binding = ActivityIntroOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.introContainer) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(left = safe.left, top = safe.top, right = safe.right, bottom = safe.bottom)
            insets
        }

        // Empty also when an earlier start was left before its first screen was placed.
        if (supportFragmentManager.findFragmentById(R.id.intro_container) == null) resumeIntro()
        DebugDemoWeek.from(intent)?.let(viewModel::useDemoWeek)
    }

    /** The first screen, or, after the app was closed midway, the one the user had reached. */
    private fun resumeIntro() {
        lifecycleScope.launch {
            val reached = viewModel.resume()
            val path = IntroFlow.resumePath(reached, viewModel.answers.value, facts())
            // Placed only while started: a commit after the state is saved would be lost.
            withStarted {
                path.forEachIndexed { i, screen ->
                    val fragment = fragmentFor(screen) ?: return@forEachIndexed
                    supportFragmentManager.commit {
                        setReorderingAllowed(true)
                        replace(R.id.intro_container, fragment)
                        // No animation: the screens before the current one are never seen.
                        if (i > 0) addToBackStack(screen.name)
                    }
                }
            }
        }
    }

    private suspend fun facts() = IntroFacts(
        usageGranted = PermissionUtils.hasUsageStatsPermission(this),
        premium = viewModel.premiumActive(),
        accessibilityOn = PermissionUtils.hasAccessibilityServiceEnabled(this)
    )

    private var advancing: Job? = null

    /**
     * Moves on from [from] to whatever [IntroFlow] says comes next. Past "Your year" that
     * depends on the real usage week, read off the main thread first.
     */
    fun advance(from: IntroScreen) {
        if (advancing?.isActive == true || !isCurrent(from)) return
        advancing = lifecycleScope.launch {
            val facts = facts()
            // The user may have gone back, or left, while premium was read.
            if (!isCurrent(from)) return@launch
            // Bought: Back from here on must not land on a paywall that only bounces forward.
            if (from == IntroScreen.PAYWALL && facts.premium) {
                supportFragmentManager.popBackStack(from.name, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            }
            show(IntroFlow.next(from, viewModel.answers.value, facts), from)
        }
    }

    private fun isCurrent(from: IntroScreen): Boolean {
        val fm = supportFragmentManager
        return !fm.isStateSaved && !isFinishing && screenOf(fm.findFragmentById(R.id.intro_container)) == from
    }

    private fun show(screen: IntroScreen, from: IntroScreen) {
        if (screen == IntroScreen.DONE) return finishIntro()
        val fragment = fragmentFor(screen) ?: return
        viewModel.noteScreen(screen)
        push(fragment, screen, fullPage = from == IntroScreen.ATTEMPT)
    }

    private fun fragmentFor(screen: IntroScreen): Fragment? = when (screen) {
        IntroScreen.ATTEMPT -> IntroAttemptFragment()
        IntroScreen.REASON -> IntroReasonFragment()
        IntroScreen.HOURS -> IntroHoursFragment()
        IntroScreen.YEAR -> IntroYearFragment()
        IntroScreen.USAGE -> IntroUsageFragment()
        IntroScreen.NOT_YOU -> IntroNotYouFragment()
        IntroScreen.GOAL -> IntroGoalFragment()
        IntroScreen.CLEAN_DEMO -> IntroCleanDemoFragment()
        IntroScreen.PAYWALL -> IntroPaywallFragment()
        IntroScreen.ACCESSIBILITY -> IntroAccessibilityFragment()
        IntroScreen.READY -> IntroReadyFragment()
        IntroScreen.DONE -> null
    }

    /**
     * Screen 1 hands over with a full-width slide (500 ms); later screens with the
     * shorter slide + fade.
     */
    private fun push(fragment: Fragment, screen: IntroScreen, fullPage: Boolean) {
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            if (fullPage) {
                setCustomAnimations(
                    R.anim.intro_page_enter, R.anim.intro_page_exit,
                    R.anim.intro_page_pop_enter, R.anim.intro_page_pop_exit
                )
            } else {
                setCustomAnimations(
                    R.anim.intro_enter_forward, R.anim.intro_exit_forward,
                    R.anim.intro_enter_back, R.anim.intro_exit_back
                )
            }
            replace(R.id.intro_container, fragment)
            addToBackStack(screen.name)
        }
    }

    private var completion: Job? = null

    /**
     * The intro is done once its last screen shows: from now on the app opens on its home
     * screen, and screen-time tracking starts, as the old onboarding's completion did.
     */
    fun completeOnboarding() {
        if (completion != null) return
        completion = lifecycleScope.launch {
            val resetTime = viewModel.markComplete()
            TrackingScheduler.ensureWorkScheduled(this@IntroOnboardingActivity, resetTime)
            TrackingScheduler.ensureStarted(this@IntroOnboardingActivity)
        }
    }

    /** "Go to home" (and Back on the last screen). */
    fun finishIntro() = leaveTo()

    /** Home underneath, the clean Instagram on top, so closing it lands on the app. */
    fun openCleanInstagram() = leaveTo(CleanFeedActivity.newIntent(this, InstagramNetwork))

    private fun leaveTo(extra: Intent? = null) {
        if (isFinishing) return
        completeOnboarding()
        lifecycleScope.launch {
            // MainActivity routes on the flag, so it must be stored first.
            completion?.join()
            val home = Intent(this@IntroOnboardingActivity, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (extra == null) startActivity(home) else startActivities(arrayOf(home, extra))
            finish()
        }
    }

    /** "Turn on protection" on the last screen: back to the accessibility step. */
    fun backToProtection() {
        val fm = supportFragmentManager
        if (fm.isStateSaved) return
        val inStack = (0 until fm.backStackEntryCount).any {
            fm.getBackStackEntryAt(it).name == IntroScreen.ACCESSIBILITY.name
        }
        if (inStack) fm.popBackStack(IntroScreen.ACCESSIBILITY.name, 0)
        else push(IntroAccessibilityFragment(), IntroScreen.ACCESSIBILITY, fullPage = false)
    }

    private fun screenOf(fragment: Fragment?): IntroScreen? = when (fragment) {
        is IntroAttemptFragment -> IntroScreen.ATTEMPT
        is IntroReasonFragment -> IntroScreen.REASON
        is IntroHoursFragment -> IntroScreen.HOURS
        is IntroYearFragment -> IntroScreen.YEAR
        is IntroUsageFragment -> IntroScreen.USAGE
        is IntroNotYouFragment -> IntroScreen.NOT_YOU
        is IntroGoalFragment -> IntroScreen.GOAL
        is IntroCleanDemoFragment -> IntroScreen.CLEAN_DEMO
        is IntroPaywallFragment -> IntroScreen.PAYWALL
        is IntroAccessibilityFragment -> IntroScreen.ACCESSIBILITY
        is IntroReadyFragment -> IntroScreen.READY
        else -> null
    }
}
