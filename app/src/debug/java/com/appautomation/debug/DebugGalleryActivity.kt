package com.appautomation.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import com.appautomation.domain.daily.CardReason
import com.appautomation.domain.daily.DayProgress
import com.appautomation.domain.daily.NeedsYouItem
import com.appautomation.presentation.ui.components.DayRing
import com.appautomation.presentation.ui.components.NeedsYouList
import com.appautomation.presentation.ui.theme.AppAutomationTheme
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.DayRingUi

/**
 * Debug-only screenshot gallery: the end-of-day ring and "Yang perlu kamu" with sample data, so
 * emulator screenshots never need a real day run (the AVD loads the team's real tasks).
 * `adb shell am start -n com.appautomation/.debug.DebugGalleryActivity`
 */
class DebugGalleryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nbsp = { s: String -> s.replace(' ', '\u00A0') }
        val ring = DayRingUi(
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
        val items = listOf(
            NeedsYouItem("1", "Platinum Kasir", "p.1", NeedsYouItem.Group.MANUAL, "Login belum diverifikasi"),
            NeedsYouItem("2", "OREBITRA", "p.2", NeedsYouItem.Group.RETRY, "Install tidak selesai dalam 4 menit"),
            NeedsYouItem("3", "Resep Nusantara", "p.3", NeedsYouItem.Group.NOT_TODAY, "HP ini tidak kompatibel dengan app ini (kata Play Store)"),
            NeedsYouItem("4", "Kas Warung", "p.4", NeedsYouItem.Group.NEEDS_ACCOUNT, CardReason.NEEDS_ACCOUNT),
            NeedsYouItem("5", "Jadwal Sholat Pro", "p.5", NeedsYouItem.Group.RETRY, "Tombol Install tidak ditemukan di Play Store"),
            NeedsYouItem("6", "Catat Utang", "p.6", NeedsYouItem.Group.NEEDS_ACCOUNT, CardReason.NEEDS_ACCOUNT)
        )
        setContent {
            AppAutomationTheme {
                LazyColumn(
                    Modifier.fillMaxSize().background(AppTheme.tokens.background),
                    contentPadding = PaddingValues(horizontal = AppSpace.gutter, vertical = AppSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
                ) {
                    item { DayRing(ring, charging = true, onStart = {}, onOpen = {}, onResume = {}, onDismiss = {}, onRetryProblems = {}) }
                    item { NeedsYouList(items, testsFailed = 2, onOpen = {}) }
                }
            }
        }
    }
}
