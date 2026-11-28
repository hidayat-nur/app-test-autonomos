package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonTextTest {

    private fun node(
        id: Int, text: String? = null, desc: String? = null, parent: Int? = null,
        clickable: Boolean = false, visible: Boolean = true, enabled: Boolean = true
    ) = NodeSnapshot(id = id, parentId = parent, text = text, desc = desc, isClickable = clickable, isVisible = visible, isEnabled = enabled)

    @Test
    fun `exact match is case and whitespace insensitive`() {
        assertTrue(ButtonText.matches(node(1, text = "  INSTALL "), ButtonText.INSTALL))
        assertTrue(ButtonText.matches(node(1, desc = "Pasang"), ButtonText.INSTALL))
    }

    @Test
    fun `install never matches installed or uninstall`() {
        assertFalse(ButtonText.matches(node(1, text = "Installed"), ButtonText.INSTALL))
        assertFalse(ButtonText.matches(node(1, text = "Uninstall"), ButtonText.INSTALL))
    }

    @Test
    fun `findClickable climbs to a clickable ancestor`() {
        val nodes = listOf(
            node(1, clickable = true),
            node(2, text = "Install", parent = 1)
        )
        assertEquals(1, ButtonText.findClickable(nodes, ButtonText.INSTALL)?.id)
    }

    @Test
    fun `findClickable ignores invisible, disabled and forbidden labels`() {
        val nodes = listOf(
            node(1, text = "Install", clickable = true, visible = false),
            node(2, text = "Install", clickable = true, enabled = false),
            node(3, text = "Cancel", clickable = true)
        )
        assertNull(ButtonText.findClickable(nodes, ButtonText.INSTALL))
        assertNull(ButtonText.findClickable(nodes, setOf("cancel")))
    }

    @Test
    fun `anyVisible supports contains matching`() {
        val nodes = listOf(node(1, text = "Continue with Google account"))
        assertTrue(ButtonText.anyVisible(nodes, ButtonText.GOOGLE_SIGN_IN, contains = true))
        assertFalse(ButtonText.anyVisible(nodes, ButtonText.GOOGLE_SIGN_IN))
    }
}
