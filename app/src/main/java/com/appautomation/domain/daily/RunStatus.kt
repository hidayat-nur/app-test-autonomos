package com.appautomation.domain.daily

/** Per-task outcome for one day on this phone. Persisted (Room) and shown on every task card. */
enum class RunStatus {
    PENDING,       // not started yet
    RUNNING,       // the pipeline is on it right now
    DONE,          // verified complete (physically or by the pipeline)
    FAILED,        // the pipeline tried and could not finish — highlighted red
    NEEDS_MANUAL,  // partly done; the operator has to finish by hand (e.g. login)
    SKIPPED        // stage switched off by the operator for this run
}

/** Sub-state of the optional login step of a TEST_APP task. */
enum class LoginState {
    NONE,          // no credentials, or never attempted
    DONE,          // form filled and submitted; password field disappeared
    NEEDS_MANUAL,  // app installed but the login form was not recognised
    FAILED,        // form recognised but submit did not succeed
    NEEDS_ACCOUNT  // no credentials, the app wants an account and offers no Google sign-in: left alone (owner rule)
}

/** Progress snapshot of one task, decoupled from the Room entity so domain code stays pure. */
data class TaskProgress(
    val status: RunStatus,
    val loginState: LoginState = LoginState.NONE,
    /** FAILED for a reason that will not change today (incompatible phone, app not on Play): not retried. */
    val permanent: Boolean = false,
    /** FAILED after the app was installed (it crashed on open, AI unreachable): never read as "installed = done". */
    val afterInstall: Boolean = false
) {
    companion object {
        /** Steps that run once the app is on the phone. */
        val AFTER_INSTALL_STEPS = setOf("login", "register")
    }
}
