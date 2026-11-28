package com.example.italianlearningapp.notification

import android.content.Context

/**
 * Facade preserved for backwards compatibility; delegates to [SrsNotificationCoordinator].
 */
object ReminderScheduler {

    fun canScheduleExactAlarms(context: Context): Boolean =
        SrsNotificationCoordinator.canScheduleExactAlarms(context)

    fun scheduleAllReminders(context: Context) {
        SrsNotificationCoordinator.syncAsync(context)
    }
}
