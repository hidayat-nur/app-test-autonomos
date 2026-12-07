package com.appautomation.service

import android.os.Build
import android.util.Log
import com.appautomation.BuildConfig
import com.appautomation.data.repository.DailyReportRepository
import com.appautomation.data.repository.DeviceIdStore
import com.appautomation.data.repository.TaskStatusRepository
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.domain.daily.DailyReport
import com.appautomation.util.DateKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the admin web what this phone did today (Fase 3 P3). An observer, not a hook in the run
 * engines: it watches the stored task status, the apps tested today and the stage times, and writes
 * one document per phone per day a few seconds after they settle. A phone with nothing to report writes nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@Singleton
class DailyReporter @Inject constructor(
    private val statuses: TaskStatusRepository,
    private val tested: TestedTodayStore,
    private val dayRun: DayRunCoordinator,
    private val deviceIds: DeviceIdStore,
    private val reports: DailyReportRepository
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            val deviceId = deviceIds.get()
            val phone = DailyReport.phoneLabel(Build.MANUFACTURER, Build.MODEL, deviceId)
            // Re-checked every minute so a run past midnight starts the next day's document.
            flow { while (true) { tested.refresh(); emit(DateKeys.today()); delay(DATE_CHECK_MS) } }
                .distinctUntilChanged()
                .flatMapLatest { date ->
                    combine(statuses.observeByDate(date), tested.tested, dayRun.state.map { it.stageMs }.distinctUntilChanged()) { rows, apps, stages ->
                        Triple(date, rows.associate { it.taskId to DailyReport.Task(it.status, it.errorMessage) }, apps) to stages
                    }
                }
                .distinctUntilChanged()
                .debounce(SETTLE_MS)
                .catch { Log.w(TAG, "reporter stopped", it) }
                .collect { (content, stages) ->
                    val (date, tasks, apps) = content
                    if (tasks.isEmpty() && apps.isEmpty() && stages.isEmpty()) return@collect
                    val doc = DailyReport.build(date, deviceId, phone, BuildConfig.VERSION_NAME, System.currentTimeMillis(), tasks, apps, stages)
                    reports.write(date, deviceId, doc)
                }
        }
    }

    private companion object {
        const val TAG = "DailyReporter"
        const val SETTLE_MS = 5_000L
        const val DATE_CHECK_MS = 60_000L
    }
}
