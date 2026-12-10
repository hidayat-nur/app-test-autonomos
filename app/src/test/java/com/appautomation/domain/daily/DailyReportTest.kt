package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DailyReportTest {

    @Test fun `report holds status, short reason, tested apps and stage times`() {
        val long = "x".repeat(300)
        val doc = DailyReport.build(
            date = "2026-12-07", deviceId = "7f2c9a00-1111", phone = "Samsung SM-A155F · 7f2c", appVersion = "1.11.0", now = 42L,
            tasks = mapOf(
                "t1" to DailyReport.Task(RunStatus.DONE, null),
                "t2" to DailyReport.Task(RunStatus.FAILED, long),
                "t3" to DailyReport.Task(RunStatus.NEEDS_MANUAL, "  ")
            ),
            tested = setOf("b.app", "a.app"),
            stageMs = mapOf("INSTALL" to 1000L)
        )
        assertEquals("2026-12-07", doc["date"])
        assertEquals("7f2c9a00-1111", doc["device"])
        assertEquals("Samsung SM-A155F · 7f2c", doc["phone"])
        assertEquals(42L, doc["updatedAt"])
        assertEquals(listOf("a.app", "b.app"), doc["tested"])
        assertEquals(mapOf("INSTALL" to 1000L), doc["stages"])
        @Suppress("UNCHECKED_CAST") val tasks = doc["tasks"] as Map<String, Map<String, Any>>
        assertEquals(mapOf("status" to "DONE"), tasks["t1"])
        assertEquals(120, (tasks["t2"]!!["reason"] as String).length)
        assertEquals(mapOf("status" to "NEEDS_MANUAL"), tasks["t3"])
    }

    // Review Fase 3: an AI give-up reason can name the tester's Google account; the report is readable by anyone.
    @Test fun `reasons lose email addresses and the package that was in front`() {
        assertEquals(
            "Login AI: akun [akun] tidak ada di pilihan",
            DailyReport.cleanReason("Login AI: akun budi.tester@gmail.com tidak ada di pilihan")
        )
        assertEquals("App tidak di depan", DailyReport.cleanReason("App tidak di depan (sekarang: com.whatsapp)"))
        assertEquals(null, DailyReport.cleanReason("   "))
        assertEquals(120, DailyReport.cleanReason("y".repeat(300))!!.length)
    }

    // v1.13.1: the Telegram guard reads which web apps each phone has ("Sari 5/10 terpasang").
    @Test fun `the anonymous uid is sent once known, and left out before sign-in`() {
        assertEquals("uid1", DailyReport.build("2026-12-10", "d", "p", "1", 0L, emptyMap(), emptySet(), emptyMap(), authUid = "uid1")["authUid"])
        assertFalse(DailyReport.build("2026-12-10", "d", "p", "1", 0L, emptyMap(), emptySet(), emptyMap()).containsKey("authUid"))
    }

    @Test fun `installed web apps are sent sorted, and left out while the server list is unknown`() {
        val doc = DailyReport.build("2026-12-10", "d", "p", "1", 0L, emptyMap(), emptySet(), emptyMap(), installed = setOf("b.app", "a.app"))
        assertEquals(listOf("a.app", "b.app"), doc["installed"])
        assertFalse(DailyReport.build("2026-12-10", "d", "p", "1", 0L, emptyMap(), emptySet(), emptyMap()).containsKey("installed"))
    }

    @Test fun `phone label never starts with a dot when the brand is unknown`() {
        assertEquals("HP · ab12", DailyReport.phoneLabel("", " ", "ab12cd"))
        assertEquals("LG LGM-V300K · ab12", DailyReport.phoneLabel("LG", "LGM-V300K", "ab12cd"))
    }

    // After the app restarts the in-memory stage times are gone: leave the stored ones alone.
    @Test fun `no stage times means the field is left out, not cleared`() {
        val doc = DailyReport.build("2026-12-07", "d", "p", "1", 0L, emptyMap(), emptySet(), emptyMap())
        assertFalse(doc.containsKey("stages"))
    }

    @Test fun `phone label is brand, model and a short id without repeating the brand`() {
        assertEquals("Samsung SM-A155F · 7f2c", DailyReport.phoneLabel("samsung", "SM-A155F", "7f2c9a00-1111"))
        assertEquals("Google Pixel 6a · ab12", DailyReport.phoneLabel("Google", "Google Pixel 6a", "ab12cd"))
        assertEquals("Xiaomi · ab12", DailyReport.phoneLabel("Xiaomi", "", "ab12cd"))
    }

    @Test fun `tester name is always written so a lost name does not linger`() {
        val named = DailyReport.build("2026-12-09", "d", "Linda · Galaxy A71 · border11", "1.12.0", 0L, emptyMap(), emptySet(), emptyMap(), tester = "Linda")
        assertEquals("Linda", named["tester"])
        assertFalse(named.values.any { it.toString().contains('@') })
        val unnamed = DailyReport.build("2026-12-09", "d", "p", "1.12.0", 0L, emptyMap(), emptySet(), emptyMap())
        assertEquals("", unnamed["tester"])
    }

    @Test fun `doc id is one per phone per day`() {
        assertEquals("2026-12-07_dev", DailyReport.docId("2026-12-07", "dev"))
    }

    @Test fun `yesterday's tasks run the next morning report the morning's tests under yesterday`() {
        val apps = setOf("a.app")
        assertEquals(apps, DailyReport.testedFor("2026-12-10", "2026-12-11", "2026-12-10", apps))
        assertEquals(apps, DailyReport.testedFor("2026-12-11", "2026-12-11", "2026-12-10", apps))
        assertEquals(apps, DailyReport.testedFor("2026-12-11", "2026-12-11", "", apps))
        assertEquals(emptySet<String>(), DailyReport.testedFor("2026-12-09", "2026-12-11", "2026-12-10", apps))
    }
}
