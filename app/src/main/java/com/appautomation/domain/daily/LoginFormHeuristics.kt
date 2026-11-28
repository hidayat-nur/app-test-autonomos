package com.appautomation.domain.daily

/** The three nodes the login step needs; [submit] may be null (fall back to IME action). */
data class LoginForm(
    val username: NodeSnapshot,
    val password: NodeSnapshot,
    val submit: NodeSnapshot?
)

sealed class LoginScreen {
    /** A username + password form is on screen. */
    data class Form(val form: LoginForm) : LoginScreen()
    /** Two-step login, page 1: one field (phone/email) + a Next/Lanjut button. */
    data class UsernameOnly(val username: NodeSnapshot, val next: NodeSnapshot) : LoginScreen()
    /** Two-step login, page 2: only the password field (+ submit). */
    data class PasswordOnly(val password: NodeSnapshot, val submit: NodeSnapshot?) : LoginScreen()
    /** Landing page with a Login/Masuk entry button but no form yet — tap it and look again. */
    data class Entry(val button: NodeSnapshot) : LoginScreen()
    /** Only social sign-in (Google) is offered; the operator must do it. */
    object GoogleOnly : LoginScreen()
    /** Nothing recognisable. */
    object Unknown : LoginScreen()
}

/**
 * Pure heuristics for a username/password form (SPEC §F3):
 * password = first visible password field; username = nearest editable non-password field above it
 * (any other editable field as fallback); submit = clickable LOGIN_SUBMIT label, preferring one below
 * the password field.
 */
object LoginFormHeuristics {

    fun classify(nodes: List<NodeSnapshot>): LoginScreen {
        findForm(nodes)?.let { return LoginScreen.Form(it) }
        findPasswordOnly(nodes)?.let { return it }
        findUsernameOnly(nodes)?.let { return it }
        // A landing page that offers BOTH "Masuk" and "Lanjutkan dengan Google" still has a form behind "Masuk".
        findEntryButton(nodes)?.let { return LoginScreen.Entry(it) }
        if (ButtonText.anyVisible(nodes, ButtonText.GOOGLE_SIGN_IN, contains = true)) return LoginScreen.GoogleOnly
        return LoginScreen.Unknown
    }

    /** Exactly one visible, non-password edit field plus a Next/Login button below it. */
    fun findUsernameOnly(nodes: List<NodeSnapshot>): LoginScreen.UsernameOnly? {
        val visible = nodes.filter { it.isVisible && it.isEnabled }
        val fields = visible.filter { it.isEditField }
        if (fields.size != 1 || fields[0].isPassword || looksLikePassword(fields[0])) return null
        val field = fields[0]
        val below = nodes.filter { it.bounds.top >= field.bounds.top }
        val next = ButtonText.findClickable(below, ButtonText.LOGIN_NEXT, contains = true, maxHops = 2, allowDisabled = true)
            ?: ButtonText.findClickable(below, ButtonText.LOGIN_SUBMIT, maxHops = 2, allowDisabled = true)
            ?: return null
        return LoginScreen.UsernameOnly(field, next)
    }

    /** A password field with no other edit field (page 2 of a two-step login). */
    fun findPasswordOnly(nodes: List<NodeSnapshot>): LoginScreen.PasswordOnly? {
        val visible = nodes.filter { it.isVisible && it.isEnabled }
        val fields = visible.filter { it.isEditField }
        if (fields.size != 1) return null
        val pw = fields[0]
        if (!(pw.isPassword || looksLikePassword(pw))) return null
        val below = nodes.filter { it.bounds.top >= pw.bounds.top }
        val submit = ButtonText.findClickable(below, ButtonText.LOGIN_SUBMIT, maxHops = 2, allowDisabled = true)
            ?: ButtonText.findClickableStartingWith(below, ButtonText.LOGIN_ENTRY, allowDisabled = true)
            ?: ButtonText.findClickable(below, ButtonText.LOGIN_NEXT, contains = true, maxHops = 2, allowDisabled = true)
        return LoginScreen.PasswordOnly(pw, submit)
    }

    fun findForm(nodes: List<NodeSnapshot>): LoginForm? {
        val visible = nodes.filter { it.isVisible && it.isEnabled }
        val password = visible.firstOrNull { it.isPassword && it.isEditField }
            ?: visible.firstOrNull { it.isEditField && looksLikePassword(it) }
            ?: return null

        val editables = visible.filter { it.isEditField && it.id != password.id && !it.isPassword }
        val username = editables
            .filter { it.bounds.top <= password.bounds.top }
            .maxByOrNull { it.bounds.top }
            ?: editables.firstOrNull()
            ?: return null

        // Submit buttons are often disabled until the fields are filled: accept them now,
        // the step re-finds the (enabled) button after typing.
        val below = nodes.filter { it.bounds.top >= password.bounds.top }
        val submit = ButtonText.findClickable(below, ButtonText.LOGIN_SUBMIT, allowDisabled = true)
            ?: ButtonText.findClickableStartingWith(below, ButtonText.LOGIN_ENTRY, allowDisabled = true)
            ?: ButtonText.findClickable(nodes, ButtonText.LOGIN_SUBMIT, allowDisabled = true)

        return LoginForm(username, password, submit)
    }

    /** A Login/Masuk button on a page that has no password field yet. */
    fun findEntryButton(nodes: List<NodeSnapshot>): NodeSnapshot? {
        if (nodes.any { it.isVisible && it.isPassword }) return null
        // Exact first ("Masuk"), then labels ENDING with the word ("Sudah punya akun? Masuk"),
        // never a Google/social button and never a heading like "Masuk ke Akun Liqaa".
        ButtonText.findClickable(nodes, ButtonText.LOGIN_ENTRY, maxHops = 2)?.let { return it }
        val social = nodes.filter { ButtonText.matches(it, ButtonText.GOOGLE_SIGN_IN, contains = true) }.map { it.id }.toSet()
        val nonSocial = nodes.filter { it.id !in social }
        return ButtonText.findClickableEndingWith(nonSocial, ButtonText.LOGIN_ENTRY)
            ?: ButtonText.findClickable(nonSocial, ButtonText.LOGIN_ENTRY_PHRASES, contains = true, maxHops = 2)
    }

    private fun looksLikePassword(n: NodeSnapshot): Boolean {
        val hint = (NodeSnapshot.normalize(n.text) + " " + NodeSnapshot.normalize(n.desc) + " " + NodeSnapshot.normalize(n.viewId))
        return hint.contains("password") || hint.contains("kata sandi") || hint.contains("sandi")
    }
}
