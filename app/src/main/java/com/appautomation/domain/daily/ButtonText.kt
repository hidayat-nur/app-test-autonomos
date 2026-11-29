package com.appautomation.domain.daily

/**
 * The ONLY button labels the daily pipeline is allowed to tap (SPEC §8). Indonesian + English,
 * matched on the normalised text or content description. Exact match by default so that
 * "Install" never matches "Installed" or "Uninstall".
 */
object ButtonText {
    val INSTALL = setOf("install", "instal", "pasang")
    val UPDATE = setOf("update", "perbarui", "update app", "perbarui aplikasi")
    val OPEN = setOf("open", "buka")
    val UNINSTALL_CONFIRM = setOf("ok", "oke", "uninstall", "uninstal", "copot pemasangan", "hapus", "copot")
    val BECOME_TESTER = setOf("become a tester", "menjadi penguji", "jadi penguji", "join", "gabung")
    val ALREADY_TESTER = setOf("you are a tester", "anda adalah penguji", "anda seorang penguji", "anda penguji", "leave the program", "keluar dari program")
    val LOGIN_SUBMIT = setOf("login", "log in", "masuk", "sign in", "signin", "lanjut", "lanjutkan", "continue", "submit", "kirim")
    val GOOGLE_SIGN_IN = setOf("sign in with google", "continue with google", "masuk dengan google", "lanjutkan dengan google", "login with google", "login dengan google")
    val WEB_SIGN_IN = setOf("sign in", "masuk", "login")  // on the Play testing page: Chrome is not logged in
    /** Play Store "Complete account setup" prompt after Install: dismiss, never continue into payment setup. */
    /** Play's "verify your age" sheet (account-level, only the owner can clear it at g.co/play/verifyage). */
    val AGE_VERIFICATION = setOf("verifikasi usia", "verify your age", "confirm your age", "konfirmasi usia", "play/verifyage")
    /** Plain acknowledge button of an information dialog. */
    val DIALOG_OK = setOf("ok", "oke", "got it", "mengerti")
    val ACCOUNT_SETUP_SKIP = setOf("skip", "lewati", "no thanks", "tidak, terima kasih", "not now", "lain kali", "nanti saja")
    /** Entry buttons on an app's landing page; matched with `contains` ("Sudah punya akun? Masuk"). */
    val LOGIN_ENTRY = setOf("masuk", "login", "log in", "sign in")
    /** Whole-phrase entry buttons ("Saya sudah punya akun", "Already have an account"); matched with `contains`. */
    val LOGIN_ENTRY_PHRASES = setOf("sudah punya akun", "already have an account", "have an account", "punya akun? masuk")
    /** "Next" buttons of a two-step login (username first, password on the next page). */
    val LOGIN_NEXT = setOf("lanjut", "lanjutkan", "continue", "next", "berikutnya", "selanjutnya")

    /** Labels that must never be tapped, whatever the step. Checked before any click. */
    val NEVER = setOf("buy", "beli", "subscribe", "berlangganan", "purchase", "cancel", "batal", "uninstall app", "delete account", "hapus akun")

    fun matches(node: NodeSnapshot, labels: Set<String>, contains: Boolean = false): Boolean {
        val candidates = listOf(NodeSnapshot.normalize(node.text), NodeSnapshot.normalize(node.desc)).filter { it.isNotEmpty() }
        if (candidates.isEmpty()) return false
        return candidates.any { c -> labels.any { l -> if (contains) c.contains(l) else c == l } }
    }

    /** "Sudah punya akun? Masuk" yes; "Masuk ke Akun Liqaa" (a heading) no: the label must END with the word. */
    fun endsWith(node: NodeSnapshot, labels: Set<String>): Boolean {
        val candidates = listOf(NodeSnapshot.normalize(node.text), NodeSnapshot.normalize(node.desc)).filter { it.isNotEmpty() }
        return candidates.any { c -> labels.any { l -> c == l || c.endsWith(" $l") || c.endsWith("?$l") || c.endsWith("? $l") } }
    }

    fun isForbidden(node: NodeSnapshot): Boolean = matches(node, NEVER)

    /** First visible, enabled node whose label is in [labels] and that is clickable itself or via an ancestor. */
    fun findClickable(nodes: List<NodeSnapshot>, labels: Set<String>, contains: Boolean = false, maxHops: Int = 12, allowDisabled: Boolean = false): NodeSnapshot? {
        for (n in nodes) {
            if (!n.isVisible || (!n.isEnabled && !allowDisabled)) continue
            if (!matches(n, labels, contains) || isForbidden(n)) continue
            nodes.clickableAncestorOrSelf(n, maxHops, allowDisabled)?.let { return it }
        }
        return null
    }

    /** "Masuk ke Akun", "Login sekarang", "Sign in now": label STARTS with the word; max 2 hops. */
    fun findClickableStartingWith(nodes: List<NodeSnapshot>, labels: Set<String>, allowDisabled: Boolean = false): NodeSnapshot? {
        for (n in nodes) {
            if (!n.isVisible || (!n.isEnabled && !allowDisabled)) continue
            val cands = listOf(NodeSnapshot.normalize(n.text), NodeSnapshot.normalize(n.desc)).filter { it.isNotEmpty() }
            val hit = cands.any { c -> labels.any { l -> c == l || c.startsWith("$l ") } }
            if (!hit || isForbidden(n)) continue
            // Never a social button ("Masuk dengan Google").
            if (matches(n, GOOGLE_SIGN_IN, contains = true)) continue
            nodes.clickableAncestorOrSelf(n, maxHops = 2, allowDisabled = allowDisabled)?.let { return it }
        }
        return null
    }

    /** Like [findClickable] but with [endsWith] matching and at most 2 hops (a button, not a whole page). */
    fun findClickableEndingWith(nodes: List<NodeSnapshot>, labels: Set<String>): NodeSnapshot? {
        for (n in nodes) {
            if (!n.isVisible || !n.isEnabled) continue
            if (!endsWith(n, labels) || isForbidden(n)) continue
            nodes.clickableAncestorOrSelf(n, maxHops = 2)?.let { return it }
        }
        return null
    }

    /** True when any visible node carries one of [labels] (no clickability needed). */
    fun anyVisible(nodes: List<NodeSnapshot>, labels: Set<String>, contains: Boolean = false): Boolean =
        nodes.any { it.isVisible && matches(it, labels, contains) }
}
