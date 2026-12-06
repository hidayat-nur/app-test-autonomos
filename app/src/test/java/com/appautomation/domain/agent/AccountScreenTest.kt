package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun `a sign-in Button not flagged clickable still asks for an account`() {
        // Play Store without an account (emulator, 6 Des): Button "Sign in" with clickable=false.
        val nodes = listOf(
            label(1, "Sign in to find the latest Android apps, games, movies, music, & more"),
            NodeSnapshot(2, 0, text = "Sign in", className = "android.widget.Button", bounds = Bounds(380, 1570, 700, 1665))
        )
        assertTrue(AccountScreen.asksForAccount(nodes))
    }

    @Test fun `a plain home screen does not`() {
        assertFalse(AccountScreen.asksForAccount(listOf(label(1, "Selamat pagi"), button(2, "Mulai belajar"), button(3, "Beranda"))))
    }

    @Test fun `a non-clickable heading with the word daftar does not`() {
        assertFalse(AccountScreen.asksForAccount(listOf(label(1, "Daftar isi"), button(2, "Bab 1"))))
    }

    // --- offersGoogle: the only sign-up path the owner allows (spec Fase 1 §2.1) ---

    @Test fun `google buttons are offered in id and en`() {
        assertTrue(AccountScreen.offersGoogle(listOf(button(1, "Lanjutkan dengan Google"))))
        assertTrue(AccountScreen.offersGoogle(listOf(button(1, "Sign up with Google"))))
        assertTrue(AccountScreen.offersGoogle(listOf(button(1, "Daftar dengan Google"))))
        assertTrue(AccountScreen.offersGoogle(listOf(button(1, "Masuk via Google"))))
    }

    @Test fun `google label on a child of the clickable row counts`() {
        val row = NodeSnapshot(id = 1, parentId = 0, isClickable = true, bounds = Bounds(0, 300, 1080, 420))
        val text = NodeSnapshot(id = 2, parentId = 1, text = "Continue with Google", bounds = Bounds(100, 320, 900, 400))
        assertTrue(AccountScreen.offersGoogle(listOf(row, text)))
    }

    @Test fun `icon-only google button counts by description or view id`() {
        assertTrue(AccountScreen.offersGoogle(listOf(NodeSnapshot(1, 0, desc = "Google", isClickable = true))))
        assertTrue(AccountScreen.offersGoogle(listOf(NodeSnapshot(1, 0, viewId = "com.a:id/btn_google_login", isClickable = true))))
    }

    @Test fun `email-only sign up and google play text do not count`() {
        assertFalse(AccountScreen.offersGoogle(listOf(button(1, "Daftar"), button(2, "Masuk"))))
        assertFalse(AccountScreen.offersGoogle(listOf(label(1, "Dapatkan di Google Play"), button(2, "Daftar"))))
        assertFalse(AccountScreen.offersGoogle(listOf(label(1, "Lanjutkan dengan Google"))))   // not tappable
    }

    // --- onboarding: skip before deciding "asks for an account?" ---

    @Test fun `onboarding prefers skip over next`() {
        assertEquals(2, AccountScreen.onboardingButton(listOf(button(1, "Berikutnya"), button(2, "Lewati")))?.id)
        assertEquals(1, AccountScreen.onboardingButton(listOf(button(1, "Next"), label(2, "Selamat datang")))?.id)
        assertEquals(1, AccountScreen.onboardingButton(listOf(button(1, "Skip")))?.id)
    }

    @Test fun `no onboarding button on a home screen`() {
        assertNull(AccountScreen.onboardingButton(listOf(button(1, "Beranda"), button(2, "Mulai belajar"))))
    }
}
