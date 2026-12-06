package com.appautomation.domain.daily

/**
 * Checked before every task of a run. Any blocker pauses the run with an instruction instead of
 * letting every remaining task fail (a locked screen or a dead accessibility service would turn the
 * whole queue red). Pure so the order of checks is tested.
 */
object RunPreflight {

    data class Checks(val accessibilityOn: Boolean, val screenOn: Boolean, val keyguardLocked: Boolean, val online: Boolean, val inCall: Boolean = false)

    enum class Blocker { ACCESSIBILITY_OFF, SCREEN_LOCKED, IN_CALL, OFFLINE }

    /** Below this, Play downloads stall for minutes and then fail (spec Fase 1 §2.2). */
    const val MIN_FREE_BYTES = 500L * 1024 * 1024

    fun blocker(c: Checks): Blocker? = when {
        !c.accessibilityOn -> Blocker.ACCESSIBILITY_OFF
        !c.screenOn || c.keyguardLocked -> Blocker.SCREEN_LOCKED
        c.inCall -> Blocker.IN_CALL
        !c.online -> Blocker.OFFLINE
        else -> null
    }

    fun message(b: Blocker): String = when (b) {
        Blocker.ACCESSIBILITY_OFF -> "Accessibility mati — aktifkan di Izin, lalu tekan Lanjutkan"
        Blocker.SCREEN_LOCKED -> "Layar terkunci — buka kunci HP, lalu tekan Lanjutkan"
        Blocker.IN_CALL -> "Ada panggilan telepon — selesaikan, lalu tekan Lanjutkan"
        Blocker.OFFLINE -> "Tidak ada internet — sambungkan, lalu tekan Lanjutkan"
    }

    /** Pause reason when the task would download (install, update, or rating an app not yet on the phone) without room. */
    fun storageMessage(freeBytes: Long, stage: Stage, installed: Boolean): String? {
        val downloads = stage == Stage.UPDATE || (!installed && (stage == Stage.INSTALL || stage == Stage.RATE))
        if (!downloads) return null
        if (freeBytes >= MIN_FREE_BYTES) return null
        return "Memori HP tinggal ${freeBytes / (1024 * 1024)} MB — kosongkan minimal ${MIN_FREE_BYTES / (1024 * 1024)} MB, lalu tekan Lanjutkan"
    }
}
