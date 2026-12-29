package com.example

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.icu.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class TimeTrackingViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val dao = db.dao()
    private val repository = TimeTrackingRepository(dao)

    val allRecords = repository.allRecords.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allReports = repository.allReports.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allLeaves = repository.allLeaves.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allHolidays = repository.allHolidays.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allHourlyLeaves = repository.allHourlyLeaves.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _activeRecord = MutableStateFlow<TimeRecord?>(null)
    val activeRecord: StateFlow<TimeRecord?> = _activeRecord

    private val _currentMonthObligatoryHours = MutableStateFlow<Double>(0.0)
    val currentMonthObligatoryHours: StateFlow<Double> = _currentMonthObligatoryHours

    private val _currentMonthHourlyLeave = MutableStateFlow<Double>(0.0)
    val currentMonthHourlyLeave: StateFlow<Double> = _currentMonthHourlyLeave

    private val _currentMonthTourahiCount = MutableStateFlow<Int>(0)
    val currentMonthTourahiCount: StateFlow<Int> = _currentMonthTourahiCount

    // Reporting States
    private val _reportWorkedHours = MutableStateFlow(0.0)
    val reportWorkedHours: StateFlow<Double> = _reportWorkedHours

    private val _reportObligatoryHours = MutableStateFlow(0.0)
    val reportObligatoryHours: StateFlow<Double> = _reportObligatoryHours

    private val _reportLeaveDays = MutableStateFlow<List<LeaveDay>>(emptyList())
    val reportLeaveDays: StateFlow<List<LeaveDay>> = _reportLeaveDays

    private val _reportHourlyLeave = MutableStateFlow<Double>(0.0)
    val reportHourlyLeave: StateFlow<Double> = _reportHourlyLeave

    private val _reportHolidayDays = MutableStateFlow<List<OfficialHoliday>>(emptyList())
    val reportHolidayDays: StateFlow<List<OfficialHoliday>> = _reportHolidayDays

    init {
        checkActiveSession()
        loadCurrentMonthObligatoryHours()
        rescheduleReminders()
    }

    private fun rescheduleReminders() {
        viewModelScope.launch {
            WorkReminderScheduler.reschedule(getApplication())
        }
    }

    fun checkActiveSession() {
        viewModelScope.launch {
            _activeRecord.value = repository.getActiveRecord()
        }
    }

    private fun loadCurrentMonthObligatoryHours() {
        viewModelScope.launch {
            val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())
            _currentMonthObligatoryHours.value = monthlyObligatoryHours(today.year, today.month)
            _currentMonthHourlyLeave.value = hourlyLeaveInMonth(today.year, today.month)
            _currentMonthTourahiCount.value = tourahiUsesInYear(today.year)
        }
    }

    /** مجموع مرخصی ساعتی یک ماه، سقف‌خورده روی MONTHLY_HOURLY_LEAVE_CAP. */
    suspend fun hourlyLeaveInMonth(year: Int, month: Int): Double =
        repository.getHourlyLeavesForMonth(year, month).sumOf { it.hours }
            .coerceAtMost(MONTHLY_HOURLY_LEAVE_CAP)

    /** تعداد «بار»های استفاده‌شده از مرخصی توراهی در یک سال شمسی. */
    suspend fun tourahiUsesInYear(year: Int): Int {
        val groups = repository.getLeavesForYear(year)
            .filter { it.leaveType == LeaveTypes.TOURAHI }
            .map { it.groupId ?: it.id }
            .distinct()
        return groups.size
    }

    /**
     * ساعت موظفی ماه = مقدار دستی ذخیره شده (اگر باشد) یا مجموع استاندارد ماه،
     * منهای ساعت روزهایی که مرخصی روزانه یا تعطیلی رسمی ثبت شده‌اند.
     * اگر یک روز هم مرخصی و هم تعطیلی باشد، فقط یک‌بار کسر می‌شود.
     */
    suspend fun monthlyObligatoryHours(year: Int, month: Int): Double {
        val savedTarget = repository.getObligatoryHours(year, month)
        val base = savedTarget?.requiredHours ?: standardMonthlyHours(year, month)
        val deduction = monthAbsenceDeduction(year, month)
        return maxOf(0.0, base - deduction)
    }

    /** مجموع ساعات روزهایی که در ماه غیرکاری بوده‌اند (مرخصی یا تعطیلی رسمی)، بدون شمارش تکراری. */
    private suspend fun monthAbsenceDeduction(year: Int, month: Int): Double {
        val offDays = repository.getLeavesForMonth(year, month).map { it.jalaliDay }.toHashSet()
        offDays += repository.getHolidaysForMonth(year, month).map { it.jalaliDay }.toHashSet()
        return offDays.sumOf { dayStandardHours(year, month, it) }
    }

    fun standardMonthlyHours(year: Int, month: Int): Double {
        val daysInMonth = JalaliCalendarHelper.getDaysInMonth(year, month)
        var total = 0.0
        for (day in 1..daysInMonth) {
            total += dayStandardHours(year, month, day)
        }
        return total
    }

    /** ساعت استاندارد یک روز: جمعه صفر، پنجشنبه ۵، سایر روزهای کاری ۷. */
    fun dayStandardHours(year: Int, month: Int, day: Int): Double {
        val dayOfWeek = JalaliCalendarHelper.getDayOfWeekInt(year, month, day)
        return when (dayOfWeek) {
            Calendar.FRIDAY -> 0.0
            Calendar.THURSDAY -> 5.0
            else -> 7.0
        }
    }

    fun standardDailyHours(leave: LeaveDay): Double =
        dayStandardHours(leave.jalaliYear, leave.jalaliMonth, leave.jalaliDay)

    fun toggleShift() {
        viewModelScope.launch {
            val active = repository.getActiveRecord()
            val now = System.currentTimeMillis()
            val jDate = JalaliCalendarHelper.fromEpochMillis(now)

            if (active == null) {
                // Start Shift
                val newRecord = TimeRecord(
                    jalaliYear = jDate.year,
                    jalaliMonth = jDate.month,
                    jalaliDay = jDate.day,
                    startTimeMillis = now,
                    endTimeMillis = null
                )
                repository.insertRecord(newRecord)
            } else {
                // End Shift (End shift cannot be before start shift)
                val updated = active.copy(endTimeMillis = maxOf(active.startTimeMillis + 1000, now))
                repository.updateRecord(updated)
            }
            WorkReminderScheduler.cancelAll(getApplication())
            checkActiveSession()
            rescheduleReminders()
        }
    }

    fun saveObligatoryHours(year: Int, month: Int, hours: Double) {
        viewModelScope.launch {
            repository.insertObligatoryHours(MonthlyObligatoryHours(year, month, hours))
            loadCurrentMonthObligatoryHours()
        }
    }

    fun addManualRecord(year: Int, month: Int, day: Int, startH: Int, startM: Int, endH: Int, endM: Int) {
        viewModelScope.launch {
            val startMillis = JalaliCalendarHelper.toEpochMillis(year, month, day, startH, startM)
            val endMillis = JalaliCalendarHelper.toEpochMillis(year, month, day, endH, endM)
            
            // Adjust end time to be after start time if needed
            val finalEndMillis = if (endMillis <= startMillis) startMillis + 60 * 1000 else endMillis

            val record = TimeRecord(
                jalaliYear = year,
                jalaliMonth = month,
                jalaliDay = day,
                startTimeMillis = startMillis,
                endTimeMillis = finalEndMillis,
                isManual = true
            )
            repository.insertRecord(record)
            checkActiveSession()
            rescheduleReminders()
        }
    }

    fun updateRecord(record: TimeRecord) {
        viewModelScope.launch {
            repository.updateRecord(record)
            if (record.endTimeMillis != null) WorkReminderScheduler.cancelAll(getApplication())
            checkActiveSession()
            rescheduleReminders()
        }
    }

    fun deleteRecord(record: TimeRecord) {
        viewModelScope.launch {
            repository.deleteRecord(record)
            checkActiveSession()
            rescheduleReminders()
        }
    }

    fun generateReport(sYear: Int, sMonth: Int, sDay: Int, eYear: Int, eMonth: Int, eDay: Int) {
        viewModelScope.launch {
            val startMillis = JalaliCalendarHelper.toEpochMillis(sYear, sMonth, sDay, 0, 0)
            val endMillis = JalaliCalendarHelper.toEpochMillis(eYear, eMonth, eDay, 23, 59)
            val list = repository.getRecordsInRange(startMillis, endMillis)

            val rawWorked = list.sumOf { record ->
                val duration = (record.endTimeMillis ?: System.currentTimeMillis()) - record.startTimeMillis
                duration.toDouble() / (1000 * 60 * 60)
            }

            val leaveDays = leavesInRange(startMillis, endMillis)
            val holidayDays = holidaysInRange(startMillis, endMillis)

            // مجموع مرخصی ساعتی بازه، با سقف ۸ ساعت برای هر ماه.
            var hourlyTotal = 0.0
            forEachMonthInRange(startMillis, endMillis) { y, m ->
                hourlyTotal += repository.getHourlyLeavesForMonth(y, m).sumOf { it.hours }
                    .coerceAtMost(MONTHLY_HOURLY_LEAVE_CAP)
            }

            // ساعات استاندارد تقویمی بازه (بدون جمعه‌ها).
            var standardSum = 0.0
            var currentDayMillis = startMillis
            val safeEndMillis = maxOf(startMillis, endMillis)
            while (currentDayMillis <= safeEndMillis) {
                val jDate = JalaliCalendarHelper.fromEpochMillis(currentDayMillis)
                standardSum += dayStandardHours(jDate.year, jDate.month, jDate.day)
                currentDayMillis += 24 * 60 * 60 * 1000
            }

            val savedTarget = if (sYear == eYear && sMonth == eMonth) {
                repository.getObligatoryHours(sYear, sMonth)
            } else {
                null
            }
            val baseHours = savedTarget?.requiredHours ?: standardSum

            // روزهای غیرکاری (مرخصی + تعطیلی رسمی) بدون شمارش تکراری.
            val offKeys: Set<Triple<Int, Int, Int>> = buildSet {
                leaveDays.forEach { add(Triple(it.jalaliYear, it.jalaliMonth, it.jalaliDay)) }
                holidayDays.forEach { add(Triple(it.jalaliYear, it.jalaliMonth, it.jalaliDay)) }
            }
            val absenceDeduction = offKeys.sumOf { dayStandardHours(it.first, it.second, it.third) }

            _reportWorkedHours.value = rawWorked + hourlyTotal
            _reportObligatoryHours.value = maxOf(0.0, baseHours - absenceDeduction)
            _reportLeaveDays.value = leaveDays
            _reportHourlyLeave.value = hourlyTotal
            _reportHolidayDays.value = holidayDays
        }
    }

    /** پیمایش ماه‌های بین دو تاریخ (شمسی) و فراخوانی action برای هر ماه. */
    private suspend fun forEachMonthInRange(startMillis: Long, endMillis: Long, action: suspend (Int, Int) -> Unit) {
        val start = JalaliCalendarHelper.fromEpochMillis(startMillis)
        val end = JalaliCalendarHelper.fromEpochMillis(maxOf(startMillis, endMillis))
        var year = start.year
        var month = start.month
        while (year < end.year || (year == end.year && month <= end.month)) {
            action(year, month)
            if (month == 12) {
                year += 1
                month = 1
            } else {
                month += 1
            }
        }
    }

    private suspend fun holidaysInRange(startMillis: Long, endMillis: Long): List<OfficialHoliday> {
        val result = mutableListOf<OfficialHoliday>()
        forEachMonthInRange(startMillis, endMillis) { y, m ->
            result += repository.getHolidaysForMonth(y, m)
        }
        return result
    }

    private suspend fun leavesInRange(startMillis: Long, endMillis: Long): List<LeaveDay> {
        val start = JalaliCalendarHelper.fromEpochMillis(startMillis)
        val end = JalaliCalendarHelper.fromEpochMillis(maxOf(startMillis, endMillis))
        val result = mutableListOf<LeaveDay>()
        var year = start.year
        var month = start.month
        while (year < end.year || (year == end.year && month <= end.month)) {
            result += repository.getLeavesForMonth(year, month)
            if (month == 12) {
                year += 1
                month = 1
            } else {
                month += 1
            }
        }
        return result
    }

    fun exportMonthCsv(context: Context, year: Int, month: Int, onComplete: (Uri?) -> Unit) {
        viewModelScope.launch {
            val records = repository.getRecordsForMonth(year, month)
            val rawWorked = records.sumOf { record ->
                val duration = (record.endTimeMillis ?: record.startTimeMillis) - record.startTimeMillis
                duration.toDouble() / (1000 * 60 * 60)
            }

            val daysInMonth = JalaliCalendarHelper.getDaysInMonth(year, month)
            val monthLeaves = repository.getLeavesForMonth(year, month).associateBy { it.jalaliDay }
            val holidayDays = repository.getHolidaysForMonth(year, month).map { it.jalaliDay }.toHashSet()
            val hourlyByDay = repository.getHourlyLeavesForMonth(year, month)
                .groupBy { it.jalaliDay }
                .mapValues { entry -> entry.value.sumOf { it.hours } }
            // مرخصی ساعتی (سقف‌خورده ماه) به کارکرد اضافه می‌شود و موظفی را کم نمی‌کند.
            val hourlyTotal = hourlyByDay.values.sum().coerceAtMost(MONTHLY_HOURLY_LEAVE_CAP)
            val totalWorked = rawWorked + hourlyTotal

            var countSatWed = 0
            var countThu = 0
            for (day in 1..daysInMonth) {
                if (monthLeaves.containsKey(day) || holidayDays.contains(day)) continue
                val dayOfWeek = JalaliCalendarHelper.getDayOfWeekInt(year, month, day)
                if (dayOfWeek == Calendar.FRIDAY) continue
                if (dayOfWeek == Calendar.THURSDAY) countThu++ else countSatWed++
            }

            val numWorkingDays = countSatWed + countThu

            // Calculate standard base required hours
            val totalStandardHours = (countSatWed * 7.0) + (countThu * 5.0)

            // Overtime or Undertime difference
            val diff = totalWorked - totalStandardHours
            val adjustmentPerHour = if (numWorkingDays > 0) diff / numWorkingDays else 0.0

            val csvBuilder = StringBuilder()
            // Excel UTF-8 with BOM standard
            csvBuilder.append("روز,تاریخ,ورود,خروج,کارکرد (ساعت),وضعیت,توضیحات\n")

            for (day in 1..daysInMonth) {
                val dayOfWeekStr = JalaliCalendarHelper.getDayOfWeekPersian(year, month, day)
                val dayOfWeekInt = JalaliCalendarHelper.getDayOfWeekInt(year, month, day)
                val dateStr = String.format(Locale.US, "%04d/%02d/%02d", year, month, day)
                val leave = monthLeaves[day]
                val hourly = hourlyByDay[day]

                if (leave != null) {
                    csvBuilder.append(
                        "$dayOfWeekStr,$dateStr,-,-,0.00,${csvField(leave.leaveType)},${csvField(leave.note)}\n"
                    )
                } else if (holidayDays.contains(day)) {
                    csvBuilder.append("$dayOfWeekStr,$dateStr,تعطیل,تعطیل,0.00,تعطیل رسمی,\n")
                } else if (dayOfWeekInt == Calendar.FRIDAY) {
                    csvBuilder.append("$dayOfWeekStr,$dateStr,تعطیل,تعطیل,0.00,تعطیل,\n")
                } else {
                    val standardDuration = if (dayOfWeekInt == Calendar.THURSDAY) 5.0 else 7.0
                    val adjustedDuration = maxOf(0.0, standardDuration + adjustmentPerHour)
                    val entryTime = "07:00"
                    val exitTime = formatExitTime(adjustedDuration)
                    val workedFormatted = String.format(Locale.US, "%.2f", adjustedDuration)
                    val hourlyNote = if (hourly != null && hourly > 0.0)
                        "مرخصی ساعتی ${String.format(Locale.US, "%.1f", hourly)} ساعت" else ""
                    csvBuilder.append("$dayOfWeekStr,$dateStr,$entryTime,$exitTime,$workedFormatted,,${csvField(hourlyNote)}\n")
                }
            }

            val uri = saveCsvToDownloads(context, year, month, csvBuilder.toString())
            onComplete(uri)
        }
    }

    private fun formatExitTime(durationHours: Double): String {
        val totalTimeInHours = 7.0 + durationHours
        var hours = totalTimeInHours.toInt()
        var minutes = Math.round((totalTimeInHours - hours) * 60).toInt()
        if (minutes >= 60) {
            hours += 1
            minutes -= 60
        }
        return String.format(Locale.US, "%02d:%02d", hours, minutes)
    }

    private fun saveCsvToDownloads(context: Context, year: Int, month: Int, csvContent: String): Uri? {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "گزارش_کارکرد_${year}_${month}.csv")
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
        }

        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
        uri?.let {
            resolver.openOutputStream(it)?.use { outputStream ->
                // Write standard UTF-8 BOM bytes
                outputStream.write(0xEF)
                outputStream.write(0xBB)
                outputStream.write(0xBF)
                val writer = OutputStreamWriter(outputStream, StandardCharsets.UTF_8)
                writer.write(csvContent)
                writer.flush()
            }
        }
        return uri
    }

    // ---------------------------------------------------------------------
    // گزارش‌های ثبت شده برای هر سابقه کارکرد
    // ---------------------------------------------------------------------

    fun addTextReport(recordId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.insertReport(
                WorkReport(
                    recordId = recordId,
                    reportType = REPORT_TYPE_TEXT,
                    textContent = trimmed
                )
            )
        }
    }

    fun deleteReport(report: WorkReport) {
        viewModelScope.launch {
            repository.deleteReport(report)
        }
    }

    /** گزارش متنی: ارسال نسخه txt به گوگل درایو. */
    suspend fun sendTextReportToGoogleDrive(record: TimeRecord, report: WorkReport): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val delivery = ReportDelivery(getApplication())
                val fileName = "report_${recordLabel(record).replace('/', '-')}_${report.id}.txt"
                val link = delivery.uploadTextToGoogleDrive(
                    fileName = fileName,
                    text = buildTextReportBody(record, report),
                    description = buildRecordDescription(record)
                )
                repository.updateReport(report.copy(driveUrl = link))
                link
            }
        }

    /** گزارش متنی: ارسال متن به تلگرام. */
    suspend fun sendTextReportToTelegram(record: TimeRecord, report: WorkReport): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val delivery = ReportDelivery(getApplication())
                val reference = delivery.sendTextToTelegram(buildTextReportBody(record, report))
                repository.updateReport(report.copy(telegramRef = reference))
                reference
            }
        }

    /**
     * گزارش صوتی: فایل صوتی فقط به گوگل درایو و تلگرام ارسال می‌شود و پس از ارسال
     * موفق از حافظه برنامه پاک می‌گردد؛ در دیتابیس تنها نشانی ارسال‌ها نگه داشته می‌شود.
     */
    suspend fun archiveVoiceReport(record: TimeRecord, audioFile: File): Result<WorkReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val delivery = ReportDelivery(getApplication())
                val settings = delivery.currentSettings()
                if (!settings.isAudioArchiveReady) {
                    throw DeliveryException(
                        "برای گزارش صوتی باید هم گوگل درایو و هم تلگرام در تنظیمات کامل شود"
                    )
                }
                val bytes = audioFile.readBytes()
                val fileName = "voice_${recordLabel(record).replace('/', '-')}_${System.currentTimeMillis()}.m4a"
                val description = buildRecordDescription(record)
                val driveLink = delivery.uploadToGoogleDrive(fileName, "audio/mp4", bytes, description)
                val telegramRef = delivery.sendFileToTelegram(
                    fileName = fileName,
                    mimeType = "audio/mp4",
                    bytes = bytes,
                    caption = description,
                    preferAudio = true
                )
                val report = WorkReport(
                    recordId = record.id,
                    reportType = REPORT_TYPE_AUDIO,
                    audioFileName = fileName,
                    driveUrl = driveLink,
                    telegramRef = telegramRef
                )
                val newId = repository.insertReport(report)
                audioFile.delete()
                report.copy(id = newId)
            }
        }

    // ---------------------------------------------------------------------
    // مرخصی
    // ---------------------------------------------------------------------

    fun saveLeave(year: Int, month: Int, day: Int, leaveType: String, note: String) {
        viewModelScope.launch {
            repository.insertLeave(
                LeaveDay(
                    jalaliYear = year,
                    jalaliMonth = month,
                    jalaliDay = day,
                    leaveType = leaveType,
                    note = note.trim().ifEmpty { null }
                )
            )
            refreshMonthlyObligatoryHours(year, month)
            rescheduleReminders()
        }
    }

    /**
     * ثبت مرخصی توراهی چندروزه. همهٔ روزهای بازه یک groupId مشترک می‌گیرند تا
     * به‌عنوان «یک بار» شمرده شوند. بازگشت تعداد روزهای ثبت‌شده از طریق callback.
     */
    fun saveTourahiRange(
        year: Int,
        month: Int,
        startDay: Int,
        endDay: Int,
        note: String,
        onSaved: (Int) -> Unit
    ) {
        viewModelScope.launch {
            val groupId = System.currentTimeMillis()
            var count = 0
            for (day in startDay..endDay) {
                repository.insertLeave(
                    LeaveDay(
                        jalaliYear = year,
                        jalaliMonth = month,
                        jalaliDay = day,
                        leaveType = LeaveTypes.TOURAHI,
                        note = note.trim().ifEmpty { null },
                        groupId = groupId
                    )
                )
                count++
            }
            refreshMonthlyObligatoryHours(year, month)
            rescheduleReminders()
            onSaved(count)
        }
    }

    /** حذف یک «بار» توراهی: تمام روزهای هم‌گروه (و اگر گروهی نبود همان رکورد) پاک می‌شوند. */
    fun deleteTourahiOccurrence(leave: LeaveDay) {
        viewModelScope.launch {
            val gid = leave.groupId
            if (gid != null) {
                repository.getLeavesForYear(leave.jalaliYear)
                    .filter { it.leaveType == LeaveTypes.TOURAHI && it.groupId == gid }
                    .forEach { repository.deleteLeave(it) }
            } else {
                repository.deleteLeave(leave)
            }
            refreshMonthlyObligatoryHours(leave.jalaliYear, leave.jalaliMonth)
            rescheduleReminders()
        }
    }

    fun deleteLeave(leave: LeaveDay) {
        viewModelScope.launch {
            repository.deleteLeave(leave)
            refreshMonthlyObligatoryHours(leave.jalaliYear, leave.jalaliMonth)
            rescheduleReminders()
        }
    }

    // ---------------------------------------------------------------------
    // تعطیلات رسمی
    // ---------------------------------------------------------------------

    fun saveHoliday(year: Int, month: Int, day: Int, title: String) {
        viewModelScope.launch {
            repository.insertHoliday(
                OfficialHoliday(
                    jalaliYear = year,
                    jalaliMonth = month,
                    jalaliDay = day,
                    title = title.trim().ifEmpty { null }
                )
            )
            refreshMonthlyObligatoryHours(year, month)
        }
    }

    fun deleteHoliday(holiday: OfficialHoliday) {
        viewModelScope.launch {
            repository.deleteHoliday(holiday)
            refreshMonthlyObligatoryHours(holiday.jalaliYear, holiday.jalaliMonth)
        }
    }

    // ---------------------------------------------------------------------
    // مرخصی ساعتی
    // ---------------------------------------------------------------------

    /**
     * ثبت مرخصی ساعتی برای یک روز. اگر مجموع ماه از سقف ۸ ساعت بیشتر شود،
     * فقط تا سقف ذخیره می‌شود و در محاسبات هم سقف‌خورده اعمال می‌گردد.
     * بازگشت پیام خطا در صورت عبور از سقف (از طریق callback).
     */
    fun saveHourlyLeave(
        year: Int,
        month: Int,
        day: Int,
        hours: Double,
        note: String,
        onResult: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val existing = repository.getHourlyLeavesForMonth(year, month).sumOf { it.hours }
            if (hours <= 0.0) {
                onResult("تعداد ساعت باید بیشتر از صفر باشد")
                return@launch
            }
            if (existing + hours > MONTHLY_HOURLY_LEAVE_CAP + 0.0001) {
                val remaining = (MONTHLY_HOURLY_LEAVE_CAP - existing).coerceAtLeast(0.0)
                onResult(
                    String.format(
                        Locale.US,
                        "سقف مرخصی ساعتی ماه %d ساعت است؛ تنها %.1f ساعت باقی مانده",
                        MONTHLY_HOURLY_LEAVE_CAP.toInt(),
                        remaining
                    )
                )
                return@launch
            }
            repository.insertHourlyLeave(
                HourlyLeave(
                    jalaliYear = year,
                    jalaliMonth = month,
                    jalaliDay = day,
                    hours = hours,
                    note = note.trim().ifEmpty { null }
                )
            )
            refreshMonthlyObligatoryHours(year, month)
            onResult(null)
        }
    }

    fun deleteHourlyLeave(hourly: HourlyLeave) {
        viewModelScope.launch {
            repository.deleteHourlyLeave(hourly)
            refreshMonthlyObligatoryHours(hourly.jalaliYear, hourly.jalaliMonth)
        }
    }

    // ---------------------------------------------------------------------
    // دریافت خودکار تعطیلات رسمی از باحساب (bahesab.ir)
    // ---------------------------------------------------------------------

    private val bahesabClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    /**
     * تعطیلات رسمی یک ماه شمسی را از صفحهٔ تقویم باحساب می‌گیرد، لیست تعطیلات
     * همان ماه را با آن جایگزین می‌کند و ساعت موظفی را به‌روز می‌نماید.
     * نتیجه از طریق callback به‌صورت تعداد روزهای ثبت‌شده یا خطا برمی‌گردد.
     */
    fun fetchOfficialHolidays(year: Int, month: Int, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val monthStr = String.format(Locale.US, "%02d", month)
                    val url = "https://www.bahesab.ir/time/$year$monthStr/"
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent",
                            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                        .header("Accept",
                            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                        .header("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.8")
                        .header("Referer", "https://www.bahesab.ir/")
                        .header("Cache-Control", "max-age=0")
                        .get()
                        .build()
                    bahesabClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw Exception("سرور باحساب پاسخ نداد (HTTP ${response.code})")
                        }
                        val body = response.body?.string()
                            ?: throw Exception("پاسخ سرور خالی بود")
                        parseHolidayDays(body)
                    }
                }
            }
            parsed.fold(
                onSuccess = { days ->
                    repository.clearHolidaysForMonth(year, month)
                    days.forEach { (day, title) ->
                        repository.insertHoliday(
                            OfficialHoliday(
                                jalaliYear = year,
                                jalaliMonth = month,
                                jalaliDay = day,
                                title = title,
                                source = "bahesab.ir"
                            )
                        )
                    }
                    refreshMonthlyObligatoryHours(year, month)
                    onResult(Result.success(days.size))
                },
                onFailure = { error ->
                    onResult(Result.failure(error))
                }
            )
        }
    }

    /** تبدیل ارقام فارسی/عربی به لاتین تا رجکس‌های عددی درست کار کنند. */
    private fun toAsciiDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            when (c) {
                in '\u06F0'..'\u06F9' -> sb.append('0' + (c - '\u06F0'))
                in '\u0660'..'\u0669' -> sb.append('0' + (c - '\u0660'))
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** استخراج شمارهٔ روز + عنوان از بلوک <ul id="holidays"> صفحهٔ تقویم باحساب. */
    private fun parseHolidayDays(rawHtml: String): List<Pair<Int, String>> {
        val page = toAsciiDigits(rawHtml)
        val ul = Regex("<ul[^>]*id=\"holidays\"[^>]*>(.*?)</ul>", RegexOption.DOT_MATCHES_ALL)
            .find(page) ?: return emptyList()
        val liRegex = Regex("<li[^>]*>(.*?)</li>", RegexOption.DOT_MATCHES_ALL)
        val dayRegex = Regex("<span class=\"M[12]\">\\s*(\\d+)")
        val titleRegex = Regex("<span class=\"M6\">(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
        val result = mutableListOf<Pair<Int, String>>()
        for (li in liRegex.findAll(ul.groupValues[1])) {
            val content = li.groupValues[1]
            val day = dayRegex.find(content)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            if (day !in 1..31) continue
            val title = titleRegex.find(content)?.groupValues?.get(1)
                ?.let { stripTags(it) }
                ?.ifBlank { null }
                ?: "تعطیل رسمی"
            result += day to title
        }
        return result.distinctBy { it.first }
    }

    private fun stripTags(value: String): String =
        value.replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun refreshMonthlyObligatoryHours(year: Int, month: Int) {
        val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())
        if (year == today.year && month == today.month) {
            loadCurrentMonthObligatoryHours()
        }
    }

    private fun recordLabel(record: TimeRecord): String =
        String.format(Locale.US, "%04d/%02d/%02d", record.jalaliYear, record.jalaliMonth, record.jalaliDay)

    private fun recordTimeLabel(record: TimeRecord): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.US)
        val start = formatter.format(Date(record.startTimeMillis))
        val end = record.endTimeMillis?.let { formatter.format(Date(it)) } ?: "در حال ثبت"
        return "$start تا $end"
    }

    private fun buildRecordDescription(record: TimeRecord): String =
        "گزارش سابقه کارکرد ${recordLabel(record)} - ساعت ${recordTimeLabel(record)}"

    private fun buildTextReportBody(record: TimeRecord, report: WorkReport): String =
        buildRecordDescription(record) + "\n\n" + report.textContent.orEmpty()

    private fun csvField(value: String?): String {
        val safe = (value ?: "").replace("\"", "\"\"")
        return "\"$safe\""
    }
}
