package com.example.stayfree.domain.onboarding

/**
 * Answers from the first onboarding screens. Kept on the device only; later screens
 * use them to put the user's own guess next to the real number and to tailor the paywall.
 *
 * Every enum carries a stable [key] for storage, so renaming a constant never loses
 * an answer that is already saved.
 */
data class IntroAnswers(
    /** Has the user tried to quit short-form content before? null = not answered yet. */
    val triedBefore: Boolean? = null,
    /** Why it didn't work. Only meaningful when [triedBefore] is true. */
    val reason: QuitReason? = null,
    val phoneHours: PhoneHoursEstimate? = null,
    /** What the user wants back from the time; the paywall and the last screen echo it. */
    val goal: IntroGoal? = null
) {
    /** Both intro screens are answered: onboarding can skip straight to the permissions. */
    val isComplete: Boolean
        get() = triedBefore != null && phoneHours != null && (triedBefore == false || reason != null)
}

/** Why an earlier attempt to quit failed, in the order the screen lists them. */
enum class QuitReason(val key: String) {
    DELETED_BUT_NEED_MESSAGES("deleted_need_messages"),
    LIMIT_OFF_ONE_TAP("limit_off_one_tap"),
    HABIT_STRONGER("habit_stronger"),
    RELAPSE_AFTER_DAYS("relapse_after_days");

    companion object {
        fun fromKey(key: String?): QuitReason? = entries.firstOrNull { it.key == key }
    }
}

/**
 * The user's own guess of daily phone time, in the order the screen lists them.
 * [hours] is the value used when the guess has to be a number (the middle of the
 * range; the open-ended ends sit half an hour / an hour past their bound).
 */
enum class PhoneHoursEstimate(val key: String, val hours: Double) {
    UNDER_2("under_2", 1.5),
    FROM_2_TO_4("2_4", 3.0),
    FROM_4_TO_6("4_6", 5.0),
    FROM_6_TO_8("6_8", 7.0),
    OVER_8("over_8", 9.0);

    val minutesPerDay: Int get() = (hours * 60).toInt()

    companion object {
        fun fromKey(key: String?): PhoneHoursEstimate? = entries.firstOrNull { it.key == key }
    }
}

/** What the user wants to gain, in the order the goal screen lists them. */
enum class IntroGoal(val key: String) {
    MORE_SLEEP("more_sleep"),
    BETTER_FOCUS("better_focus"),
    MORE_PEOPLE("more_people"),
    CALMER_MIND("calmer_mind"),
    TRAINING_HOBBY("training_hobby");

    companion object {
        fun fromKey(key: String?): IntroGoal? = entries.firstOrNull { it.key == key }
    }
}
