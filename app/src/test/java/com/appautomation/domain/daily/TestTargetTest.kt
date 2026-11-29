package com.appautomation.domain.daily

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestTargetTest {

    // A71 29 Nov: AUFPOS and PPHTGD are web apps (Trusted Web Activity) that show inside Chrome;
    // they were judged "not in front" on every run and could never count as tested.
    private val chrome = "com.android.chrome"

    @Test fun `native app counts only itself`() {
        val t = TestTarget("id.amaliyah.app", isWebApp = false)
        assertTrue(t.isInFront("id.amaliyah.app"))
        assertFalse(t.isInFront(chrome))
    }

    @Test fun `web app counts itself and the browser that hosts it`() {
        val t = TestTarget("id.aufoundation.aufpos.twa", isWebApp = true)
        assertTrue(t.isInFront("id.aufoundation.aufpos.twa"))
        assertTrue(t.isInFront(chrome))
        assertTrue(t.isInFront("com.sec.android.app.sbrowser"))
    }

    @Test fun `web app never counts an unrelated app or nothing`() {
        val t = TestTarget("org.pphtgd.member", isWebApp = true)
        assertFalse(t.isInFront("com.whatsapp"))
        assertFalse(t.isInFront(null))
    }

    // A71 29 Nov: Petani Cerdas opened with Android's permission dialog on top and failed 3 launches.
    @Test fun `the app's own permission dialog counts as the app`() {
        val t = TestTarget("id.tanicerdas.pmaas", isWebApp = false)
        assertTrue(t.isInFront("com.google.android.permissioncontroller"))
        assertTrue(t.isInFront("com.android.permissioncontroller"))
    }
}
