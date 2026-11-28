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

    fun asksForAccount(nodes: List<NodeSnapshot>): Boolean {
        if (LoginFormHeuristics.classify(nodes) != LoginScreen.Unknown) return true
        return ButtonText.findClickable(nodes, REGISTER, contains = true, maxHops = 2)?.let { btn ->
            // "Daftar isi" / "Daftar pelajaran" are lists, not sign-up: the label must start with the keyword phrase.
            val label = btn.label.ifEmpty { nodes.firstOrNull { it.parentId == btn.id && it.label.isNotEmpty() }?.label.orEmpty() }
            REGISTER.any { label == it || label.startsWith("$it ") && !label.startsWith("daftar isi") } || label.contains("akun") || label.contains("google")
        } ?: false
    }
}
