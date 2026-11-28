package com.appautomation.service.daily.steps

import android.util.Log
import com.appautomation.domain.daily.ButtonText
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.ScreenActions
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult
import com.appautomation.util.UrlOpener
import kotlinx.coroutines.delay

/**
 * TEST_APP: (a) opt in on the Play testing page in Chrome, (b) tap Install on the Play Store
 * page, (c) wait for the package, then (d) hand over to [LoginStep] when credentials exist.
 * A missed opt-in does not stop the install attempt: the page may already be joined.
 */
class InstallStep(
    private val login: LoginStep = LoginStep(),
    private val register: RegisterStep = RegisterStep()
) : PipelineStep {

    companion object {
        private const val TAG = "InstallStep"
        private val NOT_AVAILABLE = setOf("item not found", "not available", "tidak tersedia", "tidak ditemukan", "isn't available", "can't find")
    }

    override suspend fun run(ctx: StepContext): StepResult {
        val pkg = ctx.task.packageName
        if (!ctx.isInstalled(pkg)) {
            val optIn = optIn(ctx)
            val install = install(ctx)
            if (install != null) return install
            // Installed. If opt-in needed the operator, surface that but keep going with login.
            if (optIn != null) Log.w(TAG, "opt-in needs manual for $pkg: ${optIn.reason}")
        }
        if (ctx.task.hasCredentials) return login.run(ctx)
        // No credentials: reuse an account the agent created on an earlier day, else try to sign up.
        val previous = ctx.previousLogin(ctx.task.packageName)
        if (previous != null && previous.contains(':')) return login.run(ctx, previous)
        return register.run(ctx)
    }

    /** Returns a NeedsManual to report (non-blocking), or null when opted in / nothing to do. */
    private suspend fun optIn(ctx: StepContext): StepResult.NeedsManual? {
        val url = ctx.task.acceptUrl
        if (!UrlOpener.isValidHttpUrl(url)) return null
        ctx.onStep("Membuka halaman tester")
        if (!ctx.openUrlInChrome(url)) return StepResult.NeedsManual("opt-in", "Chrome tidak tersedia untuk membuka link tester")

        val outcome = ctx.screen.await(DailyRunTimings.PAGE_LOAD, ScreenActions.CHROME) { s ->
            when {
                ButtonText.anyVisible(s.nodes, ButtonText.ALREADY_TESTER, contains = true) -> "already"
                ButtonText.findClickable(s.nodes, ButtonText.BECOME_TESTER, contains = true) != null -> "join"
                ButtonText.findClickable(s.nodes, ButtonText.WEB_SIGN_IN) != null -> "signin"
                else -> null
            }
        }
        return when (outcome) {
            "already" -> null
            "join" -> {
                ctx.onStep("Menjadi tester")
                ctx.screen.clickFirst(ButtonText.BECOME_TESTER, DailyRunTimings.BUTTON_APPEAR, ScreenActions.CHROME, contains = true)
                val ok = ctx.screen.awaitVisible(ButtonText.ALREADY_TESTER, DailyRunTimings.OPT_IN_RESULT, ScreenActions.CHROME, contains = true)
                if (ok) null else StepResult.NeedsManual("opt-in", "Klik 'Become a tester' tidak terkonfirmasi")
            }
            "signin" -> StepResult.NeedsManual("opt-in", "Chrome belum login akun tester")
            else -> StepResult.NeedsManual("opt-in", "Halaman tester tidak terbaca")
        }
    }

    /** Returns a terminal result on failure, or null once the package is installed. */
    private suspend fun install(ctx: StepContext): StepResult? {
        val pkg = ctx.task.packageName
        ctx.onStep("Membuka Play Store")
        if (!ctx.launcher.openInPlayStore(pkg)) return StepResult.Failed("install", "Play Store tidak bisa dibuka")

        val found = ctx.screen.await(DailyRunTimings.PAGE_LOAD, ScreenActions.PLAY_STORE) { s ->
            when {
                ButtonText.findClickable(s.nodes, ButtonText.INSTALL) != null -> "install"
                ButtonText.anyVisible(s.nodes, NOT_AVAILABLE, contains = true) -> "missing"
                ButtonText.findClickable(s.nodes, ButtonText.OPEN) != null -> "open"
                else -> null
            }
        }
        when (found) {
            "missing" -> return StepResult.Failed("install", "App tidak tersedia di Play Store (belum opt-in atau belum publish)")
            "open" -> { if (ctx.isInstalled(pkg)) return null }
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
        val installed = ctx.screen.awaitUntil(DailyRunTimings.INSTALL_COMPLETE) { ctx.isInstalled(pkg) }
        return if (installed) null else StepResult.Failed("install", "Install tidak selesai dalam ${DailyRunTimings.INSTALL_COMPLETE / 60_000} menit")
    }
}
