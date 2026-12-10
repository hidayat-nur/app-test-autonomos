package com.appautomation.service

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.appautomation.domain.daily.StageTimes
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.service.daily.DailyRunState
import com.appautomation.util.Alerts
import com.appautomation.util.AttentionAlarm
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "MULAI kerja hari ini" (owner, 29 Nov): one tap runs the day — Hapus → Install baru → Update →
 * Rating (DailyRunManager), then "Test semua yang belum" (AutomationManager). Pause, auto-pause and
 * Stop live in the two engines; this only hands over between them and plays the single "selesai".
 */
@Singleton
class DayRunCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val daily: DailyRunManager,
    private val automation: AutomationManager,
    private val planner: TestAllPlanner
) {
    enum class Phase { IDLE, DAILY, TEST, DONE, STOPPED, ERROR }

    data class State(
        val phase: Phase = Phase.IDLE,
        /** Daily tasks in this day run (fixed at start, so the ring keeps its scale during Test). */
        val dailyTotal: Int = 0,
        val testTotal: Int = 0,
        val testDurationMs: Long = 0,
        val message: String? = null,
        /** Active ms per stage so far (Stage name or StageTimes.TEST); pauses excluded. */
        val stageMs: Map<String, Long> = emptyMap(),
        /** The day this run works on (it may go past midnight); "" when idle. */
        val date: String = ""
    ) {
        val isActive: Boolean get() = phase == Phase.DAILY || phase == Phase.TEST
    }

    sealed class StartResult {
        object Started : StartResult()
        object Busy : StartResult()
        object NothingToDo : StartResult()
        data class Error(val message: String) : StartResult()
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var watcher: Job? = null
    private var times = StageTimes()

    /** [stage] = what is being worked on now, null = paused/stopped/between engines. */
    @Synchronized
    private fun mark(stage: String?) {
        // Monotonic: a clock/NTP change during a run must not bend the durations.
        val next = times.observe(stage, SystemClock.elapsedRealtime())
        if (next == times) return
        times = next
        _state.update { it.copy(stageMs = next.ms) }
    }

    suspend fun start(date: String): StartResult {
        if (_state.value.isActive || daily.isRunning() || automation.isRunning()) return StartResult.Busy
        daily.chimeOnComplete = false
        automation.chimeOnComplete = false
        synchronized(this) {
            times = StageTimes()
            // The NothingToDo → empty-Test path keeps this state: never show the previous run's durations.
            _state.update { it.copy(stageMs = emptyMap(), date = date) }
        }
        return when (val r = daily.start(date)) {
            DailyRunManager.StartResult.Started -> {
                _state.update { State(phase = Phase.DAILY, dailyTotal = daily.state.value.progress.total, stageMs = it.stageMs, date = date) }
                // The report's "installed" needs the server list from the start of the run, not only from Test.
                scope.launch { planner.warm() }
                watchDaily()
                StartResult.Started
            }
            DailyRunManager.StartResult.NothingToDo -> startTests(fromStart = true)
            DailyRunManager.StartResult.Busy -> { restoreChimes(); StartResult.Busy }
            is DailyRunManager.StartResult.Error -> { restoreChimes(); StartResult.Error(r.message) }
        }
    }

    fun stop() {
        watcher?.cancel()
        AttentionAlarm.stop()
        if (daily.isRunning()) daily.stop()
        automation.stopAutomation()
        mark(null)
        if (_state.value.isActive) _state.update { it.copy(phase = Phase.STOPPED) }
        restoreChimes()
    }

    /** Back to idle once the operator has seen the summary. */
    fun dismiss() {
        if (!_state.value.isActive) _state.value = State()
    }

    private fun watchDaily() {
        watcher?.cancel()
        watcher = scope.launch dailyWatch@{
            daily.state.collect { s ->
                val working = s.phase == DailyRunState.Phase.RUNNING || s.phase == DailyRunState.Phase.PAUSING
                mark(if (working) s.stage?.name else null)
                when (s.phase) {
                    // Hand over in a fresh coroutine and end this collector (not the new Test watcher).
                    DailyRunState.Phase.COMPLETED -> { scope.launch { startTests(fromStart = false) }; this@dailyWatch.cancel() }
                    DailyRunState.Phase.STOPPED -> finish(Phase.STOPPED, null)
                    DailyRunState.Phase.ERROR -> finish(Phase.ERROR, s.errorMessage ?: "Kesalahan tak terduga")
                    else -> Unit
                }
            }
        }
    }

    private suspend fun startTests(fromStart: Boolean): StartResult {
        _state.update { it.copy(phase = Phase.DAILY, message = "Menyiapkan Test semua…") }
        return when (val plan = planner.remaining()) {
            TestAllPlanner.Plan.WebListUnavailable -> {
                finish(Phase.ERROR, "Daftar app web tidak termuat — cek internet, lalu tekan MULAI lagi")
                if (fromStart) StartResult.Error("Daftar app web tidak termuat") else StartResult.Started
            }
            is TestAllPlanner.Plan.Ok -> {
                if (plan.tasks.isEmpty()) {
                    finish(Phase.DONE, null)
                    if (fromStart) StartResult.NothingToDo else StartResult.Started
                } else {
                    _state.update { it.copy(phase = Phase.TEST, testTotal = plan.tasks.size, testDurationMs = planner.durationMs(), message = null) }
                    automation.startAutomation(plan.tasks)
                    // startAutomation reports a refusal (permission, lock) synchronously as Error.
                    (automation.automationState.value as? AutomationManager.AutomationState.Error)?.let {
                        finish(Phase.ERROR, it.message)
                        return if (fromStart) StartResult.Error(it.message) else StartResult.Started
                    }
                    watchTests()
                    StartResult.Started
                }
            }
        }
    }

    private fun watchTests() {
        watcher?.cancel()
        watcher = scope.launch {
            // Right after startAutomation the state can still be Idle (or a Completed from an earlier run):
            // only react once this run was seen running.
            var seenActive = false
            automation.automationState.collect { s ->
                if (s is AutomationManager.AutomationState.Running || s is AutomationManager.AutomationState.Paused) seenActive = true
                if (!seenActive) return@collect
                mark(if (s is AutomationManager.AutomationState.Running) StageTimes.TEST else null)
                when (s) {
                    is AutomationManager.AutomationState.Completed -> finish(Phase.DONE, null)
                    is AutomationManager.AutomationState.Error -> finish(Phase.ERROR, s.message)
                    AutomationManager.AutomationState.Idle -> if (_state.value.phase == Phase.TEST) finish(Phase.STOPPED, null)
                    else -> Unit
                }
            }
        }
    }

    private fun finish(phase: Phase, message: String?) {
        Log.d("DayRunCoordinator", "day run -> $phase ${message ?: ""}")
        mark(null)
        _state.update { it.copy(phase = phase, message = message) }
        when (phase) {
            Phase.DONE -> Alerts.done(context)
            Phase.ERROR -> Alerts.needYou(context)
            else -> Unit
        }
        restoreChimes()
        watcher?.cancel()
    }

    private fun restoreChimes() {
        daily.chimeOnComplete = true
        automation.chimeOnComplete = true
    }
}
