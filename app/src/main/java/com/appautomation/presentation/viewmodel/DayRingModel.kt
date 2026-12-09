package com.appautomation.presentation.viewmodel

import com.appautomation.domain.daily.DailyRunPlanner
import com.appautomation.domain.daily.DailyTestPlan
import com.appautomation.domain.daily.DayProgress
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.Stage
import com.appautomation.domain.daily.StageTimes
import com.appautomation.presentation.ui.components.label
import com.appautomation.service.AutomationManager
import com.appautomation.service.DayRunCoordinator
import com.appautomation.service.daily.DailyRunState

/** Everything the big ring on "Hari ini" shows (owner, 29 Nov: one button for the whole day). */
data class DayRingUi(
    val mode: Mode = Mode.LOADING,
    val fraction: Float = 0f,
    val title: String = "",
    val subtitle: String = "",
    val footnote: String? = null,
    val stages: List<StageRow> = emptyList(),
    val problems: Int = 0,
    /** What is being worked on right now ("Install baru · Platinum"); running and paused only. */
    val now: String? = null,
    /** "Berikutnya: OREBITRA"; null on the last item. */
    val next: String? = null,
    /** Shown in full below the ring — inside it, long reasons were cut off at font scale 1.3. */
    val pauseReason: String? = null,
    /** Done: apps of this run's Test that did not pass ("Yang perlu kamu"). */
    val testsFailed: Int = 0,
    /** Mode Malam big number, running and paused only: "Install baru", "Kas Warung", 4 to 12 (item being worked, stage-wide). */
    val stage: String? = null,
    val app: String? = null,
    val count: Pair<Int, Int>? = null
) {
    enum class Mode { LOADING, IDLE, NOTHING_LEFT, RUNNING, PAUSED, DONE, ENDED }
    /** [fraction] = share of the stage already handled (done, failed or manual) — fills its segment. */
    data class StageRow(val label: String, val detail: String, val state: DayProgress.StageState?, val fraction: Float = 0f)
}

/** Pure mapping from the run engines' states to the ring; kept out of Compose so it stays readable. */
object DayRingModel {

    fun build(
        today: TodayUiState,
        day: DayRunCoordinator.State,
        daily: DailyRunState,
        auto: AutomationManager.AutomationState,
        testLeft: Int?,
        testDurationMs: Long
    ): DayRingUi {
        val dailyStatus = { taskId: String, fallback: RunStatus -> daily.results[taskId]?.status ?: fallback }
        val stageRows = Stage.values().mapNotNull { stage ->
            val tasks = today.tasksOf(stage)
            if (tasks.isEmpty()) return@mapNotNull null
            val statuses = tasks.map { dailyStatus(it.id, today.status(it)) }
            val active = daily.isActive && daily.stage == stage
            val handled = statuses.count { it != RunStatus.PENDING && it != RunStatus.RUNNING }
            DayRingUi.StageRow(
                stage.label(), took(day, stage.name, "${statuses.count { it == RunStatus.DONE }}/${tasks.size}"),
                DayProgress.stageState(statuses, active), handled.toFloat() / tasks.size
            )
        }
        val testRunning = auto as? AutomationManager.AutomationState.Running
        val testRow = when {
            day.phase == DayRunCoordinator.Phase.TEST && testRunning != null ->
                DayRingUi.StageRow(
                    "Test semua", "${testRunning.completedCount}/${testRunning.totalCount}", DayProgress.StageState.RUNNING,
                    if (testRunning.totalCount > 0) testRunning.completedCount.toFloat() / testRunning.totalCount else 0f
                )
            // Done: count apps that PASSED (testLeft = installed web apps still untested, i.e. the ones that failed).
            day.phase == DayRunCoordinator.Phase.DONE && day.testTotal > 0 && testLeft != null -> {
                val failed = testLeft.coerceAtMost(day.testTotal)
                DayRingUi.StageRow(
                    "Test semua", took(day, StageTimes.TEST, "${day.testTotal - failed}/${day.testTotal}"),
                    if (failed > 0) DayProgress.StageState.DONE_WITH_PROBLEMS else DayProgress.StageState.DONE, 1f
                )
            }
            testLeft == null -> DayRingUi.StageRow("Test semua", "…", DayProgress.StageState.PENDING)
            testLeft == 0 -> DayRingUi.StageRow("Test semua", "sudah semua", DayProgress.StageState.DONE, 1f)
            else -> DayRingUi.StageRow("Test semua", "$testLeft app", DayProgress.StageState.PENDING)
        }
        val stages = stageRows + testRow
        val failedTests = if (day.phase == DayRunCoordinator.Phase.DONE && day.testTotal > 0) (testLeft ?: 0).coerceAtMost(day.testTotal) else 0
        val problems = failedTests + today.actionable.count {
            val s = dailyStatus(it.id, today.status(it)); s == RunStatus.FAILED || s == RunStatus.NEEDS_MANUAL
        }

        // Paused (operator or auto) — the ring turns amber with the reason.
        val autoPaused = auto as? AutomationManager.AutomationState.Paused
        if (daily.phase == DailyRunState.Phase.PAUSED || autoPaused != null) {
            // Operator pause has no reason: no strip, the title and the Lanjutkan button already say it.
            val reason = daily.pauseReason ?: autoPaused?.reason
            return DayRingUi(
                DayRingUi.Mode.PAUSED, running(day, daily, testRunning, testLeft, testDurationMs).first, "Dijeda",
                if (daily.isActive) count(daily.progress.finished, daily.progress.total) else "", null, stages, problems,
                now = if (daily.isActive) dailyNow(daily) else autoPaused?.appName?.takeIf { it.isNotBlank() }?.let { "Test · $it" }, pauseReason = reason,
                stage = if (daily.isActive) daily.current?.stage?.label() else "Test semua",
                app = if (daily.isActive) dailyApp(daily) else autoPaused?.appName?.takeIf { it.isNotBlank() },
                count = if (daily.isActive) stageCount(today, daily, dailyStatus) else null
            )
        }
        if (day.isActive || daily.isActive || testRunning != null) {
            val (fraction, remaining) = running(day, daily, testRunning, testLeft, testDurationMs)
            val sub = when {
                testRunning != null -> count(testRunning.completedCount, testRunning.totalCount)
                daily.isActive -> count(daily.progress.finished, daily.progress.total)
                else -> day.message ?: "Menyiapkan…"
            }
            val now = when {
                testRunning != null -> "Test · ${testRunning.currentApp.appName}"
                daily.isActive -> dailyNow(daily)
                else -> null
            }
            val nextName = when {
                testRunning != null -> testRunning.queue.firstOrNull()?.appName
                daily.isActive -> daily.items.getOrNull(daily.index + 1)?.task?.let { it.appName.ifBlank { it.packageName } }
                else -> null
            }
            return DayRingUi(
                DayRingUi.Mode.RUNNING, fraction, "${(fraction * 100).toInt()}%", sub, "sisa ± ${DailyTestPlan.formatDuration(remaining)}", stages, problems,
                now = now, next = nextName?.let { "Berikutnya: $it" },
                stage = when {
                    testRunning != null -> "Test semua"
                    daily.isActive -> daily.current?.stage?.label()
                    else -> null
                },
                app = when {
                    testRunning != null -> testRunning.currentApp.appName
                    daily.isActive -> dailyApp(daily)
                    else -> null
                },
                count = when {
                    testRunning != null -> (testRunning.completedCount + 1).coerceAtMost(testRunning.totalCount) to testRunning.totalCount
                    daily.isActive -> stageCount(today, daily, dailyStatus)
                    else -> null
                }
            )
        }
        when (day.phase) {
            DayRunCoordinator.Phase.DONE -> return DayRingUi(
                DayRingUi.Mode.DONE, 1f, "Selesai",
                if (problems > 0) "$problems perlu dicek" else "Semua beres hari ini",
                "Ketuk untuk tutup", stages, problems, testsFailed = failedTests
            )
            DayRunCoordinator.Phase.STOPPED, DayRunCoordinator.Phase.ERROR -> return DayRingUi(
                DayRingUi.Mode.ENDED, 0f, if (day.phase == DayRunCoordinator.Phase.STOPPED) "Dihentikan" else "Terhenti",
                day.message ?: "Tutup, lalu tekan MULAI lagi", "Ketuk untuk tutup", stages, problems
            )
            else -> Unit
        }
        if (today.loading) return DayRingUi(DayRingUi.Mode.LOADING, stages = stages)
        val dailyLeft = DailyRunPlanner.plan(today.tasks, today.effective).size
        if (dailyLeft == 0 && testLeft == 0) {
            return DayRingUi(DayRingUi.Mode.NOTHING_LEFT, 1f, "Beres", "Tidak ada yang tersisa hari ini", null, stages, problems)
        }
        val estimate = DayProgress.estimateMs(dailyLeft, testLeft ?: 0, testDurationMs)
        return DayRingUi(DayRingUi.Mode.IDLE, 0f, "MULAI", "kerja hari ini", "± ${DailyTestPlan.formatDuration(estimate)}", stages, problems)
    }

    /** Done: "3/3 · 18 mnt", the active time the stage took (Fase 3 P2); stages that did not run keep "3/3". */
    private fun took(day: DayRunCoordinator.State, key: String, detail: String): String {
        if (day.phase != DayRunCoordinator.Phase.DONE) return detail
        val ms = day.stageMs[key] ?: return detail
        // Non-breaking inside the duration: on a narrow row it wraps after "·", never inside "1 jam 5 mnt".
        return "$detail · ${DailyTestPlan.formatDuration(ms).replace(' ', '\u00A0')}"
    }

    /** "3/12" — the item being worked on, so it never reads 0/12 while busy. */
    private fun count(finished: Int, total: Int) = "${(finished + 1).coerceAtMost(total)}/$total"

    private fun dailyNow(daily: DailyRunState): String? {
        val item = daily.current ?: return null
        return "${item.stage.label()} · ${item.task.appName.ifBlank { item.task.packageName }}"
    }

    private fun dailyApp(daily: DailyRunState): String? = daily.current?.task?.let { it.appName.ifBlank { it.packageName } }

    /**
     * "4/12" across the whole stage = the stage row's DONE count + 1 (the item being worked on), so the big
     * number is always exactly one ahead of the row below it — also on a retry of a failed task (review).
     */
    private fun stageCount(today: TodayUiState, daily: DailyRunState, status: (String, RunStatus) -> RunStatus): Pair<Int, Int>? {
        val stage = daily.current?.stage ?: return null
        val tasks = today.tasksOf(stage)
        if (tasks.isEmpty()) {
            val planned = daily.items.filter { it.stage == stage }
            return (planned.indexOf(daily.current) + 1).coerceIn(1, planned.size.coerceAtLeast(1)) to planned.size
        }
        val done = tasks.count { status(it.id, today.status(it)) == RunStatus.DONE }
        return (done + 1).coerceAtMost(tasks.size) to tasks.size
    }

    /** Progres screen: one shift-board row per stage of this run (handled/total, running amber, problems orange). */
    fun runStageRows(state: DailyRunState, finished: Boolean): List<DayRingUi.StageRow> =
        state.items.map { it.stage }.distinct().map { stage ->
            val statuses = state.items.filter { it.stage == stage }.distinctBy { it.task.id }.map { state.results[it.task.id]?.status ?: RunStatus.PENDING }
            val handled = statuses.count { it != RunStatus.PENDING && it != RunStatus.RUNNING }
            val problems = statuses.any { it == RunStatus.FAILED || it == RunStatus.NEEDS_MANUAL }
            val st = when {
                !finished && stage == state.stage -> DayProgress.StageState.RUNNING
                handled == statuses.size -> if (problems) DayProgress.StageState.DONE_WITH_PROBLEMS else DayProgress.StageState.DONE
                else -> DayProgress.StageState.PENDING
            }
            DayRingUi.StageRow(stage.label(), "${statuses.count { it == RunStatus.DONE }}/${statuses.size}", st, handled.toFloat() / statuses.size)
        }

    private fun running(
        day: DayRunCoordinator.State, daily: DailyRunState, testRunning: AutomationManager.AutomationState.Running?,
        testLeft: Int?, testDurationMs: Long
    ): Pair<Float, Long> {
        val inTest = day.phase == DayRunCoordinator.Phase.TEST || (testRunning != null && !daily.isActive)
        val dailyTotal = if (day.isActive) day.dailyTotal else daily.progress.total
        val dailyFinished = if (inTest) dailyTotal else daily.progress.finished
        val testTotal = testRunning?.totalCount ?: if (day.phase == DayRunCoordinator.Phase.TEST) day.testTotal else if (day.isActive) (testLeft ?: 0) else 0
        val testFinished = testRunning?.completedCount ?: 0
        val input = DayProgress.Input(dailyTotal, dailyFinished, testTotal, testFinished, if (day.testDurationMs > 0) day.testDurationMs else testDurationMs)
        return DayProgress.fraction(input) to DayProgress.remainingMs(input)
    }
}
