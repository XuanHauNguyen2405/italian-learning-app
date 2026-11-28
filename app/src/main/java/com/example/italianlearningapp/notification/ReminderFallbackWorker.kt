package com.example.italianlearningapp.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Periodic safety-net worker (every 1 hour) that resyncs the dynamic SRS alarm and
 * persistent live countdown notification in case the OS cleared an exact alarm or
 * dismissed the notification shade entry.
 */
class ReminderFallbackWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        SrsNotificationCoordinator.syncNotificationsAndAlarm(
            context = applicationContext,
            isAlarmTrigger = true
        )
        return Result.success()
    }
}
