package com.example.stayfree.ui.onboarding.intro

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.commit
import com.example.stayfree.R
import com.example.stayfree.databinding.ActivityIntroOnboardingBinding
import com.example.stayfree.ui.onboarding.OnboardingActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * The questions that open onboarding, one per screen, before the permission steps of
 * [OnboardingActivity]. No step counter and no progress bar, by design. Screen 1 →
 * screen 2 is a back-stack entry, so Back (system or arrow) returns with answers kept.
 */
@AndroidEntryPoint
class IntroOnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityIntroOnboardingBinding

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

        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                setReorderingAllowed(true)
                replace(R.id.intro_container, IntroAttemptFragment())
            }
        }
    }

    /** Screen 1 → screen 2 (slide + fade). */
    fun showHours() {
        val fm = supportFragmentManager
        if (fm.isStateSaved || fm.findFragmentById(R.id.intro_container) is IntroHoursFragment) return
        fm.commit {
            setReorderingAllowed(true)
            setCustomAnimations(
                R.anim.intro_enter_forward, R.anim.intro_exit_forward,
                R.anim.intro_enter_back, R.anim.intro_exit_back
            )
            replace(R.id.intro_container, IntroHoursFragment())
            addToBackStack(null)
        }
    }

    /** Both questions answered: continue with the permission steps. */
    fun finishIntro() {
        if (isFinishing) return
        startActivity(Intent(this, OnboardingActivity::class.java))
        finish()
    }
}
