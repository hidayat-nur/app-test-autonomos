package com.appautomation.presentation.ui.screens

import com.appautomation.presentation.ui.theme.ButtonShape
import com.appautomation.presentation.ui.theme.ctaButtonColors
import com.appautomation.presentation.ui.components.night.SecondaryButton
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appautomation.data.model.DailyTask
import com.appautomation.domain.daily.CardReason
import com.appautomation.domain.daily.RunStatus
import com.appautomation.domain.daily.TaskProgress
import com.appautomation.domain.daily.Stage
import com.appautomation.domain.daily.StageSummary
import com.appautomation.domain.daily.StageToggles
import com.appautomation.presentation.ui.components.CredentialSheet
import com.appautomation.presentation.ui.components.IdentityDialog
import com.appautomation.presentation.ui.components.night.NightDay
import com.appautomation.presentation.ui.components.EmptyState
import com.appautomation.presentation.ui.components.ErrorState
import com.appautomation.presentation.ui.components.OfflineBanner
import com.appautomation.presentation.ui.components.RunButton
import com.appautomation.presentation.ui.components.SkeletonList
import androidx.core.net.toUri
import com.appautomation.data.model.TaskType
import com.appautomation.presentation.ui.components.NeedsYouList
import com.appautomation.presentation.viewmodel.DayRingUi
import com.appautomation.presentation.ui.components.StageHeader
import com.appautomation.presentation.ui.components.SummaryStrip
import com.appautomation.presentation.ui.components.TaskCard
import com.appautomation.presentation.ui.components.label
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.TodayUiState
import com.appautomation.presentation.viewmodel.TodayViewModel
import com.appautomation.service.AutomationForegroundService
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.util.DateKeys
import com.appautomation.util.UrlOpener
import kotlinx.coroutines.launch

/**
 * Home: the day's tasks grouped by pipeline station, one big "Jalankan semua" button,
 * every card carrying its persisted status, manual actions as the second option.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    viewModel: TodayViewModel = hiltViewModel(),
    onNavigateToRun: () -> Unit,
    onNavigateToPermissions: () -> Unit
) {
    val context = LocalContext.current
    val t = AppTheme.tokens
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showStartSheet by remember { mutableStateOf(false) }
    var credentialTask by remember { mutableStateOf<DailyTask?>(null) }
    // Finished stages are folded so the work left is on top; the operator can open them.
    var openedStages by remember { mutableStateOf(setOf<Stage>()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val ring by viewModel.ring.collectAsStateWithLifecycle()
    val charging by viewModel.charging.collectAsStateWithLifecycle()
    val identity by viewModel.identity.collectAsStateWithLifecycle()
    fun handleDayStart(result: com.appautomation.service.DayRunCoordinator.StartResult) {
        when (result) {
            com.appautomation.service.DayRunCoordinator.StartResult.Started ->
                context.startForegroundService(Intent(context, AutomationForegroundService::class.java))
            com.appautomation.service.DayRunCoordinator.StartResult.Busy -> Toast.makeText(context, "Masih ada proses berjalan", Toast.LENGTH_SHORT).show()
            com.appautomation.service.DayRunCoordinator.StartResult.NothingToDo -> Toast.makeText(context, "Tidak ada yang tersisa hari ini", Toast.LENGTH_SHORT).show()
            is com.appautomation.service.DayRunCoordinator.StartResult.Error -> Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }

    fun handleStart(result: DailyRunManager.StartResult) {
        when (result) {
            DailyRunManager.StartResult.Started -> {
                context.startForegroundService(Intent(context, AutomationForegroundService::class.java))
                onNavigateToRun()
            }
            DailyRunManager.StartResult.Busy -> Toast.makeText(context, "Masih ada proses berjalan", Toast.LENGTH_SHORT).show()
            DailyRunManager.StartResult.NothingToDo -> Toast.makeText(context, "Tidak ada task yang perlu dijalankan", Toast.LENGTH_SHORT).show()
            is DailyRunManager.StartResult.Error -> Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink),
                title = {
                    Column {
                        Text(
                            when {
                                state.isToday -> identity?.name?.let { "Hai, $it" } ?: "Hari ini"
                                state.date == DateKeys.shift(DateKeys.today(), -1) -> "Kemarin"
                                state.date == DateKeys.shift(DateKeys.today(), 1) -> "Besok"
                                else -> "Task"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(DateKeys.display(state.date), style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.shiftDate(-1) }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Hari sebelumnya", tint = t.ink) }
                    if (!state.isToday) {
                        // An icon, not a "Hari ini" text button: at 360 dp + font 1.3 the text squeezed the title to "Kemari/n".
                        IconButton(onClick = { viewModel.goToday() }) { Icon(Icons.Default.Today, contentDescription = "Kembali ke hari ini", tint = t.brand) }
                    }
                    IconButton(onClick = { viewModel.shiftDate(1) }) { Icon(Icons.Default.ChevronRight, contentDescription = "Hari berikutnya", tint = t.ink) }
                    IconButton(onClick = onNavigateToPermissions) { Icon(Icons.Default.Settings, contentDescription = "Pengaturan HP", tint = t.ink) }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = AppSpace.gutter, vertical = AppSpace.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            // Today: the one big ring runs the whole day (also on a day with no web tasks — Test semua still runs).
            val showRing = state.isToday && state.permissionsOk && !state.loading && state.error == null
            if (showRing) item(key = "ring") {
                NightDay(
                    ui = ring, charging = charging,
                    onStart = { scope.launch { handleDayStart(viewModel.startDay()) } },
                    onOpen = onNavigateToRun,
                    onResume = { viewModel.resumeDay() },
                    onDismiss = { viewModel.dismissDay() },
                    onRetryProblems = { scope.launch { handleStart(viewModel.retryAllFailed()) } }
                )
            }
            // After a run (never during one): what is left for the tester's own hands.
            val needsYou = state.needsYou
            val restful = ring.mode == DayRingUi.Mode.IDLE || ring.mode == DayRingUi.Mode.DONE || ring.mode == DayRingUi.Mode.NOTHING_LEFT
            if (showRing && restful && !state.runActive && (needsYou.isNotEmpty() || ring.testsFailed > 0)) item(key = "needs_you") {
                NeedsYouList(
                    items = needsYou, testsFailed = ring.testsFailed,
                    onOpen = { item ->
                        when (item.taskType) {
                            TaskType.DELETE_APP -> openAppInfo(context, item.packageName)
                            TaskType.RATE_APP, TaskType.UPDATE_APP -> UrlOpener.openPlayStore(context, item.packageName)
                            else -> if (!openApp(context, item.packageName)) UrlOpener.openPlayStore(context, item.packageName)
                        }
                    },
                    modifier = Modifier.padding(top = AppSpace.sm)
                )
            }
            when {
                state.loading -> item { SkeletonList(rows = 5) }
                state.error != null -> item { ErrorState(state.error!!, onRetry = { viewModel.reload() }) }
                state.tasks.isEmpty() -> item {
                    EmptyState(
                        icon = Icons.Default.EventBusy,
                        title = "Tidak ada task ${DateKeys.display(state.date)}",
                        body = "Belum ada yang dijadwalkan untuk tanggal ini. Cek hari lain atau admin web."
                    ) {
                        if (!state.isToday) SecondaryButton(onClick = { viewModel.goToday() }) { Text("Kembali ke hari ini") }
                    }
                }
                else -> {
                    if (state.fromCache) item { OfflineBanner() }
                    if (!showRing) item {
                        val p = state.progress
                        SummaryStrip(done = p.done, failed = p.failed, manual = p.manual, remaining = p.remaining)
                    }
                    // Other dates (or no permissions yet): the old wide button and summary stay.
                    if (!showRing) item {
                        Spacer(Modifier.height(AppSpace.xs))
                        PrimaryAction(
                            state = state,
                            onRun = { showStartSheet = true },
                            onViewRun = onNavigateToRun,
                            onPermissions = onNavigateToPermissions,
                            onRetryFailed = { scope.launch { handleStart(viewModel.retryAllFailed()) } }
                        )
                    }
                    Stage.values().forEach { stage ->
                        val list = state.tasksOf(stage)
                        if (list.isEmpty()) return@forEach
                        val statuses = list.map { state.status(it) }
                        val allDone = statuses.all { it == RunStatus.DONE }
                        val expanded = !allDone || stage in openedStages
                        item(key = "h_$stage") {
                            StageHeader(
                                title = stage.label(),
                                done = statuses.count { it == RunStatus.DONE },
                                total = list.size,
                                failed = statuses.count { it == RunStatus.FAILED },
                                expanded = if (allDone) expanded else null,
                                onClick = if (allDone) ({ openedStages = if (stage in openedStages) openedStages - stage else openedStages + stage }) else null
                            )
                        }
                        if (expanded) items(list, key = { it.id }) { task ->
                            TaskRow(
                                task = task,
                                stage = stage,
                                state = state,
                                onRetry = { scope.launch { handleStart(viewModel.retry(task)) } },
                                onMarkDone = { viewModel.markDone(task) },
                                onReset = { viewModel.resetStatus(task) },
                                onShowCredentials = { credentialTask = task.copy(credentials = state.login(task)) }
                            )
                        }
                    }
                    if (state.notes.isNotEmpty()) {
                        item(key = "h_notes") { StageHeader(title = "Catatan", done = 0, total = 0) }
                        items(state.notes, key = { it.id }) { note ->
                            Text(
                                note.appName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = t.ink,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(t.surfaceAlt, RoundedCornerShape(AppRadius.card))
                                    .padding(AppSpace.lg)
                            )
                        }
                    }
                    item { Spacer(Modifier.height(AppSpace.xxl)) }
                }
            }
        }
    }

    // Asked before the first MULAI; never over a run that is already going (that phone must not be touched).
    val id = identity
    // LOADING counts as busy: before the run state is read, a run that is already going looks idle (review Langkah 0).
    val busy = state.runActive || state.otherRunActive || ring.mode == DayRingUi.Mode.LOADING ||
        ring.mode == DayRingUi.Mode.RUNNING || ring.mode == DayRingUi.Mode.PAUSED
    if (id != null && !id.complete && !busy) {
        IdentityDialog(initialName = id.name, initialEmail = id.email ?: id.storedEmail, onSave = { n, e -> viewModel.saveIdentity(n, e) })
    }

    if (showStartSheet) {
        StartSheet(
            summaries = state.summaries,
            onDismiss = { showStartSheet = false },
            onStart = { toggles ->
                showStartSheet = false
                scope.launch { handleStart(viewModel.startRun(toggles)) }
            }
        )
    }
    credentialTask?.let { CredentialSheet(task = it, onDismiss = { credentialTask = null }) }
}

@Composable
private fun PrimaryAction(
    state: TodayUiState,
    onRun: () -> Unit,
    onViewRun: () -> Unit,
    onPermissions: () -> Unit,
    onRetryFailed: () -> Unit
) {
    val t = AppTheme.tokens
    val p = state.progress
    val pending = state.pendingCount
    val stageLine = state.summaries.filter { it.pending > 0 }.joinToString(" · ") { s ->
        buildString {
            append(s.stage.label()); append(' '); append(s.pending)
            if (s.stage == Stage.INSTALL && s.withLogin > 0) append(" (${s.withLogin} login)")
        }
    }
    when {
        !state.permissionsOk -> RunButton(
            title = "Aktifkan izin dulu",
            subtitle = "Accessibility & Usage Stats belum aktif",
            icon = Icons.Default.Lock,
            onClick = onPermissions
        )
        state.runActive -> RunButton(
            title = "Sedang berjalan",
            subtitle = "Ketuk untuk melihat progres",
            icon = Icons.Default.Visibility,
            onClick = onViewRun
        )
        state.otherRunActive -> RunButton(
            title = "Test/Rating sedang jalan",
            subtitle = "Hentikan dulu di layar progres",
            icon = Icons.Default.Visibility,
            onClick = onViewRun
        )
        pending == 0 && p.total > 0 && p.failed == 0 && p.manual == 0 && p.remaining == 0 -> RunButton(
            title = "Semua selesai",
            subtitle = "${p.done} task beres",
            enabled = false,
            onClick = {}
        )
        pending == 0 && (p.failed > 0 || p.manual > 0) -> RunButton(
            title = "Coba lagi yang gagal",
            subtitle = "${p.failed} gagal · ${p.manual} perlu manual",
            icon = Icons.Default.WarningAmber,
            onClick = onRetryFailed
        )
        p.done > 0 || p.failed > 0 || p.manual > 0 -> RunButton(
            title = "Lanjutkan ($pending tersisa)",
            subtitle = if (p.failed + p.manual > 0) "$stageLine · ${p.failed + p.manual} gagal ikut diulang" else stageLine,
            onClick = onRun
        )
        else -> RunButton(
            title = "Jalankan semua",
            subtitle = stageLine.ifBlank { "$pending task" },
            icon = Icons.Default.PlayArrow,
            onClick = onRun
        )
    }
    if (state.permissionsOk && !state.runActive) {
        Text(
            "Urutan: Hapus → Install (+login) → Update → Rating. Yang gagal diulang sekali otomatis; sisanya bisa Coba lagi.",
            style = MaterialTheme.typography.bodySmall,
            color = t.muted,
            modifier = Modifier.padding(top = AppSpace.sm, start = AppSpace.xs)
        )
    }
}

@Composable
private fun TaskRow(
    task: DailyTask,
    stage: Stage,
    state: TodayUiState,
    onRetry: () -> Unit,
    onMarkDone: () -> Unit,
    onReset: () -> Unit,
    onShowCredentials: () -> Unit
) {
    val context = LocalContext.current
    val t = AppTheme.tokens
    val status = state.status(task)
    val installed = task.packageName in state.installed
    val reason = CardReason.of(state.effective[task.id] ?: TaskProgress(status), state.reasons[task.id], task.hasCredentials)
    val login = state.login(task)
    val aiAccount = !task.hasCredentials && login.isNotBlank()
    val subtitle = buildString {
        append(task.packageName.ifBlank { "—" })
        if (stage == Stage.INSTALL && task.hasCredentials) append(" · login")
        if (stage == Stage.INSTALL && aiAccount) append(" · akun dibuat AI")
        if (!installed && (stage == Stage.UPDATE || stage == Stage.RATE)) append(" · tidak terpasang")
    }
    TaskCard(
        title = task.appName.ifBlank { task.packageName },
        subtitle = subtitle,
        status = status,
        reason = reason,
        badge = if (task.hasCredentials) ({ Icon(Icons.Default.Lock, contentDescription = "Ada kredensial", tint = t.muted, modifier = Modifier.size(14.dp)) }) else null,
        // While a run is going the phone must not be touched: cards show status only (owner, 6 Des).
        actions = if (state.runActive || state.otherRunActive) null else ({
            if ((status == RunStatus.FAILED || status == RunStatus.NEEDS_MANUAL) && state.permissionsOk) {
                Button(shape = ButtonShape, colors = ctaButtonColors(), onClick = onRetry) { Text("Coba lagi") }
            }
            when (stage) {
                Stage.UNINSTALL -> if (installed) SecondaryButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:${task.packageName}")))
                }) { Text("Hapus manual") }
                Stage.INSTALL -> {
                    if (!installed) {
                        SecondaryButton(onClick = { UrlOpener.openUrl(context, task.acceptUrl, "Link accept kosong") }) { Text("Gabung tes") }
                        SecondaryButton(onClick = { UrlOpener.openPlayStore(context, task.packageName) }) { Text("Play Store") }
                    } else {
                        SecondaryButton(onClick = { if (!openApp(context, task.packageName)) UrlOpener.openPlayStore(context, task.packageName) }) { Text("Buka app") }
                    }
                    if (login.isNotBlank()) TextButton(onClick = onShowCredentials) { Text("Lihat login") }
                    if (task.hasCredentials && installed && status != RunStatus.DONE && status != RunStatus.RUNNING) TextButton(onClick = onMarkDone) { Text("Sudah login") }
                }
                Stage.UPDATE, Stage.RATE -> {
                    SecondaryButton(onClick = { UrlOpener.openPlayStore(context, task.packageName) }) { Text("Play Store") }
                    if (status == RunStatus.DONE) TextButton(onClick = onReset) { Text("Batal tandai") }
                    else if (status != RunStatus.RUNNING) TextButton(onClick = onMarkDone) { Text("Tandai selesai") }
                }
            }
        })
    )
}

/** App info, where the tester can uninstall by hand. */
private fun openAppInfo(context: android.content.Context, packageName: String) {
    runCatching {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun openApp(context: android.content.Context, packageName: String): Boolean {
    return try {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) { false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartSheet(summaries: List<StageSummary>, onDismiss: () -> Unit, onStart: (StageToggles) -> Unit) {
    val t = AppTheme.tokens
    var toggles by remember { mutableStateOf(StageToggles()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = t.surface) {
        Column(Modifier.padding(horizontal = AppSpace.xl).padding(bottom = AppSpace.xxl)) {
            Text("Jalankan semua", style = MaterialTheme.typography.headlineSmall, color = t.ink)
            Text("Urutan: Hapus → Install → Update → Rating. HP jangan disentuh selama berjalan.", style = MaterialTheme.typography.bodyMedium, color = t.muted, modifier = Modifier.padding(top = AppSpace.xs))
            Spacer(Modifier.height(AppSpace.lg))
            summaries.forEach { s ->
                val on = toggles.isOn(s.stage)
                Row(
                    Modifier.fillMaxWidth().height(AppSpace.touch),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(s.stage.label(), style = MaterialTheme.typography.titleMedium, color = t.ink)
                        Text(
                            buildString {
                                if (s.pending == 0 && s.retry == 0) append("Semua ${s.total} sudah selesai")
                                else append("${s.pending} belum dikerjakan")
                                if (s.retry > 0) append(" · ${s.retry} diulang")
                                if (s.stage == Stage.INSTALL && s.withLogin > 0) append(" · ${s.withLogin} perlu login")
                            },
                            style = MaterialTheme.typography.bodySmall, color = t.muted
                        )
                    }
                    Switch(
                        checked = on,
                        onCheckedChange = { v ->
                            toggles = when (s.stage) {
                                Stage.UNINSTALL -> toggles.copy(uninstall = v)
                                Stage.INSTALL -> toggles.copy(install = v)
                                Stage.UPDATE -> toggles.copy(update = v)
                                Stage.RATE -> toggles.copy(rate = v)
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = t.brand, checkedThumbColor = t.onBrand)
                    )
                }
            }
            Spacer(Modifier.height(AppSpace.lg))
            val count = summaries.filter { toggles.isOn(it.stage) }.sumOf { it.runnable }
            RunButton(title = "Mulai", subtitle = "$count task", enabled = count > 0, onClick = { onStart(toggles) })
            Spacer(Modifier.height(AppSpace.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = t.warn, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(AppSpace.sm))
                Text("Chrome & Play Store harus login akun tester HP ini.", style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
    }
}
