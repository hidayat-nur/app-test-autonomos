package com.appautomation.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import com.appautomation.data.repository.DailyTaskRepository
import com.appautomation.data.repository.TaskStatusRepository
import com.appautomation.domain.daily.DailyRunPlanner
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.NeedsYou
import com.appautomation.domain.daily.NeedsYouItem
import com.appautomation.domain.daily.RunProgress
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.Stage
import com.appautomation.domain.daily.StageSummary
import com.appautomation.domain.daily.StageToggles
import com.appautomation.domain.daily.TaskProgress
import com.appautomation.domain.daily.TaskStatusDerivation
import com.appautomation.service.AppLauncher
import com.appautomation.service.AutomationManager
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.util.DateKeys
import com.appautomation.util.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Everything the "Hari ini" screen renders. */
data class TodayUiState(
    val date: String = DateKeys.today(),
    val loading: Boolean = true,
    val error: String? = null,
    val fromCache: Boolean = false,
    val tasks: List<DailyTask> = emptyList(),
    val effective: Map<String, TaskProgress> = emptyMap(),
    val reasons: Map<String, String> = emptyMap(),
    /** taskId -> login the register agent created ("user:pass" or "<account> (Google)"). */
    val generated: Map<String, String> = emptyMap(),
    val installed: Set<String> = emptySet(),
    val permissionsOk: Boolean = false,
    val runActive: Boolean = false,
    val otherRunActive: Boolean = false
) {
    val isToday: Boolean get() = date == DateKeys.today()
    val actionable: List<DailyTask> get() = tasks.filter { it.taskType != TaskType.NOTES }
    val notes: List<DailyTask> get() = tasks.filter { it.taskType == TaskType.NOTES }
    val progress: RunProgress get() = RunProgress.of(actionable.map { effective[it.id]?.status ?: RunStatus.PENDING })
    /** Never-run tasks only; failed/manual ones are counted separately in [progress]. */
    val pendingCount: Int get() = DailyRunPlanner.plan(tasks, effective, retryFailed = false).size
    val summaries: List<StageSummary> get() = DailyRunPlanner.summarize(tasks, effective)
    /** "Yang perlu kamu": tasks the tester has to finish by hand. */
    val needsYou: List<NeedsYouItem> get() = NeedsYou.of(actionable, effective, reasons)
    fun tasksOf(stage: Stage): List<DailyTask> = tasks.filter { DailyRunPlanner.stageOf(it.taskType) == stage }
    fun status(task: DailyTask): RunStatus = effective[task.id]?.status ?: RunStatus.PENDING
    /** Task credentials, else the account the AI created for this task. Blank = none. */
    fun login(task: DailyTask): String = task.credentials.ifBlank { generated[task.id].orEmpty() }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val taskRepository: DailyTaskRepository,
    private val statusRepository: TaskStatusRepository,
    private val launcher: AppLauncher,
    private val dailyRunManager: DailyRunManager,
    private val automationManager: AutomationManager,
    private val dayRun: com.appautomation.service.DayRunCoordinator,
    private val testPlanner: com.appautomation.service.TestAllPlanner,
    private val identities: com.appautomation.data.repository.TesterIdentityStore
) : ViewModel() {

    /** Who holds this phone; null until read, so the first-start dialog never flashes for a tester already known. */
    val identity: StateFlow<com.appautomation.data.repository.TesterIdentityStore.Identity?> =
        identities.identity.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveIdentity(name: String, email: String) {
        viewModelScope.launch(Dispatchers.IO) { identities.save(name, email) }
    }

    /** Installed web apps not tested today (null = not known yet). */
    private val testLeft = MutableStateFlow<Int?>(null)
    private val testDurationMs = MutableStateFlow(60_000L)
    private val _charging = MutableStateFlow(false)
    /** "Colok charger" hint on the ring. */
    val charging: StateFlow<Boolean> = _charging.asStateFlow()

    private fun refreshTestLeft() = viewModelScope.launch(Dispatchers.IO) {
        testDurationMs.value = testPlanner.durationMs()
        testLeft.value = (testPlanner.remaining() as? com.appautomation.service.TestAllPlanner.Plan.Ok)?.tasks?.size
    }

    private fun readCharging() {
        _charging.value = try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
            bm.isCharging
        } catch (e: Exception) { false }
    }

    private val _date = MutableStateFlow(DateKeys.today())
    val date: StateFlow<String> = _date.asStateFlow()

    /** Bumped on resume so installed-state is re-read after manual installs/uninstalls. */
    private val refresh = MutableStateFlow(0)
    private val permissions = MutableStateFlow(checkPermissions())

    private sealed class Load {
        data class Ok(val tasks: List<DailyTask>, val fromCache: Boolean) : Load()
        data class Err(val message: String) : Load()
        object Loading : Load()
    }

    /** Bumped by [reload] so a failed Firestore listener is re-attached for the same date. */
    private val reloadTick = MutableStateFlow(0)

    private val loads = combine(_date, reloadTick) { d, _ -> d }.flatMapLatest { d ->
        taskRepository.observeTasks(d)
            .map<DailyTaskRepository.TaskSnapshot, Load> { Load.Ok(it.tasks, it.fromCache) }
            .onStart { emit(Load.Loading) }
            .catch { emit(Load.Err(it.localizedMessage ?: "Tidak bisa memuat task")) }
    }

    private val statuses = _date.flatMapLatest { statusRepository.observeByDate(it) }

    // Only the booleans matter here; mapping first avoids re-deriving N PackageManager lookups
    // on every step label / one-second tick of the engines.
    private val dailyActive = dailyRunManager.state.map { it.isActive }.distinctUntilChanged()
    private val otherActive = automationManager.automationState.map { automationManager.isRunning() }.distinctUntilChanged()

    val uiState: StateFlow<TodayUiState> = combine(
        _date, loads, statuses, refresh, permissions, dailyActive, otherActive
    ) { values ->
        val d = values[0] as String
        val load = values[1] as Load
        @Suppress("UNCHECKED_CAST")
        val stored = values[2] as List<com.appautomation.data.model.TaskRunStatus>
        val perms = values[4] as Boolean
        val runActive = values[5] as Boolean
        val otherRunning = (values[6] as Boolean) && !runActive
        when (load) {
            Load.Loading -> TodayUiState(date = d, loading = true, permissionsOk = perms, runActive = runActive, otherRunActive = otherRunning)
            is Load.Err -> TodayUiState(date = d, loading = false, error = load.message, permissionsOk = perms, runActive = runActive, otherRunActive = otherRunning)
            is Load.Ok -> {
                val installed = withContext(Dispatchers.IO) {
                    load.tasks.map { it.packageName }.filter { it.isNotBlank() && launcher.isAppInstalled(it) }.toSet()
                }
                val storedMap = stored.associate { it.taskId to it.toProgress() }
                val reasons = stored.filter { !it.errorMessage.isNullOrBlank() }.associate { it.taskId to it.errorMessage!! }
                val generated = stored.filter { !it.generatedCredentials.isNullOrBlank() }.associate { it.taskId to it.generatedCredentials!! }
                TodayUiState(
                    date = d, loading = false, fromCache = load.fromCache, tasks = load.tasks,
                    effective = TaskStatusDerivation.deriveAll(load.tasks, storedMap, installed),
                    reasons = reasons, generated = generated, installed = installed, permissionsOk = perms,
                    runActive = runActive, otherRunActive = otherRunning
                )
            }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    fun setDate(d: String) { _date.value = d }
    fun shiftDate(days: Int) { _date.value = DateKeys.shift(_date.value, days) }
    fun goToday() { _date.value = DateKeys.today() }

    /** Call on ON_RESUME: re-check installed packages and permissions. */
    fun refresh() {
        refresh.value++
        permissions.value = checkPermissions()
        readCharging()
        if (!dayRun.state.value.isActive) refreshTestLeft()
    }

    /** The big ring: idle "MULAI", progress while the day runs, paused, done. */
    val ring: StateFlow<DayRingUi> = combine(
        uiState, dayRun.state, dailyRunManager.state, automationManager.automationState,
        combine(testLeft, testDurationMs) { l, d -> l to d }
    ) { today, day, daily, auto, (left, dur) ->
        DayRingModel.build(today, day, daily, auto, left, dur)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayRingUi())

    init {
        refreshTestLeft()
        readCharging()
        // When a day run ends, the "Test semua" count changes: re-read it.
        viewModelScope.launch {
            dayRun.state.collect { if (!it.isActive) refreshTestLeft() }
        }
    }

    suspend fun startDay(): com.appautomation.service.DayRunCoordinator.StartResult = dayRun.start(_date.value)

    fun resumeDay() {
        if (dailyRunManager.state.value.phase == com.appautomation.service.daily.DailyRunState.Phase.PAUSED) dailyRunManager.resume()
        else automationManager.resumeAutomation()
    }

    fun dismissDay() {
        dayRun.dismiss()
        dailyRunManager.dismiss()
        automationManager.acknowledge()
    }

    fun reload() { reloadTick.value++ }

    suspend fun startRun(toggles: StageToggles): DailyRunManager.StartResult =
        dailyRunManager.start(_date.value, toggles)

    suspend fun retry(task: DailyTask): DailyRunManager.StartResult =
        dailyRunManager.start(_date.value, StageToggles(), onlyTaskIds = setOf(task.id), includePermanent = true)

    suspend fun retryAllFailed(): DailyRunManager.StartResult {
        val s = uiState.value
        val ids = s.actionable.filter { s.status(it) == RunStatus.FAILED || s.status(it) == RunStatus.NEEDS_MANUAL }.map { it.id }.toSet()
        return dailyRunManager.start(_date.value, StageToggles(), onlyTaskIds = ids)
    }

    /** Operator finished it by hand (update / rating / login cannot be verified from the phone). */
    fun markDone(task: DailyTask) = viewModelScope.launch {
        val login = if (task.taskType == TaskType.TEST_APP && task.hasCredentials) LoginState.DONE else null
        statusRepository.markDone(task, login)
    }

    fun resetStatus(task: DailyTask) = viewModelScope.launch { statusRepository.reset(task) }

    private fun checkPermissions(): Boolean =
        PermissionHelper.isAccessibilityServiceEnabled(context) && PermissionHelper.hasUsageStatsPermission(context)
}
