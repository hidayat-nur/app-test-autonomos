package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenDigestTest {

    private fun node(id: Int, text: String? = null, cls: String = "android.widget.TextView", clickable: Boolean = false,
                     editable: Boolean = false, password: Boolean = false, visible: Boolean = true, parent: Int? = 0, top: Int = id * 100) =
        NodeSnapshot(id = id, parentId = parent, text = text, className = cls, isClickable = clickable, isEditable = editable,
            isPassword = password, isVisible = visible, bounds = Bounds(0, top, 1080, top + 80))

    @Test
    fun `keeps only visible interactive or labelled nodes`() {
        val d = ScreenDigest.of(listOf(
            node(0, parent = null, cls = "FrameLayout"),                 // bare container: dropped
            node(1, text = "Selamat datang"),                            // label: kept
            node(2, text = "Masuk", cls = "android.widget.Button", clickable = true),
            node(3, cls = "android.widget.EditText", editable = true),   // field without label: kept
            node(4, text = "Tersembunyi", visible = false)
        ))
        assertEquals(listOf(1, 2, 3), d.entries.map { it.id })
    }

    @Test
    fun `password field text is masked and flagged`() {
        val d = ScreenDigest.of(listOf(node(1, text = "rahasia123", cls = "android.widget.EditText", editable = true, password = true)))
        val line = d.lines.single()
        assertFalse(line.contains("rahasia123"))
        assertTrue(line.contains("password"))
        assertTrue(line.contains("[1]"))
    }

    @Test
    fun `lines carry id class label and flags`() {
        val d = ScreenDigest.of(listOf(node(7, text = "Lanjutkan dengan Google", cls = "android.widget.Button", clickable = true, top = 1500)))
        assertEquals("""[7] Button "Lanjutkan dengan Google" click @540,1540""", d.lines.single())
    }

    @Test
    fun `label-only child of a clickable parent with same label is folded`() {
        val d = ScreenDigest.of(listOf(
            node(1, cls = "android.view.ViewGroup", clickable = true, parent = null),
            node(2, text = "Daftar", parent = 1)
        ))
        assertEquals(1, d.entries.size)
        assertEquals(1, d.entries.single().id)
        assertTrue(d.lines.single().contains("\"Daftar\""))
        assertTrue(d.lines.single().contains("click"))
    }

    @Test
    fun `capped at max lines`() {
        val many = (1..150).map { node(it, text = "item $it", clickable = true) }
        assertEquals(ScreenDigest.MAX_LINES, ScreenDigest.of(many).lines.size)
    }

    @Test
    fun `hash is stable for same screen and changes when a label changes`() {
        val a = ScreenDigest.of(listOf(node(1, text = "Masuk", clickable = true)))
        val b = ScreenDigest.of(listOf(node(1, text = "Masuk", clickable = true)))
        val c = ScreenDigest.of(listOf(node(1, text = "Beranda", clickable = true)))
        assertEquals(a.hash, b.hash)
        assertNotEquals(a.hash, c.hash)
    }

    @Test
    fun `interactive and password helpers`() {
        val d = ScreenDigest.of(listOf(
            node(1, text = "Judul"),
            node(2, cls = "android.widget.EditText", editable = true, password = true)
        ))
        assertTrue(d.hasVisiblePassword)
        assertEquals(listOf(2), d.interactive.map { it.id })
        assertTrue(ScreenDigest.of(listOf(node(1, text = "Judul"))).interactive.isEmpty())
    }

    private fun field(id: Int, text: String?, hint: Boolean = false, password: Boolean = false) =
        NodeSnapshot(id = id, parentId = 0, text = text, className = "android.widget.EditText", isEditable = true, isClickable = true,
            isPassword = password, isShowingHint = hint, bounds = Bounds(0, 300, 1080, 420))

    /** Review fase 2 #1: values the device typed (email, phone, OTP shown in a field) must never reach the model. */
    @Test
    fun `typed values in any field are replaced by a filled marker`() {
        val line = ScreenDigest.of(listOf(field(1, "budi@x.com"))).lines.single()
        assertFalse(line.contains("budi@x.com"))
        assertTrue(line.contains("\"(filled)\""))
    }

    @Test
    fun `hint text of an empty field is kept so the model knows what the field is for`() =
        assertTrue(ScreenDigest.of(listOf(field(1, "Email atau nomor HP", hint = true))).lines.single().contains("\"Email atau nomor HP\""))

    /** Review #2: after "show password" the field is no longer isPassword, but its value is still a secret. */
    @Test
    fun `a revealed password is still masked`() {
        val line = ScreenDigest.of(listOf(field(1, "Rahasia#1", password = false))).lines.single()
        assertFalse(line.contains("Rahasia#1"))
    }

    /** Review #3: notifications / other apps' windows must not be read or tappable. */
    @Test
    fun `nodes from packages outside the allowed set are dropped`() {
        val app = NodeSnapshot(id = 1, parentId = null, text = "Masuk", isClickable = true, packageName = "com.target")
        val sms = NodeSnapshot(id = 2, parentId = null, text = "Kode OTP BCA 123456", packageName = "com.android.systemui")
        val d = ScreenDigest.of(listOf(app, sms)) { it == "com.target" }
        assertEquals(listOf(1), d.entries.map { it.id })
    }

    /** Review #4: before acting, the target must still be there — but a rotating banner elsewhere must not block it. */
    @Test
    fun `target still shown despite a changing banner, gone when the page changed`() {
        val masuk = node(3, text = "Masuk", cls = "android.widget.Button", clickable = true, top = 1800)
        val before = ScreenDigest.of(listOf(node(1, text = "Promo 1", clickable = true, top = 200), masuk))
        val bannerRotated = ScreenDigest.of(listOf(node(9, text = "Promo 2", clickable = true, top = 200), masuk.copy(id = 12)))
        val billingSheet = ScreenDigest.of(listOf(node(4, text = "Berlangganan", clickable = true, top = 1800)))
        val target = before.find(3)!!
        assertTrue(bannerRotated.stillShows(target))
        assertFalse(billingSheet.stillShows(target))
    }
}
