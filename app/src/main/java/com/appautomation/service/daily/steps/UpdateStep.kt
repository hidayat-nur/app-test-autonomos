package com.appautomation.service.daily.steps

import com.appautomation.domain.daily.ButtonText
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.ScreenActions
import kotlinx.coroutines.delay
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult

/** UPDATE_APP: tap Update on the Play Store page; "Open" alone means already up to date. */
class UpdateStep : PipelineStep {
    override suspend fun run(ctx: StepContext): StepResult {
        val pkg = ctx.task.packageName
        // Not on the phone yet: a fresh install from Play is the latest version, which is what "update" wants (audit R4).
        if (!ctx.isInstalled(pkg)) {
            ctx.onStep("Belum terpasang, memasang versi terbaru")
            return ensureInstalled(ctx) ?: StepResult.Done()
        }
        ctx.onStep("Membuka Play Store")
        if (!ctx.launcher.openInPlayStore(pkg)) return StepResult.Failed("update", "Play Store tidak bisa dibuka")

        val found = ctx.screen.await(DailyRunTimings.PAGE_LOAD, ScreenActions.PLAY_STORE) { s ->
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
                if (!ctx.screen.clickFirst(ButtonText.UPDATE, DailyRunTimings.BUTTON_APPEAR, ScreenActions.PLAY_STORE)) {
                    return StepResult.Failed("update", "Tombol Update tidak bisa ditekan")
                }
                ctx.onStep("Menunggu update selesai")
                // Poll the Play page slowly: a full tree walk every 300 ms for minutes is wasteful.
                var done = false
                val deadline = System.currentTimeMillis() + DailyRunTimings.UPDATE_COMPLETE
                while (!done && System.currentTimeMillis() < deadline) {
                    done = ctx.screen.await(2_000L, ScreenActions.PLAY_STORE) { s ->
                        val updateGone = ButtonText.findClickable(s.nodes, ButtonText.UPDATE) == null
                        if (updateGone && ButtonText.findClickable(s.nodes, ButtonText.OPEN) != null) true else null
                    } ?: false
                    if (!done) delay(3_000L)
                }
                if (done) StepResult.Done() else StepResult.Failed("update", "Update tidak selesai dalam ${DailyRunTimings.UPDATE_COMPLETE / 60_000} menit")
            }
            else -> StepResult.Failed("update", "Halaman Play Store tidak terbaca")
        }
    }
}
