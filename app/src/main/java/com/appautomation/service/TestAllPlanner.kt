package com.appautomation.service

import android.content.Context
import com.appautomation.data.model.AppTask
import com.appautomation.data.repository.MasterAppRepository
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.domain.daily.DailyTestPlan
import com.appautomation.util.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Test semua yang belum" outside the Test screen: the active web apps installed on this phone that
 * were not tested today, with the operator's per-app duration. Used by the one-button day run.
 */
@Singleton
class TestAllPlanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val masterApps: MasterAppRepository,
    private val launcher: AppLauncher,
    private val testedToday: TestedTodayStore
) {
    sealed class Plan {
        data class Ok(val tasks: List<AppTask>) : Plan()
        object WebListUnavailable : Plan()
    }

    fun durationMs(): Long {
        if (Constants.TEST_MODE) return Constants.TEST_DURATION_MILLIS
        val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(Constants.PREF_GLOBAL_DURATION, Constants.DEFAULT_DURATION_MINUTES) * 60_000L
    }

    suspend fun remaining(): Plan {
        val web = withTimeoutOrNull(WEB_LIST_TIMEOUT) {
            masterApps.observeActivePackages().firstOrNull { it is MasterAppRepository.ActivePackages.Ok && !it.isUnknown }
        } as? MasterAppRepository.ActivePackages.Ok ?: return Plan.WebListUnavailable
        testedToday.refresh()
        val duration = durationMs()
        val installed = web.apps.filter { launcher.isAppInstalled(it.packageName) }
        val left = DailyTestPlan.remaining(installed, { it.packageName }, testedToday.tested.value)
        return Plan.Ok(left.map { AppTask(packageName = it.packageName, appName = it.appName, durationMillis = duration) })
    }

    private companion object { const val WEB_LIST_TIMEOUT = 20_000L }
}
