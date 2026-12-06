package com.appautomation.service.daily.steps

import android.util.Log
import com.appautomation.domain.daily.ButtonText
import com.appautomation.domain.daily.PlayPageVerdict
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.ScreenActions
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult
import com.appautomation.util.UrlOpener
import kotlinx.coroutines.delay

private const val TAG = "PlayInstall"
private const val PLAY_STORE_PKG = "com.android.vending"
internal const val AGE_VERIFICATION_REASON = "Akun Google di HP ini perlu verifikasi usia (sekali, oleh pemilik akun di g.co/play/verifyage), lalu tekan Lanjutkan"
internal const val CHROME_SIGNED_OUT_REASON = "Chrome belum login akun tester"

/**
 * Make sure the task's app is installed: opt in on the testing page (non-blocking), then Install on
 * the Play Store page. Null when installed; a terminal result otherwise. Shared by Install, and by
 * Update/Rating when the app is not on the phone yet (audit R4: Play only lets installed apps be rated).
 */
internal suspend fun ensureInstalled(ctx: StepContext): StepResult? {
    val pkg = ctx.task.packageName
    if (ctx.isInstalled(pkg)) return null
    val optIn = optIn(ctx)
    installFromPlay(ctx)?.let { failed ->
        // Chrome signed out: no app can be opted in, so pause once instead of failing every task.
        if (optIn.problem?.reason == CHROME_SIGNED_OUT_REASON) return StepResult.Blocked("$CHROME_SIGNED_OUT_REASON — login di Chrome, lalu tekan Lanjutkan")
        // "Not on Play" is only final when this phone was already a tester: right after joining (or a failed
        // opt-in) Play needs minutes to show the app, so the sweep should try again (review Fase 1).
        if (failed is StepResult.Failed && (optIn.problem != null || optIn.justJoined)) {
            val why = optIn.problem?.let { "opt-in: ${it.reason}" } ?: "baru jadi tester, Play butuh beberapa menit"
            return failed.copy(reason = "${failed.reason} — $why", permanent = false)
        }
        return failed
    }
    // Installed. If opt-in needed the operator, surface that in the log but keep going.
    optIn.problem?.let { Log.w(TAG, "opt-in needs manual for $pkg: ${it.reason}") }
    return null
}

/** [problem]: what the operator must fix (non-blocking); [justJoined]: this run pressed "Become a tester". */
internal class OptInResult(val problem: StepResult.NeedsManual? = null, val justJoined: Boolean = false)

internal suspend fun optIn(ctx: StepContext): OptInResult {
    val url = ctx.task.acceptUrl
    if (!UrlOpener.isValidHttpUrl(url)) return OptInResult()
    ctx.onStep("Membuka halaman tester")
    if (!ctx.openUrlInChrome(url)) return OptInResult(StepResult.NeedsManual("opt-in", "Chrome tidak tersedia untuk membuka link tester"))

    val outcome = ctx.screen.await(DailyRunTimings.PAGE_LOAD, ScreenActions.CHROME) { s ->
        when {
            ButtonText.anyVisible(s.nodes, ButtonText.ALREADY_TESTER, contains = true) -> "already"
            ButtonText.findClickable(s.nodes, ButtonText.BECOME_TESTER, contains = true) != null -> "join"
            ButtonText.findClickable(s.nodes, ButtonText.WEB_SIGN_IN) != null -> "signin"
            else -> null
        }
    }
    return when (outcome) {
        "already" -> OptInResult()
        "join" -> {
            ctx.onStep("Menjadi tester")
            ctx.screen.clickFirst(ButtonText.BECOME_TESTER, DailyRunTimings.BUTTON_APPEAR, ScreenActions.CHROME, contains = true)
            val ok = ctx.screen.awaitVisible(ButtonText.ALREADY_TESTER, DailyRunTimings.OPT_IN_RESULT, ScreenActions.CHROME, contains = true)
            if (ok) OptInResult(justJoined = true) else OptInResult(StepResult.NeedsManual("opt-in", "Klik 'Become a tester' tidak terkonfirmasi"), justJoined = true)
        }
        "signin" -> OptInResult(StepResult.NeedsManual("opt-in", CHROME_SIGNED_OUT_REASON))
        else -> OptInResult(StepResult.NeedsManual("opt-in", "Halaman tester tidak terbaca"))
    }
}

/** Returns a terminal result on failure, or null once the package is installed. */
internal suspend fun installFromPlay(ctx: StepContext): StepResult? {
    val pkg = ctx.task.packageName
    ctx.onStep("Membuka Play Store")
    if (!ctx.launcher.openInPlayStore(pkg)) return StepResult.Failed("install", "Play Store tidak bisa dibuka")

    when (ctx.screen.await(DailyRunTimings.PAGE_LOAD, ScreenActions.PLAY_STORE) { s -> PlayPageVerdict.of(s.nodes) }) {
        PlayPageVerdict.INCOMPATIBLE -> return StepResult.Failed("install", "HP ini tidak kompatibel dengan app ini (kata Play Store)", permanent = true)
        PlayPageVerdict.MISSING -> return StepResult.Failed("install", "App tidak tersedia di Play Store (belum opt-in atau belum publish)", permanent = true)
        PlayPageVerdict.OPEN -> { if (ctx.isInstalled(pkg)) return null }
        PlayPageVerdict.INSTALL -> {}
        null -> return StepResult.Failed("install", "Tombol Install tidak ditemukan di Play Store")
    }
    ctx.onStep("Menekan Install")
    if (!ctx.screen.clickFirst(ButtonText.INSTALL, DailyRunTimings.BUTTON_APPEAR, ScreenActions.PLAY_STORE)) {
        return StepResult.Failed("install", "Tombol Install tidak bisa ditekan")
    }
    // "Complete account setup" prompt: skip it, never continue into payment setup.
    delay(DailyRunTimings.AFTER_CLICK)
    ctx.screen.clickFirst(ButtonText.ACCOUNT_SETUP_SKIP, DailyRunTimings.AFTER_CLICK * 2, ScreenActions.PLAY_STORE)

    ctx.onStep("Menunggu install selesai")
    // Poll the install and, meanwhile, Play's own blocking sheets: no need to sit out the full wait (A71, 29 Nov).
    val outcome = ctx.screen.await(DailyRunTimings.INSTALL_COMPLETE, ScreenActions.ANY) { s ->
        when {
            ctx.isInstalled(pkg) -> "installed"
            s.packageName == PLAY_STORE_PKG && ButtonText.anyVisible(s.nodes, ButtonText.AGE_VERIFICATION, contains = true) -> "age"
            else -> null
        }
    } ?: if (ctx.isInstalled(pkg)) "installed" else null
    return when (outcome) {
        "installed" -> null
        "age" -> {
            ctx.screen.clickFirst(ButtonText.DIALOG_OK, DailyRunTimings.BUTTON_APPEAR, ScreenActions.PLAY_STORE)
            StepResult.Blocked(AGE_VERIFICATION_REASON)
        }
        else -> StepResult.Failed("install", "Install tidak selesai dalam ${DailyRunTimings.INSTALL_COMPLETE / 60_000} menit")
    }
}
