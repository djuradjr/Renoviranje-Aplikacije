package com.example.stayfree.debug

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.stayfree.data.local.preferences.AppPreferences
import com.example.stayfree.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug builds only: walk the first run again without clearing app data (other apps,
 * blocks, premium and history stay). Forgets only the onboarding keys, then opens the app,
 * which routes into the intro:
 * adb shell am start -f 0x10008000 -n com.djuki.blockbrainrot.debug/com.example.stayfree.debug.ResetOnboardingActivity
 */
@AndroidEntryPoint
class ResetOnboardingActivity : AppCompatActivity() {

    @Inject lateinit var prefs: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            prefs.resetOnboarding()
            Toast.makeText(this@ResetOnboardingActivity, "Onboarding reset", Toast.LENGTH_SHORT).show()
            startActivity(
                Intent(this@ResetOnboardingActivity, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            finish()
        }
    }
}
