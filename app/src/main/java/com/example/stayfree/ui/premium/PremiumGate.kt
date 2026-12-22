package com.example.stayfree.ui.premium

import androidx.fragment.app.Fragment
import com.example.stayfree.data.billing.PremiumRepository
import com.example.stayfree.ui.onboarding.OnboardingActivity
import com.example.stayfree.util.PermissionUtils

/**
 * Premium is the clean feeds, plus the strict lock and the PIN; blocking apps and sites,
 * rules, Focus and Sleep are free. Paths that turn a premium feature ON go through here;
 * paths that turn one OFF never do — a user whose subscription lapsed must always be able
 * to switch it off. Returns true when premium is active, otherwise opens the paywall.
 */
fun Fragment.requirePremium(premium: PremiumRepository): Boolean {
    if (premium.isPremium.value) return true
    startActivity(PaywallActivity.newIntent(requireContext()))
    return false
}

/**
 * Every path that turns a block ON calls this. The block is kept either way; when Android's
 * accessibility access is still missing, its setup screen opens so the block actually fires.
 */
fun Fragment.ensureProtection() {
    if (!PermissionUtils.hasAccessibilityServiceEnabled(requireContext())) {
        startActivity(OnboardingActivity.protectionIntent(requireContext()))
    }
}
