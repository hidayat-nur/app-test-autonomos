package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyTestPlanTest {

    @Test fun `an app counts as tested only if it was in front at least half of its window`() {
        assertTrue(ForegroundCheck.passed(samples = 60, inFront = 30))
        assertFalse(ForegroundCheck.passed(samples = 60, inFront = 29))
        assertFalse(ForegroundCheck.passed(samples = 0, inFront = 0))   // screen off / no reading at all
    }

    @Test fun `remaining keeps the list order and drops what was tested today`() {
        val apps = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "d"), DailyTestPlan.remaining(apps, { it }, tested = setOf("a", "c")))
    }

    @Test fun `estimate counts the test time plus launch overhead per app`() {
        // 200 apps x (60 s + 6 s) = 13 200 s = 3 h 40 min
        assertEquals(13_200_000L, DailyTestPlan.estimateMillis(200, 60_000L))
        assertEquals("3 jam 40 mnt", DailyTestPlan.formatDuration(13_200_000L))
        assertEquals("45 mnt", DailyTestPlan.formatDuration(45 * 60_000L))
        assertEquals("< 1 mnt", DailyTestPlan.formatDuration(20_000L))
    }

    @Test fun `web apps not installed on this phone`() {
        assertEquals(listOf("com.c"), DailyTestPlan.notInstalled(listOf("com.a", "com.c"), installed = setOf("com.a", "com.bca")))
    }

    @Test fun `untested apps come first, order otherwise kept`() {
        val sorted = DailyTestPlan.untestedFirst(listOf("a", "b", "c", "d"), { it }, tested = setOf("a", "c"))
        assertEquals(listOf("b", "d", "a", "c"), sorted)
    }
}
