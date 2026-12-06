package com.appautomation.domain.agent

import com.appautomation.domain.daily.ButtonText

/**
 * Pure safety net between the model and the screen (spec fase 2 §1.5, §6). Every proposed
 * action passes here first; a [Verdict.Reject] with `fatal` ends the run. Reasons are
 * operator-facing Indonesian.
 */
object AgentGuard {

    const val MAX_STEPS = 12
    const val MAX_BACKS = 2
    /** type_text is for captcha answers ("12", "k7x9"): short and never something that looks like a credential. */
    const val MAX_TYPE_TEXT = 8
    /** Labels of captcha / one-time-code fields (also: when the screenshot is worth sending). */
    val CODE_FIELD = Regex("captcha|kode|code|verif|otp|=")

    data class State(
        val goal: AgentGoal,
        val stepNo: Int,                 // 1-based number of the action being checked
        val sameDigestCount: Int,        // consecutive actions after which the screen did not change
        val backsUsed: Int,
        val hasScreenshot: Boolean,
        val availableRoles: Set<FieldRole>,
        val screenWidth: Int,
        val screenHeight: Int
    )

    sealed class Verdict {
        data object Allow : Verdict()
        data class Reject(val reason: String, val fatal: Boolean = false) : Verdict()
    }

    fun check(action: AgentAction, digest: ScreenDigest, state: State): Verdict {
        if (action is AgentAction.GiveUp) {
            // An unreadable reply (empty content, no JSON, unknown action) is not the model giving up:
            // ask again; three in a row still stop the run (AgentLoopPolicy.MAX_REJECTS_IN_ROW).
            return if (action.reason.startsWith(AgentResponseParser.UNREADABLE))
                Verdict.Reject("jawaban tidak terbaca; balas tepat satu objek JSON")
            else Verdict.Allow
        }
        if (state.stepNo > MAX_STEPS) return Verdict.Reject("batas $MAX_STEPS langkah habis", fatal = true)
        if (state.sameDigestCount >= 2) return Verdict.Reject("layar tidak berubah setelah 2 aksi", fatal = true)

        return when (action) {
            is AgentAction.Tap -> {
                val e = digest.find(action.node) ?: return Verdict.Reject("node ${action.node} tidak ada di layar")
                if (isForbidden(e)) return Verdict.Reject("label terlarang: '${e.label}'")
                if (!e.clickable) return Verdict.Reject("node ${action.node} bukan tombol")
                Verdict.Allow
            }
            is AgentAction.TapXy -> when {
                digest.interactive.isNotEmpty() -> Verdict.Reject("layar punya tombol/field: pakai id node, bukan koordinat")
                !state.hasScreenshot -> Verdict.Reject("tap koordinat tanpa screenshot")
                action.x !in 0 until state.screenWidth || action.y !in 0 until state.screenHeight -> Verdict.Reject("koordinat di luar layar")
                else -> Verdict.Allow
            }
            is AgentAction.Type -> {
                val e = digest.find(action.node) ?: return Verdict.Reject("node ${action.node} tidak ada di layar")
                if (!e.editable) return Verdict.Reject("node ${action.node} bukan field")
                val roleName = action.role.name.lowercase()
                if (action.role !in state.availableRoles) return Verdict.Reject("nilai untuk peran $roleName tidak tersedia")
                val secretRole = action.role == FieldRole.PASSWORD || action.role == FieldRole.PASSWORD_CONFIRM
                if (secretRole && !(e.password || looksLikePassword(e))) return Verdict.Reject("node ${action.node} bukan field sandi")
                if (!secretRole && e.password) return Verdict.Reject("node ${action.node} adalah field sandi, bukan $roleName")
                Verdict.Allow
            }
            is AgentAction.TypeText -> {
                val e = digest.find(action.node) ?: return Verdict.Reject("node ${action.node} tidak ada di layar")
                if (!e.editable) return Verdict.Reject("node ${action.node} bukan field")
                if (e.password || looksLikePassword(e)) return Verdict.Reject("type_text tidak boleh ke field sandi")
                if (action.text.length > MAX_TYPE_TEXT) return Verdict.Reject("type_text hanya untuk jawaban pendek (captcha)")
                if (action.text.any { it == '@' || it == ' ' }) return Verdict.Reject("type_text bukan untuk email/kalimat")
                // Google sign-in never fills a sign-up form (owner rule): only a captcha/code answer.
                if (state.goal == AgentGoal.REGISTER && !CODE_FIELD.containsMatchIn(e.label.lowercase()))
                    return Verdict.Reject("saat masuk Google, type_text hanya untuk kode/captcha")
                Verdict.Allow
            }
            is AgentAction.Scroll -> Verdict.Allow
            AgentAction.Back -> if (state.backsUsed >= MAX_BACKS) Verdict.Reject("Back sudah $MAX_BACKS kali") else Verdict.Allow
            is AgentAction.Done -> when {
                action.outcome == DoneOutcome.LOGGED_IN && state.goal != AgentGoal.LOGIN -> Verdict.Reject("outcome logged_in tidak cocok dengan tujuan daftar")
                action.outcome == DoneOutcome.REGISTERED && state.goal != AgentGoal.REGISTER -> Verdict.Reject("outcome registered tidak cocok dengan tujuan login")
                digest.hasVisiblePassword -> Verdict.Reject("field password masih terlihat, belum selesai")
                else -> Verdict.Allow
            }
            is AgentAction.GiveUp -> Verdict.Allow
        }
    }

    /**
     * Words/phrases that must never be tapped by the agent, matched per word ("Beli Premium",
     * "Pay now") — stricter than [ButtonText.NEVER], which is exact-match for the fixed pipeline.
     */
    val FORBIDDEN_WORDS = setOf(
        "beli", "buy", "bayar", "pay", "payment", "pembayaran", "checkout", "subscribe", "berlangganan", "langganan",
        "purchase", "upgrade", "premium", "top up", "topup", "isi saldo", "hapus akun", "delete account", "deactivate",
        "nonaktifkan akun", "uninstall", "copot",
        // Revealing a password would put it on screen and in the screenshot (review fase 2 #2).
        "show password", "lihat password", "tampilkan password", "lihat sandi", "tampilkan sandi", "lihat kata sandi",
        "tampilkan kata sandi", "toggle password"
    )

    private fun isForbidden(e: ScreenDigest.Entry): Boolean {
        if (ButtonText.isForbidden(e.node)) return true
        if (e.node.viewId?.lowercase()?.let { it.contains("password_toggle") || it.contains("text_input_end_icon") } == true) return true
        val label = " " + e.label.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        return FORBIDDEN_WORDS.any { label.contains(" $it ") }
    }

    private fun looksLikePassword(e: ScreenDigest.Entry): Boolean {
        val hint = (e.label + " " + (e.node.viewId ?: "")).lowercase()
        return hint.contains("password") || hint.contains("sandi") || hint.contains("pin")
    }
}
