package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountScreenTest {

    private fun button(id: Int, text: String) = NodeSnapshot(id = id, parentId = 0, text = text, isClickable = true, bounds = Bounds(0, id * 150, 1080, id * 150 + 120))
    private fun label(id: Int, text: String) = NodeSnapshot(id = id, parentId = 0, text = text, bounds = Bounds(0, id * 150, 1080, id * 150 + 120))

    @Test fun `login form asks for an account`() {
        val nodes = listOf(
            NodeSnapshot(1, 0, className = "android.widget.EditText", isEditable = true, bounds = Bounds(0, 300, 1080, 420)),
            NodeSnapshot(2, 0, className = "android.widget.EditText", isEditable = true, isPassword = true, bounds = Bounds(0, 500, 1080, 620)),
            button(5, "Masuk")
        )
        assertTrue(AccountScreen.asksForAccount(nodes))
    }

    @Test fun `register or google buttons ask for an account`() {
        assertTrue(AccountScreen.asksForAccount(listOf(button(1, "Daftar"), button(2, "Lewati"))))
        assertTrue(AccountScreen.asksForAccount(listOf(button(1, "Lanjutkan dengan Google"))))
        assertTrue(AccountScreen.asksForAccount(listOf(button(1, "Sign up"))))
        assertTrue(AccountScreen.asksForAccount(listOf(button(1, "Buat Akun Baru"))))
    }

    @Test fun `a plain home screen does not`() {
        assertFalse(AccountScreen.asksForAccount(listOf(label(1, "Selamat pagi"), button(2, "Mulai belajar"), button(3, "Beranda"))))
    }

    @Test fun `a non-clickable heading with the word daftar does not`() {
        assertFalse(AccountScreen.asksForAccount(listOf(label(1, "Daftar isi"), button(2, "Bab 1"))))
    }
}
