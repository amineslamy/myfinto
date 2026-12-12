package com.example

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.icu.util.Calendar
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.TimeUnit

/**
 * یادآورهای هوشمند ورود/خروج بر اساس الگوی ساعت‌های قبلی کاربر.
 * از AlarmManager نادرست‌دقیق (setAndAllowWhileIdle) استفاده می‌شود تا روی
 * اندروید ۱۲+ به مجوز آلارم دقیق نیاز نباشد؛ چند دقیقه تأخیر اشکالی ندارد.
 */
object WorkReminderScheduler {

    const val ACTION_CHECK = "com.example.reminder.CHECK"
    const val ACTION_CLOCK_IN = "com.example.reminder.CLOCK_IN"
    const val ACTION_CLOCK_OUT = "com.example.reminder.CLOCK_OUT"
    const val ACTION_SNOOZE = "com.example.reminder.SNOOZE"
    const val ACTION_NOT_TODAY = "com.example.reminder.NOT_TODAY"

    private const val PREFS = "work_reminders"
    private const val KEY_PROMPTED_IN_DAY = "prompted_in_day"
    private const val KEY_PROMPTED_OUT_DAY = "prompted_out_day"
    private const val KEY_PROMPTED_STALE_DAY = "prompted_stale_day"
    private const val KEY_SNOOZE_UNTIL = "snooze_until"

    private const val CHANNEL_ID = "work_reminders"
    const val NOTIF_ID_CLOCK_IN = 1001
    const val NOTIF_ID_CLOCK_OUT = 1002
    private const val NOTIF_ID_STALE = 1003

    private val GRACE_IN_MS = TimeUnit.MINUTES.toMillis(45)
    private val GRACE_OUT_MS = TimeUnit.MINUTES.toMillis(30)
    private val SNOOZE_MS = TimeUnit.HOURS.toMillis(1)
    private val SOON_MS = TimeUnit.MINUTES.toMillis(2)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dayKey(date: JalaliCalendarHelper.JalaliDate): String =
        "${date.year}/${date.month}/${date.day}"

    fun snooze(context: Context) {
        prefs(context).edit()
            .putLong(KEY_SNOOZE_UNTIL, System.currentTimeMillis() + SNOOZE_MS)
            .remove(KEY_PROMPTED_OUT_DAY)
            .apply()
    }

    fun markNotToday(context: Context) {
        val today = JalaliCalendarHelper.fromEpochMillis(System.currentTimeMillis())
        prefs(context).edit().putString(KEY_PROMPTED_IN_DAY, dayKey(today)).apply()
    }

    // ------------------------------------------------------------------
    // زمان‌بندی آلارم بعدی
    // ------------------------------------------------------------------

    suspend fun reschedule(context: Context) {
        val dao = AppDatabase.getDatabase(context).dao()
        val now = System.currentTimeMillis()
        val today = JalaliCalendarHelper.fromEpochMillis(now)
        val dow = JalaliCalendarHelper.getDayOfWeekInt(today.year, today.month, today.day)
        val startOfToday = JalaliCalendarHelper.toEpochMillis(today.year, today.month, today.day)
        val history = dao.getRecordsInRange(now - TimeUnit.DAYS.toMillis(28), now)
        val pattern = WorkPattern.fromRecords(history, dow, now)
        val p = prefs(context)
        val todayKey = dayKey(today)

        val active = dao.getActiveRecord()
        val leaveToday = dao.getLeaveForDay(today.year, today.month, today.day)
        val isWorkday = dow != Calendar.FRIDAY && leaveToday == null

        var trigger: Long? = null

        if (isWorkday) {
            if (active != null && active.startTimeMillis >= startOfToday) {
                // شیفت امروز باز است ← یادآور خروج
                val due = startOfToday + TimeUnit.MINUTES.toMillis(pattern.endMinutes.toLong()) + GRACE_OUT_MS
                val snoozeUntil = p.getLong(KEY_SNOOZE_UNTIL, 0L)
                val alreadyPrompted = p.getString(KEY_PROMPTED_OUT_DAY, null) == todayKey
                if (snoozeUntil > now) {
                    trigger = snoozeUntil
                } else if (!alreadyPrompted) {
                    trigger = if (due > now) due else now + SOON_MS
                }
            } else if (active == null) {
                // هنوز ورودی ثبت نشده ← یادآور ورود (اگر رکوردی برای امروز نیست)
                val recordsToday = dao.getRecordsInRange(startOfToday, now)
                val alreadyPrompted = p.getString(KEY_PROMPTED_IN_DAY, null) == todayKey
                if (recordsToday.isEmpty() && !alreadyPrompted && now < startOfToday + TimeUnit.HOURS.toMillis(21)) {
                    val due = startOfToday + TimeUnit.MINUTES.toMillis(pattern.startMinutes.toLong()) + GRACE_IN_MS
                    trigger = if (due > now) due else now + SOON_MS
                }
            }
        }

        if (trigger == null) {
            // صبح اولین روز کاری بعد (جمعه و مرخصی‌های ثبت‌شده رد می‌شوند)
            trigger = nextWorkdayMorning(dao, today, pattern.startMinutes)
        }

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = checkPendingIntent(context)
        am.cancel(pi)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
    }

    private suspend fun nextWorkdayMorning(
        dao: TimeTrackingDao,
        today: JalaliCalendarHelper.JalaliDate,
        startMinutes: Int
    ): Long {
        var year = today.year
        var month = today.month
        var day = today.day
        repeat(15) {
            // یک روز جلو
            val daysInMonth = JalaliCalendarHelper.getDaysInMonth(year, month)
            if (day < daysInMonth) {
                day++
            } else {
                day = 1
                if (month == 12) { month = 1; year++ } else month++
            }
            val dow = JalaliCalendarHelper.getDayOfWeekInt(year, month, day)
            val leave = dao.getLeaveForDay(year, month, day)
            if (dow != Calendar.FRIDAY && leave == null) {
                return JalaliCalendarHelper.toEpochMillis(year, month, day, startMinutes / 60, startMinutes % 60) + GRACE_IN_MS
            }
        }
        return System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1)
    }

    private fun checkPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WorkReminderReceiver::class.java).setAction(ACTION_CHECK)
        return PendingIntent.getBroadcast(
            context, 100, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WorkReminderReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 101, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // ------------------------------------------------------------------
    // بررسی موقع رسیدن آلارم و ساخت نوتیفیکیشن
    // ------------------------------------------------------------------

    suspend fun runCheck(context: Context) {
        val dao = AppDatabase.getDatabase(context).dao()
        val now = System.currentTimeMillis()
        val today = JalaliCalendarHelper.fromEpochMillis(now)
        val dow = JalaliCalendarHelper.getDayOfWeekInt(today.year, today.month, today.day)
        val startOfToday = JalaliCalendarHelper.toEpochMillis(today.year, today.month, today.day)
        val history = dao.getRecordsInRange(now - TimeUnit.DAYS.toMillis(28), now)
        val pattern = WorkPattern.fromRecords(history, dow, now)
        val p = prefs(context)
        val todayKey = dayKey(today)

        val active = dao.getActiveRecord()
        val leaveToday = dao.getLeaveForDay(today.year, today.month, today.day)
        val isWorkday = dow != Calendar.FRIDAY && leaveToday == null

        when {
            // شیفت روزهای قبل باز مانده
            active != null && active.startTimeMillis < startOfToday -> {
                if (p.getString(KEY_PROMPTED_STALE_DAY, null) != todayKey) {
                    notifyStaleShift(context, active)
                    p.edit().putString(KEY_PROMPTED_STALE_DAY, todayKey).apply()
                }
            }
            // شیفت امروز باز است و ساعت خروج معمول گذشته
            active != null && isWorkday -> {
                val due = startOfToday + TimeUnit.MINUTES.toMillis(pattern.endMinutes.toLong()) + GRACE_OUT_MS
                val snoozeUntil = p.getLong(KEY_SNOOZE_UNTIL, 0L)
                val alreadyPrompted = p.getString(KEY_PROMPTED_OUT_DAY, null) == todayKey
                if (now >= due && now >= snoozeUntil && !alreadyPrompted) {
                    notifyClockOut(context, pattern.endMinutes)
                    p.edit().putString(KEY_PROMPTED_OUT_DAY, todayKey).apply()
                }
            }
            // ورودی ثبت نشده
            active == null && isWorkday -> {
                val recordsToday = dao.getRecordsInRange(startOfToday, now)
                val alreadyPrompted = p.getString(KEY_PROMPTED_IN_DAY, null) == todayKey
                if (recordsToday.isEmpty() && !alreadyPrompted) {
                    notifyClockIn(context, pattern.startMinutes)
                    p.edit().putString(KEY_PROMPTED_IN_DAY, todayKey).apply()
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // نوتیفیکیشن‌ها
    // ------------------------------------------------------------------

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "یادآور ورود و خروج", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "یادآوری ثبت ساعت ورود و خروج بر اساس ساعت‌های معمول شما" }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!canNotify(context)) return
        ensureChannel(context)
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    fun cancelNotification(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }

    fun cancelAll(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(NOTIF_ID_CLOCK_IN)
        nm.cancel(NOTIF_ID_CLOCK_OUT)
        nm.cancel(NOTIF_ID_STALE)
    }

    private fun notifyClockIn(context: Context, usualStartMinutes: Int) {
        val usual = WorkPattern.formatMinutes(usualStartMinutes)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("امروز ساعت ورود نزدی")
            .setContentText("معمولاً حدود $usual وارد می‌شوی. مرخصی هستی یا یادت رفت ورود بزنی؟")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "معمولاً حدود $usual وارد می‌شوی. اگر سر کاری، همین الان ورود را ثبت کن؛ اگر مرخصی هستی، «امروز کار ندارم» را بزن."
                )
            )
            .setContentIntent(openAppPendingIntent(context))
            .setAutoCancel(true)
            .addAction(0, "ثبت ورود", actionPendingIntent(context, ACTION_CLOCK_IN, 201))
            .addAction(0, "امروز کار ندارم", actionPendingIntent(context, ACTION_NOT_TODAY, 202))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        notify(context, NOTIF_ID_CLOCK_IN, builder)
    }

    private fun notifyClockOut(context: Context, usualEndMinutes: Int) {
        val usual = WorkPattern.formatMinutes(usualEndMinutes)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("امروز ساعت خروج نزدی")
            .setContentText("معمولاً حدود $usual خارج می‌شوی. هنوز در محل کار هستی؟")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "معمولاً حدود $usual خارج می‌شوی. اگر کارت تمام شده «خروج بزن» را بزن؛ اگر هنوز سر کاری، یک ساعت دیگر دوباره می‌پرسم."
                )
            )
            .setContentIntent(openAppPendingIntent(context))
            .setAutoCancel(true)
            .addAction(0, "خروج بزن", actionPendingIntent(context, ACTION_CLOCK_OUT, 203))
            .addAction(0, "هنوز سر کارم", actionPendingIntent(context, ACTION_SNOOZE, 204))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        notify(context, NOTIF_ID_CLOCK_OUT, builder)
    }

    private fun notifyStaleShift(context: Context, record: TimeRecord) {
        val dateLabel = "${record.jalaliDay} ${JalaliCalendarHelper.getPersianMonthName(record.jalaliMonth)}"
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("شیفت $dateLabel باز مانده")
            .setContentText("یادت رفت خروج بزنی. برنامه را باز کن تا با ساعت معمولت بسته شود.")
            .setContentIntent(openAppPendingIntent(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        notify(context, NOTIF_ID_STALE, builder)
    }

    // ------------------------------------------------------------------
    // اکشن‌های نوتیفیکیشن
    // ------------------------------------------------------------------

    suspend fun clockOutFromNotification(context: Context) {
        val dao = AppDatabase.getDatabase(context).dao()
        val active = dao.getActiveRecord() ?: return
        val now = System.currentTimeMillis()
        val startOfToday = JalaliCalendarHelper.fromEpochMillis(now).let {
            JalaliCalendarHelper.toEpochMillis(it.year, it.month, it.day)
        }
        // فقط شیفتِ امروز خودکار بسته می‌شود؛ شیفت جا مانده باید در برنامه
        // با ساعت واقعی دیروز بسته شود تا کارکرد اشتباه ثبت نشود.
        if (active.startTimeMillis >= startOfToday) {
            dao.updateRecord(active.copy(endTimeMillis = maxOf(active.startTimeMillis + 1000, now)))
            cancelNotification(context, NOTIF_ID_CLOCK_OUT)
        }
    }

    suspend fun clockInFromNotification(context: Context) {
        val dao = AppDatabase.getDatabase(context).dao()
        if (dao.getActiveRecord() != null) return
        val now = System.currentTimeMillis()
        val jDate = JalaliCalendarHelper.fromEpochMillis(now)
        dao.insertRecord(
            TimeRecord(
                jalaliYear = jDate.year,
                jalaliMonth = jDate.month,
                jalaliDay = jDate.day,
                startTimeMillis = now,
                endTimeMillis = null
            )
        )
        cancelNotification(context, NOTIF_ID_CLOCK_IN)
    }
}
