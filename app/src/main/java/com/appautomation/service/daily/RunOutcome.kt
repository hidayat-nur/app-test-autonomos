package com.appautomation.service.daily

import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.TaskProgress

/** What the run does with a step's result (spec Fase 1 §2.2): record it on the task, or pause the whole run. */
sealed class RunOutcome {
    data class Record(val progress: TaskProgress, val reason: String?) : RunOutcome()
    /** The task goes back to PENDING; "Lanjutkan" starts again from it. */
    data class Pause(val reason: String) : RunOutcome()

    companion object {
        fun of(result: StepResult): RunOutcome = when (result) {
            is StepResult.Done -> Record(TaskProgress(RunStatus.DONE, result.loginState ?: LoginState.NONE), result.note)
            is StepResult.Failed -> Record(
                TaskProgress(RunStatus.FAILED, permanent = result.permanent, afterInstall = result.step in TaskProgress.AFTER_INSTALL_STEPS),
                result.reason
            )
            is StepResult.NeedsManual -> Record(TaskProgress(RunStatus.NEEDS_MANUAL, result.loginState ?: LoginState.NONE), result.reason)
            is StepResult.Blocked -> Pause(result.reason)
        }
    }
}
