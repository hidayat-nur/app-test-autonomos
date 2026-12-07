package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType

/** One row of "Yang perlu kamu" (Fase 3 P1): a task the run could not finish on its own. */
data class NeedsYouItem(
    val taskId: String, val appName: String, val packageName: String, val group: Group, val reason: String,
    /** Picks what "Buka" opens: the app, its Play page (rating/update) or its app info (uninstall). */
    val taskType: TaskType = TaskType.TEST_APP
) {
    /** In display order: what the tester can finish now first, information last. */
    enum class Group { MANUAL, RETRY, NOT_TODAY, NEEDS_ACCOUNT }
}

/** Built from the effective status (what the phone shows), so it stays right after the app is reopened. */
object NeedsYou {

    fun of(tasks: List<DailyTask>, effective: Map<String, TaskProgress>, reasons: Map<String, String>): List<NeedsYouItem> =
        tasks.mapNotNull { task ->
            val p = effective[task.id] ?: return@mapNotNull null
            val group = when {
                p.status == RunStatus.NEEDS_MANUAL -> NeedsYouItem.Group.MANUAL
                p.status == RunStatus.FAILED && p.permanent -> NeedsYouItem.Group.NOT_TODAY
                p.status == RunStatus.FAILED -> NeedsYouItem.Group.RETRY
                p.status == RunStatus.DONE && p.loginState == LoginState.NEEDS_ACCOUNT -> NeedsYouItem.Group.NEEDS_ACCOUNT
                else -> return@mapNotNull null
            }
            val reason = CardReason.of(p, reasons[task.id], task.hasCredentials) ?: when (group) {
                NeedsYouItem.Group.RETRY -> "Belum berhasil — tekan Coba lagi"
                NeedsYouItem.Group.NOT_TODAY -> "Tidak bisa diulang hari ini"
                else -> "Selesaikan sendiri di app"
            }
            NeedsYouItem(task.id, task.appName.ifBlank { task.packageName }, task.packageName, group, reason, task.taskType)
        }.sortedBy { it.group.ordinal }   // stable: task order kept inside a group
}
