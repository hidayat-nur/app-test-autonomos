package com.appautomation.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.appautomation.data.model.AgentStepLog
import com.appautomation.data.model.AutomationLog
import com.appautomation.data.model.AutomationSession
import com.appautomation.data.model.TaskRunStatus

@Database(
    entities = [AutomationSession::class, AutomationLog::class, TaskRunStatus::class, AgentStepLog::class],
    version = 4,
    exportSchema = true
)
@TypeConverters(RunStatusConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun automationDao(): AutomationDao
    abstract fun taskRunStatusDao(): TaskRunStatusDao
    abstract fun agentStepDao(): AgentStepDao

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

        /** v2 -> v3 (fase 2): agent_steps trail + generated credentials on task_run_status (mirrors schemas/…/3.json). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `task_run_status` ADD COLUMN `generatedCredentials` TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `agent_steps` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                        "`goal` TEXT NOT NULL, `stepNo` INTEGER NOT NULL, `action` TEXT NOT NULL, `verdict` TEXT NOT NULL, " +
                        "`tokensIn` INTEGER NOT NULL, `tokensOut` INTEGER NOT NULL, `latencyMs` INTEGER NOT NULL, `at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_steps_taskId` ON `agent_steps` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_steps_date` ON `agent_steps` (`date`)")
            }
        }

        /** v3 -> v4 (Fase 1): permanent failures are not retried the same day. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `task_run_status` ADD COLUMN `failPermanent` INTEGER NOT NULL DEFAULT 0")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
