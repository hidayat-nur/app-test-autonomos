package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyRunPlannerTest {

    private fun task(id: String, type: TaskType, created: Long = 0L, cred: String = "") =
        DailyTask(id = id, date = "2026-11-28", appName = id, packageName = "com.$id", taskType = type, createdAt = created, credentials = cred)

    private val tasks = listOf(
        task("rate1", TaskType.RATE_APP, 1),
        task("test2", TaskType.TEST_APP, 2, cred = "u:p"),
        task("del3", TaskType.DELETE_APP, 3),
        task("test1", TaskType.TEST_APP, 1),
        task("note", TaskType.NOTES, 0),
        task("upd", TaskType.UPDATE_APP, 5)
    )

    @Test
    fun `orders by stage then creation, skips notes`() {
        val ids = DailyRunPlanner.plan(tasks, emptyMap()).map { it.task.id }
        assertEquals(listOf("del3", "test1", "test2", "upd", "rate1"), ids)
    }

    @Test
    fun `skips done, keeps skipped runnable, retries failed and manual by default`() {
        val eff = mapOf(
            "del3" to TaskProgress(RunStatus.DONE),
            "test1" to TaskProgress(RunStatus.FAILED),
            "test2" to TaskProgress(RunStatus.NEEDS_MANUAL),
            "upd" to TaskProgress(RunStatus.SKIPPED)
        )
        assertEquals(listOf("test1", "test2", "upd", "rate1"), DailyRunPlanner.plan(tasks, eff).map { it.task.id })
        assertEquals(listOf("upd", "rate1"), DailyRunPlanner.plan(tasks, eff, retryFailed = false).map { it.task.id })
    }

    @Test
    fun `toggles drop whole stages`() {
        val plan = DailyRunPlanner.plan(tasks, emptyMap(), StageToggles(uninstall = false, rate = false))
        assertEquals(listOf(Stage.INSTALL, Stage.INSTALL, Stage.UPDATE), plan.map { it.stage })
    }

    @Test
    fun `summary counts pending and logins per stage`() {
        val eff = mapOf("test1" to TaskProgress(RunStatus.DONE), "del3" to TaskProgress(RunStatus.FAILED))
        val s = DailyRunPlanner.summarize(tasks, eff).associateBy { it.stage }
        assertEquals(StageSummary(Stage.INSTALL, total = 2, pending = 1, retry = 0, withLogin = 1), s[Stage.INSTALL])
        assertEquals(StageSummary(Stage.UNINSTALL, total = 1, pending = 0, retry = 1, withLogin = 0), s[Stage.UNINSTALL])
        assertEquals(1, s[Stage.UNINSTALL]!!.runnable)
    }

    @Test
    fun `a permanent failure is not planned again unless the operator asks for that task`() {
        val t = listOf(task("gone", TaskType.TEST_APP), task("flaky", TaskType.TEST_APP))
        val eff = mapOf("gone" to TaskProgress(RunStatus.FAILED, permanent = true), "flaky" to TaskProgress(RunStatus.FAILED))
        assertEquals(listOf("flaky"), DailyRunPlanner.plan(t, eff).map { it.task.id })
        assertEquals(listOf("gone", "flaky"), DailyRunPlanner.plan(t, eff, includePermanent = true).map { it.task.id })
    }

    @Test
    fun `summary does not count a permanent failure as something to retry`() {
        val t = listOf(task("gone", TaskType.TEST_APP), task("flaky", TaskType.TEST_APP))
        val eff = mapOf("gone" to TaskProgress(RunStatus.FAILED, permanent = true), "flaky" to TaskProgress(RunStatus.FAILED))
        assertEquals(1, DailyRunPlanner.summarize(t, eff).first { it.stage == Stage.INSTALL }.retry)
    }
}
