package com.appautomation.domain.daily

import com.appautomation.domain.agent.AgentGuard

/**
 * Which elements the random taps of the Test stage may hit: never buy/pay/subscribe, never leave
 * the account or the app — the same words the AI guard refuses, matched per whole word.
 */
object RandomTapFilter {
    private val LEAVE = setOf("back", "close", "exit", "navigate up", "keluar", "logout", "log out", "sign out", "signout", "tutup")
    private val WORDS = AgentGuard.FORBIDDEN_WORDS + ButtonText.NEVER + LEAVE

    fun isSafe(text: String?, desc: String?): Boolean = listOf(text, desc).none { s ->
        val label = " " + (s ?: "").lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        WORDS.any { label.contains(" $it ") }
    }
}
