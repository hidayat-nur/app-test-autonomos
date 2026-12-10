package com.appautomation.service

import android.content.Context
import com.appautomation.data.model.AppTask
import com.appautomation.data.repository.MasterAppRepository
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.domain.daily.DailyTestPlan
import com.appautomation.util.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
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

    /** Fetches the server's web list ahead of Test (failure is fine: Test asks again). */
    suspend fun warm() { masterApps.fresh() }

    suspend fun remaining(): Plan = plan(masterApps.fresh())

    /** The count for "Hari ini" from the last server list, without reading Firestore (quota); null = not known yet. */
    suspend fun remainingKnown(): Plan.Ok? = masterApps.lastServer.value?.let { plan(it) as Plan.Ok }

    private suspend fun plan(web: MasterAppRepository.ActivePackages.Ok?): Plan {
        if (web == null) return Plan.WebListUnavailable
        testedToday.refresh()
        val duration = durationMs()
        val installed = web.apps.filter { launcher.isAppInstalled(it.packageName) }
        val left = DailyTestPlan.remaining(installed, { it.packageName }, testedToday.tested.value)
        return Plan.Ok(left.map { AppTask(packageName = it.packageName, appName = it.appName, durationMillis = duration) })
    }
}
