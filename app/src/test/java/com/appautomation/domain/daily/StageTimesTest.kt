package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Test

class StageTimesTest {

    private val min = 60_000L

    @Test fun `stages add up their own active time in order`() {
        val t = StageTimes()
            .observe("UNINSTALL", 0)
            .observe("INSTALL", 2 * min)
            .observe("TEST", 20 * min)
            .observe(null, 65 * min)
        assertEquals(mapOf("UNINSTALL" to 2 * min, "INSTALL" to 18 * min, "TEST" to 45 * min), t.ms)
    }

    @Test fun `a pause does not count and the stage resumes where it was`() {
        val t = StageTimes()
            .observe("INSTALL", 0)
            .observe(null, 5 * min)          // paused
            .observe("INSTALL", 30 * min)    // resumed
            .observe(null, 33 * min)
        assertEquals(mapOf("INSTALL" to 8 * min), t.ms)
    }

    @Test fun `the same observation twice changes nothing`() {
        val a = StageTimes().observe("RATE", 0)
        assertEquals(a, a.observe("RATE", 3 * min))
    }

    @Test fun `the open stage counts up to now`() {
        val t = StageTimes().observe("UPDATE", 0).observe("RATE", min)
        assertEquals(mapOf("UPDATE" to min, "RATE" to 2 * min), t.at(3 * min))
        assertEquals(mapOf("UPDATE" to min), t.ms)
    }

    @Test fun `a sweep back to an earlier stage adds to it`() {
        val t = StageTimes().observe("INSTALL", 0).observe("RATE", min).observe("INSTALL", 2 * min).observe(null, 4 * min)
        assertEquals(mapOf("INSTALL" to 3 * min, "RATE" to min), t.ms)
    }
}
