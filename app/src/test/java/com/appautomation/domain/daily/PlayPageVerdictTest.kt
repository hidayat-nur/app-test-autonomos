package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayPageVerdictTest {

    private fun button(id: Int, text: String) = NodeSnapshot(id, 0, text = text, isClickable = true)
    private fun label(id: Int, text: String) = NodeSnapshot(id, 0, text = text)

    @Test fun `install button wins`() =
        assertEquals(PlayPageVerdict.INSTALL, PlayPageVerdict.of(listOf(label(1, "Liqaa"), button(2, "Instal"))))

    @Test fun `open button means already installed`() =
        assertEquals(PlayPageVerdict.OPEN, PlayPageVerdict.of(listOf(button(1, "Uninstall"), button(2, "Open"))))

    @Test fun `incompatible phone in id and en`() {
        assertEquals(PlayPageVerdict.INCOMPATIBLE, PlayPageVerdict.of(listOf(label(1, "Your device isn't compatible with this version."))))
        assertEquals(PlayPageVerdict.INCOMPATIBLE, PlayPageVerdict.of(listOf(label(1, "Perangkat Anda tidak kompatibel dengan versi ini."))))
        assertEquals(PlayPageVerdict.INCOMPATIBLE, PlayPageVerdict.of(listOf(label(1, "This app isn't available for your device because it was made for an older version of Android."))))
    }

    @Test fun `app not on play`() {
        assertEquals(PlayPageVerdict.MISSING, PlayPageVerdict.of(listOf(label(1, "Item not found."))))
        assertEquals(PlayPageVerdict.MISSING, PlayPageVerdict.of(listOf(label(1, "Item tidak ditemukan."))))
    }

    @Test fun `loading page has no verdict yet`() = assertNull(PlayPageVerdict.of(listOf(label(1, "Google Play"))))
}
