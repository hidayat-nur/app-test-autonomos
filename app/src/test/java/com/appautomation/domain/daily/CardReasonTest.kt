package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardReasonTest {

    @Test fun `failed and manual show the stored reason`() {
        assertEquals("Play Store tidak bisa dibuka", CardReason.of(TaskProgress(RunStatus.FAILED), "Play Store tidak bisa dibuka", hasCredentials = false))
        assertEquals("x", CardReason.of(TaskProgress(RunStatus.NEEDS_MANUAL), "x", hasCredentials = true))
    }

    @Test fun `manual login without a stored reason says it is unverified`() =
        assertEquals("Login belum diverifikasi", CardReason.of(TaskProgress(RunStatus.NEEDS_MANUAL), null, hasCredentials = true))

    @Test fun `done app that needs an account shows the note`() =
        assertEquals("Terpasang · butuh akun (tanpa kredensial, tidak ada tombol Google)",
            CardReason.of(TaskProgress(RunStatus.DONE, LoginState.NEEDS_ACCOUNT), "Terpasang · butuh akun (tanpa kredensial, tidak ada tombol Google)", hasCredentials = false))

    @Test fun `needs-account note survives a missing stored text`() =
        assertEquals(CardReason.NEEDS_ACCOUNT, CardReason.of(TaskProgress(RunStatus.DONE, LoginState.NEEDS_ACCOUNT), null, hasCredentials = false))

    @Test fun `a plain done card never shows a stale failure reason`() =
        assertNull(CardReason.of(TaskProgress(RunStatus.DONE), "Install tidak selesai dalam 4 menit", hasCredentials = false))
}
