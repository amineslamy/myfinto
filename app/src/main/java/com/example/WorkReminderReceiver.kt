package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * رسیدگی به آلارم یادآورها، اکشن‌های نوتیفیکیشن و روشن شدن دوباره گوشی.
 */
class WorkReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        WorkReminderScheduler.reschedule(context)
                    }
                    WorkReminderScheduler.ACTION_CHECK -> {
                        WorkReminderScheduler.runCheck(context)
                        WorkReminderScheduler.reschedule(context)
                    }
                    WorkReminderScheduler.ACTION_CLOCK_OUT -> {
                        WorkReminderScheduler.clockOutFromNotification(context)
                        WorkReminderScheduler.reschedule(context)
                    }
                    WorkReminderScheduler.ACTION_CLOCK_IN -> {
                        WorkReminderScheduler.clockInFromNotification(context)
                        WorkReminderScheduler.reschedule(context)
                    }
                    WorkReminderScheduler.ACTION_SNOOZE -> {
                        WorkReminderScheduler.snooze(context)
                        WorkReminderScheduler.cancelNotification(context, WorkReminderScheduler.NOTIF_ID_CLOCK_OUT)
                        WorkReminderScheduler.reschedule(context)
                    }
                    WorkReminderScheduler.ACTION_NOT_TODAY -> {
                        WorkReminderScheduler.markNotToday(context)
                        WorkReminderScheduler.cancelNotification(context, WorkReminderScheduler.NOTIF_ID_CLOCK_IN)
                        WorkReminderScheduler.reschedule(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
