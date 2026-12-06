package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskStatusDerivationTest {

    private fun task(type: TaskType, cred: String = "") =
        DailyTask(id = "t", date = "2026-11-28", appName = "A", packageName = "com.a", taskType = type, credentials = cred)

    private fun derive(type: TaskType, stored: TaskProgress?, installed: Boolean, cred: String = "") =
        TaskStatusDerivation.derive(task(type, cred), stored, installed)

    @Test
    fun `delete is done once the package is gone, pending again if it reappears`() {
        assertEquals(RunStatus.DONE, derive(TaskType.DELETE_APP, null, installed = false).status)
        assertEquals(RunStatus.PENDING, derive(TaskType.DELETE_APP, TaskProgress(RunStatus.DONE), installed = true).status)
        assertEquals(RunStatus.FAILED, derive(TaskType.DELETE_APP, TaskProgress(RunStatus.FAILED), installed = true).status)
    }

    @Test
    fun `test app without credentials is done when installed`() {
        assertEquals(RunStatus.DONE, derive(TaskType.TEST_APP, null, installed = true).status)
        assertEquals(RunStatus.PENDING, derive(TaskType.TEST_APP, null, installed = false).status)
    }

    @Test
    fun `a permanent failure survives derivation while the app is not installed`() {
        val gone = TaskProgress(RunStatus.FAILED, permanent = true)
        assertEquals(gone, derive(TaskType.TEST_APP, gone, installed = false))
        assertEquals(gone, derive(TaskType.UPDATE_APP, gone, installed = false))
    }

    @Test
    fun `test app that needs an account without google stays done and keeps the mark`() {
        assertEquals(TaskProgress(RunStatus.DONE, LoginState.NEEDS_ACCOUNT),
            derive(TaskType.TEST_APP, TaskProgress(RunStatus.DONE, LoginState.NEEDS_ACCOUNT), installed = true))
    }

    @Test
    fun `test app with credentials needs manual until login verified`() {
        assertEquals(TaskProgress(RunStatus.NEEDS_MANUAL, LoginState.NONE), derive(TaskType.TEST_APP, null, true, cred = "u:p"))
        assertEquals(TaskProgress(RunStatus.DONE, LoginState.DONE),
            derive(TaskType.TEST_APP, TaskProgress(RunStatus.DONE, LoginState.DONE), true, cred = "u:p"))
        assertEquals(RunStatus.NEEDS_MANUAL,
            derive(TaskType.TEST_APP, TaskProgress(RunStatus.FAILED, LoginState.FAILED), true, cred = "u:p").status)
    }

    @Test
    fun `running is never overridden by physical state`() {
        assertEquals(RunStatus.RUNNING, derive(TaskType.DELETE_APP, TaskProgress(RunStatus.RUNNING), installed = false).status)
    }

    @Test
    fun `rate and update trust the stored status`() {
        assertEquals(RunStatus.PENDING, derive(TaskType.RATE_APP, null, true).status)
        assertEquals(RunStatus.DONE, derive(TaskType.UPDATE_APP, TaskProgress(RunStatus.DONE), true).status)
    }

    @Test
    fun `progress counts`() {
        val p = RunProgress.of(listOf(RunStatus.DONE, RunStatus.FAILED, RunStatus.PENDING, RunStatus.NEEDS_MANUAL))
        assertEquals(3, p.finished)
        assertEquals(1, p.remaining)
        assertEquals(75, p.percent)
        assertEquals(0f, RunProgress.of(emptyList()).fraction)
    }

    // A71 29 Nov (Keliling): the AI sign-up got stuck, yet the card read "Selesai" once installed.
    @Test fun `install without login stays needs-manual when the sign-up got stuck`() {
        assertEquals(RunStatus.NEEDS_MANUAL, derive(TaskType.TEST_APP, TaskProgress(RunStatus.NEEDS_MANUAL), true).status)
        assertEquals(RunStatus.DONE, derive(TaskType.TEST_APP, null, true).status)
        assertEquals(RunStatus.DONE, derive(TaskType.TEST_APP, TaskProgress(RunStatus.FAILED), true).status)   // installed by hand
    }

    // Review Fase 1: a failure AFTER the install (app crashed on open, AI unreachable) must stay a retryable FAILED.
    @Test fun `a failure after the install stays failed, with or without credentials`() {
        val afterInstall = TaskProgress(RunStatus.FAILED, afterInstall = true)
        assertEquals(afterInstall, derive(TaskType.TEST_APP, afterInstall, installed = true))
        assertEquals(afterInstall, derive(TaskType.TEST_APP, afterInstall, installed = true, cred = "u:p"))
    }
}
