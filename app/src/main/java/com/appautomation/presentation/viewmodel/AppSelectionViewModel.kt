package com.appautomation.presentation.viewmodel

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appautomation.data.model.AppInfo
import com.appautomation.data.model.AppSortOption
import com.appautomation.data.model.AppTask
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.service.AppLauncher
import com.appautomation.service.AutomationManager
import com.appautomation.util.Constants
import com.appautomation.util.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppSelectionViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLauncher: AppLauncher,
    private val automationManager: AutomationManager,
    private val testedTodayStore: TestedTodayStore,
    private val masterAppRepository: com.appautomation.data.repository.MasterAppRepository,
    private val dailyRunManager: com.appautomation.service.daily.DailyRunManager
) : ViewModel() {

    /** Where the web list stands, for the empty/error message of the Test tab. */
    sealed class WebList {
        object Loading : WebList()
        data class Ready(val activeCount: Int) : WebList()
        data class Error(val message: String) : WebList()
    }

    private val _webList = MutableStateFlow<WebList>(WebList.Loading)
    val webList: StateFlow<WebList> = _webList.asStateFlow()

    /** Today's Test work on this phone: every installed web app, how many are done, how long the rest takes. */
    data class DaySummary(val total: Int, val tested: Int, val remaining: List<AppInfo>, val estimate: String)

    /** Active web apps that are not installed on this phone ("Pasang semua"). */
    private val _notInstalled = MutableStateFlow<List<com.appautomation.data.repository.MasterAppRepository.ActiveApp>>(emptyList())
    val notInstalled: StateFlow<List<com.appautomation.data.repository.MasterAppRepository.ActiveApp>> = _notInstalled.asStateFlow()
    @Volatile private var webApps: List<com.appautomation.data.repository.MasterAppRepository.ActiveApp> = emptyList()

    // Every launcher app on the phone, before the web filter; and the web's active packages (null = not loaded yet).
    @Volatile private var allInstalled: List<AppInfo> = emptyList()
    @Volatile private var installedLoaded = false
    @Volatile private var webPackages: Set<String>? = null
    private var webJob: kotlinx.coroutines.Job? = null

    /** Outcome of a Test start request, so the screen can explain why nothing happened. */
    enum class StartResult { STARTED, EMPTY, BUSY }
    
    companion object {
        private const val PREF_SELECTED_APPS = "selected_apps"
    }
    
    // Lazy so the first (disk-touching) access happens inside the IO coroutine in
    // init, not on the main thread during ViewModel construction.
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val installedApps: StateFlow<List<AppInfo>> = _installedApps.asStateFlow()
    
    private val _selectedApps = MutableStateFlow<Map<String, AppTask>>(emptyMap())
    val selectedApps: StateFlow<Map<String, AppTask>> = _selectedApps.asStateFlow()
    
    private val _globalDurationMinutes = MutableStateFlow(Constants.DEFAULT_DURATION_MINUTES)
    val globalDurationMinutes: StateFlow<Int> = _globalDurationMinutes.asStateFlow()
    
    private val _batchSize = MutableStateFlow(Constants.DEFAULT_BATCH_SIZE)
    val batchSize: StateFlow<Int> = _batchSize.asStateFlow()
    
    private val _currentBatchIndex = MutableStateFlow(0)
    val currentBatchIndex: StateFlow<Int> = _currentBatchIndex.asStateFlow()
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    
    private val _sortOption = MutableStateFlow(AppSortOption.INSTALL_OLDEST)
    val sortOption: StateFlow<AppSortOption> = _sortOption.asStateFlow()
    
    // B7: marked by AutomationManager when an app's run actually completes.
    val testedAppsToday: StateFlow<Set<String>> = testedTodayStore.tested
    
    init {
        // Prefs reads do disk I/O; keep them off the main thread. Order matters:
        // loadGlobalDuration must run before loadSavedSelections (which reads it).
        viewModelScope.launch(Dispatchers.IO) {
            loadGlobalDuration()
            loadBatchSettings()
            loadTestedAppsToday()
            loadSavedSelections()
        }
        loadInstalledApps()
        subscribeWebList()
    }

    /** (Re)start the web-list listener; a Firestore listener that errored is dead, so "Coba lagi" calls this. */
    fun subscribeWebList() {
        webJob?.cancel()
        if (webPackages == null) _webList.value = WebList.Loading
        webJob = viewModelScope.launch(Dispatchers.IO) {
            masterAppRepository.observeActivePackages().collect { result ->
                when (result) {
                    is com.appautomation.data.repository.MasterAppRepository.ActivePackages.Ok -> {
                        // Offline with an empty cache is "unknown", not "no apps": keep waiting, never prune on it.
                        if (result.isUnknown) {
                            if (webPackages == null) _webList.value = WebList.Error("Daftar app dari web belum termuat (offline)")
                        } else {
                            webPackages = result.packages
                            webApps = result.apps
                            applyWebFilter()
                        }
                    }
                    is com.appautomation.data.repository.MasterAppRepository.ActivePackages.Error ->
                        if (webPackages == null) _webList.value = WebList.Error(result.message)
                }
            }
        }
    }

    /**
     * The Test tab only shows apps on the admin web's active list that are installed here (owner, 29 Nov:
     * "yang di test yang emg ada di daftar web"); saved selections outside that list are dropped so a
     * personal app (bank, chat) can never be tested or uninstalled from here.
     */
    @Synchronized
    private fun applyWebFilter() {
        val web = webPackages ?: return
        // Until the phone's own app list is read, "nothing visible" would wipe every saved selection.
        if (!installedLoaded) return
        val visible = com.appautomation.domain.daily.WebAppFilter.onlyWebApps(allInstalled, { it.packageName }, web)
        // PackageManager, not the launcher list: an installed app without a launcher icon is still installed.
        _notInstalled.value = webApps.filter { !appLauncher.isAppInstalled(it.packageName) }
        _installedApps.value = sortApps(visible, _sortOption.value)
        _webList.value = WebList.Ready(visible.size)
        val visiblePkgs = visible.map { it.packageName }.toSet()
        val before = _selectedApps.value
        _selectedApps.update { com.appautomation.domain.daily.WebAppFilter.prune(it, visiblePkgs) }
        if (_selectedApps.value.size != before.size) saveSelections()
    }

    private fun visiblePackages(): Set<String> = _installedApps.value.map { it.packageName }.toSet()
    
    private fun loadGlobalDuration() {
        _globalDurationMinutes.value = prefs.getInt(
            Constants.PREF_GLOBAL_DURATION,
            Constants.DEFAULT_DURATION_MINUTES
        )
    }
    
    private fun loadBatchSettings() {
        _batchSize.value = prefs.getInt(
            Constants.PREF_BATCH_SIZE,
            Constants.DEFAULT_BATCH_SIZE
        )
        _currentBatchIndex.value = prefs.getInt(
            Constants.PREF_CURRENT_BATCH_INDEX,
            0
        )
    }
    
    private fun loadTestedAppsToday() {
        // New day → the store clears itself; we also restart from batch 1.
        if (testedTodayStore.refresh()) {
            _currentBatchIndex.value = 0
            prefs.edit().putInt(Constants.PREF_CURRENT_BATCH_INDEX, 0).apply()
        }
    }
    
    fun loadInstalledApps(includeSystemApps: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            allInstalled = appLauncher.getInstalledApps(includeSystemApps)
            installedLoaded = true
            applyWebFilter()
            _isLoading.value = false
        }
    }
    
    fun setSortOption(option: AppSortOption) {
        _sortOption.value = option
        // Re-sort current list
        _installedApps.value = sortApps(_installedApps.value, option)
        
        // Save preference
        prefs.edit().putString("sort_option", option.name).apply()
    }
    
    private fun sortApps(apps: List<AppInfo>, option: AppSortOption): List<AppInfo> {
        return when (option) {
            AppSortOption.NAME_ASC -> apps.sortedBy { it.appName.lowercase() }
            AppSortOption.NAME_DESC -> apps.sortedByDescending { it.appName.lowercase() }
            AppSortOption.INSTALL_NEWEST -> apps.sortedByDescending { it.installTime }
            AppSortOption.INSTALL_OLDEST -> apps.sortedBy { it.installTime }
        }
    }
    
    private fun loadSavedSelections() {
        val savedApps = prefs.getStringSet(PREF_SELECTED_APPS, emptySet()) ?: emptySet()
        val globalDuration = if (Constants.TEST_MODE) Constants.TEST_DURATION_MILLIS else _globalDurationMinutes.value * 60 * 1000L
        
        val restoredSelections = savedApps.mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size >= 2) {
                val pkg = parts[0]
                val appName = parts[1]
                
                pkg to AppTask(
                    packageName = pkg,
                    appName = appName,
                    durationMillis = globalDuration
                )
            } else null
        }.toMap()
        
        _selectedApps.value = restoredSelections
        applyWebFilter()
    }
    
    private fun saveSelections() {
        val selectedSet = _selectedApps.value.map { (pkg, task) ->
            "$pkg|${task.appName}"
        }.toSet()
        
        prefs.edit().apply {
            putStringSet(PREF_SELECTED_APPS, selectedSet)
            apply()
        }
    }
    
    fun toggleAppSelection(app: AppInfo, isSelected: Boolean) {
        val duration = if (Constants.TEST_MODE) Constants.TEST_DURATION_MILLIS else _globalDurationMinutes.value * 60 * 1000L
        // update{} so a concurrent web-filter prune on IO cannot overwrite this tap (or vice versa).
        _selectedApps.update { current ->
            if (isSelected) current + (app.packageName to AppTask(packageName = app.packageName, appName = app.appName, durationMillis = duration))
            else current - app.packageName
        }
        saveSelections()
    }
    
    fun updateGlobalDuration(durationMinutes: Int) {
        _globalDurationMinutes.value = durationMinutes
        prefs.edit().putInt(Constants.PREF_GLOBAL_DURATION, durationMinutes).apply()
        
        // Update all selected apps with new global duration
        val updatedMap = _selectedApps.value.mapValues { (_, task) ->
            val newDuration = if (Constants.TEST_MODE) Constants.TEST_DURATION_MILLIS else durationMinutes * 60 * 1000L
            task.copy(durationMillis = newDuration)
        }
        _selectedApps.value = updatedMap
    }
    
    fun updateBatchSize(size: Int) {
        _batchSize.value = size
        prefs.edit().putInt(Constants.PREF_BATCH_SIZE, size).apply()
    }
    
    fun selectAll() {
        val globalDuration = if (Constants.TEST_MODE) Constants.TEST_DURATION_MILLIS else _globalDurationMinutes.value * 60 * 1000L
        val allSelected = _installedApps.value.associate { app ->
            app.packageName to AppTask(
                packageName = app.packageName,
                appName = app.appName,
                durationMillis = globalDuration
            )
        }
        _selectedApps.value = allSelected
        saveSelections()
    }
    
    fun clearAll() {
        _selectedApps.value = emptyMap()
        saveSelections()
    }
    
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }
    
    fun daySummary(apps: List<AppInfo>, tested: Set<String>, durationMinutes: Int): DaySummary {
        val remaining = com.appautomation.domain.daily.DailyTestPlan.remaining(apps, { it.packageName }, tested)
        val estimate = com.appautomation.domain.daily.DailyTestPlan.formatDuration(
            com.appautomation.domain.daily.DailyTestPlan.estimateMillis(remaining.size, durationMinutes * 60_000L)
        )
        return DaySummary(total = apps.size, tested = apps.size - remaining.size, remaining = remaining, estimate = estimate)
    }

    /**
     * "Test semua yang belum": every installed web app not tested today, in one run — no checkboxes,
     * no batches to pick, so nothing is left out.
     */
    fun startAllRemaining(): StartResult {
        if (automationManager.isRunning()) return StartResult.BUSY
        val tested = testedTodayStore.tested.value
        val duration = if (Constants.TEST_MODE) Constants.TEST_DURATION_MILLIS else _globalDurationMinutes.value * 60 * 1000L
        val tasks = com.appautomation.domain.daily.DailyTestPlan.remaining(_installedApps.value, { it.packageName }, tested)
            .map { AppTask(packageName = it.packageName, appName = it.appName, durationMillis = duration) }
        if (tasks.isEmpty()) return StartResult.EMPTY
        automationManager.startAutomation(tasks)
        return StartResult.STARTED
    }

    /** "Pasang semua": install every active web app missing on this phone, via the daily-run engine. */
    suspend fun installMissing(): com.appautomation.service.daily.DailyRunManager.StartResult =
        dailyRunManager.startInstallOnly(_notInstalled.value)

    fun startAutomation(): StartResult {
        // B5: never stack a Test run on top of a running Test/Rating batch.
        if (automationManager.isRunning()) return StartResult.BUSY

        val visible = visiblePackages()
        val allTasks = _selectedApps.value.values.filter { it.packageName in visible }
        if (allTasks.isEmpty()) {
            return StartResult.EMPTY
        }
        
        // Get current batch
        val batchTasks = getCurrentBatch(allTasks)
        if (batchTasks.isEmpty()) {
            // No more batches - reset to beginning
            _currentBatchIndex.value = 0
            prefs.edit().putInt(Constants.PREF_CURRENT_BATCH_INDEX, 0).apply()
            return StartResult.EMPTY
        }
        
        // B7: "tested today" is now written by AutomationManager per completed app.
        automationManager.startAutomation(batchTasks)
        return StartResult.STARTED
    }
    
    private fun getCurrentBatch(allTasks: List<AppTask>): List<AppTask> {
        val startIndex = _currentBatchIndex.value * _batchSize.value
        if (startIndex >= allTasks.size) {
            return emptyList()
        }
        val endIndex = minOf(startIndex + _batchSize.value, allTasks.size)
        return allTasks.subList(startIndex, endIndex)
    }
    
    fun moveToNextBatch() {
        _currentBatchIndex.value += 1
        prefs.edit().putInt(Constants.PREF_CURRENT_BATCH_INDEX, _currentBatchIndex.value).apply()
    }
    
    fun setBatchIndex(index: Int) {
        _currentBatchIndex.value = index
        prefs.edit().putInt(Constants.PREF_CURRENT_BATCH_INDEX, index).apply()
    }
    
    fun resetBatchIndex() {
        _currentBatchIndex.value = 0
        prefs.edit().putInt(Constants.PREF_CURRENT_BATCH_INDEX, 0).apply()
    }
    
    fun getTotalBatches(): Int {
        val totalApps = _selectedApps.value.size
        if (totalApps == 0) return 0
        return (totalApps + _batchSize.value - 1) / _batchSize.value
    }
    
    fun hasMoreBatches(): Boolean {
        val totalBatches = getTotalBatches()
        return _currentBatchIndex.value < totalBatches - 1
    }
    
    fun isAppTestedToday(packageName: String): Boolean {
        return testedAppsToday.value.contains(packageName)
    }

    /**
     * Request uninstall for all currently selected apps.
     * Each app will trigger the system uninstall dialog one by one.
     * Returns the list of package names that were requested for uninstall.
     */
    fun getSelectedPackagesForUninstall(): List<String> {
        val visible = visiblePackages()
        return _selectedApps.value.keys.filter { it in visible }
    }

    /**
     * Request uninstall for a single app and remove it from selection.
     */
    fun requestUninstallApp(packageName: String): Boolean {
        val result = appLauncher.requestUninstallApp(packageName)
        if (result) {
            // Remove from selection
            val currentMap = _selectedApps.value.toMutableMap()
            currentMap.remove(packageName)
            _selectedApps.value = currentMap
            saveSelections()
        }
        return result
    }

    /**
     * Uninstall all selected apps one by one.
     * Each app will trigger the system uninstall dialog.
     */
    fun uninstallAllSelected() {
        viewModelScope.launch(Dispatchers.Main) {
            val packagesToUninstall = getSelectedPackagesForUninstall()
            for (packageName in packagesToUninstall) {
                requestUninstallApp(packageName)
                // Small delay between uninstalls to allow system dialog to appear
                kotlinx.coroutines.delay(500)
            }
            // Chime once all uninstall dialogs have been dispatched.
            com.appautomation.util.SoundPlayer.playSuccess(context)
        }
    }
    
    /**
     * Refresh the installed apps list and remove uninstalled apps from selection.
     * This is called after uninstall to update the UI.
     */
    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            // Reload all installed apps
            val apps = appLauncher.getInstalledApps(false)
            allInstalled = apps
            installedLoaded = true
            applyWebFilter()
            
            // Remove uninstalled apps from selection
            val installedPackages = apps.map { it.packageName }.toSet()
            val currentSelection = _selectedApps.value.toMutableMap()
            
            // Remove apps that are no longer installed
            val uninstalledPackages = currentSelection.keys.filter { !installedPackages.contains(it) }
            uninstalledPackages.forEach { pkg ->
                currentSelection.remove(pkg)
            }
            
            if (uninstalledPackages.isNotEmpty()) {
                _selectedApps.value = currentSelection
                saveSelections()
            }
        }
    }
    
    /**
     * Open app page in Google Play Store
     */
    fun openAppInPlayStore(packageName: String) {
        appLauncher.openInPlayStore(packageName)
    }
}
