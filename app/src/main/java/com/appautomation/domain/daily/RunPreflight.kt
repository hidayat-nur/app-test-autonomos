package com.appautomation.domain.daily

/**
 * Checked before every task of a run. Any blocker pauses the run with an instruction instead of
 * letting every remaining task fail (a locked screen or a dead accessibility service would turn the
 * whole queue red). Pure so the order of checks is tested.
 */
object RunPreflight {

    data class Checks(val accessibilityOn: Boolean, val screenOn: Boolean, val keyguardLocked: Boolean, val online: Boolean)

    enum class Blocker { ACCESSIBILITY_OFF, SCREEN_LOCKED, OFFLINE }

    fun blocker(c: Checks): Blocker? = when {
        !c.accessibilityOn -> Blocker.ACCESSIBILITY_OFF
        !c.screenOn || c.keyguardLocked -> Blocker.SCREEN_LOCKED
        !c.online -> Blocker.OFFLINE
        else -> null
    }

    fun message(b: Blocker): String = when (b) {
        Blocker.ACCESSIBILITY_OFF -> "Accessibility mati — aktifkan di Izin, lalu tekan Lanjutkan"
        Blocker.SCREEN_LOCKED -> "Layar terkunci — buka kunci HP, lalu tekan Lanjutkan"
        Blocker.OFFLINE -> "Tidak ada internet — sambungkan, lalu tekan Lanjutkan"
    }
}
