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
