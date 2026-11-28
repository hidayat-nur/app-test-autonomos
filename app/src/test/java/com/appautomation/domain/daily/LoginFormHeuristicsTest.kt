package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginFormHeuristicsTest {

    private fun edit(id: Int, top: Int, password: Boolean = false, hint: String? = null, viewId: String? = null) =
        NodeSnapshot(id = id, parentId = 0, className = "android.widget.EditText", isEditable = true,
            isPassword = password, text = hint, viewId = viewId, bounds = Bounds(0, top, 1080, top + 120))

    private fun button(id: Int, top: Int, text: String, clickable: Boolean = true, parent: Int = 0) =
        NodeSnapshot(id = id, parentId = parent, text = text, isClickable = clickable, bounds = Bounds(0, top, 1080, top + 140))

    @Test
    fun `picks username above password and submit below`() {
        val nodes = listOf(
            NodeSnapshot(0, null),
            edit(1, top = 300),
            edit(2, top = 500, password = true),
            button(3, top = 100, text = "Login"),   // a header link above — should not win
            button(4, top = 700, text = "Masuk")
        )
        val form = LoginFormHeuristics.findForm(nodes)!!
        assertEquals(1, form.username.id)
        assertEquals(2, form.password.id)
        assertEquals(4, form.submit?.id)
    }

    @Test
    fun `password detected by hint when isPassword flag is missing`() {
        val nodes = listOf(edit(1, 300, hint = "Email"), edit(2, 500, hint = "Kata sandi"))
        val form = LoginFormHeuristics.findForm(nodes)!!
        assertEquals(2, form.password.id)
        assertEquals(1, form.username.id)
    }

    @Test
    fun `no password field means no form`() {
        assertNull(LoginFormHeuristics.findForm(listOf(edit(1, 300), button(2, 500, "Login"))))
    }

    @Test
    fun `classify finds entry button on a landing page`() {
        val screen = LoginFormHeuristics.classify(listOf(button(1, 900, "Masuk"), button(2, 1100, "Daftar")))
        assertTrue(screen is LoginScreen.Entry)
        assertEquals(1, (screen as LoginScreen.Entry).button.id)
    }

    @Test
    fun `classify reports google-only sign in`() {
        val screen = LoginFormHeuristics.classify(listOf(button(1, 900, "Sign in with Google")))
        assertEquals(LoginScreen.GoogleOnly, screen)
    }

    @Test
    fun `classify prefers a real form over google button`() {
        val nodes = listOf(edit(1, 300), edit(2, 500, password = true), button(3, 900, "Continue with Google"))
        assertTrue(LoginFormHeuristics.classify(nodes) is LoginScreen.Form)
    }

    @Test
    fun `classify is unknown when nothing matches`() {
        assertEquals(LoginScreen.Unknown, LoginFormHeuristics.classify(listOf(button(1, 100, "Beranda"))))
    }
}

class TwoStepLoginTest {
    private fun edit(id: Int, top: Int, password: Boolean = false, hint: String? = null) =
        NodeSnapshot(id = id, parentId = 0, className = "android.widget.EditText", isEditable = true,
            isPassword = password, text = hint, bounds = Bounds(0, top, 1080, top + 120))
    private fun text(id: Int, top: Int, text: String, clickable: Boolean = false, parent: Int = 0) =
        NodeSnapshot(id = id, parentId = parent, text = text, isClickable = clickable, bounds = Bounds(0, top, 1080, top + 140))

    @org.junit.Test
    fun `heading containing masuk is not an entry button, trailing masuk is`() {
        val page = listOf(NodeSnapshot(0, null, isClickable = true), text(1, 100, "Masuk ke Akun Liqaa", parent = 0))
        org.junit.Assert.assertNull(LoginFormHeuristics.findEntryButton(page))
        val landing = listOf(NodeSnapshot(0, null), text(1, 900, "Daftar Akun Baru", clickable = true), text(2, 1100, "Sudah Punya Akun? Masuk", clickable = true))
        org.junit.Assert.assertEquals(2, LoginFormHeuristics.findEntryButton(landing)?.id)
    }

    @org.junit.Test
    fun `username-only page with Lanjut button is step one`() {
        val page = listOf(NodeSnapshot(0, null), edit(1, 600, hint = "Contoh: 0812"), text(2, 900, "Lanjut Masukkan Kata Sandi", clickable = true))
        val k = LoginFormHeuristics.classify(page)
        org.junit.Assert.assertTrue(k is LoginScreen.UsernameOnly)
        org.junit.Assert.assertEquals(2, (k as LoginScreen.UsernameOnly).next.id)
    }

    @org.junit.Test
    fun `password-only page is step two`() {
        val page = listOf(NodeSnapshot(0, null), edit(1, 600, password = true), text(2, 900, "Masuk", clickable = true))
        val k = LoginFormHeuristics.classify(page)
        org.junit.Assert.assertTrue(k is LoginScreen.PasswordOnly)
        org.junit.Assert.assertEquals(2, (k as LoginScreen.PasswordOnly).submit?.id)
    }

    @org.junit.Test
    fun `disabled next button is still recognised (enabled only after typing)`() {
        val page = listOf(NodeSnapshot(0, null), edit(1, 600),
            NodeSnapshot(2, 0, text = "Lanjut", isClickable = true, isEnabled = false, bounds = Bounds(0, 900, 1080, 1040)))
        org.junit.Assert.assertTrue(LoginFormHeuristics.classify(page) is LoginScreen.UsernameOnly)
    }

    @org.junit.Test
    fun `submit button labelled Masuk ke Akun is found on the password page`() {
        val page = listOf(NodeSnapshot(0, null), edit(1, 700, password = true),
            text(2, 860, "Lupa kata sandi?", clickable = true), text(3, 955, "Masuk ke Akun", clickable = true))
        val k = LoginFormHeuristics.classify(page) as LoginScreen.PasswordOnly
        org.junit.Assert.assertEquals(3, k.submit?.id)
    }

    @org.junit.Test
    fun `'Saya sudah punya akun' is an entry button`() {
        val landing = listOf(NodeSnapshot(0, null), text(1, 900, "Daftar Sekarang", clickable = true), text(2, 1100, "Saya sudah punya akun", clickable = true))
        org.junit.Assert.assertEquals(2, LoginFormHeuristics.findEntryButton(landing)?.id)
    }
}
