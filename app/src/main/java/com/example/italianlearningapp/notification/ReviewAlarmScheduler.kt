package com.example.italianlearningapp.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.italianlearningapp.MainActivity
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class AlarmNotificationPayload(
    val targetMillis: Long,
    val dueCount: Int,
    val wordTitle: String,
    val wordBody: String,
    val wordId: Long,
    val isTest: Boolean = false,
    val isRescueBatch: Boolean = false
)

/**
 * Single-responsibility scheduler for exact SRS wakeup alarms, legacy slot cleanup,
 * whole-second alignment / 300ms lead compensation, and the periodic WorkManager fallback.
 */
object ReviewAlarmScheduler {

    private const val DYNAMIC_ALARM_REQUEST_CODE = 2100
    private const val COUNTDOWN_ALARM_REQUEST_CODE = 2101
    private const val ALARM_CLOCK_SHOW_REQUEST_CODE = 2102
    private const val TEST_COUNTDOWN_ALARM_REQUEST_CODE = 2103
    private val LEGACY_SLOT_REQUEST_CODES = intArrayOf(2000, 2001, 2002)
    private const val FALLBACK_WORK_NAME = "italian_srs_reminder_fallback_work"
    private const val FALLBACK_INTERVAL_HOURS = 1L

    // Compensate BroadcastReceiver dispatch + Android audio mixer latency so "keng" rings right at 00:00
    const val ALARM_LEAD_COMPENSATION_MS = 300L
    const val MIN_ALARM_DELAY_MS = 100L
    internal const val COINCIDENT_ALARM_TOLERANCE_MS = 2_000L

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    /**
     * Rounds a raw review timestamp to the nearest whole-second boundary so Channel A's
     * native Chronometer (`setWhen(targetMillis)`) and AlarmManager stay perfectly aligned.
     */
    internal fun normalizeToSecondBoundary(rawTargetMillis: Long): Long {
        return ((rawTargetMillis + 500L) / 1_000L) * 1_000L
    }

    /**
     * Computes the exact whole-second target timestamp for the 10-second synchronized test.
     */
    internal fun computeTestCountdownTargetMillis(nowMillis: Long): Long {
        return ((nowMillis + 10_000L) / 1_000L) * 1_000L
    }

    /**
     * Schedules AlarmManager 300ms ahead of [targetMillis] (clamped to at least now + 100ms)
     * to compensate for BroadcastReceiver wakeup and Android audio mixer latency.
     */
    internal fun computeCompensatedTriggerMillis(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return (targetMillis - ALARM_LEAD_COMPENSATION_MS)
            .coerceAtLeast(nowMillis + MIN_ALARM_DELAY_MS)
    }

    fun scheduleTestCountdownAlarm(
        context: Context,
        payload: AlarmNotificationPayload,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val testPendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = TEST_COUNTDOWN_ALARM_REQUEST_CODE,
            action = ReminderAlarmReceiver.ACTION_TEST_COUNTDOWN_ALARM,
            payload = payload
        )
        alarmManager.cancel(testPendingIntent)

        val triggerAtMillis = computeCompensatedTriggerMillis(
            targetMillis = payload.targetMillis,
            nowMillis = nowMillis
        )
        scheduleExactWakeupAlarm(
            context = context,
            alarmManager = alarmManager,
            triggerAtMillis = triggerAtMillis,
            pendingIntent = testPendingIntent
        )
    }

    fun scheduleOrCancelExactAlarms(
        context: Context,
        prefs: ReminderPreferences,
        alertPayload: AlarmNotificationPayload?,
        countdownPayload: AlarmNotificationPayload?,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        // Cancel any legacy 3-slot alarms so old fixed reminders never fire again
        for (legacyCode in LEGACY_SLOT_REQUEST_CODES) {
            val legacyIntent = PendingIntent.getBroadcast(
                context,
                legacyCode,
                Intent(context, ReminderAlarmReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (legacyIntent != null) {
                alarmManager.cancel(legacyIntent)
                legacyIntent.cancel()
            }
        }

        // Cancel any previously scheduled alert / countdown alarms first
        cancelPendingAlarm(
            context = context,
            alarmManager = alarmManager,
            requestCode = DYNAMIC_ALARM_REQUEST_CODE,
            action = ReminderAlarmReceiver.ACTION_DYNAMIC_SRS_ALARM
        )
        cancelPendingAlarm(
            context = context,
            alarmManager = alarmManager,
            requestCode = COUNTDOWN_ALARM_REQUEST_CODE,
            action = ReminderAlarmReceiver.ACTION_COUNTDOWN_REFRESH_ALARM
        )

        // Schedule Channel B Golden Time exact AlarmClock wakeup (-300ms lead compensation)
        if (alertPayload != null) {
            prefs.setExpectedAlarmTargetMillis(alertPayload.targetMillis)
            val alertPendingIntent = buildAlarmPendingIntent(
                context = context,
                requestCode = DYNAMIC_ALARM_REQUEST_CODE,
                action = ReminderAlarmReceiver.ACTION_DYNAMIC_SRS_ALARM,
                payload = alertPayload
            )
            val triggerAtMillis = computeCompensatedTriggerMillis(
                targetMillis = alertPayload.targetMillis,
                nowMillis = nowMillis
            )
            scheduleExactWakeupAlarm(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = triggerAtMillis,
                pendingIntent = alertPendingIntent
            )
        } else {
            prefs.setExpectedAlarmTargetMillis(0L)
        }

        // Schedule decoupled silent countdown-refresh AlarmClock if distinct from the alert alarm
        val distinctCountdownPayload = countdownPayload?.takeIf { candidate ->
            alertPayload == null ||
                abs(candidate.targetMillis - alertPayload.targetMillis) > COINCIDENT_ALARM_TOLERANCE_MS
        }
        if (distinctCountdownPayload != null) {
            prefs.setExpectedCountdownTargetMillis(distinctCountdownPayload.targetMillis)
            val countdownPendingIntent = buildAlarmPendingIntent(
                context = context,
                requestCode = COUNTDOWN_ALARM_REQUEST_CODE,
                action = ReminderAlarmReceiver.ACTION_COUNTDOWN_REFRESH_ALARM,
                payload = distinctCountdownPayload
            )
            val triggerAtMillis = computeCompensatedTriggerMillis(
                targetMillis = distinctCountdownPayload.targetMillis,
                nowMillis = nowMillis
            )
            scheduleExactWakeupAlarm(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = triggerAtMillis,
                pendingIntent = countdownPendingIntent
            )
        } else {
            prefs.setExpectedCountdownTargetMillis(0L)
        }
    }

    fun syncFallbackWorker(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(FALLBACK_WORK_NAME)
            return
        }

        val periodicRequest = PeriodicWorkRequestBuilder<ReminderFallbackWorker>(
            FALLBACK_INTERVAL_HOURS,
            TimeUnit.HOURS
        ).build()

        workManager.enqueueUniquePeriodicWork(
            FALLBACK_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest
        )
    }

    private fun cancelPendingAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String
    ) {
        val existing = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, ReminderAlarmReceiver::class.java).apply { this.action = action },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    /**
     * Uses AlarmManager.setAlarmClock() whenever exact alarms are permitted so the device wakes
     * on the exact compensated timestamp even in deep Doze mode; falls back safely otherwise.
     */
    private fun scheduleExactWakeupAlarm(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        if (canScheduleExactAlarms(context)) {
            val showIntent = PendingIntent.getActivity(
                context,
                ALARM_CLOCK_SHOW_REQUEST_CODE,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(ReviewNotificationHelper.EXTRA_OPEN_STUDY, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
                return
            } catch (_: SecurityException) {
                // Fall through to setExactAndAllowWhileIdle / setAndAllowWhileIdle
            }

            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall through to inexact wakeup
            }
        }

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        payload: AlarmNotificationPayload
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(SrsNotificationCoordinator.EXTRA_TARGET_MILLIS, payload.targetMillis)
            putExtra(SrsNotificationCoordinator.EXTRA_DUE_COUNT, payload.dueCount)
            putExtra(SrsNotificationCoordinator.EXTRA_WORD_TITLE, payload.wordTitle)
            putExtra(SrsNotificationCoordinator.EXTRA_WORD_BODY, payload.wordBody)
            putExtra(SrsNotificationCoordinator.EXTRA_WORD_ID, payload.wordId)
            putExtra(SrsNotificationCoordinator.EXTRA_IS_TEST, payload.isTest)
            putExtra(SrsNotificationCoordinator.EXTRA_IS_RESCUE_BATCH, payload.isRescueBatch)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
