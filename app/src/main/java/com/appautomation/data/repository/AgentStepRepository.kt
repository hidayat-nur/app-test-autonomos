package com.appautomation.data.repository

import com.appautomation.data.local.AgentStepDao
import com.appautomation.data.model.AgentStepLog
import com.appautomation.data.model.AgentSummary
import com.appautomation.data.model.DailyTask
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.service.agent.ScreenAgent
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Persisted trail of the screen agent, per task. */
@Singleton
class AgentStepRepository @Inject constructor(private val dao: AgentStepDao) {

    suspend fun log(task: DailyTask, goal: AgentGoal, step: ScreenAgent.AgentStep) = dao.insert(
        AgentStepLog(
            taskId = task.id, date = task.date, goal = goal.name, stepNo = step.no, action = step.action,
            verdict = step.verdict, tokensIn = step.tokensIn, tokensOut = step.tokensOut, latencyMs = step.latencyMs,
            at = System.currentTimeMillis()
        )
    )

    suspend fun forTask(taskId: String): List<AgentStepLog> = dao.forTask(taskId)

    /** Model calls already made for this task on its date. */
    suspend fun countFor(task: DailyTask): Int = dao.countFor(task.id, task.date)

    fun observeSummaries(fromDate: String): Flow<List<AgentSummary>> = dao.observeSummaries(fromDate)

    suspend fun pruneBefore(date: String) = dao.deleteBefore(date)
}
