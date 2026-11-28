package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType

/**
 * "Pernah gagal" markers: the owner flags an app in the admin web (master_apps.warning + warningNote,
 * e.g. "gagal1"); the phone highlights that app's tasks so the team works on them with extra care.
 */
object WarningFlags {

    /** The few master_apps fields this needs, Firestore-free so it can be unit-tested. */
    data class MasterRow(val packageName: String, val warning: Boolean, val note: String, val status: String)

    private const val DEFAULT_NOTE = "gagal"

    /** packageName -> note, for flagged apps that still matter (not deleted). */
    fun fromMasterApps(rows: List<MasterRow>): Map<String, String> =
        rows.filter { it.warning && it.packageName.isNotBlank() && it.status != "DELETED" }
            .associate { it.packageName.trim() to it.note.trim().ifEmpty { DEFAULT_NOTE } }

    /** taskId -> note for the day's tasks whose package is flagged. Notes (free text) are never flagged. */
    fun forTasks(tasks: List<DailyTask>, warnings: Map<String, String>): Map<String, String> =
        tasks.filter { it.taskType != TaskType.NOTES && it.packageName.isNotBlank() }
            .mapNotNull { t -> warnings[t.packageName.trim()]?.let { t.id to it.trim().ifEmpty { DEFAULT_NOTE } } }
            .toMap()
}
