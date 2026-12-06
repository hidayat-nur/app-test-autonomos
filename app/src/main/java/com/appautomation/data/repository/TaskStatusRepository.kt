package com.appautomation.data.repository

import com.appautomation.data.local.TaskRunStatusDao
import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskRunStatus
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.RunStatus
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Persisted per-task status on this phone. Thin, intention-revealing wrapper over the DAO. */
@Singleton
class TaskStatusRepository @Inject constructor(
    private val dao: TaskRunStatusDao
) {
    fun observeByDate(date: String): Flow<List<TaskRunStatus>> = dao.observeByDate(date)
    suspend fun getByDate(date: String): List<TaskRunStatus> = dao.getByDate(date)
    fun observeSince(fromDate: String): Flow<List<TaskRunStatus>> = dao.observeSince(fromDate)
    suspend fun get(taskId: String): TaskRunStatus? = dao.get(taskId)

    suspend fun markRunning(task: DailyTask, step: String) = write(task) {
        it.copy(status = RunStatus.RUNNING, step = step, errorMessage = null, attempts = it.attempts + 1, failPermanent = false)
    }

    /** [note]: kept in errorMessage so a done card can still say e.g. "butuh akun". */
    suspend fun markDone(task: DailyTask, loginState: LoginState? = null, generatedCredentials: String? = null, note: String? = null) = write(task) {
        it.copy(
            status = RunStatus.DONE, step = null, errorMessage = note, loginState = loginState ?: it.loginState,
            generatedCredentials = generatedCredentials ?: it.generatedCredentials
        )
    }

    /** Login the register agent created for [packageName] on any earlier day. */
    suspend fun latestGeneratedCredentials(packageName: String): String? = dao.latestGeneratedCredentials(packageName)

    suspend fun markFailed(task: DailyTask, step: String, error: String, permanent: Boolean = false) = write(task) {
        it.copy(status = RunStatus.FAILED, step = step, errorMessage = error, failPermanent = permanent)
    }

    suspend fun markNeedsManual(task: DailyTask, step: String, reason: String, loginState: LoginState? = null) = write(task) {
        it.copy(status = RunStatus.NEEDS_MANUAL, step = step, errorMessage = reason, loginState = loginState ?: it.loginState)
    }

    suspend fun markSkipped(task: DailyTask) = write(task) {
        it.copy(status = RunStatus.SKIPPED, step = null, errorMessage = null)
    }

    /** Back to PENDING (e.g. Stop pressed mid-task, or "Coba lagi"). Keeps the attempt count. */
    suspend fun reset(task: DailyTask) = write(task) {
        it.copy(status = RunStatus.PENDING, step = null, errorMessage = null, failPermanent = false)
    }

    suspend fun pruneBefore(date: String) = dao.deleteBefore(date)

    /** After a crash/kill: nothing is running, so no row may say RUNNING. */
    suspend fun resetStaleRunning(): Int = dao.resetRunning()

    private suspend fun write(task: DailyTask, mutate: (TaskRunStatus) -> TaskRunStatus) {
        val base = dao.get(task.id) ?: TaskRunStatus(
            taskId = task.id,
            date = task.date,
            taskType = task.taskType.name,
            packageName = task.packageName,
            appName = task.appName,
            status = RunStatus.PENDING,
            updatedAt = 0L
        )
        dao.upsert(mutate(base).copy(
            date = task.date,
            packageName = task.packageName,
            appName = task.appName,
            updatedAt = System.currentTimeMillis()
        ))
    }
}
