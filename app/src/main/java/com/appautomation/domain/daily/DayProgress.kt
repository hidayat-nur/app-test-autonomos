package com.appautomation.domain.daily

/**
 * One number for the whole day run (owner, 29 Nov: one big ring): daily tasks and app tests weighted
 * by the time they usually take, so the ring and "sisa ± …" move at an honest pace.
 */
object DayProgress {

    /** A daily task (uninstall / install+login / update / rating) takes about this long on the A71. */
    const val DAILY_TASK_MS = 90_000L

    data class Input(val dailyTotal: Int, val dailyFinished: Int, val testTotal: Int, val testFinished: Int, val testDurationMs: Long)

    enum class StageState { PENDING, RUNNING, DONE, DONE_WITH_PROBLEMS }

    private fun testUnit(durationMs: Long) = durationMs + DailyTestPlan.OVERHEAD_PER_APP_MS

    fun fraction(i: Input): Float {
        val total = i.dailyTotal * DAILY_TASK_MS + i.testTotal * testUnit(i.testDurationMs)
        if (total <= 0) return 1f
        val done = i.dailyFinished.coerceAtMost(i.dailyTotal) * DAILY_TASK_MS + i.testFinished.coerceAtMost(i.testTotal) * testUnit(i.testDurationMs)
        return (done.toFloat() / total).coerceIn(0f, 1f)
    }

    fun remainingMs(i: Input): Long =
        (i.dailyTotal - i.dailyFinished).coerceAtLeast(0) * DAILY_TASK_MS +
            (i.testTotal - i.testFinished).coerceAtLeast(0) * testUnit(i.testDurationMs)

    fun estimateMs(dailyCount: Int, testCount: Int, testDurationMs: Long): Long =
        dailyCount * DAILY_TASK_MS + testCount * testUnit(testDurationMs)

    /** Null = the stage has no work today (hidden or greyed). */
    fun stageState(statuses: List<RunStatus>, active: Boolean): StageState? {
        if (statuses.isEmpty()) return null
        if (active) return StageState.RUNNING
        val finished = statuses.all { it == RunStatus.DONE || it == RunStatus.FAILED || it == RunStatus.NEEDS_MANUAL || it == RunStatus.SKIPPED }
        if (!finished) return StageState.PENDING
        return if (statuses.any { it == RunStatus.FAILED || it == RunStatus.NEEDS_MANUAL }) StageState.DONE_WITH_PROBLEMS else StageState.DONE
    }
}
