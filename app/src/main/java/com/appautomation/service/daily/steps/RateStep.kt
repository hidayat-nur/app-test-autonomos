package com.appautomation.service.daily.steps

import com.appautomation.service.AutomationAccessibilityService
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult
import kotlinx.coroutines.delay

private const val PLAY_STORE = "com.android.vending"

/** RATE_APP: reuse the proven Play Store rating flow with a fresh review text per app. */
class RateStep(
    private val stars: Int,
    private val nextReview: () -> String
) : PipelineStep {
    override suspend fun run(ctx: StepContext): StepResult {
        val pkg = ctx.task.packageName
        // Play only lets installed apps be rated: install first instead of skipping the task (audit R4).
        if (!ctx.isInstalled(pkg)) {
            ctx.onStep("Memasang dulu agar bisa diberi rating")
            ensureInstalled(ctx)?.let { r -> return if (r is StepResult.Failed) r.copy(step = "rating", reason = "Belum terpasang dan gagal dipasang: ${r.reason}") else r }
        }
        val service = AutomationAccessibilityService.getInstance()
            ?: return StepResult.Failed("rating", "Accessibility service tidak aktif")
        ctx.onStep("Membuka Play Store")
        if (!ctx.launcher.openInPlayStore(pkg)) return StepResult.Failed("rating", "Play Store tidak bisa dibuka")
        // Every swipe and tap below acts on the active window: only start once Play Store is really in front.
        if (!ctx.screen.awaitPackage(PLAY_STORE, DailyRunTimings.PAGE_LOAD)) {
            return StepResult.Failed("rating", "Play Store tidak muncul di depan (sekarang: ${ctx.screen.currentPackage() ?: "?"})")
        }
        delay(DailyRunTimings.RATING_PAGE_LOAD)
        if (ctx.screen.currentPackage() != PLAY_STORE) return StepResult.Failed("rating", "Play Store tertutup sebelum rating")
        ctx.onStep("Memberi $stars bintang + ulasan")
        val ok = service.performRatingOnCurrentScreen(stars, nextReview())
        ctx.screen.pressBack()
        return if (ok) StepResult.Done() else StepResult.Failed("rating", "Kontrol rating tidak ditemukan atau Post gagal")
    }
}
