package com.appautomation.domain.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Test

class NeedsYouTest {

    private fun task(id: String, type: TaskType = TaskType.TEST_APP, name: String = id, creds: String = "") =
        DailyTask(id = id, date = "2026-12-07", appName = name, packageName = "p.$id", taskType = type, credentials = creds)

    @Test fun `only tasks that need a hand show up, most actionable first`() {
        val tasks = listOf(
            task("done"), task("acct"), task("perm"), task("retry"), task("manual", creds = "u:p"), task("pending"), task("note", TaskType.NOTES)
        )
        val effective = mapOf(
            "done" to TaskProgress(RunStatus.DONE),
            "acct" to TaskProgress(RunStatus.DONE, LoginState.NEEDS_ACCOUNT),
            "perm" to TaskProgress(RunStatus.FAILED, permanent = true),
            "retry" to TaskProgress(RunStatus.FAILED),
            "manual" to TaskProgress(RunStatus.NEEDS_MANUAL, LoginState.NEEDS_MANUAL),
            "pending" to TaskProgress(RunStatus.PENDING)
        )
        val reasons = mapOf("perm" to "HP ini tidak kompatibel", "retry" to "Tombol Install tidak ditemukan", "done" to "stale")
        val items = NeedsYou.of(tasks, effective, reasons)
        assertEquals(listOf("manual", "retry", "perm", "acct"), items.map { it.taskId })
        assertEquals(
            listOf(NeedsYouItem.Group.MANUAL, NeedsYouItem.Group.RETRY, NeedsYouItem.Group.NOT_TODAY, NeedsYouItem.Group.NEEDS_ACCOUNT),
            items.map { it.group }
        )
        assertEquals("Login belum diverifikasi", items[0].reason)
        assertEquals("Tombol Install tidak ditemukan", items[1].reason)
        assertEquals("HP ini tidak kompatibel", items[2].reason)
        assertEquals(CardReason.NEEDS_ACCOUNT, items[3].reason)
    }

    @Test fun `a blank app name falls back to the package, order inside a group follows the task list`() {
        val tasks = listOf(task("b", name = ""), task("a"))
        val effective = mapOf("a" to TaskProgress(RunStatus.FAILED), "b" to TaskProgress(RunStatus.FAILED))
        val items = NeedsYou.of(tasks, effective, emptyMap())
        assertEquals(listOf("p.b", "a"), items.map { it.appName })
        assertEquals("Belum berhasil — tekan Coba lagi", items[1].reason)
    }

    @Test fun `nothing to do gives an empty list`() {
        assertEquals(emptyList<NeedsYouItem>(), NeedsYou.of(listOf(task("x")), mapOf("x" to TaskProgress(RunStatus.DONE)), emptyMap()))
        assertEquals(emptyList<NeedsYouItem>(), NeedsYou.of(listOf(task("y")), emptyMap(), emptyMap()))
    }
}
