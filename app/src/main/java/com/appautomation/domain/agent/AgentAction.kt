package com.appautomation.domain.agent

/** What the agent is trying to achieve on this app. Decides which actions and outcomes are legal. */
enum class AgentGoal { LOGIN, REGISTER }

/**
 * The only thing the model may say about a field's content. The app maps a role to the real
 * value locally (task credentials for LOGIN, the phone's profile for REGISTER); the model never
 * receives the value itself.
 */
enum class FieldRole {
    USERNAME, EMAIL, PHONE, PASSWORD, PASSWORD_CONFIRM, OTP, NAME;

    companion object {
        private val ALIASES = mapOf(
            "user" to USERNAME, "login" to USERNAME, "username" to USERNAME,
            "email" to EMAIL, "mail" to EMAIL,
            "phone" to PHONE, "phone_number" to PHONE, "nomor" to PHONE, "hp" to PHONE, "tel" to PHONE,
            "password" to PASSWORD, "sandi" to PASSWORD, "pass" to PASSWORD, "pin" to PASSWORD,
            "password_confirm" to PASSWORD_CONFIRM, "confirm_password" to PASSWORD_CONFIRM, "repeat_password" to PASSWORD_CONFIRM,
            "otp" to OTP, "code" to OTP, "kode" to OTP, "verification_code" to OTP,
            "name" to NAME, "nama" to NAME, "full_name" to NAME, "fullname" to NAME
        )

        fun parse(raw: String?): FieldRole? {
            val key = raw?.trim()?.lowercase()?.replace(' ', '_')?.replace('-', '_') ?: return null
            return ALIASES[key]
        }
    }
}

enum class ScrollDir { UP, DOWN }

enum class DoneOutcome { LOGGED_IN, REGISTERED, NO_ACCOUNT_NEEDED }

/** One step the model proposes. Always filtered through [AgentGuard] before it touches the screen. */
sealed class AgentAction {
    /** Tap a node by the id shown in the digest. */
    data class Tap(val node: Int) : AgentAction()
    /** Tap raw coordinates — only when the tree has no interactive nodes and a screenshot exists. */
    data class TapXy(val x: Int, val y: Int) : AgentAction()
    /** Fill a field with the local value for [role]. */
    data class Type(val node: Int, val role: FieldRole) : AgentAction()
    /** Short literal text the model composes itself — captcha answers only, never credentials (guarded). */
    data class TypeText(val node: Int, val text: String) : AgentAction()
    data class Scroll(val dir: ScrollDir) : AgentAction()
    data object Back : AgentAction()
    /** Pick the profile's Google account in the system account chooser (REGISTER only). */
    data object ChooseGoogleAccount : AgentAction()
    /** Wait for an SMS verification code (REGISTER only, needs RECEIVE_SMS). */
    data object WaitOtp : AgentAction()
    data class Done(val outcome: DoneOutcome) : AgentAction()
    data class GiveUp(val reason: String) : AgentAction()
}
