package com.appautomation.domain.daily

/** "Was this app really tested?" — sampled once per second during its test window. */
object ForegroundCheck {
    /** At least half of the samples saw the app in front; no samples (screen off, no reading) is a fail. */
    fun passed(samples: Int, inFront: Int, minRatio: Double = 0.5): Boolean =
        samples > 0 && inFront >= samples * minRatio

    /** What the team reads (and can pass on to the app owner) when an app did not stay in front. */
    fun failReason(samples: Int, inFront: Int): String = when {
        samples == 0 -> "Waktu test tidak terbaca (layar mati?)"
        inFront == 0 -> "App langsung tertutup setiap dibuka (kemungkinan crash)"
        else -> "App sering tertutup atau berpindah (${inFront * 100 / samples}% waktu di depan)"
    }
}

/**
 * The day's Test work on one phone (owner, 29 Nov: "ga boleh ada yang terlewat"): every installed web
 * app gets tested, untested ones first, with an honest time estimate.
 */
object DailyTestPlan {

    /** Launch, settle and the gap between apps, measured roughly on the A71. */
    const val OVERHEAD_PER_APP_MS = 6_000L

    fun <T> remaining(apps: List<T>, packageOf: (T) -> String, tested: Set<String>): List<T> =
        apps.filter { packageOf(it) !in tested }

    fun <T> untestedFirst(apps: List<T>, packageOf: (T) -> String, tested: Set<String>): List<T> =
        apps.sortedBy { packageOf(it) in tested }   // stable: keeps the chosen order within each group

    fun estimateMillis(count: Int, durationPerAppMs: Long): Long = count * (durationPerAppMs + OVERHEAD_PER_APP_MS)

    fun formatDuration(ms: Long): String {
        val totalMin = ms / 60_000
        if (totalMin < 1) return "< 1 mnt"
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "$h jam $m mnt" else "$m mnt"
    }

    /** Active web apps that are not on this phone, in web order. */
    fun notInstalled(webPackages: List<String>, installed: Set<String>): List<String> =
        webPackages.filter { it !in installed }
}
