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
        val action = intent.action ?: ACTION_DYNAMIC_SRS_ALARM
        val targetMillis = intent.getLongExtra(SrsNotificationCoordinator.EXTRA_TARGET_MILLIS, 0L)
        val dueCount = intent.getIntExtra(SrsNotificationCoordinator.EXTRA_DUE_COUNT, 0)
        val wordTitle = intent.getStringExtra(SrsNotificationCoordinator.EXTRA_WORD_TITLE)
        val wordBody = intent.getStringExtra(SrsNotificationCoordinator.EXTRA_WORD_BODY)
        val wordId = intent.getLongExtra(SrsNotificationCoordinator.EXTRA_WORD_ID, -1L)
        val isTest = intent.getBooleanExtra(SrsNotificationCoordinator.EXTRA_IS_TEST, false)

        val prefs = ReminderPreferences(appContext)
        val settings = prefs.getSettings()
        val nowMillis = System.currentTimeMillis()

        // Guard against stale or superseded alarms before posting anything
        val isCountdownOnlyAlarm = action == ACTION_COUNTDOWN_REFRESH_ALARM
        val expectedTargetMillis = if (isCountdownOnlyAlarm) {
            prefs.getExpectedCountdownTargetMillis()
        } else {
            prefs.getExpectedAlarmTargetMillis()
        }
        val hasTargetExtra = intent.hasExtra(SrsNotificationCoordinator.EXTRA_TARGET_MILLIS)
        if (!isTest && hasTargetExtra && (expectedTargetMillis <= 0L || targetMillis != expectedTargetMillis)) {
            return
        }

        // FAST PATH (zero Room DB calls — executes immediately on first lines of onReceive):
        val inQuietHours = !isTest && settings.quietHoursEnabled &&
            SrsNotificationCoordinator.isWithinQuietHours(
                timestampMillis = nowMillis,
                quietStart = settings.quietHoursStart,
                quietEnd = settings.quietHoursEnd
            )
        val pastDebounce = isTest ||
            (nowMillis - prefs.getLastNotifiedAt()) >= SrsNotificationCoordinator.ALERT_DEBOUNCE_MILLIS

        var fastPathAlertPosted = false
        if (!isCountdownOnlyAlarm && (isTest || (settings.notificationsEnabled && !inQuietHours && pastDebounce))) {
            if (!wordTitle.isNullOrBlank() && !wordBody.isNullOrBlank()) {
                fastPathAlertPosted = ReviewNotificationHelper.showPrepackagedDueAlert(
                    context = appContext,
                    title = wordTitle,
                    body = wordBody,
                    wordId = wordId,
                    kengSoundEnabled = settings.kengSoundEnabled
                )
            }
        }

        if (isTest || settings.liveCountdownEnabled) {
            ReviewNotificationHelper.showPinnedGoldenTimeNow(
                context = appContext,
                dueCount = dueCount.coerceAtLeast(1),
                wordId = wordId,
                wordTitle = wordTitle,
                wordBody = wordBody
            )
        }

        // BACKGROUND SYNC: only AFTER both notifications are already posted, reconcile exact Room
        // counts and schedule the next upcoming alarm.
        if (isTest) {
            // Test alarm already posted Channel B "keng" + Channel A static Golden Time;
            // keep it visible until user interacts with it.
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val effectiveNow = if (targetMillis > 0L) {
                    maxOf(System.currentTimeMillis(), targetMillis + 1_000L)
                } else {
                    System.currentTimeMillis() + 1_000L
                }
                SrsNotificationCoordinator.syncNotificationsAndAlarm(
                    context = appContext,
                    isAlarmTrigger = !fastPathAlertPosted,
                    nowMillis = effectiveNow
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DYNAMIC_SRS_ALARM =
            "com.example.italianlearningapp.ACTION_DYNAMIC_SRS_ALARM"
        const val ACTION_COUNTDOWN_REFRESH_ALARM =
            "com.example.italianlearningapp.ACTION_COUNTDOWN_REFRESH_ALARM"
        const val ACTION_TEST_COUNTDOWN_ALARM =
            "com.example.italianlearningapp.ACTION_TEST_COUNTDOWN_ALARM"
    }
}
