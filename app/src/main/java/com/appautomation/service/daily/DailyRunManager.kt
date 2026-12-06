package com.appautomation.service.daily

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Environment
import android.os.StatFs
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.appautomation.R
import com.appautomation.data.model.DailyTask
import com.appautomation.data.repository.AgentStepRepository
import com.appautomation.data.repository.DailyTaskRepository
import com.appautomation.data.repository.RegisterProfileStore
import com.appautomation.data.repository.TaskStatusRepository
import com.appautomation.domain.agent.AgentRetryPolicy
import com.appautomation.domain.agent.AiBreaker
import com.appautomation.domain.daily.DailyRunPlanner
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.PlannedItem
import com.appautomation.domain.daily.RunProgress
import com.appautomation.domain.daily.RunPreflight
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.RunSweep
import com.appautomation.domain.daily.Stage
import com.appautomation.domain.daily.StageToggles
import com.appautomation.domain.daily.TaskProgress
import com.appautomation.domain.daily.TaskStatusDerivation
import com.appautomation.service.AppLauncher
import com.appautomation.service.AutomationAccessibilityService
import com.appautomation.service.RunLock
import com.appautomation.service.agent.DeepSeekClient
import com.appautomation.service.agent.ScreenAgent
import com.appautomation.service.daily.steps.InstallOnlyStep
import com.appautomation.service.daily.steps.InstallStep
import com.appautomation.service.daily.steps.RateStep
import com.appautomation.service.daily.steps.UninstallStep
import com.appautomation.service.daily.steps.UpdateStep
import com.appautomation.util.ReviewPicker
import com.appautomation.util.Alerts
import com.appautomation.util.AttentionAlarm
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
    val errorMessage: String? = null,
    /** Why the run paused itself (screen locked, no internet, …); null when the operator paused. */
    val pauseReason: String? = null
) {
    enum class Phase { IDLE, STARTING, RUNNING, PAUSING, PAUSED, COMPLETED, STOPPED, ERROR }

    val isActive: Boolean get() = phase == Phase.STARTING || phase == Phase.RUNNING || phase == Phase.PAUSING || phase == Phase.PAUSED
    val current: PlannedItem? get() = items.getOrNull(index)
    val stage: Stage? get() = current?.stage
    /** Per distinct task: the end-of-run sweep may queue a task a second time. */
    val progress: RunProgress get() = RunSweep.progress(items, results.mapValues { it.value.status })
    val failed: List<PlannedItem> get() = items.distinctBy { it.task.id }.filter { results[it.task.id]?.status == RunStatus.FAILED }
    val manual: List<PlannedItem> get() = items.distinctBy { it.task.id }.filter { results[it.task.id]?.status == RunStatus.NEEDS_MANUAL }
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
    /** False while the one-button day run owns this run: it plays a single "selesai" at the very end. */
    @Volatile var chimeOnComplete = true
    private var lastReview: String? = null
    // What this run covers, for the end-of-run sweep; reset by every start.
    private var runToggles = StageToggles()
    private var runOnly: Set<String>? = null
    private var sweepDone = false
    private var screenLock: PowerManager.WakeLock? = null
    /** One per run: AI off for the rest of the run after repeated outages or a used-up quota. */
    private var aiBreaker = AiBreaker()

    /** Plan from Firestore + Room + PackageManager, then run. Safe to call from the main thread. */
    /** [includePermanent]: the operator retries one task by hand, so a permanent failure runs too. */
    suspend fun start(date: String, toggles: StageToggles = StageToggles(), onlyTaskIds: Set<String>? = null, includePermanent: Boolean = false): StartResult {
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
            DailyRunPlanner.plan(tasks, effective, toggles, includePermanent = includePermanent).filter { onlyTaskIds == null || it.task.id in onlyTaskIds }
        } catch (e: Exception) {
            Log.e(TAG, "start failed", e)
            runLock.release(LOCK_OWNER)
            return StartResult.Error(e.message ?: "Gagal menyiapkan pipeline")
        }
        if (items.isEmpty()) { runLock.release(LOCK_OWNER); return StartResult.NothingToDo }
        if (!isOnline()) { runLock.release(LOCK_OWNER); return StartResult.Error(RunPreflight.message(RunPreflight.Blocker.OFFLINE)) }

        pauseRequested = false
        runToggles = toggles
        runOnly = onlyTaskIds
        sweepDone = false
        aiBreaker = AiBreaker()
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
        return startSingleForDebug(task)
    }

    /** Debug builds only: run a task that is not in Firestore (emulator checks, see DebugRunReceiver). */
    suspend fun startSingleForDebug(task: DailyTask): StartResult {
        if (_state.value.isActive) return StartResult.Busy
        if (AutomationAccessibilityService.getInstance() == null) return StartResult.Error("Accessibility service tidak aktif")
        val date = task.date
        val taskId = task.id
        val stage = DailyRunPlanner.stageOf(task.taskType) ?: return StartResult.NothingToDo
        if (!runLock.tryAcquire(LOCK_OWNER)) return StartResult.Busy
        val items = listOf(PlannedItem(task, stage))
        pauseRequested = false
        runOnly = setOf(taskId)
        sweepDone = true   // a debug re-run is exactly one task
        aiBreaker = AiBreaker()
        _state.value = DailyRunState(
            phase = DailyRunState.Phase.STARTING, date = date, items = items,
            startedAt = System.currentTimeMillis(), stepStartedAt = System.currentTimeMillis()
        )
        job = scope.launch { runAll(items) }
        return StartResult.Started
    }

    /**
     * "Pasang semua" from the Test tab: install every given web app from Play with the same safety net
     * as "Jalankan semua" (auto-pause, per-task cap, screen kept on). Rows are written for today so they
     * show in Riwayat; there is no sweep (these are not admin-web tasks).
     */
    suspend fun startInstallOnly(apps: List<com.appautomation.data.repository.MasterAppRepository.ActiveApp>): StartResult {
        if (_state.value.isActive) return StartResult.Busy
        if (AutomationAccessibilityService.getInstance() == null) return StartResult.Error("Accessibility service tidak aktif")
        if (!isOnline()) return StartResult.Error(RunPreflight.message(RunPreflight.Blocker.OFFLINE))
        val todo = apps.filter { !launcher.isAppInstalled(it.packageName) }
        if (todo.isEmpty()) return StartResult.NothingToDo
        if (!runLock.tryAcquire(LOCK_OWNER)) return StartResult.Busy
        val date = com.appautomation.util.DateKeys.today()
        val items = todo.map { app ->
            PlannedItem(
                task = DailyTask(
                    id = "pasang-${app.packageName}", date = date, appName = app.appName, packageName = app.packageName,
                    taskType = com.appautomation.data.model.TaskType.TEST_APP, playStoreUrl = app.playStoreUrl, acceptUrl = app.acceptUrl
                ),
                stage = Stage.INSTALL,
                installOnly = true
            )
        }
        pauseRequested = false
        runToggles = StageToggles()
        runOnly = items.map { it.task.id }.toSet()
        sweepDone = true
        aiBreaker = AiBreaker()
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
        // The operator fixed what paused the run (often the internet): give the AI a fresh chance.
        aiBreaker = AiBreaker()
        AttentionAlarm.stop()
        _state.update { it.copy(phase = DailyRunState.Phase.RUNNING, stepLabel = "Melanjutkan", pauseReason = null) }
        job = scope.launch { runFrom(s.items, s.index) }
    }

    fun stop() {
        val s = _state.value
        if (!s.isActive) return
        val old = job
        old?.cancel()
        job = null
        AttentionAlarm.stop()
        pauseRequested = false
        // Flip the phase synchronously so the UI reacts at once and no late write can land after it.
        _state.update { it.copy(phase = DailyRunState.Phase.STOPPED, stepLabel = "Dihentikan") }
        releaseScreen()
        runLock.release(LOCK_OWNER)
        scope.launch {
            // Wait for the cancelled run to unwind first, so its last write cannot land after the reset.
            old?.join()
            releaseScreen()
            // The task that was interrupted goes back to PENDING so "Lanjutkan" picks it up.
            s.current?.let { if (s.results[it.task.id]?.status == RunStatus.RUNNING) statusRepository.reset(it.task) }
        }
    }

    /** Back to idle after the summary screen was dismissed. */
    fun dismiss() {
        if (!_state.value.isActive) _state.value = DailyRunState()
    }

    private suspend fun runAll(items: List<PlannedItem>) = runFrom(items, 0)

    private suspend fun runFrom(startItems: List<PlannedItem>, startIndex: Int) {
        var items = startItems
        var i = startIndex
        try {
            keepScreenOn()
            while (true) {
                while (i < items.size) {
                    if (pauseRequested) {
                        _state.update { it.copy(phase = DailyRunState.Phase.PAUSED, index = i, stepLabel = "Dijeda", pauseReason = null) }
                        releaseScreen()
                        return
                    }
                    // A locked screen, a dead accessibility service or no internet would fail every task
                    // left: pause with the reason instead, the untouched tasks stay "Belum" (audit R1).
                    preflight()?.let { blocker ->
                        val reason = RunPreflight.message(blocker)
                        Log.w(TAG, "auto-pause before ${items[i].task.appName}: $reason")
                        _state.update { it.copy(phase = DailyRunState.Phase.PAUSED, index = i, stepLabel = "Dijeda otomatis", pauseReason = reason) }
                        AttentionAlarm.start(context)
                        releaseScreen()
                        return
                    }
                    // Pause may have been pressed during the internet wait: honour it before starting a task.
                    if (pauseRequested) {
                        _state.update { it.copy(phase = DailyRunState.Phase.PAUSED, index = i, stepLabel = "Dijeda", pauseReason = null) }
                        releaseScreen()
                        return
                    }
                    runOne(items, i)?.let { reason ->
                        // A problem every app would hit: pause once with the reason, this task stays "Belum".
                        _state.update { it.copy(phase = DailyRunState.Phase.PAUSED, index = i, stepLabel = "Dijeda otomatis", pauseReason = reason) }
                        AttentionAlarm.start(context)
                        releaseScreen()
                        return
                    }
                    i++
                    if (i < items.size) delay(DailyRunTimings.BETWEEN_TASKS)
                }
                // One sweep: FAILED tasks get a second try, tasks added in the admin web meanwhile join (audit R3).
                if (sweepDone) break
                sweepDone = true
                val extra = sweepItems(_state.value.date)
                if (extra.isEmpty()) break
                Log.d(TAG, "sweep: ${extra.size} task(s) — ${extra.joinToString { it.task.appName }}")
                items = items + extra
                _state.update { it.copy(items = items, stepLabel = "Putaran ulang: ${extra.size} task") }
                delay(DailyRunTimings.BETWEEN_TASKS)
            }
            // Free the lock and screen BEFORE announcing COMPLETED: the day run starts Test semua on that signal.
            releaseScreen()
            runLock.release(LOCK_OWNER)
            _state.update { it.copy(phase = DailyRunState.Phase.COMPLETED, index = items.size, stepLabel = "Selesai") }
            if (chimeOnComplete) Alerts.done(context)
        } catch (e: CancellationException) {
            Log.d(TAG, "pipeline cancelled")
        } catch (e: Exception) {
            Log.e(TAG, "pipeline crashed", e)
            _state.update { it.copy(phase = DailyRunState.Phase.ERROR, errorMessage = e.message ?: "Kesalahan tak terduga") }
            releaseScreen()
            runLock.release(LOCK_OWNER)
        }
    }

    /** FAILED + new tasks for the end-of-run sweep; any load error simply means no sweep. */
    private suspend fun sweepItems(date: String): List<PlannedItem> = try {
        val tasks = withTimeoutOrNull(FIRESTORE_TIMEOUT) { taskRepository.getTasksByDate(date).first() } ?: emptyList()
        val stored = statusRepository.getByDate(date).associate { it.taskId to it.toProgress() }
        val installed = tasks.map { it.packageName }.filter { launcher.isAppInstalled(it) }.toSet()
        RunSweep.items(tasks, TaskStatusDerivation.deriveAll(tasks, stored, installed), runToggles, runOnly)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Log.w(TAG, "sweep load failed", e); emptyList()
    }

    /** Null when the next task can run; waits up to [DailyRunTimings.OFFLINE_WAIT] for the network. */
    private suspend fun preflight(): RunPreflight.Blocker? {
        keepScreenOn()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val started = System.currentTimeMillis()
        while (true) {
            val blocker = RunPreflight.blocker(
                RunPreflight.Checks(
                    accessibilityOn = AutomationAccessibilityService.getInstance() != null,
                    screenOn = pm.isInteractive,
                    keyguardLocked = km.isKeyguardLocked,
                    online = isOnline(),
                    inCall = inCall()
                )
            )
            val waited = System.currentTimeMillis() - started
            when {
                blocker == RunPreflight.Blocker.OFFLINE && waited < DailyRunTimings.OFFLINE_WAIT ->
                    _state.update { it.copy(stepLabel = "Menunggu internet…") }
                blocker == RunPreflight.Blocker.IN_CALL && waited < DailyRunTimings.CALL_WAIT ->
                    _state.update { it.copy(stepLabel = "Menunggu telepon selesai…") }
                else -> return blocker
            }
            delay(5_000)
        }
    }

    /** Ringing, a phone call or a VoIP call (WhatsApp): taps would land in the call screen. */
    private fun inCall(): Boolean = try {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE
    } catch (e: Exception) { false }

    /** Free bytes on the data partition, where Play installs apps. */
    private fun freeBytes(): Long = try { StatFs(Environment.getDataDirectory().path).availableBytes } catch (e: Exception) { Long.MAX_VALUE }

    private fun isOnline(): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) { true }   // cannot tell: let the step itself find out

    /**
     * Keep the screen on for the whole run: the old PARTIAL lock let it time out mid-install, and a dark
     * screen cannot be tapped. SCREEN_DIM + ACQUIRE_CAUSES_WAKEUP is deprecated but is the only way a
     * service (no window of its own) can do this.
     */
    @Suppress("DEPRECATION")
    @Synchronized
    private fun keepScreenOn() {
        if (!_state.value.isActive) return   // a Stop that raced us: never re-acquire after it
        if (screenLock?.isHeld == true) return
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            screenLock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "AppAutomation::DailyRunScreen")
                .apply { acquire(DailyRunTimings.SCREEN_LOCK_MAX) }
        } catch (e: Exception) { Log.w(TAG, "screen wake lock", e) }
    }

    @Synchronized
    private fun releaseScreen() {
        try { screenLock?.let { if (it.isHeld) it.release() } } catch (e: Exception) { Log.w(TAG, "release screen lock", e) }
        screenLock = null
    }

    /** Runs one task; returns a reason when the whole run must pause (phone/account problem), else null. */
    private suspend fun runOne(items: List<PlannedItem>, i: Int): String? {
        val item = items[i]
        val task = item.task
        val service = AutomationAccessibilityService.getInstance()
        _state.update {
            it.copy(
                // Keep PAUSING visible if Pause was pressed: the task still finishes, then the run pauses.
                phase = if (it.phase == DailyRunState.Phase.PAUSING) DailyRunState.Phase.PAUSING else DailyRunState.Phase.RUNNING,
                index = i, stepLabel = "Memulai",
                stepStartedAt = System.currentTimeMillis(),
                results = it.results + (task.id to TaskProgress(RunStatus.RUNNING))
            )
        }
        // Read before markRunning overwrites it: was this task already left to the operator after an AI try today?
        val aiAllowed = try {
            AgentRetryPolicy.allowed(statusRepository.get(task.id)?.status, agentSteps.countFor(task))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { true }
        statusRepository.markRunning(task, item.stage.name.lowercase())

        val noRoom = RunPreflight.storageMessage(freeBytes(), item.stage, launcher.isAppInstalled(task.packageName))
        val result: StepResult = if (noRoom != null) {
            StepResult.Blocked(noRoom)
        } else if (service == null) {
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
                agentFactory = if (deepSeek.isConfigured && aiAllowed) ({ ScreenAgent(deepSeek, service, screen, aiBreaker) }) else null,
                agentUnavailableReason = if (!aiAllowed) AgentRetryPolicy.SKIPPED_REASON else null,
                onAgentStep = { goal, step ->
                    // Never swallow a Stop: the agent must not act after the run was cancelled (review fase 2 #5).
                    try { agentSteps.log(task, goal, step) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "agent step log", e) }
                },
                registerProfile = { registerProfiles.get() },
                previousLogin = { pkg -> statusRepository.latestGeneratedCredentials(pkg) }
            )
            try {
                // Hard cap per task: no single app may hold the queue (audit R2).
                withTimeoutOrNull(DailyRunTimings.TASK_MAX) { stepFor(item).run(ctx) }
                    ?: StepResult.Failed(item.stage.name.lowercase(), "Task macet lebih dari ${DailyRunTimings.TASK_MAX / 60_000} menit, dilewati")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "step crashed for ${task.appName}", e)
                StepResult.Failed(item.stage.name.lowercase(), e.message ?: "Kesalahan tak terduga")
            }
        }

        val outcome = RunOutcome.of(result)
        when (result) {
            is StepResult.Done -> statusRepository.markDone(task, result.loginState, result.generatedCredentials, result.note)
            is StepResult.Failed -> statusRepository.markFailed(task, result.step, result.reason, result.permanent)
            is StepResult.NeedsManual -> statusRepository.markNeedsManual(task, result.step, result.reason, result.loginState)
            is StepResult.Blocked -> statusRepository.reset(task)
        }
        val (progress, reason) = when (outcome) {
            is RunOutcome.Record -> outcome.progress to outcome.reason
            is RunOutcome.Pause -> TaskProgress(RunStatus.PENDING) to null
        }
        _state.update {
            it.copy(
                results = it.results + (task.id to progress),
                reasons = if (reason != null) it.reasons + (task.id to reason) else it.reasons - task.id
            )
        }
        Log.d(TAG, "${item.stage} ${task.appName} -> ${progress.status} ${reason ?: ""}${(outcome as? RunOutcome.Pause)?.let { " (jeda: ${it.reason})" } ?: ""}")
        return (outcome as? RunOutcome.Pause)?.reason
    }

    private fun stepFor(item: PlannedItem): PipelineStep = if (item.installOnly) InstallOnlyStep() else stepFor(item.stage)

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
