package com.appautomation.service.daily.steps

import android.util.Log
import com.appautomation.domain.daily.LoginFormHeuristics
import com.appautomation.domain.daily.LoginScreen
import com.appautomation.domain.daily.LoginState
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.ScreenActions
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult
import kotlinx.coroutines.delay

/**
 * Best-effort username/password login (SPEC §F3). The app being installed is the goal; a
 * login that cannot be recognised yields NEEDS_MANUAL, never FAILED.
 */
class LoginStep : PipelineStep {

    companion object {
        private const val TAG = "LoginStep"
        private const val ROUNDS = 5
        private const val PERMISSION_CONTROLLER = "com.google.android.permissioncontroller"
        private const val PACKAGE_INSTALLER = "com.android.packageinstaller"
    }

    override suspend fun run(ctx: StepContext): StepResult {
        val task = ctx.task
        val pkg = task.packageName
        ctx.onStep("Membuka app untuk login")
        // Right after an install the package can be "installed" while the launcher entry is
        // still being registered (seen on the A71): give it a moment and try twice.
        delay(DailyRunTimings.APP_SETTLE)
        var inFront = false
        repeat(2) { attempt ->
            if (inFront) return@repeat
            if (!ctx.launcher.launchApp(pkg)) { if (attempt == 1) return manual("App tidak bisa dibuka untuk login") else return@repeat }
            inFront = ctx.screen.awaitPackage(pkg, DailyRunTimings.APP_LAUNCH)
        }
        if (!inFront) return manual("App tidak muncul di depan (sekarang: ${ctx.screen.currentPackage() ?: "?"})")
        delay(DailyRunTimings.APP_SETTLE)

        var usernameTyped = false
        var entryClicked = false
        repeat(ROUNDS) { round ->
            var current = ctx.screen.currentPackage()
            if (current == PERMISSION_CONTROLLER || current == PACKAGE_INSTALLER) {
                // Runtime-permission prompt at first launch: dismiss, never grant on the app's behalf.
                ctx.screen.pressBack(); delay(DailyRunTimings.AFTER_CLICK)
                current = ctx.screen.currentPackage()
            }
            // Never read or type into anything but the app itself (SPEC §8).
            if (current != pkg) return manual("App tidak lagi di depan (sekarang: ${current ?: "?"})")
            val screen = ctx.screen.snapshot()
            if (screen.packageName != pkg) return manual("App tidak lagi di depan")
            when (val kind = LoginFormHeuristics.classify(screen.nodes)) {
                is LoginScreen.Form -> {
                    ctx.onStep("Mengisi form login")
                    val f = kind.form
                    if (!ctx.screen.setText(screen, f.username, task.credentialUsername)) return manual("Field username tidak bisa diisi")
                    delay(400)
                    if (!ctx.screen.setText(screen, f.password, task.credentialPassword)) return manual("Field password tidak bisa diisi")
                    delay(400)
                    val submit = f.submit ?: return manual("Tombol login tidak ditemukan (data sudah terisi)")
                    clickAfterTyping(ctx, submit)
                    ctx.onStep("Menunggu login")
                    val gone = ctx.screen.await(DailyRunTimings.LOGIN_SUBMIT, ScreenActions.app(pkg)) { s ->
                        if (s.nodes.none { it.isVisible && it.isPassword }) true else null
                    } ?: false
                    return if (gone) StepResult.Done(LoginState.DONE)
                    else StepResult.NeedsManual("login", "Login dikirim tapi form masih tampil (cek kredensial)", LoginState.FAILED)
                }
                is LoginScreen.UsernameOnly -> {
                    if (usernameTyped) return manual("Halaman username muncul lagi setelah Lanjut (cek nomor/email)")
                    ctx.onStep("Mengisi username, lanjut")
                    if (!ctx.screen.setText(screen, kind.username, task.credentialUsername)) return manual("Field username tidak bisa diisi")
                    usernameTyped = true
                    clickAfterTyping(ctx, kind.next)
                    delay(DailyRunTimings.APP_SETTLE)
                }
                is LoginScreen.PasswordOnly -> {
                    ctx.onStep("Mengisi kata sandi")
                    if (!ctx.screen.setText(screen, kind.password, task.credentialPassword)) return manual("Field password tidak bisa diisi")
                    delay(400)
                    val submit = kind.submit ?: return manual("Tombol login tidak ditemukan (data sudah terisi)")
                    clickAfterTyping(ctx, submit)
                    ctx.onStep("Menunggu login")
                    val gone = ctx.screen.await(DailyRunTimings.LOGIN_SUBMIT, ScreenActions.app(pkg)) { s ->
                        if (s.nodes.none { it.isVisible && it.isPassword }) true else null
                    } ?: false
                    return if (gone) StepResult.Done(LoginState.DONE)
                    else StepResult.NeedsManual("login", "Login dikirim tapi form masih tampil (cek kredensial)", LoginState.FAILED)
                }
                is LoginScreen.Entry -> {
                    if (entryClicked) return manual("Tombol Masuk sudah ditekan tapi form tidak muncul")
                    entryClicked = true
                    ctx.onStep("Membuka halaman login")
                    ctx.screen.click(screen, kind.button)
                    delay(DailyRunTimings.APP_SETTLE)
                }
                LoginScreen.GoogleOnly -> return manual("App hanya menyediakan login Google")
                LoginScreen.Unknown -> {
                    // Diagnostics only: counts and button labels, never field contents.
                    val edits = screen.nodes.filter { it.isEditField }
                    Log.d(TAG, "round $round: no login form on screen for $pkg — nodes=${screen.nodes.size} " +
                        "edits=${edits.size} [${edits.joinToString { "vis=${it.isVisible} en=${it.isEnabled} pw=${it.isPassword} cls=${it.className?.substringAfterLast('.')}" }}] " +
                        "buttons=${screen.nodes.filter { it.isClickable && it.label.isNotEmpty() }.joinToString { "'${it.label.take(30)}'" }}")
                    delay(DailyRunTimings.APP_SETTLE)
                }
            }
        }
        return manual("Form login tidak dikenali")
    }

    private fun manual(reason: String) = StepResult.NeedsManual("login", reason, LoginState.NEEDS_MANUAL)

    /** After typing, the button we saw (possibly disabled) is looked up again on a fresh screen and tapped. */
    private suspend fun clickAfterTyping(ctx: StepContext, seen: com.appautomation.domain.daily.NodeSnapshot) {
        delay(600)
        val fresh = ctx.screen.snapshot()
        val again = fresh.nodes.firstOrNull { it.label == seen.label && it.isVisible && it.isClickable }
            ?: fresh.nodes.firstOrNull { it.bounds == seen.bounds && it.isClickable }
            ?: seen
        ctx.screen.click(fresh, again)
    }
}
