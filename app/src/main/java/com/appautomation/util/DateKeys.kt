package com.appautomation.util

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Firestore `daily_tasks.date` keys are plain `yyyy-MM-dd` ASCII strings. They must be
 * produced with [Locale.US]: with the device locale some languages render digits in
 * their own script and the key would never match (B4). Display formatting is separate
 * and may use the user's locale.
 */
object DateKeys {
    private const val KEY_PATTERN = "yyyy-MM-dd"

    private fun keyFormat(tz: TimeZone = TimeZone.getDefault()) =
        SimpleDateFormat(KEY_PATTERN, Locale.US).apply { timeZone = tz; isLenient = false }

    /** Today's key in the device time zone. */
    fun today(now: Date = Date(), tz: TimeZone = TimeZone.getDefault()): String = keyFormat(tz).format(now)

    /** Parse a key; null when malformed. */
    fun parse(key: String, tz: TimeZone = TimeZone.getDefault()): Date? = try {
        keyFormat(tz).parse(key)
    } catch (e: ParseException) {
        null
    }

    /** Shift a key by [days]; a malformed key falls back to today. */
    fun shift(key: String, days: Int, tz: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(tz)
        parse(key, tz)?.let { cal.time = it }
        cal.add(Calendar.DAY_OF_MONTH, days)
        return keyFormat(tz).format(cal.time)
    }

    /** Human form for the UI, e.g. "28 Nov 26". Malformed keys are shown as-is. */
    fun display(key: String, tz: TimeZone = TimeZone.getDefault()): String {
        val date = parse(key, tz) ?: return key
        return SimpleDateFormat("d MMM yy", Locale("id", "ID")).apply { timeZone = tz }.format(date)
    }
}
