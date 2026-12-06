package com.appautomation.domain.agent

/**
 * What a task without credentials does once the app is open (owner rule, spec Fase 1 §2.1):
 * never sign up by email/username; only Google, and only when the app offers it.
 */
enum class RegisterDecision {
    NO_ACCOUNT_NEEDED,   // home screen: done, no AI
    GOOGLE,              // the agent signs in with the tester's Google account
    NEEDS_ACCOUNT;       // the app wants an account it cannot get: mark and move on, no AI

    companion object {
        fun of(asksForAccount: Boolean, offersGoogle: Boolean): RegisterDecision = when {
            offersGoogle -> GOOGLE
            asksForAccount -> NEEDS_ACCOUNT
            else -> NO_ACCOUNT_NEEDED
        }
    }
}
