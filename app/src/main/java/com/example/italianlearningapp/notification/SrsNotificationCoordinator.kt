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
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.ui.preview.SampleData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class AlarmNotificationPayload(
    val targetMillis: Long,
    val dueCount: Int,
    val wordTitle: String,
    val wordBody: String,
    val wordId: Long,
    val isTest: Boolean = false
)

object SrsNotificationCoordinator {

    private const val DYNAMIC_ALARM_REQUEST_CODE = 2100
    private const val COUNTDOWN_ALARM_REQUEST_CODE = 2101
    private const val ALARM_CLOCK_SHOW_REQUEST_CODE = 2102
    private const val TEST_COUNTDOWN_ALARM_REQUEST_CODE = 2103
    private val LEGACY_SLOT_REQUEST_CODES = intArrayOf(2000, 2001, 2002)
    private const val FALLBACK_WORK_NAME = "italian_srs_reminder_fallback_work"

    // Intent extras pre-packaged when scheduling alarms for zero-latency firing in BroadcastReceiver
    const val EXTRA_TARGET_MILLIS = "extra_target_millis"
    const val EXTRA_DUE_COUNT = "extra_due_count"
    const val EXTRA_WORD_TITLE = "extra_word_title"
    const val EXTRA_WORD_BODY = "extra_word_body"
    const val EXTRA_WORD_ID = "extra_word_id"
    const val EXTRA_IS_TEST = "extra_is_test"

    // Short 20-second debounce prevents duplicate rings from coincident triggers
    // while ensuring consecutive 3m / 5m / 10m SRS reminders always ring the "keng" chime.
    const val ALERT_DEBOUNCE_MILLIS = 20L * 1000L
    const val STRUGGLING_ALERT_COOLDOWN_MILLIS = 5L * 60L * 1000L
    const val ALERT_COOLDOWN_MILLIS = 15L * 60L * 1000L
    const val UPCOMING_BATCH_WINDOW_MILLIS = 15L * 60L * 1000L

    // Compensate BroadcastReceiver dispatch + Android audio mixer latency so "keng" rings right at 00:00
    const val ALARM_LEAD_COMPENSATION_MS = 300L
    const val MIN_ALARM_DELAY_MS = 100L
    private const val FALLBACK_INTERVAL_HOURS = 1L
    private const val COINCIDENT_ALARM_TOLERANCE_MS = 2_000L

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    /**
     * Fire-and-forget async trigger for UI / Repository / Lifecycle call sites.
     */
    fun syncAsync(
        context: Context,
        isAlarmTrigger: Boolean = false
    ) {
        val appContext = context.applicationContext
        coordinatorScope.launch {
            syncNotificationsAndAlarm(
                context = appContext,
                isAlarmTrigger = isAlarmTrigger
            )
        }
    }

    /**
     * Starts a 10-second live countdown test with identical whole-second alignment and
     * -300ms AlarmClock lead compensation, pre-packaging test extras for zero-latency firing.
     */
    fun scheduleTestCountdown10s(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val appContext = context.applicationContext
        ReviewNotificationHelper.createNotificationChannels(appContext)
        if (!ReviewNotificationHelper.hasPostNotificationPermission(appContext)) {
            return null
        }

        val targetMillis = computeTestCountdownTargetMillis(nowMillis)
        val sample = SampleData.rendersiWord
        val (title, body) = ReviewNotificationHelper.buildAlertTitleAndBody(
            details = sample,
            dueCount = 1,
            isDemo = true
        )

        // Immediately show Channel A counting down to exact whole-second targetMillis
        ReviewNotificationHelper.showTestCountdownNotification(
            context = appContext,
            targetMillis = targetMillis
        )

        val payload = AlarmNotificationPayload(
            targetMillis = targetMillis,
            dueCount = 1,
            wordTitle = title,
            wordBody = body,
            wordId = -1L,
            isTest = true
        )

        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
            ?: return targetMillis
        val testPendingIntent = buildAlarmPendingIntent(
            context = appContext,
            requestCode = TEST_COUNTDOWN_ALARM_REQUEST_CODE,
            action = ReminderAlarmReceiver.ACTION_TEST_COUNTDOWN_ALARM,
            payload = payload
        )
        alarmManager.cancel(testPendingIntent)

        val triggerAtMillis = computeCompensatedTriggerMillis(
            targetMillis = targetMillis,
            nowMillis = nowMillis
        )
        scheduleExactWakeupAlarm(
            context = appContext,
            alarmManager = alarmManager,
            triggerAtMillis = triggerAtMillis,
            pendingIntent = testPendingIntent
        )
        return targetMillis
    }

    /**
     * Picks the highest-priority due word for the high-priority Golden Time notification:
     * highest (forgetCount - rememberCount) score first, then earliest nextReviewAt.
     */
    internal fun selectPriorityDueWord(dueWords: List<WordWithDetails>): WordWithDetails? {
        return dueWords.minWithOrNull(
            compareByDescending<WordWithDetails> {
                it.srsProgress.forgetCount - it.srsProgress.rememberCount
            }.thenBy { it.srsProgress.nextReviewAt }
        )
    }

    /**
     * Adaptive cooldown metadata helper (kept for diagnostics/tests).
     */
    internal fun computeAlertCooldownMillis(dueWords: List<WordWithDetails>): Long {
        val hasStrugglingWord = dueWords.any { SrsScheduler.isStruggling(it.srsProgress) }
        return if (hasStrugglingWord) STRUGGLING_ALERT_COOLDOWN_MILLIS else ALERT_COOLDOWN_MILLIS
    }

    /**
     * Central dynamic SRS coordinator:
     * 1. Reads due words, totalWordCount, earliestNextReviewAt, and upcoming batch words from Room.
     * 2. Normalizes earliestNextReviewAt to a whole-second boundary (`targetMillis`) for both
     *    Channel A `setWhen(targetMillis)` and AlarmManager scheduling.
     * 3. Updates (or cancels) Channel A (pinned notification, immune to Clear All, no timeout).
     * 4. On fallback alarm triggers where fast-path didn't already ring, posts Channel B.
     * 5. Pre-packages upcoming batch count, top word title/body, and wordId directly into the
     *    alarm Intent extras and persists `expectedAlarmTargetMillis` for zero-latency firing.
     * 6. Schedules AlarmManager.setAlarmClock() 300ms ahead of `targetMillis`.
     * 7. Maintains a 1-hour periodic WorkManager fallback as a safety net.
     */
    suspend fun syncNotificationsAndAlarm(
        context: Context,
        isAlarmTrigger: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appContext = context.applicationContext
        ReviewNotificationHelper.createNotificationChannels(appContext)

        val prefs = ReminderPreferences(appContext)
        val settings = prefs.getSettings()
        val wordDao = AppDatabase.getInstance(appContext).wordDao()

        val totalWordCount = wordDao.getTotalWordCount()
        val dueWords = wordDao.getDueWordsOnce(nowMillis)
        val dueCount = dueWords.size
        val priorityDueWord = selectPriorityDueWord(dueWords)
        val rawEarliestNextReviewAt = wordDao.getEarliestUpcomingReviewAt(nowMillis)
        val normalizedEarliestNextReviewAt = rawEarliestNextReviewAt?.let {
            normalizeToSecondBoundary(it)
        }
        val upcomingBatchWords = if (rawEarliestNextReviewAt != null) {
            wordDao.getUpcomingBatchWordsOnce(
                targetTime = rawEarliestNextReviewAt,
                windowMillis = UPCOMING_BATCH_WINDOW_MILLIS
            )
        } else {
            emptyList()
        }
        val upcomingBatchCount = upcomingBatchWords.size

        // Clean up any stale high-priority alert if the user finished all due reviews
        if (dueCount == 0) {
            ReviewNotificationHelper.cancelReviewNotification(appContext)
        }

        // Step 2: Update or cancel Channel A (Pinned Notification) using exact normalized targetMillis
        if (settings.liveCountdownEnabled) {
            ReviewNotificationHelper.updateLiveCountdownNotification(
                context = appContext,
                totalWordCount = totalWordCount,
                dueCount = dueCount,
                priorityDueWord = priorityDueWord,
                earliestNextReviewAt = normalizedEarliestNextReviewAt,
                upcomingBatchCount = upcomingBatchCount,
                nowMillis = nowMillis
            )
        } else {
            ReviewNotificationHelper.cancelLiveCountdownNotification(appContext)
        }

        // Step 3: Trigger Channel B on fallback alarm paths (when receiver fast-path didn't already post)
        var lastNotifiedAt = prefs.getLastNotifiedAt()
        if (isAlarmTrigger && settings.notificationsEnabled && dueCount > 0) {
            val inQuietHours = settings.quietHoursEnabled && isWithinQuietHours(
                timestampMillis = nowMillis,
                quietStart = settings.quietHoursStart,
                quietEnd = settings.quietHoursEnd
            )
            val pastDebounce = (nowMillis - lastNotifiedAt) >= ALERT_DEBOUNCE_MILLIS
            if (!inQuietHours && pastDebounce) {
                val posted = ReviewNotificationHelper.showDueWordNotification(
                    context = appContext,
                    forceDemoIfEmpty = false,
                    nowMillis = nowMillis
                )
                if (posted) {
                    lastNotifiedAt = System.currentTimeMillis()
                }
            }
        }

        // Step 4: Compute exact whole-second target timestamps & pre-package alarm payloads
        val nextAlertTargetMillis = computeNextAlertAlarmTimestamp(
            nowMillis = nowMillis,
            dueCount = dueCount,
            earliestNextReviewAt = normalizedEarliestNextReviewAt,
            lastNotifiedAt = lastNotifiedAt,
            settings = settings
        )
        val nextCountdownTargetMillis = computeNextCountdownAlarmTimestamp(
            dueCount = dueCount,
            earliestNextReviewAt = normalizedEarliestNextReviewAt,
            settings = settings
        )

        val alertPayload = nextAlertTargetMillis?.let { target ->
            buildPayloadForTarget(
                targetMillis = target,
                dueWords = dueWords,
                upcomingBatchWords = upcomingBatchWords,
                normalizedEarliestNextReviewAt = normalizedEarliestNextReviewAt
            )
        }
        val countdownPayload = nextCountdownTargetMillis?.let { target ->
            buildPayloadForTarget(
                targetMillis = target,
                dueWords = dueWords,
                upcomingBatchWords = upcomingBatchWords,
                normalizedEarliestNextReviewAt = normalizedEarliestNextReviewAt
            )
        }

        scheduleOrCancelExactAlarms(
            context = appContext,
            prefs = prefs,
            alertPayload = alertPayload,
            countdownPayload = countdownPayload
        )

        // Step 5: Maintain periodic WorkManager safety net (every 1 hour)
        syncFallbackWorker(
            context = appContext,
            enabled = settings.notificationsEnabled || settings.liveCountdownEnabled
        )
    }

    private fun buildPayloadForTarget(
        targetMillis: Long,
        dueWords: List<WordWithDetails>,
        upcomingBatchWords: List<WordWithDetails>,
        normalizedEarliestNextReviewAt: Long?
    ): AlarmNotificationPayload {
        val includesUpcomingBatch = normalizedEarliestNextReviewAt != null &&
            targetMillis >= normalizedEarliestNextReviewAt
        val projectedWords = when {
            includesUpcomingBatch -> dueWords + upcomingBatchWords
            dueWords.isNotEmpty() -> dueWords
            else -> upcomingBatchWords
        }
        val projectedCount = projectedWords.size.coerceAtLeast(1)
        val topWord = selectPriorityDueWord(projectedWords)

        val (title, body) = if (topWord != null) {
            ReviewNotificationHelper.buildAlertTitleAndBody(
                details = topWord,
                dueCount = projectedCount,
                isDemo = false
            )
        } else {
            "🔥 Thời điểm vàng ($projectedCount từ)" to
                "Có $projectedCount từ tiếng Ý đã sẵn sàng ôn tập."
        }

        return AlarmNotificationPayload(
            targetMillis = targetMillis,
            dueCount = projectedCount,
            wordTitle = title,
            wordBody = body,
            wordId = topWord?.word?.id ?: -1L,
            isTest = false
        )
    }

    internal fun isWithinQuietHours(
        timestampMillis: Long,
        quietStart: ReminderTime,
        quietEnd: ReminderTime,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val startMin = quietStart.toMinutesOfDay()
        val endMin = quietEnd.toMinutesOfDay()
        if (startMin == endMin) return false

        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMillis }
        val currentMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        return if (startMin > endMin) {
            // Overnight quiet window (e.g., 23:00 -> 07:30)
            currentMin >= startMin || currentMin < endMin
        } else {
            // Same-day quiet window (e.g., 13:00 -> 15:00)
            currentMin in startMin until endMin
        }
    }

    /**
     * If [timestampMillis] falls inside Quiet Hours, returns the exact next Quiet Hours end time.
     * Otherwise returns [timestampMillis] unchanged.
     */
    internal fun deferOutsideQuietHours(
        timestampMillis: Long,
        quietStart: ReminderTime,
        quietEnd: ReminderTime,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (!isWithinQuietHours(timestampMillis, quietStart, quietEnd, timeZone)) {
            return timestampMillis
        }

        val startMin = quietStart.toMinutesOfDay()
        val endMin = quietEnd.toMinutesOfDay()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMillis }
        val currentMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val endCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMillis
            set(Calendar.HOUR_OF_DAY, quietEnd.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, quietEnd.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            if (startMin > endMin && currentMin >= startMin) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return endCal.timeInMillis
    }

    /**
     * Decoupled silent countdown-refresh target timestamp (whole-second normalized, no +1000ms delay):
     * Always aligned right to earliestNextReviewAt (even when Quiet Hours are enabled)
     * when live countdown is enabled and dueCount == 0.
     */
    internal fun computeNextCountdownAlarmTimestamp(
        dueCount: Int,
        earliestNextReviewAt: Long?,
        settings: ReminderSettings
    ): Long? {
        if (!settings.liveCountdownEnabled || dueCount > 0 || earliestNextReviewAt == null) {
            return null
        }
        return normalizeToSecondBoundary(earliestNextReviewAt)
    }

    /**
     * Loud Channel B alert target timestamp (whole-second normalized, no +1000ms delay):
     * - Only defers for Quiet Hours when settings.quietHoursEnabled is true.
     * - Uses a short 20-second debounce (NOT a 5-15m cooldown) so consecutive 3m/5m/10m
     *   SRS reminders always trigger the "keng" chime right on time.
     */
    internal fun computeNextAlertAlarmTimestamp(
        nowMillis: Long,
        dueCount: Int,
        earliestNextReviewAt: Long?,
        lastNotifiedAt: Long,
        settings: ReminderSettings,
        debounceMillis: Long = ALERT_DEBOUNCE_MILLIS,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (!settings.notificationsEnabled) {
            return null
        }

        val candidates = mutableListOf<Long>()

        // 1) If Quiet Hours are enabled and words are already due during Quiet Hours,
        //    schedule right at Quiet Hours end.
        if (settings.quietHoursEnabled &&
            dueCount > 0 &&
            isWithinQuietHours(
                timestampMillis = nowMillis,
                quietStart = settings.quietHoursStart,
                quietEnd = settings.quietHoursEnd,
                timeZone = timeZone
            )
        ) {
            val quietEndMillis = deferOutsideQuietHours(
                timestampMillis = nowMillis,
                quietStart = settings.quietHoursStart,
                quietEnd = settings.quietHoursEnd,
                timeZone = timeZone
            )
            candidates += maxOf(quietEndMillis, lastNotifiedAt + debounceMillis)
        }

        // 2) Next upcoming review timestamp, applying short debounce + optional Quiet Hours deferral
        if (earliestNextReviewAt != null) {
            val afterDebounce = maxOf(
                earliestNextReviewAt,
                lastNotifiedAt + debounceMillis
            )
            val alertAt = if (settings.quietHoursEnabled) {
                deferOutsideQuietHours(
                    timestampMillis = afterDebounce,
                    quietStart = settings.quietHoursStart,
                    quietEnd = settings.quietHoursEnd,
                    timeZone = timeZone
                )
            } else {
                afterDebounce
            }
            candidates += alertAt
        }

        val earliestCandidate = candidates.minOrNull() ?: return null
        return normalizeToSecondBoundary(earliestCandidate)
    }

    /**
     * Earliest next alarm target across both decoupled alarms.
     */
    internal fun computeNextAlarmTimestamp(
        nowMillis: Long,
        dueCount: Int,
        earliestNextReviewAt: Long?,
        lastNotifiedAt: Long,
        settings: ReminderSettings,
        debounceMillis: Long = ALERT_DEBOUNCE_MILLIS,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val alertAt = computeNextAlertAlarmTimestamp(
            nowMillis = nowMillis,
            dueCount = dueCount,
            earliestNextReviewAt = earliestNextReviewAt,
            lastNotifiedAt = lastNotifiedAt,
            settings = settings,
            debounceMillis = debounceMillis,
            timeZone = timeZone
        )
        val countdownAt = computeNextCountdownAlarmTimestamp(
            dueCount = dueCount,
            earliestNextReviewAt = earliestNextReviewAt,
            settings = settings
        )
        return listOfNotNull(alertAt, countdownAt).minOrNull()
    }

    private fun scheduleOrCancelExactAlarms(
        context: Context,
        prefs: ReminderPreferences,
        alertPayload: AlarmNotificationPayload?,
        countdownPayload: AlarmNotificationPayload?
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
        cancelPendingAlarm(context, alarmManager, DYNAMIC_ALARM_REQUEST_CODE, ReminderAlarmReceiver.ACTION_DYNAMIC_SRS_ALARM)
        cancelPendingAlarm(context, alarmManager, COUNTDOWN_ALARM_REQUEST_CODE, ReminderAlarmReceiver.ACTION_COUNTDOWN_REFRESH_ALARM)

        val nowMillis = System.currentTimeMillis()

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

    private fun syncFallbackWorker(context: Context, enabled: Boolean) {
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

    private fun buildAlarmPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        payload: AlarmNotificationPayload
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TARGET_MILLIS, payload.targetMillis)
            putExtra(EXTRA_DUE_COUNT, payload.dueCount)
            putExtra(EXTRA_WORD_TITLE, payload.wordTitle)
            putExtra(EXTRA_WORD_BODY, payload.wordBody)
            putExtra(EXTRA_WORD_ID, payload.wordId)
            putExtra(EXTRA_IS_TEST, payload.isTest)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
