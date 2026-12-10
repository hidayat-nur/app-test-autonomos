package com.appautomation.service

import android.os.Build
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.appautomation.BuildConfig
import com.appautomation.data.model.TaskType
import com.appautomation.data.repository.DailyReportRepository
import com.appautomation.data.repository.DailyTaskRepository
import com.appautomation.data.repository.DeviceIdStore
import com.appautomation.data.repository.MasterAppRepository
import com.appautomation.data.repository.TaskStatusRepository
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.data.repository.TesterIdentityStore
import com.appautomation.domain.daily.CardReason
import com.appautomation.domain.daily.DailyReport
import com.appautomation.domain.daily.TaskStatusDerivation
import com.appautomation.util.DateKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the admin web what this phone did (Fase 3 P3). An observer, not a hook in the run engines.
 * Reports the *effective* status — the same one the phone shows (work done by hand counts) — for the
 * day being run (a run may pass midnight), else today. A phone whose pipeline did nothing that day writes nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@Singleton
class DailyReporter @Inject constructor(
    private val tasks: DailyTaskRepository,
    private val statuses: TaskStatusRepository,
    private val tested: TestedTodayStore,
    private val dayRun: DayRunCoordinator,
    private val launcher: AppLauncher,
    private val deviceIds: DeviceIdStore,
    private val identities: TesterIdentityStore,
    private val reports: DailyReportRepository,
    private val masterApps: MasterAppRepository,
    private val auth: FirebaseAuth
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var started = false

    private data class Snapshot(
        val date: String,
        val tasks: Map<String, DailyReport.Task>,
        val tested: Set<String>,
        val stages: Map<String, Long>,
        val pipelineTouched: Boolean,
        val installed: Set<String>? = null,
        val phone: String = "",
        val tester: String? = null
    )

    fun start() {
        if (started) return
        started = true
        scope.launch {
            val deviceId = deviceIds.get()
            // Until the tester fills in who they are, the phone is still told apart by brand, model and id.
            val unnamed = DailyReport.phoneLabel(Build.MANUFACTURER, Build.MODEL, deviceId)
            // Once a minute: new day, and install state (installs never trigger a Room/Firestore event).
            val tick = flow { while (true) { tested.refresh(); emit(System.currentTimeMillis()); delay(TICK_MS) } }
                .shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1)
            val reportDate = combine(tick, dayRun.state) { _, day -> if (day.isActive && day.date.isNotEmpty()) day.date else DateKeys.today() }
                .distinctUntilChanged()

            reportDate
                .flatMapLatest { date ->
                    // A changed name or account rewrites the report within a minute (spec Langkah 0).
                    snapshots(date, tick).combine(identities.identity) { snap, id ->
                        snap.copy(phone = id.label ?: unnamed, tester = id.name.takeIf { id.complete })
                    }.combine(installedWebApps(tick)) { snap, installed -> snap.copy(installed = installed) }
                }
                .distinctUntilChanged()
                .debounce(SETTLE_MS)
                .retryWhen { e, _ -> Log.w(TAG, "reporter restarts in 1 min", e); delay(TICK_MS); true }
                .collect { snap ->
                    if (!snap.pipelineTouched && snap.tested.isEmpty() && snap.stages.isEmpty()) return@collect
                    runCatching {
                        val doc = DailyReport.build(snap.date, deviceId, snap.phone, BuildConfig.VERSION_NAME, System.currentTimeMillis(), snap.tasks, snap.tested, snap.stages, snap.tester, snap.installed, auth.currentUser?.uid)
                        reports.write(snap.date, deviceId, doc)
                    }.onFailure { Log.w(TAG, "report not built", it) }
                }
        }
    }

    /**
     * Active web apps installed here, from the server list only (MULAI fetches it); null until known. Checked once a
     * tick, not on every status change, so installs show within a minute without ~200 package lookups per update.
     */
    private fun installedWebApps(tick: Flow<Long>): Flow<Set<String>?> =
        tick.map { masterApps.lastServer.value?.packages?.filter { launcher.isAppInstalled(it) }?.toSet() }.distinctUntilChanged()

    private fun snapshots(date: String, tick: Flow<Long>): Flow<Snapshot> {
        // No placeholder list: an empty "tasks" would wipe the stored one (fields are replaced whole).
        // Cache only, re-read each tick: a live listener here would stay up all day (the accessibility service keeps
        // the process alive) and re-read every task from the server after each reconnect — daily read quota.
        val dayTasks = tick.map { tasks.cachedTasks(date) }.filter { it.isNotEmpty() }
        return combine(dayTasks, statuses.observeByDate(date), tested.tested, dayRun.state, tick) { list, rows, apps, day, _ ->
            val actionable = list.filter { it.taskType != TaskType.NOTES }
            val installed = actionable.map { it.packageName }.filter { it.isNotBlank() && launcher.isAppInstalled(it) }.toSet()
            val stored = rows.associate { it.taskId to it.toProgress() }
            val reasons = rows.mapNotNull { r -> r.errorMessage?.let { r.taskId to it } }.toMap()
            val effective = TaskStatusDerivation.deriveAll(actionable, stored, installed)
            Snapshot(
                date = date,
                tasks = actionable.associate { t ->
                    val p = effective.getValue(t.id)
                    t.id to DailyReport.Task(p.status, CardReason.of(p, reasons[t.id], t.hasCredentials))
                },
                tested = DailyReport.testedFor(date, DateKeys.today(), day.date, apps),
                stages = if (day.date == date) day.stageMs else emptyMap(),
                pipelineTouched = rows.isNotEmpty()
            )
        }
    }

    private companion object {
        const val TAG = "DailyReporter"
        const val SETTLE_MS = 5_000L
        const val TICK_MS = 60_000L
    }
}
