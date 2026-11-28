package com.appautomation.service.daily.steps

import android.util.Log
import com.appautomation.domain.daily.ButtonText
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.ScreenActions
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult

/** DELETE_APP: system uninstall dialog, confirmed by tapping its OK/Uninstall button. */
class UninstallStep : PipelineStep {
    override suspend fun run(ctx: StepContext): StepResult {
        val pkg = ctx.task.packageName
        if (!ctx.isInstalled(pkg)) return StepResult.Done()

        ctx.onStep("Membuka dialog hapus")
        if (!ctx.launcher.requestUninstallApp(pkg)) {
            return StepResult.Failed("hapus", "Dialog hapus tidak bisa dibuka")
        }
        ctx.onStep("Mengonfirmasi hapus")
        val confirmed = ctx.screen.clickFirst(ButtonText.UNINSTALL_CONFIRM, DailyRunTimings.DIALOG_CONFIRM, ScreenActions.PACKAGE_INSTALLER)
        if (!confirmed) {
            Log.w("UninstallStep", "confirm button not found for $pkg")
            return StepResult.Failed("hapus", "Tombol konfirmasi hapus tidak ditemukan")
        }
        ctx.onStep("Menunggu app terhapus")
        val gone = ctx.screen.awaitUntil(DailyRunTimings.UNINSTALL_GONE) { !ctx.isInstalled(pkg) }
        return if (gone) StepResult.Done() else StepResult.Failed("hapus", "App masih terpasang setelah konfirmasi")
    }
}
