package com.appautomation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class DateKeysTest {
    private val tz = TimeZone.getTimeZone("Asia/Jakarta")

    @Test
    fun `today uses ascii digits regardless of default locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            val cal = Calendar.getInstance(tz).apply { set(2026, Calendar.NOVEMBER, 28, 10, 0, 0) }
            assertEquals("2026-11-28", DateKeys.today(cal.time, tz))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `shift moves across month boundaries`() {
        assertEquals("2026-12-01", DateKeys.shift("2026-11-30", 1, tz))
        assertEquals("2026-10-31", DateKeys.shift("2026-11-01", -1, tz))
    }

    @Test
    fun `parse rejects malformed keys`() {
        assertNull(DateKeys.parse("28/11/2026", tz))
        assertNull(DateKeys.parse("", tz))
    }

    @Test
    fun `display renders indonesian short form`() {
        assertEquals("28 Nov 26", DateKeys.display("2026-11-28", tz))
        assertEquals("garbage", DateKeys.display("garbage", tz))
    }
}
