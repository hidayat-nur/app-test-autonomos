package com.appautomation.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.StageToggles
import com.appautomation.service.AutomationManager
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.service.daily.DailyRunState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** One progress screen for both engines: the daily pipeline and the legacy Test/Rating batches. */
@HiltViewModel
class RunViewModel @Inject constructor(
    private val dailyRunManager: DailyRunManager,
    private val automationManager: AutomationManager
) : ViewModel() {

    val dailyState: StateFlow<DailyRunState> = dailyRunManager.state
    val automationState: StateFlow<AutomationManager.AutomationState> = automationManager.automationState

    fun pause() {
        if (dailyState.value.isActive) dailyRunManager.pause() else automationManager.pauseAutomation()
    }

    fun resume() {
        if (dailyState.value.isActive) dailyRunManager.resume() else automationManager.resumeAutomation()
    }

    fun stop() {
        if (dailyState.value.isActive) dailyRunManager.stop() else automationManager.stopAutomation()
    }

    /** Clear the finished daily summary. */
    fun dismissDaily() = dailyRunManager.dismiss()

    suspend fun retryFailed(): DailyRunManager.StartResult {
        val s = dailyState.value
        val ids = s.items.filter { (s.results[it.task.id]?.status) == RunStatus.FAILED || (s.results[it.task.id]?.status) == RunStatus.NEEDS_MANUAL }
            .map { it.task.id }.toSet()
        dailyRunManager.dismiss()
        return dailyRunManager.start(s.date, StageToggles(), onlyTaskIds = ids)
    }
}
