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
        // A landing page that offers BOTH "Masuk" and "Lanjutkan dengan Google" still has a form behind "Masuk".
        findEntryButton(nodes)?.let { return LoginScreen.Entry(it) }
        if (ButtonText.anyVisible(nodes, ButtonText.GOOGLE_SIGN_IN, contains = true)) return LoginScreen.GoogleOnly
        return LoginScreen.Unknown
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

        val submit = ButtonText.findClickable(
            nodes.filter { it.bounds.top >= password.bounds.top }, ButtonText.LOGIN_SUBMIT
        ) ?: ButtonText.findClickable(nodes, ButtonText.LOGIN_SUBMIT)

        return LoginForm(username, password, submit)
    }

    /** A Login/Masuk button on a page that has no password field yet. */
    fun findEntryButton(nodes: List<NodeSnapshot>): NodeSnapshot? {
        if (nodes.any { it.isVisible && it.isPassword }) return null
        // Exact first ("Masuk"), then contains ("Sudah punya akun? Masuk") but never a Google/social button.
        ButtonText.findClickable(nodes, ButtonText.LOGIN_ENTRY)?.let { return it }
        val social = nodes.filter { ButtonText.matches(it, ButtonText.GOOGLE_SIGN_IN, contains = true) }.map { it.id }.toSet()
        return ButtonText.findClickable(nodes.filter { it.id !in social }, ButtonText.LOGIN_ENTRY, contains = true)
    }

    private fun looksLikePassword(n: NodeSnapshot): Boolean {
        val hint = (NodeSnapshot.normalize(n.text) + " " + NodeSnapshot.normalize(n.desc) + " " + NodeSnapshot.normalize(n.viewId))
        return hint.contains("password") || hint.contains("kata sandi") || hint.contains("sandi")
    }
}
