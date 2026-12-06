package com.appautomation.domain.daily

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomTapFilterTest {

    @Test fun `ordinary buttons are safe`() {
        assertTrue(RandomTapFilter.isSafe("Beranda", null))
        assertTrue(RandomTapFilter.isSafe("Lihat detail", null))
        assertTrue(RandomTapFilter.isSafe(null, "Profil"))
        assertTrue(RandomTapFilter.isSafe("Pembelian saya", null))   // a list, not "Beli"
    }

    @Test fun `buying, subscribing and paying are never tapped`() {
        assertFalse(RandomTapFilter.isSafe("Beli Premium", null))
        assertFalse(RandomTapFilter.isSafe("Langganan sekarang", null))
        assertFalse(RandomTapFilter.isSafe("Subscribe", null))
        assertFalse(RandomTapFilter.isSafe("Top up saldo", null))
        assertFalse(RandomTapFilter.isSafe(null, "Bayar"))
    }

    @Test fun `leaving the account or the app is never tapped`() {
        assertFalse(RandomTapFilter.isSafe("Keluar", null))
        assertFalse(RandomTapFilter.isSafe("Log out", null))
        assertFalse(RandomTapFilter.isSafe("Sign out", null))
        assertFalse(RandomTapFilter.isSafe("Hapus akun", null))
        assertFalse(RandomTapFilter.isSafe("Uninstall", null))
    }

    @Test fun `back and close stay excluded as before`() {
        assertFalse(RandomTapFilter.isSafe(null, "Navigate up"))
        assertFalse(RandomTapFilter.isSafe("Close", null))
        assertFalse(RandomTapFilter.isSafe(null, "Back"))
    }
}
