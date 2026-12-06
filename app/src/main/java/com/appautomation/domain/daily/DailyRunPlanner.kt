package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType

/** Pipeline stages in execution order (SPEC D1): free space first, fragile Play UI last. */
enum class Stage { UNINSTALL, INSTALL, UPDATE, RATE }

/** Which stages the operator switched on in the start sheet. */
data class StageToggles(
    val uninstall: Boolean = true,
    val install: Boolean = true,
    val update: Boolean = true,
    val rate: Boolean = true
) {
    fun isOn(stage: Stage) = when (stage) {
        Stage.UNINSTALL -> uninstall
        Stage.INSTALL -> install
        Stage.UPDATE -> update
        Stage.RATE -> rate
    }
}

/** [installOnly]: "Pasang semua" from the Test tab — install from Play, no login/register. */
data class PlannedItem(val task: DailyTask, val stage: Stage, val installOnly: Boolean = false)

/**
 * Per-stage counts for the start sheet ("Hapus 3 · Install 5 (2 login) · …").
 * [pending] = never finished (PENDING/RUNNING); [retry] = FAILED/NEEDS_MANUAL, run again on request.
 */
data class StageSummary(val stage: Stage, val total: Int, val pending: Int, val retry: Int, val withLogin: Int) {
    val runnable: Int get() = pending + retry
}

object DailyRunPlanner {

    fun stageOf(type: TaskType): Stage? = when (type) {
        TaskType.DELETE_APP -> Stage.UNINSTALL
        TaskType.TEST_APP -> Stage.INSTALL
        TaskType.UPDATE_APP -> Stage.UPDATE
        TaskType.RATE_APP -> Stage.RATE
        TaskType.NOTES -> null
    }

    /**
     * Build the ordered queue for a run. Uses the *effective* status (see [TaskStatusDerivation])
     * so work done by hand is not redone. FAILED / NEEDS_MANUAL items are retried when
     * [retryFailed] is true (default: "Lanjutkan" and "Coba lagi" both retry).
     */
    fun plan(
        tasks: List<DailyTask>,
        effective: Map<String, TaskProgress>,
        toggles: StageToggles = StageToggles(),
        retryFailed: Boolean = true,
        /** Only when the operator retries that one task: a permanent failure is skipped otherwise. */
        includePermanent: Boolean = false
    ): List<PlannedItem> {
        return tasks
            .mapNotNull { t -> stageOf(t.taskType)?.let { PlannedItem(t, it) } }
            .filter { toggles.isOn(it.stage) }
            .filter { item -> includePermanent || effective[item.task.id]?.permanent != true }
            .filter { item ->
                when (effective[item.task.id]?.status ?: RunStatus.PENDING) {
                    RunStatus.DONE -> false
                    RunStatus.FAILED, RunStatus.NEEDS_MANUAL -> retryFailed
                    // SKIPPED means "left out of an earlier run", never "done": it stays runnable.
                    RunStatus.PENDING, RunStatus.RUNNING, RunStatus.SKIPPED -> true
                }
            }
            .sortedWith(compareBy({ it.stage.ordinal }, { it.task.createdAt }))
    }

    fun summarize(tasks: List<DailyTask>, effective: Map<String, TaskProgress>): List<StageSummary> =
        Stage.values().map { stage ->
            val inStage = tasks.filter { stageOf(it.taskType) == stage }
            val progress = inStage.map { effective[it.id] ?: TaskProgress(RunStatus.PENDING) }
            val statuses = progress.map { it.status }
            StageSummary(
                stage = stage,
                total = inStage.size,
                pending = statuses.count { it == RunStatus.PENDING || it == RunStatus.RUNNING || it == RunStatus.SKIPPED },
                // A permanent failure is not retried by "Coba lagi semua", so it is not counted here either.
                retry = progress.count { (it.status == RunStatus.FAILED && !it.permanent) || it.status == RunStatus.NEEDS_MANUAL },
                withLogin = inStage.count { it.hasCredentials }
            )
        }.filter { it.total > 0 }
}
