package com.example

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * تست منطق الگوی ساعت ورود/خروج (میانگین‌گیری از تاریخچه).
 */
class WorkPatternTest {

    private val now = System.currentTimeMillis()

    private fun record(daysAgo: Int, startH: Int, startM: Int, endH: Int, endM: Int, dayOfWeek: Int? = null): TimeRecord {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now - TimeUnit.DAYS.toMillis(daysAgo.toLong())
        cal.set(Calendar.HOUR_OF_DAY, startH)
        cal.set(Calendar.MINUTE, startM)
        cal.set(Calendar.SECOND, 0)
        val start = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, endH)
        cal.set(Calendar.MINUTE, endM)
        var end = cal.timeInMillis
        if (end <= start) end += TimeUnit.DAYS.toMillis(1)
        return TimeRecord(
            jalaliYear = 1405, jalaliMonth = 9, jalaliDay = 1,
            startTimeMillis = start, endTimeMillis = end
        )
    }

    @Test
    fun medianOfSameWeekdayIsPreferred() {
        // سه شنبه‌های قبل: خروج 16:00، 16:30، 17:00 → میانه 16:30
        val targetDow = Calendar.TUESDAY
        val records = mutableListOf<TimeRecord>()
        var daysAgo = 1
        var added = 0
        while (added < 3 && daysAgo < 28) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = now - TimeUnit.DAYS.toMillis(daysAgo.toLong())
            if (cal.get(Calendar.DAY_OF_WEEK) == targetDow) {
                val endH = 16 + added / 2
                val endM = if (added % 2 == 0) 0 else 30
                records += record(daysAgo, 7, 0, endH, endM)
                added++
            }
            daysAgo++
        }
        // یک روز دیگر با خروج خیلی دیرتر که نباید روی میانه همان روز هفته اثر بگذارد
        records += record(2, 7, 0, 22, 0)

        val pattern = WorkPattern.fromRecords(records, targetDow, now)
        assertEquals(16 * 60 + 30, pattern.endMinutes)
        assertEquals(7 * 60, pattern.startMinutes)
    }

    @Test
    fun overnightOutlierIsExcluded() {
        // شیفتی که شب جا مانده و صبح روز بعد بسته شده (۲۵ ساعت) باید حذف شود
        val cal = Calendar.getInstance()
        cal.timeInMillis = now - TimeUnit.DAYS.toMillis(3)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        cal.set(Calendar.HOUR_OF_DAY, 7)
        cal.set(Calendar.MINUTE, 0)
        val start = cal.timeInMillis
        val bad = TimeRecord(
            jalaliYear = 1405, jalaliMonth = 9, jalaliDay = 1,
            startTimeMillis = start,
            endTimeMillis = start + TimeUnit.HOURS.toMillis(25)
        )
        val good = record(10, 7, 30, 16, 0)
        val pattern = WorkPattern.fromRecords(listOf(bad, good), dow, now)
        assertEquals(16 * 60, pattern.endMinutes)
    }

    @Test
    fun emptyHistoryFallsBackToDefaults() {
        val pattern = WorkPattern.fromRecords(emptyList(), Calendar.SATURDAY, now)
        assertEquals(WorkPattern.DEFAULT_START_MINUTES, pattern.startMinutes)
        assertEquals(WorkPattern.DEFAULT_START_MINUTES + 7 * 60, pattern.endMinutes)

        val thursday = WorkPattern.fromRecords(emptyList(), Calendar.THURSDAY, now)
        assertEquals(WorkPattern.DEFAULT_START_MINUTES + 5 * 60, thursday.endMinutes)
    }

    @Test
    fun openShiftIsIgnored() {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now - TimeUnit.DAYS.toMillis(1)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val open = TimeRecord(
            jalaliYear = 1405, jalaliMonth = 9, jalaliDay = 1,
            startTimeMillis = cal.timeInMillis, endTimeMillis = null
        )
        val pattern = WorkPattern.fromRecords(listOf(open), dow, now)
        assertEquals(WorkPattern.DEFAULT_START_MINUTES, pattern.startMinutes)
    }
}
