package com.example.stayfree.data.billing

/** What "Restore purchase" found. */
enum class RestoreResult {
    OWNED,
    /** Play answered: this Google account has no active subscription. */
    NONE,
    /** Play could not answer, so nothing is known: never tell a payer they own nothing. */
    UNAVAILABLE;

    companion object {
        /** [answer] is Play's own (null = none came), [cached] the last known premium state. */
        fun of(answer: Boolean?, cached: Boolean): RestoreResult = when {
            answer ?: cached -> OWNED
            answer == null -> UNAVAILABLE
            else -> NONE
        }
    }
}
