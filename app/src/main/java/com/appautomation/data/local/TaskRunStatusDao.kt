package com.appautomation.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import com.appautomation.data.model.TaskRunStatus
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.RunStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskRunStatusDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(status: TaskRunStatus)

    @Query("SELECT * FROM task_run_status WHERE taskId = :taskId")
    suspend fun get(taskId: String): TaskRunStatus?

    @Query("SELECT * FROM task_run_status WHERE date = :date")
    fun observeByDate(date: String): Flow<List<TaskRunStatus>>

    @Query("SELECT * FROM task_run_status WHERE date = :date")
    suspend fun getByDate(date: String): List<TaskRunStatus>

    @Query("SELECT * FROM task_run_status WHERE date >= :fromDate ORDER BY date DESC, updatedAt DESC")
    fun observeSince(fromDate: String): Flow<List<TaskRunStatus>>

    @Query("SELECT generatedCredentials FROM task_run_status WHERE packageName = :packageName AND generatedCredentials IS NOT NULL ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestGeneratedCredentials(packageName: String): String?

    @Query("DELETE FROM task_run_status WHERE taskId = :taskId")
    suspend fun delete(taskId: String)

    @Query("DELETE FROM task_run_status WHERE date < :beforeDate")
    suspend fun deleteBefore(beforeDate: String)

    @Query("UPDATE task_run_status SET status = 'PENDING', step = NULL WHERE status = 'RUNNING'")
    suspend fun resetRunning(): Int
}

/** Enum <-> String for Room. */
class RunStatusConverters {
    @TypeConverter fun fromRunStatus(v: RunStatus): String = v.name
    @TypeConverter fun toRunStatus(v: String): RunStatus =
        runCatching { RunStatus.valueOf(v) }.getOrDefault(RunStatus.PENDING)

    @TypeConverter fun fromLoginState(v: LoginState): String = v.name
    @TypeConverter fun toLoginState(v: String): LoginState =
        runCatching { LoginState.valueOf(v) }.getOrDefault(LoginState.NONE)
}
