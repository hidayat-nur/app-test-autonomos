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

    /** "Samsung SM-A155F · 7f2c": no setup on the phone, still tells phones apart (owner, 7 Des). */
    fun phoneLabel(manufacturer: String, model: String, deviceId: String): String {
        val brand = manufacturer.trim().replaceFirstChar { it.uppercase() }
        val m = model.trim().let { if (it.startsWith(brand, ignoreCase = true)) it.substring(brand.length).trim() else it }
        val name = listOf(brand, m).filter { it.isNotEmpty() }.joinToString(" ")
        return "$name · ${deviceId.take(4)}"
    }

    fun build(
        date: String,
        deviceId: String,
        phone: String,
        appVersion: String,
        now: Long,
        tasks: Map<String, Task>,
        tested: Set<String>,
        stageMs: Map<String, Long>
    ): Map<String, Any> = buildMap {
        put("date", date)
        put("device", deviceId)
        put("phone", phone)
        put("appVersion", appVersion)
        put("updatedAt", now)
        put("tasks", tasks.mapValues { (_, t) ->
            buildMap<String, Any> {
                put("status", t.status.name)
                t.reason?.trim()?.takeIf { it.isNotEmpty() }?.let { put("reason", it.take(REASON_MAX)) }
            }
        })
        put("tested", tested.sorted())
        if (stageMs.isNotEmpty()) put("stages", stageMs)
    }
}
