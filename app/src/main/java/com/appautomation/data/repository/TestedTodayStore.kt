package com.appautomation.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.appautomation.util.Constants
import com.appautomation.util.DateKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which packages finished a Test run today. Shared by [com.appautomation.service.AutomationManager]
 * (writes when an app's run actually completes — B7) and the Test screen (reads).
 * Resets itself on the first access of a new day.
 */
@Singleton
class TestedTodayStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _tested = MutableStateFlow<Set<String>>(emptySet())
    val tested: StateFlow<Set<String>> = _tested.asStateFlow()

    @Volatile private var loadedFor: String? = null

    /** Load today's set (clearing yesterday's). Returns true when a new day started. */
    @Synchronized
    fun refresh(): Boolean {
        val today = DateKeys.today()
        if (loadedFor == today) return false
        val lastDate = prefs.getString(Constants.PREF_LAST_TEST_DATE, "")
        val newDay = lastDate != today
        _tested.value = if (newDay) emptySet()
        else prefs.getStringSet(Constants.PREF_TESTED_APPS_TODAY, emptySet())?.toSet() ?: emptySet()
        if (newDay) {
            prefs.edit()
                .putStringSet(Constants.PREF_TESTED_APPS_TODAY, emptySet())
                .putString(Constants.PREF_LAST_TEST_DATE, today)
                .apply()
        }
        loadedFor = today
        return newDay
    }

    @Synchronized
    fun markTested(packageName: String) {
        refresh()
        val next = _tested.value + packageName
        _tested.value = next
        prefs.edit()
            .putStringSet(Constants.PREF_TESTED_APPS_TODAY, next)
            .putString(Constants.PREF_LAST_TEST_DATE, DateKeys.today())
            .apply()
    }
}
