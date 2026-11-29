package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayProgressTest {

    private val minute = 60_000L

    @Test fun `progress is weighted by expected time, not by count`() {
        // 10 daily tasks (90 s each = 900 s) done, 0 of 100 tests (66 s each = 6 600 s): 900 / 7 500 = 12%
        val p = DayProgress.Input(dailyTotal = 10, dailyFinished = 10, testTotal = 100, testFinished = 0, testDurationMs = minute)
        assertEquals(0.12f, DayProgress.fraction(p), 0.001f)
        assertEquals(6_600_000L, DayProgress.remainingMs(p))
    }

    @Test fun `nothing to do is complete, everything done is complete`() {
        assertEquals(1f, DayProgress.fraction(DayProgress.Input(0, 0, 0, 0, minute)), 0f)
        assertEquals(1f, DayProgress.fraction(DayProgress.Input(3, 3, 5, 5, minute)), 0f)
        assertEquals(0L, DayProgress.remainingMs(DayProgress.Input(3, 3, 5, 5, minute)))
    }

    @Test fun `estimate before starting`() =
        assertEquals(20 * 90_000L + 200 * 66_000L, DayProgress.estimateMs(dailyCount = 20, testCount = 200, testDurationMs = minute))

    @Test fun `stage state from its task statuses`() {
        assertNull(DayProgress.stageState(emptyList(), active = false))
        assertEquals(DayProgress.StageState.RUNNING, DayProgress.stageState(listOf(RunStatus.DONE, RunStatus.PENDING), active = true))
        assertEquals(DayProgress.StageState.PENDING, DayProgress.stageState(listOf(RunStatus.PENDING), active = false))
        assertEquals(DayProgress.StageState.DONE, DayProgress.stageState(listOf(RunStatus.DONE, RunStatus.DONE), active = false))
        assertEquals(DayProgress.StageState.DONE_WITH_PROBLEMS, DayProgress.stageState(listOf(RunStatus.DONE, RunStatus.NEEDS_MANUAL), active = false))
        assertEquals(DayProgress.StageState.DONE_WITH_PROBLEMS, DayProgress.stageState(listOf(RunStatus.FAILED), active = false))
    }
}
