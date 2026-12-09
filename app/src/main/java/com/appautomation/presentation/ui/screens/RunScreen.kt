package com.appautomation.presentation.ui.screens

import com.appautomation.domain.daily.DayProgress
import com.appautomation.presentation.ui.components.night.BigCount
import com.appautomation.presentation.ui.components.night.BigWord
import com.appautomation.presentation.ui.components.night.StageSegments
import com.appautomation.presentation.ui.components.night.SummaryRows
import com.appautomation.presentation.viewmodel.DayRingUi
import androidx.compose.ui.graphics.StrokeCap
import com.appautomation.presentation.ui.theme.ButtonShape
import com.appautomation.presentation.ui.components.night.SecondaryButton
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.Stage
import com.appautomation.presentation.ui.components.RunButton
import com.appautomation.presentation.ui.components.StatusChip
import com.appautomation.presentation.ui.components.TaskCard
import com.appautomation.presentation.ui.components.label
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.RunViewModel
import com.appautomation.service.AutomationForegroundService
import com.appautomation.service.AutomationManager
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.service.daily.DailyRunState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Progress for whatever is running: the daily pipeline, or a Test/Rating batch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunScreen(
    viewModel: RunViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit
) {
    val t = AppTheme.tokens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val daily by viewModel.dailyState.collectAsStateWithLifecycle()
    val automation by viewModel.automationState.collectAsStateWithLifecycle()
    var confirmStop by remember { mutableStateOf(false) }

    fun stopService() = context.stopService(Intent(context, AutomationForegroundService::class.java))
    val showDaily = viewModel.showDaily(daily, automation)
    fun leave() {
        // Leaving a finished summary (back arrow or Selesai) acknowledges it for both engines.
        if (!daily.isActive) viewModel.dismissFinished()
        onNavigateBack()
    }

    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink),
                title = { Text("Progres", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = { leave() }) { Icon(Icons.Default.ArrowBack, contentDescription = "Kembali", tint = t.ink) } }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                showDaily -> DailyRunContent(
                    state = daily,
                    onPause = { viewModel.pause() },
                    onResume = { viewModel.resume() },
                    onStop = { confirmStop = true },
                    onDone = { leave() },
                    onRetryFailed = {
                        scope.launch {
                            when (val r = viewModel.retryFailed()) {
                                DailyRunManager.StartResult.Started -> context.startForegroundService(Intent(context, AutomationForegroundService::class.java))
                                is DailyRunManager.StartResult.Error -> Toast.makeText(context, r.message, Toast.LENGTH_LONG).show()
                                else -> Toast.makeText(context, "Tidak ada yang bisa diulang", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
                else -> LegacyContent(
                    state = automation,
                    onPause = { viewModel.pause() },
                    onResume = { viewModel.resume() },
                    onStop = { viewModel.stop(); stopService(); leave() },
                    onDone = { leave() }
                )
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Hentikan proses?") },
            text = { Text("Task yang sedang berjalan kembali ke \"Belum\". Yang sudah selesai tetap tersimpan.") },
            confirmButton = {
                Button(
                    shape = ButtonShape,
                    onClick = { confirmStop = false; viewModel.stop() },
                    colors = ButtonDefaults.buttonColors(containerColor = t.danger)
                ) { Text("Hentikan") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Lanjutkan") } }
        )
    }
}

@Composable
internal fun DailyRunContent(
    state: DailyRunState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onDone: () -> Unit,
    onRetryFailed: () -> Unit
) {
    val t = AppTheme.tokens
    val p = state.progress
    val finished = state.phase == DailyRunState.Phase.COMPLETED || state.phase == DailyRunState.Phase.STOPPED || state.phase == DailyRunState.Phase.ERROR

    // Elapsed time of the current sub-step, ticking once a second.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.isActive) { while (state.isActive) { delay(1000); now = System.currentTimeMillis() } }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = AppSpace.gutter, vertical = AppSpace.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            item {
                // Mode Malam (spec rombak §7): the same production counter as Hari ini, no brand block.
                val paused = state.phase == DailyRunState.Phase.PAUSED || state.phase == DailyRunState.Phase.PAUSING
                Column(Modifier.fillMaxWidth().padding(top = AppSpace.sm)) {
                    if (finished) {
                        val title = when (state.phase) {
                            DailyRunState.Phase.COMPLETED -> "Selesai"
                            DailyRunState.Phase.STOPPED -> "Dihentikan"
                            else -> "Terhenti"
                        }
                        val color = when {
                            state.phase == DailyRunState.Phase.ERROR -> t.danger
                            state.phase == DailyRunState.Phase.STOPPED || p.failed > 0 || p.manual > 0 -> t.warn
                            else -> t.ok
                        }
                        BigWord(title.uppercase(), color)
                        Text("${p.done} selesai · ${p.failed} gagal · ${p.manual} perlu manual", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    } else {
                        val label = when (state.phase) {
                            DailyRunState.Phase.PAUSED -> if (state.pauseReason != null) "DIJEDA OTOMATIS" else "DIJEDA"
                            DailyRunState.Phase.PAUSING -> "MENJEDA…"
                            else -> (state.stage?.label() ?: "Memulai").uppercase()
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing * 12),
                            color = if (paused) t.warn else t.cta
                        )
                        BigCount(p.finished, p.total, Modifier.padding(top = AppSpace.xs))
                        Text("task selesai · ${p.percent}%", style = MaterialTheme.typography.labelLarge, color = t.muted)
                        val current = state.current?.task
                        if (current != null) {
                            Text(current.appName.ifBlank { current.packageName }, style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.padding(top = AppSpace.md))
                            val stepSec = ((now - state.stepStartedAt) / 1000).coerceAtLeast(0)
                            Text("${state.stepLabel} · ${formatTime(stepSec * 1000)}", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                        }
                    }
                    if (state.phase == DailyRunState.Phase.PAUSED && state.pauseReason != null) {
                        // What the operator must fix before "Lanjutkan" (screen locked, no internet, …).
                        Text(
                            state.pauseReason, style = MaterialTheme.typography.titleSmall, color = t.onWarnSoft,
                            modifier = Modifier.padding(top = AppSpace.md).fillMaxWidth().background(t.warnSoft, RoundedCornerShape(AppRadius.control)).padding(AppSpace.md)
                        )
                    }
                    if (state.phase == DailyRunState.Phase.ERROR && state.errorMessage != null) {
                        Text(state.errorMessage, style = MaterialTheme.typography.bodyMedium, color = t.danger, modifier = Modifier.padding(top = AppSpace.xs))
                    }
                    val rows = stageRows(state, finished)
                    StageSegments(rows, Modifier.padding(top = AppSpace.xl))
                    SummaryRows(rows, Modifier.padding(top = AppSpace.sm))
                }
            }
            if (finished && (p.failed > 0 || p.manual > 0)) {
                item {
                    RunButton(title = "Coba lagi yang gagal", subtitle = "${p.failed} gagal · ${p.manual} perlu manual", onClick = onRetryFailed)
                }
            }
            // The end-of-run sweep can queue a task twice: one row per task (duplicate keys crash LazyColumn).
            items(state.items.distinctBy { it.task.id }, key = { it.task.id }) { item ->
                val status = state.results[item.task.id]?.status ?: RunStatus.PENDING
                TaskCard(
                    title = item.task.appName.ifBlank { item.task.packageName },
                    subtitle = "${item.stage.label()} · ${item.task.packageName}",
                    status = status,
                    reason = state.reasons[item.task.id]
                )
            }
            item { Spacer(Modifier.height(AppSpace.xl)) }
        }
        Row(
            Modifier.fillMaxWidth().padding(AppSpace.gutter),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            when {
                finished -> SecondaryButton(onClick = onDone, modifier = Modifier.weight(1f).height(AppSpace.touch)) { Text("Tutup") }
                state.phase == DailyRunState.Phase.PAUSED -> {
                    Button(
                        shape = ButtonShape, onClick = onResume, colors = ButtonDefaults.buttonColors(containerColor = t.cta, contentColor = t.onCta),
                        modifier = Modifier.weight(1f).height(AppSpace.touch)
                    ) {
                        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(AppSpace.sm)); Text("Lanjutkan")
                    }
                    SecondaryButton(onClick = onStop, contentColor = t.danger, modifier = Modifier.weight(1f).height(AppSpace.touch)) { Text("Hentikan") }
                }
                else -> {
                    SecondaryButton(onClick = onPause, enabled = state.phase == DailyRunState.Phase.RUNNING, modifier = Modifier.weight(1f).height(AppSpace.touch)) {
                        Icon(Icons.Default.Pause, null); Spacer(Modifier.width(AppSpace.sm)); Text("Jeda")
                    }
                    SecondaryButton(onClick = onStop, contentColor = t.danger, modifier = Modifier.weight(1f).height(AppSpace.touch)) {
                        Icon(Icons.Default.Stop, null); Spacer(Modifier.width(AppSpace.sm)); Text("Hentikan")
                    }
                }
            }
        }
    }
}

/** One shift-board row per stage of this run: handled/total, running stage amber, problems orange. */
private fun stageRows(state: DailyRunState, finished: Boolean): List<DayRingUi.StageRow> =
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

// ---------------------------------------------------------------------------------------------
// Legacy Test / Rating batch states (previously MonitoringScreen), restyled with the tokens.
// ---------------------------------------------------------------------------------------------

@Composable
private fun LegacyContent(
    state: AutomationManager.AutomationState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onDone: () -> Unit
) {
    val t = AppTheme.tokens
    Column(Modifier.fillMaxSize().padding(AppSpace.gutter)) {
        when (state) {
            is AutomationManager.AutomationState.Running -> {
                HeroCard(
                    title = state.currentApp.appName,
                    subtitle = "Test · sisa ${formatTime(state.remainingTimeMillis)} · ${state.completedCount}/${state.totalCount} selesai",
                    fraction = if (state.currentApp.durationMillis > 0) (1f - state.remainingTimeMillis.toFloat() / state.currentApp.durationMillis).coerceIn(0f, 1f) else 0f
                )
                Spacer(Modifier.height(AppSpace.md))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = AppSpace.xs)) {
                    Icon(Icons.Default.TouchApp, null, tint = t.muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(AppSpace.sm))
                    Text("Interaksi acak aktif (tap, swipe, scroll tiap 0,5 dtk)", style = MaterialTheme.typography.bodySmall, color = t.muted)
                }
                Spacer(Modifier.height(AppSpace.lg))
                if (state.queue.isNotEmpty()) {
                    Text("Berikutnya", style = MaterialTheme.typography.titleMedium, color = t.ink)
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = AppSpace.sm), verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                        items(state.queue) { app ->
                            TaskCard(title = app.appName, subtitle = "${app.durationMillis / 60000} menit", status = RunStatus.PENDING)
                        }
                    }
                } else Spacer(Modifier.weight(1f))
                Controls(paused = false, onPause = onPause, onResume = onResume, onStop = onStop)
            }
            is AutomationManager.AutomationState.Paused -> {
                HeroCard(
                    title = if (state.reason != null) "Dijeda otomatis" else "Dijeda",
                    subtitle = state.reason ?: "Test menunggu — tekan Lanjutkan",
                    fraction = null
                )
                Spacer(Modifier.weight(1f))
                Controls(paused = true, onPause = onPause, onResume = onResume, onStop = onStop)
            }
            is AutomationManager.AutomationState.RatingRunning -> {
                HeroCard(title = state.currentApp.appName, subtitle = "Rating · ${state.completedCount}/${state.totalCount} selesai", fraction = if (state.totalCount > 0) state.completedCount.toFloat() / state.totalCount else 0f, icon = Icons.Default.Star)
                Spacer(Modifier.weight(1f))
                SecondaryButton(onClick = onStop, contentColor = t.danger, modifier = Modifier.fillMaxWidth().height(AppSpace.touch)) { Text("Hentikan") }
            }
            is AutomationManager.AutomationState.Completed -> Finished("Test selesai", "${state.completedCount} dari ${state.totalCount} app berhasil", onDone)
            is AutomationManager.AutomationState.RatingCompleted -> Finished("Rating selesai", "${state.completedCount} dari ${state.totalCount} app berhasil", onDone)
            is AutomationManager.AutomationState.Error -> Finished("Terhenti karena error", state.message, onStop, Look.ERROR)
            AutomationManager.AutomationState.Idle -> Finished("Tidak ada yang berjalan", "Mulai dari layar Hari ini atau Test.", onDone, Look.IDLE)
        }
    }
}

@Composable
private fun HeroCard(title: String, subtitle: String, fraction: Float?, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    val t = AppTheme.tokens
    // Night surface, no brand block: amber only for the progress that is moving now.
    Column(Modifier.fillMaxWidth().padding(top = AppSpace.sm)) {
        if (icon != null) Icon(icon, null, tint = t.cta, modifier = Modifier.size(28.dp).padding(bottom = AppSpace.xs))
        Text(title, style = MaterialTheme.typography.headlineMedium, color = t.ink)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = t.muted, modifier = Modifier.padding(top = AppSpace.xs))
        if (fraction != null) {
            Spacer(Modifier.height(AppSpace.lg))
            LinearProgressIndicator(progress = fraction, color = t.cta, trackColor = t.line, strokeCap = StrokeCap.Round, modifier = Modifier.fillMaxWidth().height(6.dp))
        }
    }
}

@Composable
private fun Controls(paused: Boolean, onPause: () -> Unit, onResume: () -> Unit, onStop: () -> Unit) {
    val t = AppTheme.tokens
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpace.md)) {
        if (paused) Button(shape = ButtonShape, onClick = onResume, colors = ButtonDefaults.buttonColors(containerColor = t.cta, contentColor = t.onCta), modifier = Modifier.weight(1f).height(AppSpace.touch)) { Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(AppSpace.sm)); Text("Lanjutkan") }
        else SecondaryButton(onClick = onPause, modifier = Modifier.weight(1f).height(AppSpace.touch)) { Icon(Icons.Default.Pause, null); Spacer(Modifier.width(AppSpace.sm)); Text("Jeda") }
        SecondaryButton(onClick = onStop, contentColor = t.danger, modifier = Modifier.weight(1f).height(AppSpace.touch)) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(AppSpace.sm)); Text("Hentikan") }
    }
}

private enum class Look { DONE, ERROR, IDLE }

@Composable
private fun Finished(title: String, body: String, onDone: () -> Unit, look: Look = Look.DONE) {
    val t = AppTheme.tokens
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        // A green tick on an error read as success (analisa 6 Des §5).
        when (look) {
            Look.DONE -> Icon(Icons.Default.CheckCircle, null, tint = t.ok, modifier = Modifier.size(48.dp))
            Look.ERROR -> Icon(Icons.Default.ErrorOutline, null, tint = t.danger, modifier = Modifier.size(48.dp))
            Look.IDLE -> Icon(Icons.Default.HourglassEmpty, null, tint = t.muted, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(AppSpace.lg))
        Text(title, style = MaterialTheme.typography.headlineMedium, color = t.ink)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = t.muted, modifier = Modifier.padding(top = AppSpace.xs))
        Spacer(Modifier.height(AppSpace.xl))
        SecondaryButton(onClick = onDone, modifier = Modifier.fillMaxWidth().height(AppSpace.touch)) { Text("Tutup") }
    }
}

fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60)
}
