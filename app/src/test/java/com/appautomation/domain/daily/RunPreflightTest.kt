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

    @Test fun `offline blocks`() = assertEquals(RunPreflight.Blocker.OFFLINE, RunPreflight.blocker(ok().copy(online = false)))

    @Test fun `every blocker has an operator-facing instruction`() {
        RunPreflight.Blocker.values().forEach { b -> assert(RunPreflight.message(b).contains("Lanjutkan")) { b.name } }
    }
}
