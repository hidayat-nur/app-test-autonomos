package com.appautomation.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import com.appautomation.service.daily.DailyRunManager
import com.appautomation.util.DateKeys
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug-only: `adb shell am broadcast -a com.appautomation.DEBUG_RUN_TASK -p com.appautomation
 * --es taskId <id> [--es date yyyy-MM-dd]` runs that task's stage once, whatever its status.
 * Add `--es pkg <package> [--es appName <name>]` to run a local TEST_APP task that does not exist in
 * Firestore (emulator checks without touching the team's data).
 */
class DebugRunReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun dailyRunManager(): DailyRunManager
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra("taskId") ?: return
        val date = intent.getStringExtra("date") ?: DateKeys.today()
        val manager = EntryPointAccessors.fromApplication(context.applicationContext, Deps::class.java).dailyRunManager()
        val local = intent.getStringExtra("pkg")?.let { pkg ->
            DailyTask(id = taskId, date = date, appName = intent.getStringExtra("appName") ?: pkg, packageName = pkg, taskType = TaskType.TEST_APP)
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val result = if (local != null) manager.startSingleForDebug(local) else manager.startSingleForDebug(date, taskId)
                Log.d("DebugRunReceiver", "run $taskId on $date -> $result")
            } finally {
                pending.finish()
            }
        }
    }
}
