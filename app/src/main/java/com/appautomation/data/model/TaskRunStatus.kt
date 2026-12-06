package com.appautomation.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.TaskProgress

/**
 * Room entity: what happened to one daily task on THIS phone. One row per task id.
 * Written before and after every pipeline step so a crash never loses the trail.
 */
@Entity(tableName = "task_run_status", indices = [Index("date")])
data class TaskRunStatus(
    @PrimaryKey val taskId: String,
    val date: String,              // yyyy-MM-dd, mirrors DailyTask.date
    val taskType: String,          // TaskType.name
    val packageName: String,
    val appName: String,
    val status: RunStatus,
    val loginState: LoginState = LoginState.NONE,
    val step: String? = null,      // last step label, e.g. "install:wait"
    val errorMessage: String? = null,
    val attempts: Int = 0,
    val updatedAt: Long,
    /** "user:pass" created by the register agent (fase 2); shown under "Lihat login", reused next day. */
    val generatedCredentials: String? = null,
    /** FAILED that will not change today (Fase 1): skipped by MULAI and the sweep. */
    @ColumnInfo(defaultValue = "0") val failPermanent: Boolean = false
) {
    fun toProgress() = TaskProgress(
        status, loginState,
        permanent = status == RunStatus.FAILED && failPermanent,
        afterInstall = status == RunStatus.FAILED && step in TaskProgress.AFTER_INSTALL_STEPS
    )

    /** Never print a credential (data-class toString would). */
    override fun toString(): String =
        "TaskRunStatus(taskId=$taskId, date=$date, status=$status, loginState=$loginState, step=$step, " +
            "generatedCredentials=${if (generatedCredentials.isNullOrBlank()) "" else "***"})"
}
