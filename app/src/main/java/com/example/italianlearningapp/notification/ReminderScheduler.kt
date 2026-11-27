package com.example.italianlearningapp.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.concurrent.TimeUnit

object ReminderScheduler {

    private const val BASE_ALARM_REQUEST_CODE = 2000
    private const val FALLBACK_WORK_NAME = "italian_srs_reminder_fallback_work"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    fun scheduleAllReminders(context: Context) {
        val appContext = context.applicationContext
        val settings = ReminderPreferences(appContext).getSettings()

        if (!settings.notificationsEnabled) {
            cancelAllReminders(appContext)
            return
        }

        scheduleExactAlarmsOnly(appContext)

        val periodicRequest = PeriodicWorkRequestBuilder<ReminderFallbackWorker>(
            6,
            TimeUnit.HOURS
        ).build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            FALLBACK_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest
        )
    }

    fun scheduleExactAlarmsOnly(context: Context) {
        val appContext = context.applicationContext
        val settings = ReminderPreferences(appContext).getSettings()
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()

        cancelAlarmsOnly(appContext, alarmManager)

        if (!settings.notificationsEnabled) return

        settings.slots.forEachIndexed { index, reminderTime ->
            val triggerAtMillis = computeNextTriggerMillis(
                slot = reminderTime,
                nowMillis = now
            )
            val pendingIntent = buildAlarmPendingIntent(appContext, index)

            if (canScheduleExactAlarms(appContext)) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } catch (_: SecurityException) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
    }

    fun cancelAllReminders(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        if (alarmManager != null) {
            cancelAlarmsOnly(appContext, alarmManager)
        }
        WorkManager.getInstance(appContext).cancelUniqueWork(FALLBACK_WORK_NAME)
    }

    internal fun computeNextTriggerMillis(
        slot: ReminderTime,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, slot.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, slot.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return calendar.timeInMillis
    }

    private fun cancelAlarmsOnly(context: Context, alarmManager: AlarmManager) {
        for (index in 0..2) {
            val pendingIntent = buildAlarmPendingIntent(context, index)
            alarmManager.cancel(pendingIntent)
        }
    }

    private fun buildAlarmPendingIntent(context: Context, slotIndex: Int): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderAlarmReceiver.EXTRA_SLOT_INDEX, slotIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            BASE_ALARM_REQUEST_CODE + slotIndex,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
