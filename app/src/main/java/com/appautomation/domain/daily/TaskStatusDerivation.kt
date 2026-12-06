package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType

/**
 * Effective status = stored pipeline status corrected by what the phone physically shows
 * (SPEC §F4), so work done by hand still counts and a stale DONE is not trusted.
 */
object TaskStatusDerivation {

    fun derive(task: DailyTask, stored: TaskProgress?, installed: Boolean): TaskProgress {
        val s = stored ?: TaskProgress(RunStatus.PENDING)
        if (s.status == RunStatus.RUNNING) return s          // the pipeline owns it right now
        return when (task.taskType) {
            TaskType.DELETE_APP ->
                if (!installed) TaskProgress(RunStatus.DONE, s.loginState)
                else if (s.status == RunStatus.DONE) TaskProgress(RunStatus.PENDING)   // reinstalled? redo
                else s
            TaskType.TEST_APP -> when {
                !installed -> if (s.status == RunStatus.DONE) TaskProgress(RunStatus.PENDING) else s
                // Crashed on open / AI unreachable after the install: retry it, never "Selesai" (review Fase 1).
                s.status == RunStatus.FAILED && s.afterInstall -> s
                // No login to check: installed is enough, unless the AI sign-up got stuck (that stays visible).
                !task.hasCredentials -> if (s.status == RunStatus.NEEDS_MANUAL) s else TaskProgress(RunStatus.DONE, s.loginState)
                s.loginState == LoginState.DONE -> TaskProgress(RunStatus.DONE, LoginState.DONE)
                s.status == RunStatus.FAILED -> TaskProgress(RunStatus.NEEDS_MANUAL, s.loginState)
                else -> TaskProgress(RunStatus.NEEDS_MANUAL, s.loginState)   // installed, login unverified
            }
            TaskType.UPDATE_APP, TaskType.RATE_APP -> s
            TaskType.NOTES -> TaskProgress(RunStatus.DONE)
        }
    }

    fun deriveAll(tasks: List<DailyTask>, stored: Map<String, TaskProgress>, installed: Set<String>): Map<String, TaskProgress> =
        tasks.associate { it.id to derive(it, stored[it.id], it.packageName in installed) }
}
