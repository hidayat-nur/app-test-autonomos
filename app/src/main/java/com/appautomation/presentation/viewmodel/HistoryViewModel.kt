package com.appautomation.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appautomation.data.model.AutomationLog
import com.appautomation.data.model.TaskRunStatus
import com.appautomation.data.repository.AgentStepRepository
import com.appautomation.data.repository.AppRepository
import com.appautomation.data.repository.TaskStatusRepository
import com.appautomation.domain.agent.AgentCost
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.daily.RunStatus
import com.appautomation.util.DateKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HistoryUiState(
    val onlyProblems: Boolean = false,
    val byDate: List<Pair<String, List<TaskRunStatus>>> = emptyList(),
    val failedLogs: List<AutomationLog> = emptyList(),
    /** taskId -> "Login AI 7 langkah · ≈Rp 48" */
    val agentByTask: Map<String, String> = emptyMap(),
    val loading: Boolean = true
)

/** Last 14 days of task statuses on this phone, plus failed Test/Rating log lines. */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    statusRepository: TaskStatusRepository,
    appRepository: AppRepository,
    agentStepRepository: AgentStepRepository
) : ViewModel() {

    private val onlyProblems = MutableStateFlow(false)
    private val since = DateKeys.shift(DateKeys.today(), -14)

    val uiState: StateFlow<HistoryUiState> = combine(
        statusRepository.observeSince(since),
        appRepository.getFailedLogs(),
        agentStepRepository.observeSummaries(since),
        onlyProblems
    ) { statuses, logs, agent, problems ->
        val filtered = if (problems) statuses.filter { it.status == RunStatus.FAILED || it.status == RunStatus.NEEDS_MANUAL } else statuses
        HistoryUiState(
            onlyProblems = problems,
            byDate = filtered.groupBy { it.date }.toSortedMap(compareByDescending { it }).map { it.key to it.value.sortedByDescending { s -> s.updatedAt } },
            failedLogs = logs.take(30),
            agentByTask = agent.groupBy { it.taskId }.mapValues { (_, rows) ->
                rows.joinToString(" · ") { s ->
                    val name = if (s.goal == AgentGoal.REGISTER.name) "Daftar AI" else "Login AI"
                    "$name ${s.steps} langkah ≈Rp ${AgentCost.idr(s.tokensIn, s.tokensOut)}"
                }
            },
            loading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setOnlyProblems(v: Boolean) { onlyProblems.value = v }
}
