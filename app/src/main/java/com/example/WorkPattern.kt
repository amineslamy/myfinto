package com.example

import android.icu.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * الگوی ساعت ورود/خروج کاربر از روی تاریخچه ۲۸ روز اخیر.
 * ترجیح با همان روز هفته است (مثلاً خروج‌های شنبه‌های قبل)؛ اگر نمونه کافی
 * نباشد از میانه (median) همه روزهای اخیر استفاده می‌شود.
 */
object WorkPattern {

    data class Pattern(val startMinutes: Int, val endMinutes: Int)

    const val DEFAULT_START_MINUTES = 7 * 60 // 07:00

    private val HISTORY_MS = TimeUnit.DAYS.toMillis(28)
    private val MAX_SHIFT_MS = TimeUnit.HOURS.toMillis(16)

    fun standardEndMinutes(startMinutes: Int, dayOfWeek: Int): Int {
        val hours = if (dayOfWeek == Calendar.THURSDAY) 5 else 7
        return (startMinutes + hours * 60).coerceAtMost(23 * 60 + 59)
    }

    fun minutesOfDay(millis: Long): Int {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }

    fun dayOfWeekOf(millis: Long): Int {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(java.util.Calendar.DAY_OF_WEEK)
    }

    private fun median(values: List<Int>): Int? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    /**
     * رکوردهای ناقص (شیفت باز) و رکوردهای پرت (بیش از ۱۶ ساعت، مثلاً شیفتی که
     * شب جا مانده) کنار گذاشته می‌شوند تا الگو خراب نشود.
     */
    fun fromRecords(records: List<TimeRecord>, dayOfWeek: Int, nowMillis: Long): Pattern {
        val cutoff = nowMillis - HISTORY_MS
        val completed = records.filter { r ->
            val end = r.endTimeMillis ?: return@filter false
            val duration = end - r.startTimeMillis
            r.startTimeMillis >= cutoff && duration > 0 && duration <= MAX_SHIFT_MS
        }
        val sameDow = completed.filter { dayOfWeekOf(it.startTimeMillis) == dayOfWeek }
        val pool = if (sameDow.size >= 2) sameDow else completed

        val start = median(pool.map { minutesOfDay(it.startTimeMillis) }) ?: DEFAULT_START_MINUTES
        val end = median(pool.map { minutesOfDay(it.endTimeMillis!!) })
            ?: standardEndMinutes(start, dayOfWeek)

        return Pattern(
            startMinutes = start.coerceIn(0, 23 * 60 + 59),
            endMinutes = if (end > start) end else standardEndMinutes(start, dayOfWeek)
        )
    }

    fun formatMinutes(minutes: Int): String =
        String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60)
}
