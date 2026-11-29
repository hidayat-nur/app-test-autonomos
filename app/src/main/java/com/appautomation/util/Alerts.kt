package com.appautomation.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The only two sounds of a run (owner, 29 Nov): "selesai" when everything is done, and "butuh kamu"
 * when the run paused itself and someone has to act. A normal run is silent.
 */
object Alerts {
    private const val TAG = "Alerts"

    /** Chime + one short buzz. */
    fun done(context: Context) {
        SoundPlayer.playSuccess(context)
        vibrate(context, longArrayOf(0, 120, 80, 120))
    }

    /** Three rising beeps on the alarm stream (audible on silent ringer) + a long buzz. */
    fun needYou(context: Context) {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1_200)
            CoroutineScope(Dispatchers.Default).launch { delay(1_500); tg.release() }
        } catch (e: Exception) {
            Log.w(TAG, "tone failed", e)
        }
        vibrate(context, longArrayOf(0, 400, 200, 400, 200, 400))
    }

    private fun vibrate(context: Context, pattern: LongArray) {
        try {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (e: Exception) {
            Log.w(TAG, "vibrate failed", e)
        }
    }
}

/**
 * Repeats [Alerts.needYou] every 2 minutes while a run waits for a person (auto-pause), at most 30
 * minutes, until [stop] — resume, stop and a new task all call it.
 */
object AttentionAlarm {
    const val INTERVAL_MS = 2 * 60_000L
    const val MAX_MS = 30 * 60_000L

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    @Volatile private var job: Job? = null

    @Synchronized
    fun start(context: Context) {
        job?.cancel()
        val app = context.applicationContext
        job = scope.launch {
            val until = System.currentTimeMillis() + MAX_MS
            while (isActive && System.currentTimeMillis() < until) {
                Alerts.needYou(app)
                delay(INTERVAL_MS)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }
}
