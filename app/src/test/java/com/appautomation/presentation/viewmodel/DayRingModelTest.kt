package com.appautomation.presentation.viewmodel

import com.appautomation.data.model.AppTask
import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import com.appautomation.domain.daily.DayProgress
import com.appautomation.domain.daily.PlannedItem
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.Stage
import com.appautomation.domain.daily.TaskProgress
import com.appautomation.service.AutomationManager
import com.appautomation.service.DayRunCoordinator
import com.appautomation.service.daily.DailyRunState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayRingModelTest {

    private val minute = 60_000L
    private fun task(id: String, type: TaskType) = DailyTask(id = id, date = "2026-11-29", appName = id, packageName = "p.$id", taskType = type)
    private val tasks = listOf(task("del", TaskType.DELETE_APP), task("ins", TaskType.TEST_APP), task("rate", TaskType.RATE_APP))
    private fun today(done: Set<String> = emptySet()) = TodayUiState(
        loading = false, tasks = tasks,
        effective = tasks.associate { it.id to TaskProgress(if (it.id in done) RunStatus.DONE else RunStatus.PENDING) }
    )

    @Test fun `idle shows MULAI with a time estimate and every stage`() {
        val ui = DayRingModel.build(today(), DayRunCoordinator.State(), DailyRunState(), AutomationManager.AutomationState.Idle, testLeft = 10, testDurationMs = minute)
        assertEquals(DayRingUi.Mode.IDLE, ui.mode)
        assertEquals("MULAI", ui.title)
        // 3 daily x 90 s + 10 tests x 66 s = 930 s = 15 min
        assertEquals("± 15 mnt", ui.footnote)
        assertEquals(listOf("Hapus", "Install baru", "Rating", "Test semua"), ui.stages.map { it.label })
        assertEquals("10 app", ui.stages.last().detail)
    }

    @Test fun `nothing left when all daily tasks are done and every app was tested`() {
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), DayRunCoordinator.State(), DailyRunState(), AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals(DayRingUi.Mode.NOTHING_LEFT, ui.mode)
    }

    @Test fun `daily phase shows the current stage and a percentage`() {
        val items = tasks.map { PlannedItem(it, if (it.taskType == TaskType.DELETE_APP) Stage.UNINSTALL else if (it.taskType == TaskType.TEST_APP) Stage.INSTALL else Stage.RATE) }
        val daily = DailyRunState(phase = DailyRunState.Phase.RUNNING, items = items, index = 1, results = mapOf("del" to TaskProgress(RunStatus.DONE), "ins" to TaskProgress(RunStatus.RUNNING)))
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 3)
        val ui = DayRingModel.build(today(), day, daily, AutomationManager.AutomationState.Idle, testLeft = 10, testDurationMs = minute)
        assertEquals(DayRingUi.Mode.RUNNING, ui.mode)
        assertEquals("Install baru · ins", ui.now)
        assertEquals("2/3", ui.subtitle)
        assertEquals("Berikutnya: rate", ui.next)
        assertTrue(ui.title.endsWith("%"))
        assertEquals(DayProgress.StageState.RUNNING, ui.stages.first { it.label == "Install baru" }.state)
        assertEquals(DayProgress.StageState.DONE, ui.stages.first { it.label == "Hapus" }.state)
    }

    @Test fun `test phase counts apps and the auto-pause reason turns it amber`() {
        val app = AppTask("p.x", "X", minute)
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.TEST, dailyTotal = 3, testTotal = 10, testDurationMs = minute)
        val running = AutomationManager.AutomationState.Running(app, 30_000, 0, emptyList(), completedCount = 4, totalCount = 10)
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), running, 6, minute)
        assertEquals("Test · X", ui.now)
        assertEquals("5/10", ui.subtitle)
        assertEquals("4/10", ui.stages.last().detail)
        assertEquals(null, ui.next)

        val paused = DayRingModel.build(today(), day, DailyRunState(), AutomationManager.AutomationState.Paused("Layar terkunci — buka kunci HP, lalu tekan Lanjutkan"), 6, minute)
        assertEquals(DayRingUi.Mode.PAUSED, paused.mode)
        assertEquals("Dijeda", paused.title)
        assertEquals("Layar terkunci — buka kunci HP, lalu tekan Lanjutkan", paused.pauseReason)
        assertTrue(paused.subtitle.isEmpty() || !paused.subtitle.contains("Layar terkunci"))
    }

    @Test fun `test phase names the next app from the queue`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.TEST, testTotal = 3, testDurationMs = minute)
        val running = AutomationManager.AutomationState.Running(
            AppTask("p.a", "Alpha", minute), 30_000, 0, listOf(AppTask("p.b", "Beta", minute), AppTask("p.c", "Gamma", minute)), 0, 3
        )
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), running, 3, minute)
        assertEquals("Test · Alpha", ui.now)
        assertEquals("Berikutnya: Beta", ui.next)
    }

    @Test fun `last daily item has no next and a paused daily run keeps the app it stopped on`() {
        val items = tasks.map { PlannedItem(it, Stage.INSTALL) }
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 3)
        val last = DailyRunState(phase = DailyRunState.Phase.RUNNING, items = items, index = 2)
        val ui = DayRingModel.build(today(), day, last, AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals("Install baru · rate", ui.now)
        assertEquals(null, ui.next)

        val paused = last.copy(phase = DailyRunState.Phase.PAUSED, pauseReason = "Memori HP tinggal 343 MB — tutup app lain, lalu tekan Lanjutkan")
        val p = DayRingModel.build(today(), day, paused, AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals(DayRingUi.Mode.PAUSED, p.mode)
        assertEquals("Memori HP tinggal 343 MB — tutup app lain, lalu tekan Lanjutkan", p.pauseReason)
        assertEquals("Install baru · rate", p.now)
    }

    @Test fun `paused test names the app it stopped on, auto or operator`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.TEST, testTotal = 3, testDurationMs = minute)
        val auto = DayRingModel.build(today(), day, DailyRunState(), AutomationManager.AutomationState.Paused("Layar terkunci", appName = "Beta"), 3, minute)
        assertEquals("Test · Beta", auto.now)
        val operator = DayRingModel.build(today(), day, DailyRunState(), AutomationManager.AutomationState.Paused(appName = "Beta"), 3, minute)
        assertEquals("Test · Beta", operator.now)
        assertEquals(null, operator.pauseReason)
    }

    @Test fun `operator pause has no reason strip`() {
        val items = tasks.map { PlannedItem(it, Stage.INSTALL) }
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 3)
        val paused = DailyRunState(phase = DailyRunState.Phase.PAUSED, items = items, index = 1)
        val ui = DayRingModel.build(today(), day, paused, AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals(DayRingUi.Mode.PAUSED, ui.mode)
        assertEquals(null, ui.pauseReason)
        assertEquals("1/3", ui.subtitle)   // nothing finished yet
    }

    @Test fun `done shows how many tasks need a look`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DONE, dailyTotal = 3, testTotal = 10)
        val t = today().copy(effective = mapOf("del" to TaskProgress(RunStatus.DONE), "ins" to TaskProgress(RunStatus.NEEDS_MANUAL), "rate" to TaskProgress(RunStatus.DONE)))
        val ui = DayRingModel.build(t, day, DailyRunState(), AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals(DayRingUi.Mode.DONE, ui.mode)
        assertEquals("1 perlu dicek", ui.subtitle)
    }

    // A71 29 Nov: 4 of 23 apps failed the test, yet the ring read "Test semua 23/23" with a green tick.
    @Test fun `done counts only apps that passed and flags the rest`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DONE, testTotal = 23)
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), AutomationManager.AutomationState.Idle, testLeft = 4, testDurationMs = minute)
        val test = ui.stages.last()
        assertEquals("19/23", test.detail)
        assertEquals(DayProgress.StageState.DONE_WITH_PROBLEMS, test.state)
        assertEquals(4, ui.problems)
        assertEquals("4 perlu dicek", ui.subtitle)
    }

    @Test fun `done adds the time each stage took, only for stages that ran`() {
        val ms = mapOf("UNINSTALL" to 30_000L, "INSTALL" to 18 * minute, "TEST" to 65 * minute)
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DONE, testTotal = 10, stageMs = ms)
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), AutomationManager.AutomationState.Idle, testLeft = 0, testDurationMs = minute)
        assertEquals(listOf("1/1 · < 1 mnt", "1/1 · 18 mnt", "1/1", "10/10 · 1 jam 5 mnt"), ui.stages.map { it.detail.replace('\u00A0', ' ') })
    }

    @Test fun `stage times stay hidden while running`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 3, stageMs = mapOf("UNINSTALL" to minute))
        val ui = DayRingModel.build(today(done = setOf("del")), day, DailyRunState(), AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals("1/1", ui.stages.first().detail)
    }

    // Mode Malam (spec rombak §6): the big "INSTALL 4/12" needs the stage, the app and the count apart.
    @Test fun `running daily splits stage, app and the stage-wide count for the big number`() {
        val more = tasks + listOf(task("ins2", TaskType.TEST_APP), task("ins3", TaskType.TEST_APP))
        val t = TodayUiState(loading = false, tasks = more, effective = more.associate { it.id to TaskProgress(if (it.id == "del" || it.id == "ins") RunStatus.DONE else RunStatus.PENDING) })
        // "ins" was installed on an earlier night: tonight's plan holds only ins2, ins3 and rate.
        val items = listOf(PlannedItem(more.first { it.id == "ins2" }, Stage.INSTALL), PlannedItem(more.first { it.id == "ins3" }, Stage.INSTALL), PlannedItem(more.first { it.id == "rate" }, Stage.RATE))
        val daily = DailyRunState(phase = DailyRunState.Phase.RUNNING, items = items, index = 1, results = mapOf("ins2" to TaskProgress(RunStatus.DONE)))
        val ui = DayRingModel.build(t, DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 3), daily, AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals("Install baru", ui.stage)
        assertEquals("ins3", ui.app)
        assertEquals(3 to 3, ui.count)   // two installs done (one on an earlier night) + the one being worked on
        assertEquals("2/3", ui.stages.first { it.label == "Install baru" }.detail)
        assertEquals(2f / 3f, ui.stages.first { it.label == "Install baru" }.fraction, 0.001f)
        assertEquals(1f, ui.stages.first { it.label == "Hapus" }.fraction, 0.001f)
    }

    @Test fun `running test gives the test stage and the app being tested`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.TEST, testTotal = 10, testDurationMs = minute)
        val running = AutomationManager.AutomationState.Running(AppTask("p.x", "X", minute), 30_000, 0, emptyList(), completedCount = 4, totalCount = 10)
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), running, 6, minute)
        assertEquals("Test semua", ui.stage)
        assertEquals("X", ui.app)
        assertEquals(5 to 10, ui.count)
        assertEquals(0.4f, ui.stages.last().fraction, 0.001f)
    }

    @Test fun `paused keeps the stage and count, idle has none`() {
        val paused = DailyRunState(phase = DailyRunState.Phase.PAUSED, items = listOf(PlannedItem(tasks[1], Stage.INSTALL)), index = 0)
        val p = DayRingModel.build(today(), DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 1), paused, AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals("Install baru", p.stage)
        assertEquals(1 to 1, p.count)
        val idle = DayRingModel.build(today(), DayRunCoordinator.State(), DailyRunState(), AutomationManager.AutomationState.Idle, 10, minute)
        assertEquals(null, idle.stage)
        assertEquals(null, idle.count)
        assertEquals(0f, idle.stages.first().fraction, 0.001f)
    }

    // Review: a retry of one failed install read "12/12" above a row saying "11/12" — big number = DONE + 1.
    @Test fun `big count stays one ahead of the stage row when a failed task is retried`() {
        val two = listOf(task("a", TaskType.TEST_APP), task("b", TaskType.TEST_APP))
        val t = TodayUiState(loading = false, tasks = two, effective = mapOf("a" to TaskProgress(RunStatus.DONE), "b" to TaskProgress(RunStatus.FAILED)))
        val daily = DailyRunState(phase = DailyRunState.Phase.RUNNING, items = listOf(PlannedItem(two[1], Stage.INSTALL)), index = 0)
        val ui = DayRingModel.build(t, DayRunCoordinator.State(phase = DayRunCoordinator.Phase.DAILY, dailyTotal = 1), daily, AutomationManager.AutomationState.Idle, 0, minute)
        assertEquals(2 to 2, ui.count)
        assertEquals("1/2", ui.stages.single { it.label == "Install baru" }.detail)
    }

    @Test fun `test count with an empty queue and on the last app`() {
        val day = DayRunCoordinator.State(phase = DayRunCoordinator.Phase.TEST, testTotal = 3, testDurationMs = minute)
        val last = AutomationManager.AutomationState.Running(AppTask("p.x", "X", minute), 0, 0, emptyList(), completedCount = 3, totalCount = 3)
        assertEquals(3 to 3, DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), last, 0, minute).count)
        val empty = AutomationManager.AutomationState.Running(AppTask("p.x", "X", minute), 0, 0, emptyList(), completedCount = 0, totalCount = 0)
        val ui = DayRingModel.build(today(done = setOf("del", "ins", "rate")), day, DailyRunState(), empty, 0, minute)
        assertEquals(0 to 0, ui.count)
        assertEquals(0f, ui.stages.last().fraction, 0.001f)
    }

    @Test fun `progres stage rows mark the running stage, problems and handled share`() {
        val items = listOf(PlannedItem(tasks[0], Stage.UNINSTALL), PlannedItem(tasks[1], Stage.INSTALL), PlannedItem(tasks[2], Stage.RATE))
        val running = DailyRunState(phase = DailyRunState.Phase.RUNNING, items = items, index = 1, results = mapOf("del" to TaskProgress(RunStatus.DONE)))
        val rows = DayRingModel.runStageRows(running, finished = false)
        assertEquals(listOf(DayProgress.StageState.DONE, DayProgress.StageState.RUNNING, DayProgress.StageState.PENDING), rows.map { it.state })
        assertEquals(listOf(1f, 0f, 0f), rows.map { it.fraction })

        val done = running.copy(phase = DailyRunState.Phase.COMPLETED, results = mapOf("del" to TaskProgress(RunStatus.DONE), "ins" to TaskProgress(RunStatus.FAILED), "rate" to TaskProgress(RunStatus.DONE)))
        val end = DayRingModel.runStageRows(done, finished = true)
        assertEquals(DayProgress.StageState.DONE_WITH_PROBLEMS, end[1].state)
        assertEquals("0/1", end[1].detail)
        assertEquals(1f, end[1].fraction)
    }
}
