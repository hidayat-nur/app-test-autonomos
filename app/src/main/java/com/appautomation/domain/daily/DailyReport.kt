package com.appautomation.domain.daily

/**
 * What one phone tells the admin web about its day (Fase 3 P3): one Firestore document per phone per
 * day, `daily_reports/{date}_{deviceId}`. Status and a short reason only — never credentials or the
 * login the AI created. Written with mergeFields over [build]'s keys, so each field is replaced whole
 * (a stale reason never survives a later DONE) and a missing "stages" keeps the stored times.
 */
object DailyReport {
    const val COLLECTION = "daily_reports"
    private const val REASON_MAX = 120

    data class Task(val status: RunStatus, val reason: String?)

    fun docId(date: String, deviceId: String) = "${date}_$deviceId"

    /**
     * "Samsung SM-A155F · 7f2c": the label of a phone whose tester has not filled in [TesterIdentity] yet
     * (owner, 7 Des), still telling phones apart.
     */
    fun phoneLabel(manufacturer: String, model: String, deviceId: String): String =
        "${brandModel(manufacturer, model)} · ${deviceId.take(4)}"

    /** "Samsung SM-A155F"; "HP" when the phone tells nothing. */
    fun brandModel(manufacturer: String, model: String): String {
        val brand = manufacturer.trim().replaceFirstChar { it.uppercase() }
        // Drop a repeated brand only as a whole word: "Google Pixel 6a" → "Pixel 6a", but "LGM-V300K" stays.
        val m = model.trim().let { if (brand.isNotEmpty() && it.startsWith("$brand ", ignoreCase = true)) it.substring(brand.length).trim() else it }
        return listOf(brand, m).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "HP" }
    }

    private val EMAIL = Regex("""[^\s@()]+@[^\s@()]+""")
    private val IN_FRONT = Regex("""\s*\(sekarang:[^)]*\)""")

    /**
     * Report-safe reason (review Fase 3): an AI give-up text can name the tester's Google account and
     * "(sekarang: <package>)" names an unrelated app; both stay on the phone only.
     */
    fun cleanReason(reason: String?): String? =
        reason?.replace(EMAIL, "[akun]")?.replace(IN_FRONT, "")?.trim()?.takeIf { it.isNotEmpty() }?.take(REASON_MAX)

    /**
     * The apps to report as tested in [reportDate]'s document. [tested] is the phone's set for [today]. A run of an
     * earlier date ([runDate], e.g. yesterday's tasks done the next morning, owner 10 Des) tests under that date, so its
     * report gets the set too — before v1.14 it got nothing and the phone looked untested. Any other date: none.
     */
    fun testedFor(reportDate: String, today: String, runDate: String, tested: Set<String>): Set<String> =
        if (reportDate == today || reportDate == runDate) tested else emptySet()

    fun build(
        date: String,
        deviceId: String,
        phone: String,
        appVersion: String,
        now: Long,
        tasks: Map<String, Task>,
        tested: Set<String>,
        stageMs: Map<String, Long>,
        tester: String? = null,
        /** Active web apps installed on this phone; null (server list not known yet) keeps the stored field. */
        installed: Set<String>? = null,
        /** Firebase anonymous uid (v1.14); null (not signed in yet) keeps the stored field. */
        authUid: String? = null
    ): Map<String, Any> = buildMap {
        put("date", date)
        put("device", deviceId)
        put("phone", phone)
        // Always written: fields are replaced whole, so a phone that lost its name must not keep the old one.
        put("tester", tester.orEmpty())
        put("appVersion", appVersion)
        put("updatedAt", now)
        put("tasks", tasks.mapValues { (_, t) ->
            buildMap<String, Any> {
                put("status", t.status.name)
                cleanReason(t.reason)?.let { put("reason", it) }
            }
        })
        put("tested", tested.sorted())
        if (stageMs.isNotEmpty()) put("stages", stageMs)
        installed?.let { put("installed", it.sorted()) }
        authUid?.let { put("authUid", it) }
    }
}
