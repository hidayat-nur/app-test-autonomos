package com.appautomation.domain.daily

/**
 * Active time per stage of one day run (Fase 3 P2). Fed with "the stage being worked on now"
 * (a [Stage] name or [TEST]; null = paused, stopped or between engines), so pauses never count.
 */
data class StageTimes(
    /** Closed time per stage key, ms. */
    val ms: Map<String, Long> = emptyMap(),
    val current: String? = null,
    val since: Long = 0L
) {
    fun observe(stage: String?, now: Long): StageTimes {
        if (stage == current) return this
        return StageTimes(at(now), stage, now)
    }

    /** [ms] plus the stage still open at [now]. */
    fun at(now: Long): Map<String, Long> {
        val open = current ?: return ms
        return ms + (open to (ms[open] ?: 0L) + (now - since).coerceAtLeast(0L))
    }

    companion object {
        const val TEST = "TEST"
    }
}
