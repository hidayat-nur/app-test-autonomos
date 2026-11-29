package com.appautomation.domain.daily

/**
 * Apps the owner flagged with a Warning in the admin web (master_apps.warning + warningNote, e.g.
 * "gagal1"), listed on their own tab so the team knows which apps failed a test before.
 */
object WarningFlags {

    /** The master_apps fields this needs, Firestore-free so it can be unit-tested. */
    data class MasterRow(
        val packageName: String,
        val warning: Boolean,
        val note: String,
        val status: String,
        val appName: String = "",
        val updatedAt: Long = 0
    )

    data class WarningApp(val appName: String, val packageName: String, val note: String, val updatedAt: Long)

    private const val DEFAULT_NOTE = "gagal"
    /** Archived/deleted apps are finished business; the list shows what the team still works on. */
    private val INACTIVE = setOf("ARCHIVED", "DELETED")

    fun activeApps(rows: List<MasterRow>): List<WarningApp> =
        rows.filter { it.warning && it.status !in INACTIVE && (it.packageName.isNotBlank() || it.appName.isNotBlank()) }
            .map {
                val pkg = it.packageName.trim()
                WarningApp(
                    appName = it.appName.trim().ifEmpty { pkg },
                    packageName = pkg,
                    note = it.note.trim().ifEmpty { DEFAULT_NOTE },
                    updatedAt = it.updatedAt
                )
            }
            .sortedByDescending { it.updatedAt }
}
