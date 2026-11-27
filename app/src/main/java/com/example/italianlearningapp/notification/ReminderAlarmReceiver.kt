package com.example.italianlearningapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = ReminderPreferences(appContext).getSettings()
                if (settings.notificationsEnabled) {
                    // Reschedule next day's exact alarm for all slots first
                    ReminderScheduler.scheduleExactAlarmsOnly(appContext)
                    ReviewNotificationHelper.showDueWordNotification(
                        context = appContext,
                        forceDemoIfEmpty = false
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_SLOT_INDEX = "extra_slot_index"
    }
}
