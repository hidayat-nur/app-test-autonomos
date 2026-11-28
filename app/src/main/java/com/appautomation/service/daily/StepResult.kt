package com.appautomation.service.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.domain.daily.LoginState

/** Outcome of one pipeline step. Reasons are operator-facing Indonesian sentences. */
sealed class StepResult {
    data class Done(val loginState: LoginState? = null) : StepResult()
    data class Failed(val step: String, val reason: String) : StepResult()
    data class NeedsManual(val step: String, val reason: String, val loginState: LoginState? = null) : StepResult()
}

/** What every step gets to work with. */
class StepContext(
    val task: DailyTask,
    val screen: ScreenActions,
    val launcher: com.appautomation.service.AppLauncher,
    val isInstalled: (String) -> Boolean,
    val openUrlInChrome: (String) -> Boolean,
    /** Called when the step moves to a new sub-step, for the progress UI/notification. */
    val onStep: (String) -> Unit
)

interface PipelineStep {
    suspend fun run(ctx: StepContext): StepResult
}
