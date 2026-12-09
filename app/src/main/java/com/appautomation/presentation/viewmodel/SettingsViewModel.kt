package com.appautomation.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appautomation.data.repository.AppRepository
import com.appautomation.data.repository.MasterAppRepository
import com.appautomation.data.repository.TesterIdentityStore
import com.appautomation.service.AppLauncher
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.util.Constants
import com.appautomation.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AppRepository,
    private val identities: TesterIdentityStore,
    private val masterApps: MasterAppRepository,
    private val launcher: AppLauncher,
    private val dailyRunManager: DailyRunManager
) : ViewModel() {

    private val prefs by lazy { context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE) }

    /** Minutes each app is tested (MULAI and Manual both read it). */
    private val _durationMinutes = MutableStateFlow(Constants.DEFAULT_DURATION_MINUTES)
    val durationMinutes: StateFlow<Int> = _durationMinutes.asStateFlow()

    fun setDurationMinutes(minutes: Int) {
        val m = minutes.coerceIn(MIN_DURATION, MAX_DURATION)
        _durationMinutes.value = m
        prefs.edit().putInt(Constants.PREF_GLOBAL_DURATION, m).apply()
    }

    /** Active web apps that are not on this phone ("Pasang semua"). */
    sealed class Missing {
        object Loading : Missing()
        object Unavailable : Missing()
        data class Ready(val apps: List<MasterAppRepository.ActiveApp>) : Missing()
    }
    private val _missing = MutableStateFlow<Missing>(Missing.Loading)
    val missing: StateFlow<Missing> = _missing.asStateFlow()

    /** One-shot read of the web list (on screen resume); offline with no cache = Unavailable, never "0 missing". */
    fun refreshMissing() = viewModelScope.launch(Dispatchers.IO) {
        if (_missing.value !is Missing.Ready) _missing.value = Missing.Loading
        val web = withTimeoutOrNull(WEB_LIST_TIMEOUT) {
            masterApps.observeActivePackages().firstOrNull { it !is MasterAppRepository.ActivePackages.Ok || !it.isUnknown }
        } as? MasterAppRepository.ActivePackages.Ok
        _missing.value = if (web == null) Missing.Unavailable
        else Missing.Ready(web.apps.filter { !launcher.isAppInstalled(it.packageName) })
    }

    suspend fun installMissing(): DailyRunManager.StartResult {
        val apps = (_missing.value as? Missing.Ready)?.apps.orEmpty()
        return dailyRunManager.startInstallOnly(apps)
    }

    /** The tester's name + Google account (the AI's Google sign-in uses the same account); null until read. */
    val identity: StateFlow<TesterIdentityStore.Identity?> =
        identities.identity.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveIdentity(name: String, email: String) {
        viewModelScope.launch(Dispatchers.IO) { identities.save(name, email) }
    }
    
    private val _permissionsState = MutableStateFlow(PermissionsState())
    val permissionsState: StateFlow<PermissionsState> = _permissionsState.asStateFlow()
    
    data class PermissionsState(
        val accessibilityEnabled: Boolean = false,
        val usageStatsGranted: Boolean = false,
        val batteryOptimizationDisabled: Boolean = false,
        val notificationPermissionGranted: Boolean = false,
        val overlayPermissionGranted: Boolean = false
    )
    
    init {
        _durationMinutes.value = prefs.getInt(Constants.PREF_GLOBAL_DURATION, Constants.DEFAULT_DURATION_MINUTES)
        checkPermissions()
    }
    
    fun checkPermissions() {
        val overlayGranted = android.provider.Settings.canDrawOverlays(context)
        android.util.Log.d("SettingsViewModel", "🔍 Checking permissions...")
        android.util.Log.d("SettingsViewModel", "  Accessibility: ${PermissionHelper.isAccessibilityServiceEnabled(context)}")
        android.util.Log.d("SettingsViewModel", "  Usage Stats: ${PermissionHelper.hasUsageStatsPermission(context)}")
        android.util.Log.d("SettingsViewModel", "  Overlay: $overlayGranted")
        
        _permissionsState.value = PermissionsState(
            accessibilityEnabled = PermissionHelper.isAccessibilityServiceEnabled(context),
            usageStatsGranted = PermissionHelper.hasUsageStatsPermission(context),
            batteryOptimizationDisabled = PermissionHelper.isBatteryOptimizationDisabled(context),
            notificationPermissionGranted = PermissionHelper.hasNotificationPermission(context),
            overlayPermissionGranted = overlayGranted
        )
    }
    
    fun openAccessibilitySettings() {
        PermissionHelper.openAccessibilitySettings(context)
    }
    
    fun openUsageStatsSettings() {
        PermissionHelper.openUsageStatsSettings(context)
    }
    
    fun requestBatteryOptimizationExemption() {
        PermissionHelper.requestBatteryOptimizationExemption(context)
    }
    
    fun openNotificationSettings() {
        PermissionHelper.openNotificationSettings(context)
    }
    
    fun openOverlaySettings() {
        val intent = android.content.Intent(
            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:${context.packageName}")
        )
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
    
    fun cleanOldLogs() {
        viewModelScope.launch {
            repository.cleanOldLogs(30)
        }
    }

    companion object {
        const val MIN_DURATION = 1
        const val MAX_DURATION = 60
        private const val WEB_LIST_TIMEOUT = 20_000L
    }
}
