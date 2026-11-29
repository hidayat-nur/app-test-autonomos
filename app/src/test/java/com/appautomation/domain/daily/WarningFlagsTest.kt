package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Test

class WarningFlagsTest {

    private fun row(pkg: String, status: String, note: String = "gagal", warning: Boolean = true, name: String = pkg, updated: Long = 0) =
        WarningFlags.MasterRow(packageName = pkg, warning = warning, note = note, status = status, appName = name, updatedAt = updated)

    @Test fun `only active flagged apps are listed - archived, deleted and unflagged are not`() {
        val rows = listOf(
            row("com.a", "PUBLISHED"), row("com.b", "ARCHIVED"), row("com.c", "DELETED"),
            row("com.d", "PUBLISHED", warning = false), row("com.e", "DRAFT")
        )
        assertEquals(listOf("com.a", "com.e"), WarningFlags.activeApps(rows).map { it.packageName }.sorted())
    }

    @Test fun `newest warning first, blank note reads gagal, name falls back to package`() {
        val list = WarningFlags.activeApps(listOf(
            row("com.old", "PUBLISHED", name = "Lama", updated = 1),
            row("com.new", "PUBLISHED", note = " ", name = "", updated = 9)
        ))
        assertEquals(listOf("com.new", "com.old"), list.map { it.packageName })
        assertEquals("gagal", list[0].note)
        assertEquals("com.new", list[0].appName)
    }

    @Test fun `rows without a package are kept by name (client registered before the app existed)`() {
        val list = WarningFlags.activeApps(listOf(row("", "PUBLISHED", name = "Klien X")))
        assertEquals(listOf("Klien X"), list.map { it.appName })
    }
}
