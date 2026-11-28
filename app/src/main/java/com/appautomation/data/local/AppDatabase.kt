package com.appautomation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.appautomation.data.model.AutomationLog
import com.appautomation.data.model.AutomationSession
import com.appautomation.data.model.TaskRunStatus

@Database(
    entities = [AutomationSession::class, AutomationLog::class, TaskRunStatus::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(RunStatusConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun automationDao(): AutomationDao
    abstract fun taskRunStatusDao(): TaskRunStatusDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "app_automation_database"
                )
                    // Local logs/status are disposable; v1 -> v2 only adds a table.
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
