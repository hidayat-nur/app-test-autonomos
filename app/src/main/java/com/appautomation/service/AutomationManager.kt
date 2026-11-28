package com.appautomation.service

import android.content.Context
import android.util.Log
import com.appautomation.R
import com.appautomation.data.model.AppTask
import com.appautomation.data.model.AutomationLog
import com.appautomation.data.repository.AppRepository
import com.appautomation.data.repository.TestedTodayStore
import com.appautomation.util.ReviewPicker
import com.appautomation.util.SoundPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutomationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLauncher: AppLauncher,
    private val appMonitor: AppMonitor,
    private val repository: AppRepository,
    private val testedTodayStore: TestedTodayStore,
    private val runLock: RunLock
) {

    companion object {
        private const val TAG = "AutomationManager"
        private const val LAUNCH_GRACE_PERIOD = 3000L // 3 seconds for app to open
        private const val MAX_LAUNCH_RETRIES = 3
        private const val INTERACTION_INTERVAL_SECONDS = 15

        // Auto-rating tuning.
        private const val RATING_STARS = 5
        private const val PLAY_STORE_LOAD_DELAY = 4000L // wait for the store page to render
        private const val RATING_GAP_DELAY = 1500L      // small gap between apps

        /** Owner name used with [RunLock]. */
        const val LOCK_OWNER = "batch"
    }
    
    sealed class AutomationState {
        object Idle : AutomationState()
        data class Running(
            val currentApp: AppTask,
            val remainingTimeMillis: Long,
            val elapsedTimeMillis: Long,
            val queue: List<AppTask>,
            val completedCount: Int,
            val totalCount: Int
        ) : AutomationState()
        object Paused : AutomationState()
        data class Completed(val completedCount: Int, val totalCount: Int) : AutomationState()
        data class Error(val message: String) : AutomationState()

        // Auto-rating batch states.
        data class RatingRunning(
            val currentApp: AppTask,
            val completedCount: Int,
            val totalCount: Int
        ) : AutomationState()
        data class RatingCompleted(val completedCount: Int, val totalCount: Int) : AutomationState()
    }
    
    private val _automationState = MutableStateFlow<AutomationState>(AutomationState.Idle)
    val automationState: StateFlow<AutomationState> = _automationState.asStateFlow()
    
    private var automationJob: Job? = null
    private val automationScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    
    // Written on the caller thread, read inside the automation coroutine
    // (Dispatchers.Default catch block) — @Volatile for cross-thread visibility.
    @Volatile private var isPaused = false
    private var pausedSession: PausedSession? = null
    private var sessionStartTime: Long = 0

    init {
        // Hand the shared lock back whenever a batch reaches a terminal state, so the
        // daily pipeline can start afterwards (Paused keeps it).
        automationScope.launch {
            _automationState.collect { state ->
                val terminal = state is AutomationState.Idle || state is AutomationState.Completed ||
                    state is AutomationState.RatingCompleted || state is AutomationState.Error
                if (terminal) runLock.release(LOCK_OWNER)
            }
        }
    }
    
    /**
     * Start automation with list of apps
     */
    fun startAutomation(apps: List<AppTask>) {
        if (apps.isEmpty()) {
            Log.w(TAG, "No apps to automate")
            return
        }
        
        if (!appMonitor.hasUsageStatsPermission()) {
            _automationState.value = AutomationState.Error("Usage stats permission not granted")
            return
        }
        if (!runLock.tryAcquire(LOCK_OWNER)) {
            _automationState.value = AutomationState.Error("Pipeline harian sedang berjalan")
            return
        }
        
        // Reset flags/interactions WITHOUT nulling automationJob — launchRun joins
        // the previous job so its terminal state write can't stomp the new run.
        resetForNewRun()

        // Fresh run: start counts at zero, full app list, new session clock.
        launchRun(apps, startCompletedCount = 0, totalCount = apps.size, sessionStart = System.currentTimeMillis())
    }

    /**
     * Launch the automation coroutine. Used by both a fresh start and a resume;
     * the difference is purely in the counts/session-clock passed in.
     */
    private fun launchRun(apps: List<AppTask>, startCompletedCount: Int, totalCount: Int, sessionStart: Long) {
        val previous = automationJob
        automationJob = automationScope.launch {
            // Wait for any prior run to fully finish (incl. its catch/finally that may
            // set Idle) BEFORE we run, so stale terminal writes cannot overwrite the
            // fresh Running/RatingRunning state.
            previous?.cancelAndJoin()
            try {
                runAutomation(apps, startCompletedCount, totalCount, sessionStart)
            } catch (e: CancellationException) {
                Log.d(TAG, "Automation cancelled")
                if (!isPaused) {
                    _automationState.value = AutomationState.Idle
                }
            } catch (e: Exception) {
                Log.e(TAG, "Automation error", e)
                _automationState.value = AutomationState.Error(e.message ?: "Unknown error")
            }
        }
    }
    
    /**
     * Main automation loop
     */
    private suspend fun CoroutineScope.runAutomation(
        apps: List<AppTask>,
        startCompletedCount: Int,
        totalCount: Int,
        sessionStart: Long
    ) {
        var completedCount = startCompletedCount

        // Session clock is decided by the caller (fresh start vs resume).
        sessionStartTime = sessionStart

        for ((index, appTask) in apps.withIndex()) {
            if (!isActive) break

            val appStartTime = System.currentTimeMillis()
            var accessibilityService: AutomationAccessibilityService? = null

            try {
                Log.d(TAG, "Starting automation for ${appTask.appName} (${index + 1}/$totalCount)")

                // Launch the app
                val launched = launchAppWithRetry(appTask.packageName, MAX_LAUNCH_RETRIES)
                if (!launched) {
                    val errorMsg = "Failed to launch ${appTask.appName}"
                    Log.e(TAG, errorMsg)

                    // Log the failure but DO NOT stop automation
                    repository.logAutomation(
                        AutomationLog(
                            timestamp = System.currentTimeMillis(),
                            appPackage = appTask.packageName,
                            appName = appTask.appName,
                            durationMillis = 0,
                            success = false,
                            errorMessage = errorMsg
                        )
                    )

                    Log.w(TAG, "⏭️ Skipping ${appTask.appName}, continuing to next app...")
                    continue // Move to next app instead of stopping
                }

                // Start random interactions if accessibility service is enabled
                accessibilityService = AutomationAccessibilityService.getInstance()
                if (accessibilityService != null) {
                    accessibilityService.startRandomInteractions(500, appTask.packageName)
                    Log.d(TAG, "✅ Random interactions started (every 500ms) for ${appTask.packageName}")
                } else {
                    Log.e(TAG, "❌ CRITICAL: Accessibility service not available!")
                    Log.e(TAG, "❌ Service instance is NULL - gestures will NOT work!")
                    Log.e(TAG, "❌ Please enable Accessibility Service in Settings")
                }

                // Run timer with countdown - MUST complete regardless of app state
                val endTime = appStartTime + appTask.durationMillis

                while (System.currentTimeMillis() < endTime && isActive) {
                    val remaining = endTime - System.currentTimeMillis()
                    val elapsed = System.currentTimeMillis() - sessionStartTime

                    _automationState.value = AutomationState.Running(
                        currentApp = appTask,
                        remainingTimeMillis = remaining.coerceAtLeast(0),
                        elapsedTimeMillis = elapsed,
                        queue = apps.drop(index + 1),
                        completedCount = completedCount,
                        totalCount = totalCount
                    )

                    delay(1000) // Update every second
                }

                // Stop interactions after timer completes
                accessibilityService?.stopRandomInteractions()

                if (isActive) {
                    completedCount++
                    // B7: only a run that actually finished counts as "tested today".
                    testedTodayStore.markTested(appTask.packageName)

                    // Log success
                    repository.logAutomation(
                        AutomationLog(
                            timestamp = System.currentTimeMillis(),
                            appPackage = appTask.packageName,
                            appName = appTask.appName,
                            durationMillis = appTask.durationMillis,
                            success = true
                        )
                    )

                    Log.d(TAG, "✅ Completed ${appTask.appName}")
                }

            } catch (e: CancellationException) {
                // Only re-throw cancellation (user stopped automation)
                accessibilityService?.stopRandomInteractions()
                throw e
            } catch (e: Exception) {
                // Catch ANY other exception - log it but continue to next app
                Log.e(TAG, "❌ Error during automation for ${appTask.appName}", e)
                accessibilityService?.stopRandomInteractions()

                repository.logAutomation(
                    AutomationLog(
                        timestamp = System.currentTimeMillis(),
                        appPackage = appTask.packageName,
                        appName = appTask.appName,
                        durationMillis = System.currentTimeMillis() - appStartTime,
                        success = false,
                        errorMessage = e.message ?: "Runtime error"
                    )
                )

                Log.w(TAG, "⏭️ Error handled, continuing to next app...")
                // Do NOT break or return - continue to next app
            }

            // Small delay between apps
            if (index < apps.size - 1 && isActive) {
                delay(1000)
            }
        }
        
        if (isActive) {
            _automationState.value = AutomationState.Completed(completedCount, totalCount)
            SoundPlayer.playSuccess(context)
            Log.d(TAG, "Automation completed: $completedCount/$totalCount apps")

            // NOTE: Do NOT send user to Home here. Keep app in control so Foreground
            // service (or UI) can bring our app to foreground and show completion.
        }
    }
    
    /**
     * Launch app with retry logic
     */
    private suspend fun launchAppWithRetry(packageName: String, maxRetries: Int): Boolean {
        repeat(maxRetries) { attempt ->
            Log.d(TAG, "Launching $packageName (attempt ${attempt + 1}/$maxRetries)")
            
            if (appLauncher.launchApp(packageName)) {
                delay(LAUNCH_GRACE_PERIOD)
                
                // Verify app is in foreground
                if (appMonitor.isAppInForeground(packageName)) {
                    Log.d(TAG, "$packageName is now in foreground")
                    return true
                } else {
                    Log.w(TAG, "$packageName not in foreground after launch")
                }
            }
            
            // Exponential backoff
            if (attempt < maxRetries - 1) {
                delay(1000L * (attempt + 1))
            }
        }
        
        return false
    }
    
    /**
     * Pause automation
     */
    fun pauseAutomation() {
        val currentState = _automationState.value
        if (currentState is AutomationState.Running) {
            // B1: capture the FULL remaining queue (current app + everything after it)
            // so resume can continue the whole run instead of just the current app.
            pausedSession = PausedSession(
                currentApp = currentState.currentApp,
                remainingTimeMillis = currentState.remainingTimeMillis,
                remainingQueue = currentState.queue,
                completedCount = currentState.completedCount,
                totalCount = currentState.totalCount,
                elapsedTimeMillis = currentState.elapsedTimeMillis
            )
            isPaused = true

            automationJob?.cancel()

            // Stop interactions
            AutomationAccessibilityService.getInstance()?.stopRandomInteractions()

            _automationState.value = AutomationState.Paused
            Log.d(TAG, "Automation paused")
        }
    }

    /**
     * Resume automation
     */
    fun resumeAutomation() {
        val paused = pausedSession
        if (_automationState.value is AutomationState.Paused && paused != null) {
            val plan = buildResumePlan(paused, System.currentTimeMillis())
            isPaused = false
            pausedSession = null

            // launchRun joins the lingering (paused) job before starting, so we don't
            // cancel it here — and we must NOT call stopAutomation() (it would wipe
            // the saved session). Relaunch the full remaining queue.
            launchRun(plan.apps, plan.startCompletedCount, plan.totalCount, plan.sessionStartTime)

            Log.d(TAG, "Automation resumed with ${plan.apps.size} app(s) remaining")
        }
    }
    
    /**
     * T5: Rate all given apps one-by-one on the Play Store (5 stars + a random
     * positive review). Sequential, best-effort: a failed app is logged and the
     * batch continues. Reuses automationJob so the existing Stop button works.
     */
    fun startRatingAll(apps: List<AppTask>): Boolean {
        if (apps.isEmpty()) {
            Log.w(TAG, "No apps to rate")
            return false
        }
        // B5: refuse to start while a Test/Rating batch or the daily pipeline is running.
        if (isRunning() || !runLock.tryAcquire(LOCK_OWNER)) {
            Log.w(TAG, "Rating refused: another run is active")
            return false
        }

        resetForNewRun() // reset flags/interactions; launchRun-style join below

        val templates = try {
            context.resources.getStringArray(R.array.review_templates).toList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load review templates", e)
            emptyList()
        }

        val previous = automationJob
        automationJob = automationScope.launch {
            previous?.cancelAndJoin()
            try {
                runRating(apps, templates)
            } catch (e: CancellationException) {
                Log.d(TAG, "Rating cancelled")
                _automationState.value = AutomationState.Idle
            } catch (e: Exception) {
                Log.e(TAG, "Rating error", e)
                _automationState.value = AutomationState.Error(e.message ?: "Unknown error")
            }
        }
        return true
    }

    private suspend fun CoroutineScope.runRating(apps: List<AppTask>, templates: List<String>) {
        var completed = 0
        val total = apps.size
        var lastReview: String? = null

        for ((index, appTask) in apps.withIndex()) {
            if (!isActive) break

            _automationState.value = AutomationState.RatingRunning(appTask, completed, total)
            Log.d(TAG, "⭐ Rating ${appTask.appName} (${index + 1}/$total)")

            var success = false
            var errorMsg: String? = null
            try {
                val opened = appLauncher.openInPlayStore(appTask.packageName)
                if (!opened) {
                    errorMsg = "Failed to open Play Store for ${appTask.appName}"
                } else {
                    delay(PLAY_STORE_LOAD_DELAY)

                    val review = ReviewPicker.pick(templates, lastReview)
                    lastReview = review

                    val service = AutomationAccessibilityService.getInstance()
                    if (service == null) {
                        errorMsg = "Accessibility service not available"
                    } else {
                        success = service.performRatingOnCurrentScreen(RATING_STARS, review)
                        if (!success) errorMsg = "Rating UI not found / timed out"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.message ?: "Runtime error"
                Log.e(TAG, "❌ Rating failed for ${appTask.appName}", e)
            }

            repository.logAutomation(
                AutomationLog(
                    timestamp = System.currentTimeMillis(),
                    appPackage = appTask.packageName,
                    appName = appTask.appName,
                    durationMillis = 0,
                    success = success,
                    errorMessage = errorMsg
                )
            )
            if (success) completed++

            // Leave the Play Store page before moving to the next app.
            AutomationAccessibilityService.getInstance()?.pressBack()

            if (index < apps.size - 1 && isActive) {
                delay(RATING_GAP_DELAY)
            }
        }

        if (isActive) {
            _automationState.value = AutomationState.RatingCompleted(completed, total)
            SoundPlayer.playSuccess(context)
            Log.d(TAG, "Rating completed: $completed/$total apps")
        }
    }

    /**
     * Reset run flags and stop live interactions in preparation for a new run,
     * WITHOUT cancelling/nulling automationJob (launchRun joins it) or forcing the
     * state to Idle. Used by startAutomation/startRatingAll.
     */
    private fun resetForNewRun() {
        isPaused = false
        pausedSession = null
        AutomationAccessibilityService.getInstance()?.stopRandomInteractions()
    }

    /**
     * Stop automation completely
     */
    fun stopAutomation() {
        automationJob?.cancel()
        automationJob = null
        isPaused = false
        pausedSession = null

        // Stop interactions
        AutomationAccessibilityService.getInstance()?.stopRandomInteractions()
        
        if (_automationState.value !is AutomationState.Idle) {
            _automationState.value = AutomationState.Idle
            Log.d(TAG, "Automation stopped")
        }
    }
    
    /**
     * Check if a batch is actively running (normal automation OR rating).
     * Callers use this to avoid starting overlapping work, so it must cover both.
     */
    fun isRunning(): Boolean {
        val state = _automationState.value
        return state is AutomationState.Running || state is AutomationState.RatingRunning ||
            state is AutomationState.Paused ||
            (runLock.isHeld && runLock.holder() != LOCK_OWNER)
    }

    /** The operator saw the Completed/Error summary; go back to Idle so it is not shown again. */
    fun acknowledge() {
        val state = _automationState.value
        if (state is AutomationState.Completed || state is AutomationState.RatingCompleted || state is AutomationState.Error) {
            _automationState.value = AutomationState.Idle
        }
    }
    
    /**
     * Get current state
     */
    fun getCurrentState(): AutomationState {
        return _automationState.value
    }
}
