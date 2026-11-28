package com.example.italianlearningapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Re-posts the pinned Channel A live countdown / Golden Time notification if Android 14+
 * allows the user to manually swipe it away while the persistent status-bar toggle is enabled.
 */
class CountdownDismissedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_COUNTDOWN_DISMISSED) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = ReminderPreferences(appContext).getSettings()
                if (settings.liveCountdownEnabled) {
                    SrsNotificationCoordinator.syncNotificationsAndAlarm(
                        context = appContext,
                        isAlarmTrigger = false
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_COUNTDOWN_DISMISSED =
            "com.example.italianlearningapp.ACTION_COUNTDOWN_DISMISSED"
    }
}
