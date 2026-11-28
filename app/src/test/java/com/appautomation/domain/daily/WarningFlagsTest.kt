package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Test

class WarningFlagsTest {

    private fun task(id: String, pkg: String, type: TaskType = TaskType.TEST_APP) = DailyTask(id = id, packageName = pkg, taskType = type, appName = id)

    @Test fun `tasks of a flagged package carry the admin note`() {
        val tasks = listOf(task("a", "com.widzu.lunaya", TaskType.DELETE_APP), task("b", "com.loketpro.app", TaskType.RATE_APP))
        assertEquals(mapOf("a" to "gagal"), WarningFlags.forTasks(tasks, mapOf("com.widzu.lunaya" to "gagal")))
    }

    @Test fun `notes are never flagged and a blank note reads gagal`() {
        val tasks = listOf(task("n", "com.x", TaskType.NOTES), task("t", "com.x"))
        assertEquals(mapOf("t" to "gagal"), WarningFlags.forTasks(tasks, mapOf("com.x" to "  ")))
    }

    @Test fun `master apps - only flagged, not deleted, with a package`() {
        val rows = listOf(
            WarningFlags.MasterRow(packageName = "com.a", warning = true, note = "gagal1", status = "PUBLISHED"),
            WarningFlags.MasterRow(packageName = "com.b", warning = true, note = "gagal", status = "DELETED"),
            WarningFlags.MasterRow(packageName = "com.c", warning = false, note = "", status = "PUBLISHED"),
            WarningFlags.MasterRow(packageName = "", warning = true, note = "gagal", status = "DRAFT")
        )
        assertEquals(mapOf("com.a" to "gagal1"), WarningFlags.fromMasterApps(rows))
    }
}
