package com.appautomation.service.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.appautomation.R
import com.appautomation.data.model.DailyTask
import com.appautomation.data.repository.AgentStepRepository
import com.appautomation.data.repository.DailyTaskRepository
import com.appautomation.data.repository.RegisterProfileStore
import com.appautomation.data.repository.TaskStatusRepository
import com.appautomation.domain.daily.DailyRunPlanner
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.PlannedItem
import com.appautomation.domain.daily.RunProgress
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.Stage
import com.appautomation.domain.daily.StageToggles
import com.appautomation.domain.daily.TaskProgress
import com.appautomation.domain.daily.TaskStatusDerivation
import com.appautomation.service.AppLauncher
import com.appautomation.service.AutomationAccessibilityService
import com.appautomation.service.RunLock
import com.appautomation.service.agent.DeepSeekClient
import com.appautomation.service.agent.ScreenAgent
import com.appautomation.service.daily.steps.InstallStep
import com.appautomation.service.daily.steps.RateStep
import com.appautomation.service.daily.steps.UninstallStep
import com.appautomation.service.daily.steps.UpdateStep
import com.appautomation.util.ReviewPicker
import com.appautomation.util.SoundPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Live state of the "Jalankan semua" pipeline, consumed by the Run screen and the notification. */
data class DailyRunState(
    val phase: Phase = Phase.IDLE,
    val date: String = "",
    val items: List<PlannedItem> = emptyList(),
    val index: Int = 0,                       // position in [items] of the task being worked on
    val stepLabel: String = "",
    val results: Map<String, TaskProgress> = emptyMap(),   // taskId -> outcome so far
    val reasons: Map<String, String> = emptyMap(),         // taskId -> operator-facing reason
    val startedAt: Long = 0L,
    val stepStartedAt: Long = 0L,
    val errorMessage: String? = null
) {
    enum class Phase { IDLE, STARTING, RUNNING, PAUSING, PAUSED, COMPLETED, STOPPED, ERROR }

    val isActive: Boolean get() = phase == Phase.STARTING || phase == Phase.RUNNING || phase == Phase.PAUSING || phase == Phase.PAUSED
    val current: PlannedItem? get() = items.getOrNull(index)
    val stage: Stage? get() = current?.stage
    val progress: RunProgress get() = RunProgress.of(items.map { results[it.task.id]?.status ?: RunStatus.PENDING })
    val failed: List<PlannedItem> get() = items.filter { results[it.task.id]?.status == RunStatus.FAILED }
    val manual: List<PlannedItem> get() = items.filter { results[it.task.id]?.status == RunStatus.NEEDS_MANUAL }
}

/**
 * Orchestrates one day's tasks through the stages (SPEC §F1). Status is written to Room before
 * and after every task, a failure never stops the run, and Pause finishes the current task first.
 */
@Singleton
class DailyRunManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val taskRepository: DailyTaskRepository,
    private val statusRepository: TaskStatusRepository,
    private val launcher: AppLauncher,
    private val runLock: RunLock,
    private val deepSeek: DeepSeekClient,
    private val agentSteps: AgentStepRepository,
    private val registerProfiles: RegisterProfileStore
) {
    companion object {
        private const val TAG = "DailyRunManager"
        const val LOCK_OWNER = "daily"
        private const val CHROME = "com.android.chrome"
        private const val RATING_STARS = 5
        private const val FIRESTORE_TIMEOUT = 15_000L
    }

    sealed class StartResult {
        object Started : StartResult()
        object Busy : StartResult()
        object NothingToDo : StartResult()
        data class Error(val message: String) : StartResult()
    }

    private val _state = MutableStateFlow(DailyRunState())
    val state: StateFlow<DailyRunState> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var job: Job? = null

    init {
        // Rows left RUNNING by a process death would show "Berjalan" forever with no retry.
        scope.launch { runCatching { statusRepository.resetStaleRunning() }.onFailure { Log.w(TAG, "resetStaleRunning", it) } }
    }
    @Volatile private var pauseRequested = false
    private var lastReview: String? = null

    /** Plan from Firestore + Room + PackageManager, then run. Safe to call from the main thread. */
    suspend fun start(date: String, toggles: StageToggles = StageToggles(), onlyTaskIds: Set<String>? = null): StartResult {
        if (_state.value.isActive) return StartResult.Busy
        if (AutomationAccessibilityService.getInstance() == null) return StartResult.Error("Accessibility service tidak aktif")
        if (!runLock.tryAcquire(LOCK_OWNER)) return StartResult.Busy

        // Everything up to launching the job can fail (Firestore, Room); the lock must come back.
        val items = try {
            val tasks = withTimeoutOrNull(FIRESTORE_TIMEOUT) { taskRepository.getTasksByDate(date).first() }
                ?: run { runLock.release(LOCK_OWNER); return StartResult.Error("Task tidak bisa dimuat dari server") }
            val stored = statusRepository.getByDate(date).associate { it.taskId to it.toProgress() }
            val installed = tasks.map { it.packageName }.filter { launcher.isAppInstalled(it) }.toSet()
            val effective = TaskStatusDerivation.deriveAll(tasks, stored, installed)
            DailyRunPlanner.plan(tasks, effective, toggles).filter { onlyTaskIds == null || it.task.id in onlyTaskIds }
        } catch (e: Exception) {
            Log.e(TAG, "start failed", e)
            runLock.release(LOCK_OWNER)
            return StartResult.Error(e.message ?: "Gagal menyiapkan pipeline")
        }
        if (items.isEmpty()) { runLock.release(LOCK_OWNER); return StartResult.NothingToDo }

        pauseRequested = false
        _state.value = DailyRunState(
            phase = DailyRunState.Phase.STARTING, date = date, items = items,
            startedAt = System.currentTimeMillis(), stepStartedAt = System.currentTimeMillis()
        )
        job = scope.launch { runAll(items) }
        return StartResult.Started
    }

    /**
     * Run one task's stage regardless of its stored status (debug builds only, via adb — see
     * src/debug/DebugRunReceiver). Lets a tester re-run e.g. the register step on an app that is
     * already installed without uninstalling it.
     */
    suspend fun startSingleForDebug(date: String, taskId: String): StartResult {
        if (_state.value.isActive) return StartResult.Busy
        if (AutomationAccessibilityService.getInstance() == null) return StartResult.Error("Accessibility service tidak aktif")
        val task = withTimeoutOrNull(FIRESTORE_TIMEOUT) { taskRepository.getTasksByDate(date).first() }?.firstOrNull { it.id == taskId }
            ?: return StartResult.Error("Task $taskId tidak ada di $date")
        val stage = DailyRunPlanner.stageOf(task.taskType) ?: return StartResult.NothingToDo
        if (!runLock.tryAcquire(LOCK_OWNER)) return StartResult.Busy
        val items = listOf(PlannedItem(task, stage))
        pauseRequested = false
        _state.value = DailyRunState(
            phase = DailyRunState.Phase.STARTING, date = date, items = items,
            startedAt = System.currentTimeMillis(), stepStartedAt = System.currentTimeMillis()
        )
        job = scope.launch { runAll(items) }
        return StartResult.Started
    }

    fun pause() {
        if (_state.value.phase == DailyRunState.Phase.RUNNING) {
            pauseRequested = true
            _state.update { it.copy(phase = DailyRunState.Phase.PAUSING, stepLabel = "Menyelesaikan langkah ini, lalu jeda") }
        }
    }

    fun resume() {
        val s = _state.value
        if (s.phase != DailyRunState.Phase.PAUSED) return
        pauseRequested = false
        _state.update { it.copy(phase = DailyRunState.Phase.RUNNING, stepLabel = "Melanjutkan") }
        job = scope.launch { runFrom(s.items, s.index) }
    }

    fun stop() {
        val s = _state.value
        if (!s.isActive) return
        job?.cancel()
        job = null
        pauseRequested = false
        // Flip the phase synchronously so the UI reacts at once and no late write can land after it.
        _state.update { it.copy(phase = DailyRunState.Phase.STOPPED, stepLabel = "Dihentikan") }
        runLock.release(LOCK_OWNER)
        scope.launch {
            // The task that was interrupted goes back to PENDING so "Lanjutkan" picks it up.
            s.current?.let { if (s.results[it.task.id]?.status == RunStatus.RUNNING) statusRepository.reset(it.task) }
        }
    }

    /** Back to idle after the summary screen was dismissed. */
    fun dismiss() {
        if (!_state.value.isActive) _state.value = DailyRunState()
    }

    private suspend fun runAll(items: List<PlannedItem>) = runFrom(items, 0)

    private suspend fun runFrom(items: List<PlannedItem>, startIndex: Int) {
        try {
            for (i in startIndex until items.size) {
                if (pauseRequested) {
                    _state.update { it.copy(phase = DailyRunState.Phase.PAUSED, index = i, stepLabel = "Dijeda") }
                    return
                }
                runOne(items, i)
                if (i < items.lastIndex) delay(DailyRunTimings.BETWEEN_TASKS)
            }
            _state.update { it.copy(phase = DailyRunState.Phase.COMPLETED, index = items.size, stepLabel = "Selesai") }
            SoundPlayer.playSuccess(context)
            runLock.release(LOCK_OWNER)
        } catch (e: CancellationException) {
            Log.d(TAG, "pipeline cancelled")
        } catch (e: Exception) {
            Log.e(TAG, "pipeline crashed", e)
            _state.update { it.copy(phase = DailyRunState.Phase.ERROR, errorMessage = e.message ?: "Kesalahan tak terduga") }
            runLock.release(LOCK_OWNER)
        }
    }

    private suspend fun runOne(items: List<PlannedItem>, i: Int) {
        val item = items[i]
        val task = item.task
        val service = AutomationAccessibilityService.getInstance()
        _state.update {
            it.copy(
                phase = DailyRunState.Phase.RUNNING, index = i, stepLabel = "Memulai",
                stepStartedAt = System.currentTimeMillis(),
                results = it.results + (task.id to TaskProgress(RunStatus.RUNNING))
            )
        }
        statusRepository.markRunning(task, item.stage.name.lowercase())

        val result: StepResult = if (service == null) {
            StepResult.Failed(item.stage.name.lowercase(), "Accessibility service mati di tengah jalan")
        } else {
            val screen = ScreenActions(service)
            val ctx = StepContext(
                task = task,
                screen = screen,
                launcher = launcher,
                isInstalled = launcher::isAppInstalled,
                openUrlInChrome = ::openInChrome,
                onStep = { label -> _state.update { it.copy(stepLabel = label, stepStartedAt = System.currentTimeMillis()) } },
                agentFactory = if (deepSeek.isConfigured) ({ ScreenAgent(deepSeek, service, screen) }) else null,
                onAgentStep = { goal, step ->
                    // Never swallow a Stop: the agent must not act after the run was cancelled (review fase 2 #5).
                    try { agentSteps.log(task, goal, step) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "agent step log", e) }
                },
                registerProfile = { registerProfiles.get() },
                previousLogin = { pkg -> statusRepository.latestGeneratedCredentials(pkg) }
            )
            try {
                stepFor(item.stage).run(ctx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "step crashed for ${task.appName}", e)
                StepResult.Failed(item.stage.name.lowercase(), e.message ?: "Kesalahan tak terduga")
            }
        }

        val (progress, reason) = when (result) {
            is StepResult.Done -> {
                statusRepository.markDone(task, result.loginState, result.generatedCredentials)
                TaskProgress(RunStatus.DONE, result.loginState ?: LoginState.NONE) to null
            }
            is StepResult.Failed -> {
                statusRepository.markFailed(task, result.step, result.reason)
                TaskProgress(RunStatus.FAILED) to result.reason
            }
            is StepResult.NeedsManual -> {
                statusRepository.markNeedsManual(task, result.step, result.reason, result.loginState)
                TaskProgress(RunStatus.NEEDS_MANUAL, result.loginState ?: LoginState.NONE) to result.reason
            }
        }
        _state.update {
            it.copy(
                results = it.results + (task.id to progress),
                reasons = if (reason != null) it.reasons + (task.id to reason) else it.reasons - task.id
            )
        }
        Log.d(TAG, "${item.stage} ${task.appName} -> ${progress.status} ${reason ?: ""}")
    }

    private fun stepFor(stage: Stage): PipelineStep = when (stage) {
        Stage.UNINSTALL -> UninstallStep()
        Stage.INSTALL -> InstallStep()
        Stage.UPDATE -> UpdateStep()
        Stage.RATE -> RateStep(RATING_STARS) {
            val templates = try { context.resources.getStringArray(R.array.review_templates).toList() } catch (e: Exception) { emptyList() }
            ReviewPicker.pick(templates, lastReview).also { lastReview = it }
        }
    }

    /** Opt-in pages only work in Chrome (web nodes exposed to accessibility, account logged in). */
    private fun openInChrome(url: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(CHROME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        Log.w(TAG, "Chrome unavailable for $url", e)
        false
    }

    fun tasksForDate(date: String) = taskRepository.getTasksByDate(date)

    /** True while this manager owns the automation. Used by the other screens' guards. */
    fun isRunning(): Boolean = _state.value.isActive

    /** Progress helpers for UI without recomputing. */
    fun currentTask(): DailyTask? = _state.value.current?.task
}
