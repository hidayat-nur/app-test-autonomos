package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask

/**
 * The one extra pass at the end of a run: tasks that FAILED (often a slow page or a pop-up) get a
 * second chance, and tasks added in the admin web while the run was going are picked up. "Perlu
 * manual" is left for the operator — the AI already tried those.
 */
object RunSweep {

    fun items(tasks: List<DailyTask>, effective: Map<String, TaskProgress>, toggles: StageToggles, onlyTaskIds: Set<String>?): List<PlannedItem> =
        DailyRunPlanner.plan(tasks, effective, toggles, retryFailed = true)
            .filter { onlyTaskIds == null || it.task.id in onlyTaskIds }
            .filter { (effective[it.task.id]?.status ?: RunStatus.PENDING) != RunStatus.NEEDS_MANUAL }

    /** Progress over distinct tasks: a task that ran twice (main pass + sweep) counts once, by its latest result. */
    fun progress(items: List<PlannedItem>, results: Map<String, RunStatus>): RunProgress =
        RunProgress.of(items.map { it.task.id }.distinct().map { results[it] ?: RunStatus.PENDING })
}
