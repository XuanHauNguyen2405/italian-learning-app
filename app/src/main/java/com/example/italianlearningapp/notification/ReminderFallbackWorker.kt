package com.example.italianlearningapp.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class ReminderFallbackWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = ReminderPreferences(applicationContext)
        val settings = prefs.getSettings()
        if (!settings.notificationsEnabled) {
            return Result.success()
        }

        // Re-ensure AlarmManager alarms remain registered in case One UI cleared them
        ReminderScheduler.scheduleExactAlarmsOnly(applicationContext)

        val now = System.currentTimeMillis()
        val elapsedSinceLastNotify = now - prefs.getLastNotifiedAt()
        if (elapsedSinceLastNotify >= MIN_FALLBACK_INTERVAL_MS) {
            ReviewNotificationHelper.showDueWordNotification(
                context = applicationContext,
                forceDemoIfEmpty = false
            )
        }

        return Result.success()
    }

    companion object {
        private const val MIN_FALLBACK_INTERVAL_MS = 4L * 60L * 60L * 1000L
    }
}
