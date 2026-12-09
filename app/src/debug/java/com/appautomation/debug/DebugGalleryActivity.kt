package com.appautomation.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import com.appautomation.domain.daily.CardReason
import com.appautomation.domain.daily.DayProgress
import com.appautomation.domain.daily.NeedsYouItem
import com.appautomation.presentation.ui.components.NeedsYouList
import com.appautomation.presentation.ui.components.night.NightDay
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.DayRingUi

/**
 * Debug-only screenshot gallery: "Hari ini" (Mode Malam) in every state with sample data, so
 * emulator screenshots never need a real day run (the AVD loads the team's real tasks).
 * `adb shell am start -n com.appautomation/.debug.DebugGalleryActivity --es mode idle|running|paused|done|demo|progres|progres-done`
 * (demo cycles idle → running 4..7/12 → paused → done every 2.5 s, to watch the transitions).
 */
class DebugGalleryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nbsp = { s: String -> s.replace(' ', '\u00A0') }
        val running = listOf(
            DayRingUi.StageRow("Hapus", "3/3", DayProgress.StageState.DONE, 1f),
            DayRingUi.StageRow("Install baru", "3/12", DayProgress.StageState.RUNNING, 0.25f),
            DayRingUi.StageRow("Rating", "0/11", DayProgress.StageState.PENDING),
            DayRingUi.StageRow("Test semua", "12 app", DayProgress.StageState.PENDING)
        )
        val done = DayRingUi(
            DayRingUi.Mode.DONE, 1f, "Selesai", "5 perlu dicek", "Ketuk untuk tutup",
            listOf(
                DayRingUi.StageRow("Hapus", "3/3 · ${nbsp("2 mnt")}", DayProgress.StageState.DONE),
                DayRingUi.StageRow("Install baru", "9/12 · ${nbsp("18 mnt")}", DayProgress.StageState.DONE_WITH_PROBLEMS),
                DayRingUi.StageRow("Update", "1/1 · ${nbsp("< 1 mnt")}", DayProgress.StageState.DONE),
                DayRingUi.StageRow("Rating", "11/11 · ${nbsp("6 mnt")}", DayProgress.StageState.DONE),
                DayRingUi.StageRow("Test semua", "10/12 · ${nbsp("1 jam 5 mnt")}", DayProgress.StageState.DONE_WITH_PROBLEMS)
            ),
            problems = 5, testsFailed = 2
        )
        val mode = intent.getStringExtra("mode")
        val ring = when (mode) {
            "idle" -> DayRingUi(DayRingUi.Mode.IDLE, 0f, "MULAI", "kerja hari ini", "± 1 jam 10 mnt", running.map { it.copy(state = if (it.label == "Hapus") it.state else DayProgress.StageState.PENDING, fraction = if (it.label == "Hapus") 1f else 0f) }, problems = 2)
            "running" -> DayRingUi(
                DayRingUi.Mode.RUNNING, 0.3f, "30%", "4/26", "sisa ± 38 mnt", running,
                now = "Install baru · Kas Warung", next = "Berikutnya: Resep Nusantara", stage = "Install baru", app = "Kas Warung", count = 4 to 12
            )
            "paused" -> DayRingUi(
                DayRingUi.Mode.PAUSED, 0.3f, "Dijeda", "4/26", null, running,
                now = "Install baru · Kas Warung", pauseReason = "Layar terkunci — buka kunci HP, lalu tekan Lanjutkan",
                stage = "Install baru", app = "Kas Warung", count = 4 to 12
            )
            else -> done
        }
        val items = listOf(
            NeedsYouItem("1", "Platinum Kasir", "p.1", NeedsYouItem.Group.MANUAL, "Login belum diverifikasi"),
            NeedsYouItem("2", "OREBITRA", "p.2", NeedsYouItem.Group.RETRY, "Install tidak selesai dalam 4 menit"),
            NeedsYouItem("3", "Resep Nusantara", "p.3", NeedsYouItem.Group.NOT_TODAY, "HP ini tidak kompatibel dengan app ini (kata Play Store)"),
            NeedsYouItem("4", "Kas Warung", "p.4", NeedsYouItem.Group.NEEDS_ACCOUNT, CardReason.NEEDS_ACCOUNT),
            NeedsYouItem("5", "Jadwal Sholat Pro", "p.5", NeedsYouItem.Group.RETRY, "Tombol Install tidak ditemukan di Play Store"),
            NeedsYouItem("6", "Catat Utang", "p.6", NeedsYouItem.Group.NEEDS_ACCOUNT, CardReason.NEEDS_ACCOUNT)
        )
        setContent {
            var step by remember { mutableIntStateOf(0) }
            if (mode == "demo") LaunchedEffect(Unit) { while (true) { delay(2500); step = (step + 1) % 7 } }
            val shown = if (mode != "demo") ring else when (step) {
                0 -> DayRingUi(DayRingUi.Mode.IDLE, 0f, "MULAI", "kerja hari ini", "± 1 jam 10 mnt", running.map { it.copy(state = if (it.label == "Hapus") it.state else DayProgress.StageState.PENDING, fraction = if (it.label == "Hapus") 1f else 0f) })
                in 1..4 -> DayRingUi(
                    DayRingUi.Mode.RUNNING, 0.3f, "30%", "", "sisa ± 38 mnt",
                    running.map { if (it.label == "Install baru") it.copy(detail = "${step + 2}/12", fraction = (step + 2) / 12f) else it },
                    next = "Berikutnya: Resep Nusantara", stage = "Install baru", app = listOf("Kas Warung", "Resep Nusantara", "Catat Utang", "Jadwal Sholat")[step - 1], count = (step + 3) to 12
                )
                5 -> DayRingUi(DayRingUi.Mode.PAUSED, 0.3f, "Dijeda", "", null, running, pauseReason = "Layar terkunci — buka kunci HP, lalu tekan Lanjutkan", stage = "Install baru", app = "Jadwal Sholat", count = 7 to 12)
                else -> done
            }
            if (mode == "progres" || mode == "progres-done") {
                AppAutomationTheme {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(AppTheme.tokens.background)) {
                        com.appautomation.presentation.ui.screens.DailyRunContent(sampleRun(mode == "progres-done"), {}, {}, {}, {}, {})
                    }
                }
                return@setContent
            }
            AppAutomationTheme {
                LazyColumn(
                    Modifier.fillMaxSize().background(AppTheme.tokens.background),
                    contentPadding = PaddingValues(horizontal = AppSpace.gutter, vertical = AppSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
                ) {
                    item { NightDay(shown, charging = shown.mode != DayRingUi.Mode.RUNNING, onStart = {}, onOpen = {}, onResume = {}, onDismiss = {}, onRetryProblems = {}) }
                    if (shown.mode == DayRingUi.Mode.DONE) item { NeedsYouList(items, testsFailed = 2, onOpen = {}) }
                }
            }
        }
    }

    private fun sampleRun(done: Boolean): com.appautomation.service.daily.DailyRunState {
        fun task(id: String, name: String, type: com.appautomation.data.model.TaskType) =
            com.appautomation.data.model.DailyTask(id = id, date = "2026-12-09", appName = name, packageName = "com.contoh.$id", taskType = type)
        val del = listOf("Kalkulator Zakat", "Doa Harian", "Catatan Kas").mapIndexed { i, n -> task("d$i", n, com.appautomation.data.model.TaskType.DELETE_APP) }
        val ins = listOf("Kas Warung", "Resep Nusantara", "Catat Utang", "Jadwal Sholat", "Platinum Kasir", "OREBITRA").mapIndexed { i, n -> task("i$i", n, com.appautomation.data.model.TaskType.TEST_APP) }
        val rate = listOf("Axolotlku", "Liqaa Taaruf").mapIndexed { i, n -> task("r$i", n, com.appautomation.data.model.TaskType.RATE_APP) }
        val items = del.map { com.appautomation.domain.daily.PlannedItem(it, com.appautomation.domain.daily.Stage.UNINSTALL) } +
            ins.map { com.appautomation.domain.daily.PlannedItem(it, com.appautomation.domain.daily.Stage.INSTALL) } +
            rate.map { com.appautomation.domain.daily.PlannedItem(it, com.appautomation.domain.daily.Stage.RATE) }
        val st = com.appautomation.domain.daily.RunStatus.DONE
        val results = if (done) items.associate { it.task.id to com.appautomation.domain.daily.TaskProgress(st) } +
            mapOf("i4" to com.appautomation.domain.daily.TaskProgress(com.appautomation.domain.daily.RunStatus.NEEDS_MANUAL), "i5" to com.appautomation.domain.daily.TaskProgress(com.appautomation.domain.daily.RunStatus.FAILED))
        else (del + ins.take(3)).associate { it.id to com.appautomation.domain.daily.TaskProgress(st) } + mapOf("i3" to com.appautomation.domain.daily.TaskProgress(com.appautomation.domain.daily.RunStatus.RUNNING))
        return com.appautomation.service.daily.DailyRunState(
            phase = if (done) com.appautomation.service.daily.DailyRunState.Phase.COMPLETED else com.appautomation.service.daily.DailyRunState.Phase.RUNNING,
            items = items, index = 6, stepLabel = "Menunggu Play Store memasang", results = results,
            reasons = if (done) mapOf("i4" to "Login belum diverifikasi", "i5" to "Install tidak selesai dalam 4 menit") else emptyMap(),
            stepStartedAt = System.currentTimeMillis() - 42_000
        )
    }
}
