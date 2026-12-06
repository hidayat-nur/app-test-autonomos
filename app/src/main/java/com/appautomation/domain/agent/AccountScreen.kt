package com.appautomation.domain.agent

import com.appautomation.domain.daily.ButtonText
import com.appautomation.domain.daily.LoginFormHeuristics
import com.appautomation.domain.daily.LoginScreen
import com.appautomation.domain.daily.NodeSnapshot

/**
 * Free check (no model call) for "does this app want an account?" right after opening it. Only
 * then is the register agent worth its cost; a plain home screen ends the task as before.
 */
object AccountScreen {

    val REGISTER = setOf("daftar", "register", "sign up", "signup", "buat akun", "create account", "daftar sekarang",
        "daftar gratis", "get started with google", "registrasi")

    private val BUTTON_LABELS = ButtonText.LOGIN_ENTRY + REGISTER

    fun asksForAccount(nodes: List<NodeSnapshot>): Boolean {
        if (LoginFormHeuristics.classify(nodes) != LoginScreen.Unknown) return true
        // Some apps (Play Store, 6 Des) expose their "Sign in" Button without the clickable flag.
        if (nodes.any { it.isVisible && it.className?.endsWith("Button") == true && it.label in BUTTON_LABELS }) return true
        return ButtonText.findClickable(nodes, REGISTER, contains = true, maxHops = 2)?.let { btn ->
            // "Daftar isi" / "Daftar pelajaran" are lists, not sign-up: the label must start with the keyword phrase.
            val label = btn.label.ifEmpty { nodes.firstOrNull { it.parentId == btn.id && it.label.isNotEmpty() }?.label.orEmpty() }
            REGISTER.any { label == it || label.startsWith("$it ") && !label.startsWith("daftar isi") } || label.contains("akun") || label.contains("google")
        } ?: false
    }

    /** Google sign-in phrases; matched with `contains`. Wider than [ButtonText.GOOGLE_SIGN_IN]: sign-up wording too. */
    val GOOGLE = ButtonText.GOOGLE_SIGN_IN + setOf("sign up with google", "daftar dengan google", "masuk via google",
        "login via google", "daftar via google", "lanjut dengan google", "get started with google", "continue using google")

    /**
     * Does the screen offer a tappable Google sign-in? The only way the owner allows an account to be made
     * (spec Fase 1 §2.1). Free check: the agent is only paid for when this is true.
     */
    fun offersGoogle(nodes: List<NodeSnapshot>): Boolean {
        if (ButtonText.findClickable(nodes, GOOGLE, contains = true, maxHops = 2) != null) return true
        // Icon-only buttons: the logo's description is just "Google", or the view id names it.
        return nodes.any { n ->
            n.isVisible && n.isEnabled && n.isClickable &&
                (n.label == "google" || n.viewId?.substringAfter(":id/")?.lowercase()?.contains("google") == true)
        }
    }

    /** Onboarding slides: "skip" buttons win over "next" ones. Exact labels only. */
    val ONBOARDING_SKIP = setOf("lewati", "skip", "lewati semua", "skip all", "nanti", "nanti saja", "not now", "lain kali")
    val ONBOARDING_NEXT = setOf("next", "berikutnya", "selanjutnya", "lanjut", "lanjutkan", "continue", "get started", "ayo mulai", "mulai sekarang")

    /** The button that moves an onboarding slide on, or null when the screen has none. */
    fun onboardingButton(nodes: List<NodeSnapshot>): NodeSnapshot? =
        ButtonText.findClickable(nodes, ONBOARDING_SKIP, maxHops = 2) ?: ButtonText.findClickable(nodes, ONBOARDING_NEXT, maxHops = 2)
}
