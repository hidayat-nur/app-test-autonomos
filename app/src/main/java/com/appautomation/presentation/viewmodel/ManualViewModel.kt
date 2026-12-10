package com.appautomation.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appautomation.data.model.AppInfo
import com.appautomation.data.model.AppTask
import com.appautomation.data.repository.MasterAppRepository
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.domain.daily.DailyTestPlan
import com.appautomation.domain.daily.WebAppFilter
import com.appautomation.service.AppLauncher
import com.appautomation.service.AutomationManager
import com.appautomation.service.TestAllPlanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ManualUiState(
    val loading: Boolean = true,
    val error: String? = null,
    /** Installed web apps, not tested today first. */
    val apps: List<AppInfo> = emptyList(),
    val tested: Set<String> = emptySet(),
    val durationMinutes: Int = 1
)

/**
 * "Manual" tab (owner, 29 Nov): for the odd case of testing ONE particular app. Daily work goes through
 * MULAI on Hari ini. Only installed apps from the admin web's active list are shown.
 */
@HiltViewModel
class ManualViewModel @Inject constructor(
    private val launcher: AppLauncher,
    private val masterApps: MasterAppRepository,
    private val testedToday: TestedTodayStore,
    private val automation: AutomationManager,
    private val planner: TestAllPlanner
) : ViewModel() {

    sealed class StartResult {
        object Started : StartResult()
        data class Refused(val message: String) : StartResult()
    }

    private val _state = MutableStateFlow(ManualUiState())
    val state: StateFlow<ManualUiState> = _state.asStateFlow()

    @Volatile private var installed: List<AppInfo>? = null
    @Volatile private var web: Set<String>? = null
    private var webJob: Job? = null

    init {
        refresh()
        viewModelScope.launch { testedToday.tested.collect { t -> _state.value = _state.value.copy(tested = t); publish() } }
    }

    /** Re-read installed apps, the per-app duration and the active list (on screen resume; the list is memoised). */
    fun refresh(): Job {
        subscribeWeb()
        return viewModelScope.launch(Dispatchers.IO) {
            testedToday.refresh()
            installed = launcher.getInstalledApps(false)
            _state.value = _state.value.copy(durationMinutes = (planner.durationMs() / 60_000).toInt().coerceAtLeast(1))
            publish()
        }
    }

    /**
     * The server's active list, read once per open ([MasterAppRepository.fresh]: shared memo + fingerprint, v1.14) instead
     * of a live listener that re-read ~220 documents on every reconnect. [retry] = the tester's "Coba lagi".
     */
    fun subscribeWeb(retry: Boolean = false) {
        // Opening the screen calls this twice (init + ON_RESUME): let a read in flight finish instead of restarting it.
        if (!retry && webJob?.isActive == true) return
        webJob?.cancel()
        if (web == null) _state.value = _state.value.copy(loading = true, error = null)
        webJob = viewModelScope.launch(Dispatchers.IO) {
            val r = masterApps.fresh(retry)
            if (r != null) { web = r.packages; publish() }
            else if (web == null) _state.value = _state.value.copy(loading = false, error = "Daftar app web belum termuat (offline)")
        }
    }

    @Synchronized
    private fun publish() {
        val w = web ?: return
        val i = installed ?: return
        val tested = _state.value.tested
        val visible = WebAppFilter.onlyWebApps(i, { it.packageName }, w).sortedBy { it.appName.lowercase() }
        _state.value = _state.value.copy(loading = false, error = null, apps = DailyTestPlan.untestedFirst(visible, { it.packageName }, tested))
    }

    fun testOne(app: AppInfo): StartResult {
        if (automation.isRunning()) return StartResult.Refused("Masih ada test berjalan. Lihat di Hari ini.")
        automation.startAutomation(listOf(AppTask(packageName = app.packageName, appName = app.appName, durationMillis = planner.durationMs())))
        // startAutomation refuses by writing Error (e.g. the daily pipeline holds the lock, Usage access off).
        val s = automation.automationState.value
        return if (s is AutomationManager.AutomationState.Error) StartResult.Refused("Belum bisa mulai: ${s.message}")
        else StartResult.Started
    }

    fun openPlayStore(packageName: String) { launcher.openInPlayStore(packageName) }
}
