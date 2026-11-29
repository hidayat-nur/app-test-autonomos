package com.appautomation.service

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.appautomation.R
import com.appautomation.presentation.ui.MainActivity
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.service.daily.DailyRunState
import com.appautomation.domain.daily.Stage
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import javax.inject.Inject

@AndroidEntryPoint
class AutomationForegroundService : Service() {
    
    companion object {
        private const val TAG = "ForegroundService"
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "automation_channel"
        const val ACTION_PAUSE = "com.appautomation.ACTION_PAUSE"
        const val ACTION_STOP = "com.appautomation.ACTION_STOP"
        const val ACTION_RESUME = "com.appautomation.ACTION_RESUME"
    }
    
    @Inject
    lateinit var automationManager: AutomationManager

    @Inject
    lateinit var dayRunCoordinator: DayRunCoordinator

    @Inject
    lateinit var dailyRunManager: DailyRunManager
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var wakeLock: PowerManager.WakeLock? = null
    
    override fun onCreate() {
        super.onCreate()
        
        try {
            // Log to Crashlytics
            FirebaseCrashlytics.getInstance().log("ForegroundService onCreate - Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            
            createNotificationChannel()
            // ServiceCompat passes the type only where the OS supports it (API 29+).
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                createNotification("Initializing...", 0),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            )
            android.util.Log.d(TAG, "✅ Foreground service started")
            
        } catch (e: Exception) {
            android.util.Log.e(TAG, "❌ Failed to start foreground - Device: ${Build.MANUFACTURER} ${Build.MODEL}", e)
            // Report to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("error_location", "ForegroundService.onCreate")
                setCustomKey("device_manufacturer", Build.MANUFACTURER)
                setCustomKey("device_model", Build.MODEL)
                recordException(e)
            }
            throw e
        }
        
        // Acquire wake lock to prevent device from sleeping
        acquireWakeLock()
        
        // Start floating timer bubble (optional - don't crash if fails)
        if (android.provider.Settings.canDrawOverlays(this)) {
            val floatingIntent = Intent(this, FloatingTimerService::class.java).apply {
                action = FloatingTimerService.ACTION_SHOW
            }
            try {
                startService(floatingIntent)
                android.util.Log.d(TAG, "✅ FloatingTimerService started")
            } catch (e: Exception) {
                android.util.Log.w(TAG, "⚠️ FloatingTimerService failed (non-critical)", e)
                FirebaseCrashlytics.getInstance().log("FloatingTimer failed on ${Build.MANUFACTURER} - non-critical")
            }
        } else {
            android.util.Log.d(TAG, "⚠️ Overlay permission not granted - skipping floating timer")
        }
        
        // Observe the daily pipeline: stage + app + sub-step in the notification.
        serviceScope.launch {
            // A stale COMPLETED/STOPPED left over from an earlier run must not stop this
            // service instance; only react to terminal states after seeing an active one.
            var seenActive = false
            dailyRunManager.state.collectLatest { state ->
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (state.isActive) seenActive = true
                else if (!seenActive) return@collectLatest
                when (state.phase) {
                    DailyRunState.Phase.STARTING, DailyRunState.Phase.RUNNING, DailyRunState.Phase.PAUSING -> {
                        val task = state.current?.task
                        val stage = stageLabel(state.stage)
                        val text = if (task != null) "$stage ${task.appName} (${state.progress.finished + 1}/${state.progress.total}) · ${state.stepLabel}" else state.stepLabel
                        nm.notify(NOTIFICATION_ID, createNotification(text, state.progress.percent))
                    }
                    DailyRunState.Phase.PAUSED -> nm.notify(
                        NOTIFICATION_ID,
                        createNotification(state.pauseReason ?: "Dijeda · ${state.progress.finished}/${state.progress.total}", state.progress.percent, isPaused = true)
                    )
                    DailyRunState.Phase.COMPLETED, DailyRunState.Phase.STOPPED, DailyRunState.Phase.ERROR -> {
                        // One-button day run: Test semua follows right away — keep the service and stay in the background.
                        if (state.phase == DailyRunState.Phase.COMPLETED && dayRunCoordinator.state.value.isActive) {
                            nm.notify(NOTIFICATION_ID, createNotification("Lanjut ke Test semua…", 100))
                            return@collectLatest
                        }
                        val p = state.progress
                        val text = when (state.phase) {
                            DailyRunState.Phase.COMPLETED -> "Selesai: ${p.done} ok · ${p.failed} gagal · ${p.manual} manual"
                            DailyRunState.Phase.STOPPED -> "Dihentikan: ${p.finished}/${p.total}"
                            else -> "Error: ${state.errorMessage}"
                        }
                        nm.notify(NOTIFICATION_ID, createStopNotification(text))
                        bringAppToFront()
                        delay(2000)
                        stopSelf()
                    }
                    DailyRunState.Phase.IDLE -> Unit
                }
            }
        }

        // Observe automation state and update notification
        serviceScope.launch {
            var seenRunning = false
            automationManager.automationState.collectLatest { state ->
                val active = state is AutomationManager.AutomationState.Running ||
                    state is AutomationManager.AutomationState.RatingRunning ||
                    state is AutomationManager.AutomationState.Paused
                if (active) seenRunning = true
                else if (!seenRunning) return@collectLatest
                when (state) {
                    is AutomationManager.AutomationState.Running -> {
                        val progress = com.appautomation.util.computeProgress(
                            state.currentApp.durationMillis,
                            state.remainingTimeMillis
                        )
                        val timeStr = formatTime(state.remainingTimeMillis)
                        val elapsedStr = formatTime(state.elapsedTimeMillis)
                        val notification = createNotification(
                            "${state.currentApp.appName} - $timeStr remaining",
                            progress,
                            elapsedTime = elapsedStr
                        )
                        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, notification)
                    }
                    is AutomationManager.AutomationState.Completed -> {
                        // No completion notification (permission may be missing).
                        // Still bring our app to foreground so user sees the Completed UI.
                        try {
                            delay(500)
                            val intent = Intent(this@AutomationForegroundService, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            startActivity(intent)
                            android.util.Log.d(TAG, "Launched MainActivity after completion")
                        } catch (e: Exception) {
                            android.util.Log.e(TAG, "Failed to launch MainActivity on completion", e)
                        }

                        // Keep service alive briefly to ensure activity is shown, then stop
                        delay(2000)
                        stopSelf()
                    }
                    is AutomationManager.AutomationState.Error -> {
                        val notification = createNotification("Error: ${state.message}", 0)
                        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, notification)
                        delay(5000)
                        stopSelf()
                    }
                    is AutomationManager.AutomationState.Paused -> {
                        val notification = createNotification(state.reason ?: "Test dijeda", 0, isPaused = true)
                        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, notification)
                    }
                    is AutomationManager.AutomationState.RatingRunning -> {
                        val notification = createNotification(
                            "Rating ${state.currentApp.appName} (${state.completedCount + 1}/${state.totalCount})",
                            0
                        )
                        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        notificationManager.notify(NOTIFICATION_ID, notification)
                    }
                    is AutomationManager.AutomationState.RatingCompleted -> {
                        try {
                            delay(500)
                            val intent = Intent(this@AutomationForegroundService, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            startActivity(intent)
                        } catch (e: Exception) {
                            android.util.Log.e(TAG, "Failed to launch MainActivity after rating", e)
                        }
                        delay(2000)
                        stopSelf()
                    }
                    is AutomationManager.AutomationState.Idle -> {
                        // Will stop service
                    }
                }
            }
        }
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val dailyActive = dailyRunManager.state.value.isActive
        when (intent?.action) {
            ACTION_PAUSE -> {
                if (dailyActive) dailyRunManager.pause() else automationManager.pauseAutomation()
            }
            ACTION_RESUME -> {
                if (dailyActive) dailyRunManager.resume() else automationManager.resumeAutomation()
            }
            ACTION_STOP -> {
                android.util.Log.d(TAG, "🛑 STOP button pressed - stopping automation")
                if (dayRunCoordinator.state.value.isActive) dayRunCoordinator.stop()
                if (dailyActive) dailyRunManager.stop()
                automationManager.stopAutomation()
                
                // Show stop notification briefly
                val stopNotification = createStopNotification()
                val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(NOTIFICATION_ID, stopNotification)
                
                // Stop service after brief delay
                serviceScope.launch {
                    delay(1000)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onDestroy() {
        super.onDestroy()
        
        // Hide floating timer bubble
        val floatingIntent = Intent(this, FloatingTimerService::class.java).apply {
            action = FloatingTimerService.ACTION_HIDE
        }
        startService(floatingIntent)
        
        releaseWakeLock()
        serviceScope.cancel()
    }
    
    private fun acquireWakeLock() {
        try {
            // B6: release any previously held lock before acquiring a new one so a
            // service restart (START_STICKY) can't leak a 10-hour PARTIAL_WAKE_LOCK.
            releaseWakeLock()
            val powerManager = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AppAutomation::AutomationWakeLock"
            ).apply {
                acquire(10 * 60 * 60 * 1000L) // 10 hours max
            }
            android.util.Log.d(TAG, "✅ Wake lock acquired - device won't sleep during automation")
        } catch (e: Exception) {
            android.util.Log.e(TAG, "❌ Failed to acquire wake lock", e)
        }
    }
    
    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) {
                    it.release()
                    android.util.Log.d(TAG, "✅ Wake lock released")
                }
            }
            wakeLock = null
        } catch (e: Exception) {
            android.util.Log.e(TAG, "❌ Failed to release wake lock", e)
        }
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(text: String, progress: Int, isPaused: Boolean = false, elapsedTime: String? = null): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        
        // Add elapsed time as subtext if provided
        if (elapsedTime != null) {
            builder.setSubText(getString(R.string.notification_elapsed_time, elapsedTime))
        }
        
        if (progress > 0) {
            builder.setProgress(100, progress, false)
        }
        
        // Add action buttons
        if (isPaused) {
            val resumeIntent = Intent(this, AutomationForegroundService::class.java).apply {
                action = ACTION_RESUME
            }
            val resumePendingIntent = PendingIntent.getService(
                this, 1, resumeIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(
                R.drawable.ic_play, 
                "▶️ ${getString(R.string.resume)}", 
                resumePendingIntent
            )
        } else {
            val pauseIntent = Intent(this, AutomationForegroundService::class.java).apply {
                action = ACTION_PAUSE
            }
            val pausePendingIntent = PendingIntent.getService(
                this, 1, pauseIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(
                R.drawable.ic_pause, 
                "⏸️ ${getString(R.string.pause)}", 
                pausePendingIntent
            )
        }
        
        // STOP button - always visible and prominent
        val stopIntent = Intent(this, AutomationForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        builder.addAction(
            R.drawable.ic_stop, 
            "⛔ ${getString(R.string.stop)}", 
            stopPendingIntent
        )
        
        // Make notification persistent and high priority
        builder.setOngoing(true)
        builder.setPriority(NotificationCompat.PRIORITY_HIGH)
        builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        
        return builder.build()
    }
    
    private fun bringAppToFront() {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to bring MainActivity to front", e)
        }
    }

    private fun stageLabel(stage: Stage?): String = when (stage) {
        Stage.UNINSTALL -> "Hapus"
        Stage.INSTALL -> "Install"
        Stage.UPDATE -> "Update"
        Stage.RATE -> "Rating"
        null -> ""
    }

    private fun createStopNotification(text: String = "⛔ Automation Stopped"): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("BorderTech Automation")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stop)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        
        return builder.build()
    }
    
    private fun formatTime(millis: Long): String {
        val totalSeconds = millis / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }
}
