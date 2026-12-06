package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunPreflightTest {

    private fun ok() = RunPreflight.Checks(accessibilityOn = true, screenOn = true, keyguardLocked = false, online = true)

    @Test fun `all good - no blocker`() = assertNull(RunPreflight.blocker(ok()))

    @Test fun `accessibility off is reported first`() =
        assertEquals(RunPreflight.Blocker.ACCESSIBILITY_OFF, RunPreflight.blocker(ok().copy(accessibilityOn = false, online = false)))

    @Test fun `screen off or locked blocks`() {
        assertEquals(RunPreflight.Blocker.SCREEN_LOCKED, RunPreflight.blocker(ok().copy(screenOn = false)))
        assertEquals(RunPreflight.Blocker.SCREEN_LOCKED, RunPreflight.blocker(ok().copy(keyguardLocked = true)))
    }

    @Test fun `a phone call blocks, before the network check`() =
        assertEquals(RunPreflight.Blocker.IN_CALL, RunPreflight.blocker(ok().copy(inCall = true, online = false)))

    @Test fun `free storage under the limit blocks install and update only`() {
        val low = 400L * 1024 * 1024
        assertEquals(true, RunPreflight.storageMessage(low, Stage.INSTALL)?.contains("Lanjutkan"))
        assertEquals(true, RunPreflight.storageMessage(low, Stage.UPDATE) != null)
        assertNull(RunPreflight.storageMessage(low, Stage.RATE))
        assertNull(RunPreflight.storageMessage(low, Stage.UNINSTALL))
        assertNull(RunPreflight.storageMessage(2L * 1024 * 1024 * 1024, Stage.INSTALL))
    }

    @Test fun `offline blocks`() = assertEquals(RunPreflight.Blocker.OFFLINE, RunPreflight.blocker(ok().copy(online = false)))

    @Test fun `every blocker has an operator-facing instruction`() {
        RunPreflight.Blocker.values().forEach { b -> assert(RunPreflight.message(b).contains("Lanjutkan")) { b.name } }
    }
}
