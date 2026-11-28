package com.appautomation.service.daily.steps

import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.StepContext
import kotlinx.coroutines.delay

/**
 * Open the task's app and wait until it is in front. Returns null when it is, else an
 * operator-facing reason. Right after an install the package can be "installed" while the launcher
 * entry is still being registered (seen on the A71): give it a moment and try twice.
 */
internal suspend fun bringAppToFront(ctx: StepContext): String? {
    val pkg = ctx.task.packageName
    delay(DailyRunTimings.APP_SETTLE)
    var inFront = false
    for (attempt in 0..1) {
        if (!ctx.launcher.launchApp(pkg)) { if (attempt == 1) return "App tidak bisa dibuka" else continue }
        inFront = ctx.screen.awaitPackage(pkg, DailyRunTimings.APP_LAUNCH)
        if (inFront) break
    }
    if (!inFront) return "App tidak muncul di depan (sekarang: ${ctx.screen.currentPackage() ?: "?"})"
    delay(DailyRunTimings.APP_SETTLE)
    return null
}
