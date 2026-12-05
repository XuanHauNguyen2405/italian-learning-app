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
        val wordTitle = intent.getStringExtra(SrsNotificationCoordinator.EXTRA_WORD_TITLE)
        val wordBody = intent.getStringExtra(SrsNotificationCoordinator.EXTRA_WORD_BODY)
        val wordId = intent.getLongExtra(SrsNotificationCoordinator.EXTRA_WORD_ID, -1L)
        val isTest = intent.getBooleanExtra(SrsNotificationCoordinator.EXTRA_IS_TEST, false)
        val isRescueBatch = intent.getBooleanExtra(SrsNotificationCoordinator.EXTRA_IS_RESCUE_BATCH, false)

        val prefs = ReminderPreferences(appContext)
        val nowMillis = System.currentTimeMillis()
        val settings = prefs.refreshDailyQuota(nowMillis)
        val remainingDailyQuota = settings.remainingDailyQuota()

        // Dedicated 10-second test countdown path (SettingsScreen test button)
        if (isTest) {
            ReviewNotificationHelper.cancelLiveCountdownNotification(appContext)
            if (!wordTitle.isNullOrBlank() && !wordBody.isNullOrBlank()) {
                ReviewNotificationHelper.showPrepackagedDueAlert(
                    context = appContext,
                    title = wordTitle,
                    body = wordBody,
                    wordId = wordId,
                    kengSoundEnabled = settings.kengSoundEnabled,
                    silentUpdate = false,
                    bypassForegroundSuppression = true,
                    nowMillis = nowMillis
                )
            }
            return
        }

        // Guard against stale or superseded alarms before posting anything
        val isCountdownOnlyAlarm = action == ACTION_COUNTDOWN_REFRESH_ALARM
        val expectedTargetMillis = if (isCountdownOnlyAlarm) {
            prefs.getExpectedCountdownTargetMillis()
        } else {
            prefs.getExpectedAlarmTargetMillis()
        }
        val hasTargetExtra = intent.hasExtra(SrsNotificationCoordinator.EXTRA_TARGET_MILLIS)
        if (hasTargetExtra && (expectedTargetMillis <= 0L || targetMillis != expectedTargetMillis)) {
            return
        }

        // FAST PATH (zero Room DB calls — respects foreground study session, snooze, active alert,
        // quiet hours, and 15-minute cooldown before playing "keng"; Rescue Batch bypasses daily cap).
        val decision = SrsNotificationCoordinator.evaluateFastPathAlarmDecision(
            nowMillis = nowMillis,
            isCountdownOnlyAlarm = isCountdownOnlyAlarm,
            settings = settings,
            lastAlertTimestamp = prefs.getLastAlertTimestamp(),
            snoozeUntilMillis = prefs.getSnoozeUntilMillis(),
            isDueAlertActive = ReviewNotificationHelper.isDueAlertNotificationActive(appContext),
            isReviewingInForeground = StudySessionState.isReviewingInForeground,
            remainingDailyQuota = remainingDailyQuota,
            isRescueBatch = isRescueBatch
        )

        if (decision.shouldClearSnooze) {
            prefs.clearSnoozeUntil()
        }
        if (decision.shouldCancelCountdown) {
            ReviewNotificationHelper.cancelLiveCountdownNotification(appContext)
        }

        var fastPathAlertHandled = false
        when (decision.alertAction) {
            AlertNotificationAction.CANCEL -> {
                ReviewNotificationHelper.cancelReviewNotification(appContext)
            }
            AlertNotificationAction.POST_LOUD -> {
                if (!wordTitle.isNullOrBlank() && !wordBody.isNullOrBlank()) {
                    fastPathAlertHandled = ReviewNotificationHelper.showPrepackagedDueAlert(
                        context = appContext,
                        title = wordTitle,
                        body = wordBody,
                        wordId = wordId,
                        kengSoundEnabled = settings.kengSoundEnabled,
                        silentUpdate = false,
                        bypassForegroundSuppression = false,
                        nowMillis = nowMillis,
                        openRescueOnly = isRescueBatch
                    )
                }
            }
            AlertNotificationAction.UPDATE_SILENT -> {
                if (!wordTitle.isNullOrBlank() && !wordBody.isNullOrBlank()) {
                    fastPathAlertHandled = ReviewNotificationHelper.showPrepackagedDueAlert(
                        context = appContext,
                        title = wordTitle,
                        body = wordBody,
                        wordId = wordId,
                        kengSoundEnabled = false,
                        silentUpdate = true,
                        bypassForegroundSuppression = false,
                        nowMillis = nowMillis,
                        openRescueOnly = isRescueBatch
                    )
                }
            }
            AlertNotificationAction.NONE -> Unit
        }

        // BACKGROUND SYNC: reconcile exact Room counts, cancel future chime alarms while dueCount > 0,
        // and only schedule the next countdown/alarm when the current batch is finished.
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
                    isAlarmTrigger = decision.shouldRunAlarmTriggerSync && !fastPathAlertHandled,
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
