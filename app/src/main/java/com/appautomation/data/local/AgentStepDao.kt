package com.appautomation.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.appautomation.data.model.AgentStepLog
import com.appautomation.data.model.AgentSummary
import kotlinx.coroutines.flow.Flow

@Dao
interface AgentStepDao {

    @Insert
    suspend fun insert(step: AgentStepLog)

    @Query("SELECT * FROM agent_steps WHERE taskId = :taskId ORDER BY id")
    suspend fun forTask(taskId: String): List<AgentStepLog>

    @Query(
        "SELECT taskId, goal, COUNT(*) AS steps, SUM(tokensIn) AS tokensIn, SUM(tokensOut) AS tokensOut " +
            "FROM agent_steps WHERE date >= :fromDate GROUP BY taskId, goal"
    )
    fun observeSummaries(fromDate: String): Flow<List<AgentSummary>>

    @Query("SELECT COUNT(*) FROM agent_steps WHERE taskId = :taskId AND date = :date")
    suspend fun countFor(taskId: String, date: String): Int

    @Query("DELETE FROM agent_steps WHERE date < :beforeDate")
    suspend fun deleteBefore(beforeDate: String)
}
