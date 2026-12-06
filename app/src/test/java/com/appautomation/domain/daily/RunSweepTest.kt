package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Test

class RunSweepTest {

    private fun task(id: String, type: TaskType = TaskType.RATE_APP) = DailyTask(id = id, packageName = "p.$id", taskType = type, appName = id)
    private fun p(s: RunStatus) = TaskProgress(s)

    @Test fun `sweep retries failed, picks up new tasks, leaves manual and done alone`() {
        val tasks = listOf(task("done"), task("failed"), task("manual"), task("new"), task("notes", TaskType.NOTES))
        val effective = mapOf("done" to p(RunStatus.DONE), "failed" to p(RunStatus.FAILED), "manual" to p(RunStatus.NEEDS_MANUAL))
        val sweep = RunSweep.items(tasks, effective, StageToggles(), onlyTaskIds = null)
        assertEquals(listOf("failed", "new"), sweep.map { it.task.id }.sorted())
    }

    @Test fun `sweep never retries a permanent failure`() {
        val tasks = listOf(task("gone"), task("flaky"))
        val effective = mapOf("gone" to TaskProgress(RunStatus.FAILED, permanent = true), "flaky" to p(RunStatus.FAILED))
        assertEquals(listOf("flaky"), RunSweep.items(tasks, effective, StageToggles(), onlyTaskIds = null).map { it.task.id })
    }

    @Test fun `sweep respects stage toggles and a single-task retry`() {
        val tasks = listOf(task("a"), task("b"), task("c", TaskType.UPDATE_APP))
        val effective = mapOf("a" to p(RunStatus.FAILED), "b" to p(RunStatus.FAILED), "c" to p(RunStatus.FAILED))
        assertEquals(listOf("a"), RunSweep.items(tasks, effective, StageToggles(), onlyTaskIds = setOf("a")).map { it.task.id })
        assertEquals(listOf("a", "b"), RunSweep.items(tasks, effective, StageToggles(update = false), onlyTaskIds = null).map { it.task.id })
    }

    @Test fun `progress counts each task once even if it ran twice`() {
        val a = PlannedItem(task("a"), Stage.RATE)
        val b = PlannedItem(task("b"), Stage.RATE)
        val prog = RunSweep.progress(listOf(a, b, a), mapOf("a" to RunStatus.DONE, "b" to RunStatus.FAILED))
        assertEquals(2, prog.done + prog.failed + prog.manual + prog.remaining)
        assertEquals(1, prog.done)
    }
}
