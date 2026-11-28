package com.appautomation.domain.daily

/** Counts for the summary strip and the overall progress bar. */
data class RunProgress(
    val done: Int = 0,
    val failed: Int = 0,
    val manual: Int = 0,
    val skipped: Int = 0,
    val total: Int = 0
) {
    val finished: Int get() = done + failed + manual + skipped
    val remaining: Int get() = (total - finished).coerceAtLeast(0)
    val fraction: Float get() = if (total <= 0) 0f else (finished.toFloat() / total).coerceIn(0f, 1f)
    val percent: Int get() = (fraction * 100).toInt()
    val isComplete: Boolean get() = total > 0 && finished >= total

    companion object {
        fun of(statuses: Collection<RunStatus>): RunProgress = RunProgress(
            done = statuses.count { it == RunStatus.DONE },
            failed = statuses.count { it == RunStatus.FAILED },
            manual = statuses.count { it == RunStatus.NEEDS_MANUAL },
            skipped = statuses.count { it == RunStatus.SKIPPED },
            total = statuses.size
        )
    }
}
