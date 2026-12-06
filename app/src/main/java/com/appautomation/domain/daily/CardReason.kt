package com.appautomation.domain.daily

/** The one line under a task card's title. Pure, so a stale failure text can never leak onto a done card. */
object CardReason {
    const val NEEDS_ACCOUNT = "Terpasang · butuh akun (tanpa kredensial, tidak ada tombol Google)"

    fun of(progress: TaskProgress, stored: String?, hasCredentials: Boolean): String? = when (progress.status) {
        RunStatus.FAILED, RunStatus.NEEDS_MANUAL -> stored
            ?: if (progress.status == RunStatus.NEEDS_MANUAL && hasCredentials) "Login belum diverifikasi" else null
        RunStatus.DONE -> if (progress.loginState == LoginState.NEEDS_ACCOUNT) stored ?: NEEDS_ACCOUNT else null
        else -> null
    }
}
