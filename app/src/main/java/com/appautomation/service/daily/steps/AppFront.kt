package com.appautomation.service.daily.steps

import com.appautomation.domain.agent.AgentFailureKind
import com.appautomation.domain.daily.LoginState
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult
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

/**
 * A screen-agent failure as a step result (spec Fase 1 §2.2): unreachable AI is a retryable failure
 * (the sweep tries again); a used-up quota or a model that gave up is left to the operator.
 */
internal fun agentFailure(step: String, kind: AgentFailureKind, reason: String): StepResult = when (kind) {
    AgentFailureKind.NETWORK -> StepResult.Failed(step, reason)
    AgentFailureKind.QUOTA, AgentFailureKind.GAVE_UP -> StepResult.NeedsManual(step, reason, LoginState.NEEDS_MANUAL)
}
