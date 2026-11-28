package com.appautomation.service.daily.steps

import com.appautomation.domain.daily.ButtonText
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult

/** UPDATE_APP: tap Update on the Play Store page; "Open" alone means already up to date. */
class UpdateStep : PipelineStep {
    override suspend fun run(ctx: StepContext): StepResult {
        val pkg = ctx.task.packageName
        if (!ctx.isInstalled(pkg)) return StepResult.Failed("update", "App belum terpasang, tidak bisa di-update")
        ctx.onStep("Membuka Play Store")
        if (!ctx.launcher.openInPlayStore(pkg)) return StepResult.Failed("update", "Play Store tidak bisa dibuka")

        val found = ctx.screen.await(DailyRunTimings.PAGE_LOAD) { s ->
            when {
                ButtonText.findClickable(s.nodes, ButtonText.UPDATE) != null -> "update"
                ButtonText.findClickable(s.nodes, ButtonText.OPEN) != null -> "open"
                ButtonText.findClickable(s.nodes, ButtonText.INSTALL) != null -> "install"
                else -> null
            }
        }
        return when (found) {
            "open" -> StepResult.Done()
            "install" -> StepResult.Failed("update", "Play Store menawarkan Install, bukan Update (akun beda?)")
            "update" -> {
                ctx.onStep("Menekan Update")
                if (!ctx.screen.clickFirst(ButtonText.UPDATE, DailyRunTimings.AFTER_CLICK * 3)) {
                    return StepResult.Failed("update", "Tombol Update tidak bisa ditekan")
                }
                ctx.onStep("Menunggu update selesai")
                val done = ctx.screen.await(DailyRunTimings.UPDATE_COMPLETE) { s ->
                    val updateGone = ButtonText.findClickable(s.nodes, ButtonText.UPDATE) == null
                    if (updateGone && ButtonText.findClickable(s.nodes, ButtonText.OPEN) != null) true else null
                } ?: false
                if (done) StepResult.Done() else StepResult.Failed("update", "Update tidak selesai dalam ${DailyRunTimings.UPDATE_COMPLETE / 60_000} menit")
            }
            else -> StepResult.Failed("update", "Halaman Play Store tidak terbaca")
        }
    }
}
