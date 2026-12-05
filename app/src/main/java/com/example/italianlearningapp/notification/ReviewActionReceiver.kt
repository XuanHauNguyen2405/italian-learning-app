package com.example.italianlearningapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogEntity
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.FsrsState
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReviewActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext

        when (intent.action) {
            ACTION_SNOOZE_REVIEW -> handleSnoozeAction(appContext, intent)
            ACTION_REVIEW_FROM_NOTIFICATION -> handleReviewAction(appContext, intent)
            else -> return
        }
    }

    private fun handleSnoozeAction(appContext: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            ReviewNotificationHelper.REVIEW_NOTIFICATION_ID
        )
        val snoozeDurationMillis = intent.getLongExtra(
            EXTRA_SNOOZE_DURATION_MILLIS,
            SrsNotificationCoordinator.SNOOZE_DURATION_MILLIS
        ).coerceAtLeast(60_000L)

        // Immediately dismiss the due alert notification and persist snoozeUntil
        ReviewNotificationHelper.cancelReviewNotification(appContext)
        NotificationManagerCompat.from(appContext).cancel(notificationId)

        val now = System.currentTimeMillis()
        val snoozeUntil = SrsNotificationCoordinator.computeSnoozeUntilMillis(
            nowMillis = now,
            durationMillis = snoozeDurationMillis
        )
        ReminderPreferences(appContext).setSnoozeUntilMillis(snoozeUntil)

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SrsNotificationCoordinator.syncNotificationsAndAlarm(
                    context = appContext,
                    isAlarmTrigger = false,
                    nowMillis = now
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleReviewAction(appContext: Context, intent: Intent) {
        val wordId = intent.getLongExtra(EXTRA_WORD_ID, -1L)
        val ratingName = intent.getStringExtra(EXTRA_RATING) ?: return
        val rating = runCatching { ReviewRating.valueOf(ratingName) }.getOrNull() ?: return
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            ReviewNotificationHelper.REVIEW_NOTIFICATION_ID
        )

        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = ReminderPreferences(appContext)
                if (wordId > 0L) {
                    val db = AppDatabase.getInstance(appContext)
                    val wordDao = db.wordDao()
                    val currentProgress = wordDao.getSrsProgress(wordId)
                    if (currentProgress != null) {
                        val now = System.currentTimeMillis()
                        val settings = prefs.refreshDailyQuota(now)
                        val previousState = SrsScheduler.effectiveStateOf(currentProgress)
                        val elapsedDays = if (currentProgress.lastReviewedAt != null) {
                            ((now - currentProgress.lastReviewedAt).coerceAtLeast(0L)).toDouble() /
                                SrsScheduler.ONE_DAY_MS.toDouble()
                        } else {
                            0.0
                        }
                        val scheduled = SrsScheduler.schedule(
                            progress = currentProgress,
                            rating = rating,
                            now = now,
                            desiredRetention = settings.desiredRetention
                        )
                        val updated = if (
                            scheduled.fsrsState == FsrsState.REVIEW &&
                            scheduled.intervalDays >= 1
                        ) {
                            scheduled.copy(
                                nextReviewAt = SrsScheduler.alignRememberedCohortTimestamp(
                                    nowMillis = now,
                                    intervalDays = scheduled.intervalDays,
                                    quietHoursEnabled = settings.quietHoursEnabled,
                                    quietHoursEndHour = settings.quietHoursEnd.hour,
                                    quietHoursEndMinute = settings.quietHoursEnd.minute
                                )
                            )
                        } else {
                            scheduled
                        }
                        val scheduledDays = if (updated.intervalDays > 0) {
                            updated.intervalDays.toDouble()
                        } else {
                            ((updated.nextReviewAt - now).coerceAtLeast(0L)).toDouble() /
                                SrsScheduler.ONE_DAY_MS.toDouble()
                        }
                        wordDao.updateSrsProgress(updated)
                        db.reviewLogDao().insert(
                            ReviewLogEntity(
                                wordId = wordId,
                                reviewedAt = now,
                                rating = rating.grade,
                                previousState = previousState,
                                newState = updated.fsrsState,
                                elapsedDays = elapsedDays,
                                scheduledDays = scheduledDays,
                                stabilityAfter = updated.fsrsStability,
                                difficultyAfter = updated.fsrsDifficulty,
                                exerciseType = ExerciseTypeKey.FLASHCARD
                            )
                        )
                        StudyStreakPreferences(appContext).recordReviewCompleted(now)
                        if (!DailyReviewQueueSelector.isRescueWord(currentProgress)) {
                            prefs.recordReviewedWordToday(wordId, now)
                        }
                    }
                }
                prefs.clearSnoozeUntil()
                ReviewNotificationHelper.cancelReviewNotification(appContext)
                NotificationManagerCompat.from(appContext).cancel(notificationId)
                SrsNotificationCoordinator.syncNotificationsAndAlarm(
                    context = appContext,
                    isAlarmTrigger = false
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REVIEW_FROM_NOTIFICATION =
            "com.example.italianlearningapp.ACTION_REVIEW_FROM_NOTIFICATION"
        const val ACTION_SNOOZE_REVIEW =
            "com.example.italianlearningapp.ACTION_SNOOZE_REVIEW"
        const val EXTRA_WORD_ID = "extra_word_id"
        const val EXTRA_RATING = "extra_rating"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_SNOOZE_DURATION_MILLIS = "extra_snooze_duration_millis"
    }
}
