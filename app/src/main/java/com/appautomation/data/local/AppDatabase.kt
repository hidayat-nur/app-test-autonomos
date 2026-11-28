package com.appautomation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.appautomation.data.model.AutomationLog
import com.appautomation.data.model.AutomationSession
import com.appautomation.data.model.TaskRunStatus

@Database(
    entities = [AutomationSession::class, AutomationLog::class, TaskRunStatus::class],
    version = 2,
    exportSchema = true
)
@TypeConverters(RunStatusConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun automationDao(): AutomationDao
    abstract fun taskRunStatusDao(): TaskRunStatusDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** v1 -> v2: adds task_run_status (statement mirrors schemas/…/2.json). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_run_status` (" +
                        "`taskId` TEXT NOT NULL, `date` TEXT NOT NULL, `taskType` TEXT NOT NULL, " +
                        "`packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                        "`loginState` TEXT NOT NULL, `step` TEXT, `errorMessage` TEXT, " +
                        "`attempts` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`taskId`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_run_status_date` ON `task_run_status` (`date`)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "app_automation_database"
                )
                    // Task status must survive upgrades (SPEC §8): explicit migrations only.
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
