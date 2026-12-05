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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

enum class AlertNotificationAction {
    NONE,
    CANCEL,
    POST_LOUD,
    UPDATE_SILENT
}

sealed interface CountdownNotificationAction {
    data object Cancel : CountdownNotificationAction
    data object ShowEmptyState : CountdownNotificationAction
    data class ShowUpcomingCountdown(
        val targetMillis: Long,
        val batchCount: Int
    ) : CountdownNotificationAction
    data class ShowSnoozeCountdown(
        val snoozeUntilMillis: Long,
        val dueCount: Int
    ) : CountdownNotificationAction
}

data class NotificationSyncPlan(
    val alertAction: AlertNotificationAction,
    val countdownAction: CountdownNotificationAction,
    val nextAlertAlarmTargetMillis: Long?,
    val nextCountdownAlarmTargetMillis: Long?,
    val shouldClearSnooze: Boolean,
    val shouldResetAlertCooldown: Boolean
)

data class FastPathAlarmDecision(
    val alertAction: AlertNotificationAction,
    val shouldCancelCountdown: Boolean,
    val shouldClearSnooze: Boolean,
    val shouldRunAlarmTriggerSync: Boolean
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

    // Cooldown, snooze, and smart-batching windows
    const val ALERT_DEBOUNCE_MILLIS = 20L * 1000L
    const val STRUGGLING_ALERT_COOLDOWN_MILLIS = 5L * 60L * 1000L
    const val ALERT_COOLDOWN_MILLIS = 15L * 60L * 1000L
    const val SNOOZE_DURATION_MILLIS = 30L * 60L * 1000L
    const val SMART_BATCH_MIN_INTERVAL_MILLIS = 30L * 60L * 1000L
    const val SMART_BATCH_WINDOW_MILLIS = 5L * 60L * 1000L
    const val UPCOMING_BATCH_WINDOW_MILLIS = 15L * 60L * 1000L

    // Compensate BroadcastReceiver dispatch + Android audio mixer latency so "keng" rings right at 00:00
    const val ALARM_LEAD_COMPENSATION_MS = 300L
    const val MIN_ALARM_DELAY_MS = 100L
    private const val FALLBACK_INTERVAL_HOURS = 1L
    internal const val COINCIDENT_ALARM_TOLERANCE_MS = 2_000L

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncRunner = SerialSyncRunner(coordinatorScope)

    /**
     * Serializes all notification/alarm synchronization calls with a coroutine [Mutex] and
     * coalesces bursts of overlapping fire-and-forget triggers into at most one active pass plus
     * one trailing reconciliation pass (preserving `isAlarmTrigger = pending || incoming`).
     */
    internal class SerialSyncRunner(
        private val scope: CoroutineScope,
        private val mutex: Mutex = Mutex()
    ) {
        private val stateLock = Any()
        private var isDraining = false
        private var hasPendingRun = false
        private var pendingAlarmTrigger = false
        private var activeJob: Job? = null

        suspend fun runExclusive(block: suspend () -> Unit) {
            mutex.withLock {
                block()
            }
        }

        fun submitCoalesced(
            isAlarmTrigger: Boolean,
            action: suspend (Boolean) -> Unit
        ): Job {
            val jobToStart: Job?
            val returnedJob: Job
            synchronized(stateLock) {
                hasPendingRun = true
                pendingAlarmTrigger = pendingAlarmTrigger || isAlarmTrigger
                val existing = activeJob
                if (isDraining && existing != null && existing.isActive) {
                    return existing
                }
                isDraining = true
                lateinit var launchedJob: Job
                launchedJob = scope.launch(start = CoroutineStart.LAZY) {
                    try {
                        while (true) {
                            val nextAlarmTrigger: Boolean? = synchronized(stateLock) {
                                if (!hasPendingRun) {
                                    isDraining = false
                                    if (activeJob === launchedJob) {
                                        activeJob = null
                                    }
                                    null
                                } else {
                                    val alarm = pendingAlarmTrigger
                                    hasPendingRun = false
                                    pendingAlarmTrigger = false
                                    alarm
                                }
                            }
                            if (nextAlarmTrigger == null) break
                            mutex.withLock {
                                action(nextAlarmTrigger)
                            }
                        }
                    } finally {
                        synchronized(stateLock) {
                            if (activeJob === launchedJob) {
                                isDraining = false
                                activeJob = null
                            }
                        }
                    }
                }
                activeJob = launchedJob
                jobToStart = launchedJob
                returnedJob = launchedJob
            }
            jobToStart?.start()
            return returnedJob
        }
    }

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
     * Overlapping calls are serialized and coalesced so rapid bursts cannot interleave or
     * clobber newer alarms with stale snapshots.
     */
    fun syncAsync(
        context: Context,
        isAlarmTrigger: Boolean = false
    ) {
        val appContext = context.applicationContext
        syncRunner.submitCoalesced(isAlarmTrigger) { coalescedAlarmTrigger ->
            syncNotificationsAndAlarmLocked(
                context = appContext,
                isAlarmTrigger = coalescedAlarmTrigger,
                nowMillis = System.currentTimeMillis()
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
     * Checks whether the minimum cooldown (default 15 minutes) has elapsed since [lastAlertTimestamp].
     */
    internal fun hasAlertCooldownPassed(
        nowMillis: Long,
        lastAlertTimestamp: Long,
        cooldownMillis: Long = ALERT_COOLDOWN_MILLIS
    ): Boolean {
        if (lastAlertTimestamp <= 0L) return true
        if (nowMillis < lastAlertTimestamp) return true
        return (nowMillis - lastAlertTimestamp) >= cooldownMillis
    }

    /**
     * Computes the whole-second normalized snooze target timestamp (`now + 30 minutes`).
     */
    internal fun computeSnoozeUntilMillis(
        nowMillis: Long,
        durationMillis: Long = SNOOZE_DURATION_MILLIS
    ): Long {
        return normalizeToSecondBoundary(nowMillis + durationMillis)
    }

    /**
     * Smart batching for Case B (`dueCount == 0`):
     * If the earliest upcoming review is more than 30 minutes away and additional words become due
     * within a 5-minute window after it, batch them together at the latest timestamp in that window
     * so the user gets one combined review notification without double-ringing.
     * Short intervals (<= 30 minutes) fire at the exact earliest timestamp without delay.
     */
    internal fun computeSmartBatchedUpcomingTarget(
        nowMillis: Long,
        earliestNextReviewAt: Long?,
        upcomingReviewTimestamps: List<Long> = listOfNotNull(earliestNextReviewAt)
    ): Long? {
        if (earliestNextReviewAt == null) return null
        val delayUntilEarliest = earliestNextReviewAt - nowMillis
        if (delayUntilEarliest <= SMART_BATCH_MIN_INTERVAL_MILLIS) {
            return normalizeToSecondBoundary(earliestNextReviewAt)
        }
        val windowEnd = earliestNextReviewAt + SMART_BATCH_WINDOW_MILLIS
        val latestInWindow = upcomingReviewTimestamps
            .filter { it in earliestNextReviewAt..windowEnd }
            .maxOrNull()
            ?: earliestNextReviewAt
        return normalizeToSecondBoundary(latestInWindow)
    }

    /**
     * Pure "Finish Current Batch First" state machine that determines exact actions for
     * Channel A (countdown), Channel B (due alert / silent update), and AlarmManager scheduling.
     */
    internal fun computeSyncPlan(
        nowMillis: Long,
        totalWordCount: Int,
        dueCount: Int,
        earliestNextReviewAt: Long?,
        upcomingReviewTimestamps: List<Long> = listOfNotNull(earliestNextReviewAt),
        upcomingBatchCount: Int = upcomingReviewTimestamps.size,
        settings: ReminderSettings,
        lastAlertTimestamp: Long,
        snoozeUntilMillis: Long,
        isDueAlertActive: Boolean,
        isReviewingInForeground: Boolean,
        isAlarmTrigger: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): NotificationSyncPlan {
        // Case A-Snoozed: Due words exist, but user explicitly snoozed ("Nhắc sau 30p")
        if (dueCount > 0 && snoozeUntilMillis > nowMillis) {
            val normalizedSnoozeAt = normalizeToSecondBoundary(snoozeUntilMillis)
            val alertAlarmAt = if (settings.notificationsEnabled) {
                if (settings.quietHoursEnabled) {
                    normalizeToSecondBoundary(
                        deferOutsideQuietHours(
                            timestampMillis = normalizedSnoozeAt,
                            quietStart = settings.quietHoursStart,
                            quietEnd = settings.quietHoursEnd,
                            timeZone = timeZone
                        )
                    )
                } else {
                    normalizedSnoozeAt
                }
            } else {
                null
            }
            val countdownAction = if (settings.liveCountdownEnabled) {
                CountdownNotificationAction.ShowSnoozeCountdown(
                    snoozeUntilMillis = normalizedSnoozeAt,
                    dueCount = dueCount
                )
            } else {
                CountdownNotificationAction.Cancel
            }
            val countdownAlarmAt = if (settings.liveCountdownEnabled) normalizedSnoozeAt else null
            return NotificationSyncPlan(
                alertAction = AlertNotificationAction.CANCEL,
                countdownAction = countdownAction,
                nextAlertAlarmTargetMillis = alertAlarmAt,
                nextCountdownAlarmTargetMillis = countdownAlarmAt,
                shouldClearSnooze = false,
                shouldResetAlertCooldown = false
            )
        }

        // Case A: Unfinished review batch exists (dueCount > 0)
        // Strict rule: cancel any countdown notification and NEVER schedule another chime alarm
        // for future words until the user finishes the current batch.
        if (dueCount > 0) {
            val shouldClearExpiredSnooze = snoozeUntilMillis > 0L
            val inQuietHours = settings.quietHoursEnabled && isWithinQuietHours(
                timestampMillis = nowMillis,
                quietStart = settings.quietHoursStart,
                quietEnd = settings.quietHoursEnd,
                timeZone = timeZone
            )
            val cooldownPassed = hasAlertCooldownPassed(
                nowMillis = nowMillis,
                lastAlertTimestamp = lastAlertTimestamp
            )

            val alertAction = when {
                isReviewingInForeground -> AlertNotificationAction.CANCEL
                !settings.notificationsEnabled -> AlertNotificationAction.CANCEL
                inQuietHours -> {
                    if (isDueAlertActive) AlertNotificationAction.UPDATE_SILENT
                    else AlertNotificationAction.NONE
                }
                isDueAlertActive -> AlertNotificationAction.UPDATE_SILENT
                isAlarmTrigger && cooldownPassed -> AlertNotificationAction.POST_LOUD
                else -> AlertNotificationAction.NONE
            }

            // Only schedule a single wakeup at Quiet Hours end if due words arrived during sleep
            // and no due alert is active yet; never schedule alarms for future words while dueCount > 0.
            val nextAlertAlarmAt = if (settings.notificationsEnabled &&
                inQuietHours &&
                !isDueAlertActive
            ) {
                normalizeToSecondBoundary(
                    deferOutsideQuietHours(
                        timestampMillis = nowMillis,
                        quietStart = settings.quietHoursStart,
                        quietEnd = settings.quietHoursEnd,
                        timeZone = timeZone
                    )
                )
            } else {
                null
            }

            return NotificationSyncPlan(
                alertAction = alertAction,
                countdownAction = CountdownNotificationAction.Cancel,
                nextAlertAlarmTargetMillis = nextAlertAlarmAt,
                nextCountdownAlarmTargetMillis = null,
                shouldClearSnooze = shouldClearExpiredSnooze,
                shouldResetAlertCooldown = false
            )
        }

        // Case B: All due words finished (dueCount == 0) and an upcoming review exists
        val batchedTargetMillis = computeSmartBatchedUpcomingTarget(
            nowMillis = nowMillis,
            earliestNextReviewAt = earliestNextReviewAt,
            upcomingReviewTimestamps = upcomingReviewTimestamps
        )
        if (batchedTargetMillis != null) {
            val countdownAction = if (settings.liveCountdownEnabled) {
                CountdownNotificationAction.ShowUpcomingCountdown(
                    targetMillis = batchedTargetMillis,
                    batchCount = upcomingBatchCount.coerceAtLeast(1)
                )
            } else {
                CountdownNotificationAction.Cancel
            }
            val alertAlarmAt = if (settings.notificationsEnabled) {
                if (settings.quietHoursEnabled) {
                    normalizeToSecondBoundary(
                        deferOutsideQuietHours(
                            timestampMillis = batchedTargetMillis,
                            quietStart = settings.quietHoursStart,
                            quietEnd = settings.quietHoursEnd,
                            timeZone = timeZone
                        )
                    )
                } else {
                    batchedTargetMillis
                }
            } else {
                null
            }
            val countdownAlarmAt = if (settings.liveCountdownEnabled) batchedTargetMillis else null

            return NotificationSyncPlan(
                alertAction = AlertNotificationAction.CANCEL,
                countdownAction = countdownAction,
                nextAlertAlarmTargetMillis = alertAlarmAt,
                nextCountdownAlarmTargetMillis = countdownAlarmAt,
                shouldClearSnooze = snoozeUntilMillis > 0L,
                shouldResetAlertCooldown = lastAlertTimestamp > 0L
            )
        }

        // Case C: dueCount == 0 and no upcoming reviews scheduled
        val emptyCountdownAction = if (settings.liveCountdownEnabled && totalWordCount <= 0) {
            CountdownNotificationAction.ShowEmptyState
        } else {
            CountdownNotificationAction.Cancel
        }
        return NotificationSyncPlan(
            alertAction = AlertNotificationAction.CANCEL,
            countdownAction = emptyCountdownAction,
            nextAlertAlarmTargetMillis = null,
            nextCountdownAlarmTargetMillis = null,
            shouldClearSnooze = snoozeUntilMillis > 0L,
            shouldResetAlertCooldown = lastAlertTimestamp > 0L
        )
    }

    /**
     * Pure decision helper for [ReminderAlarmReceiver]'s zero-latency fast path before Room sync.
     */
    internal fun evaluateFastPathAlarmDecision(
        nowMillis: Long,
        isCountdownOnlyAlarm: Boolean,
        settings: ReminderSettings,
        lastAlertTimestamp: Long,
        snoozeUntilMillis: Long,
        isDueAlertActive: Boolean,
        isReviewingInForeground: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): FastPathAlarmDecision {
        // Active foreground study session ALWAYS suppresses due alerts and the "keng" chime
        if (isReviewingInForeground) {
            return FastPathAlarmDecision(
                alertAction = AlertNotificationAction.CANCEL,
                shouldCancelCountdown = true,
                shouldClearSnooze = snoozeUntilMillis in 1L..nowMillis + COINCIDENT_ALARM_TOLERANCE_MS,
                shouldRunAlarmTriggerSync = false
            )
        }

        // Respect active snooze if alarm arrived before snoozeUntil
        if (snoozeUntilMillis > nowMillis + COINCIDENT_ALARM_TOLERANCE_MS) {
            return FastPathAlarmDecision(
                alertAction = AlertNotificationAction.NONE,
                shouldCancelCountdown = false,
                shouldClearSnooze = false,
                shouldRunAlarmTriggerSync = false
            )
        }

        val snoozeJustExpired = snoozeUntilMillis > 0L
        val inQuietHours = settings.quietHoursEnabled && isWithinQuietHours(
            timestampMillis = nowMillis,
            quietStart = settings.quietHoursStart,
            quietEnd = settings.quietHoursEnd,
            timeZone = timeZone
        )
        val cooldownPassed = hasAlertCooldownPassed(
            nowMillis = nowMillis,
            lastAlertTimestamp = lastAlertTimestamp
        )

        val alertAction = when {
            isCountdownOnlyAlarm || !settings.notificationsEnabled || inQuietHours ->
                AlertNotificationAction.NONE
            isDueAlertActive -> AlertNotificationAction.UPDATE_SILENT
            cooldownPassed -> AlertNotificationAction.POST_LOUD
            else -> AlertNotificationAction.NONE
        }

        return FastPathAlarmDecision(
            alertAction = alertAction,
            shouldCancelCountdown = true,
            shouldClearSnooze = snoozeJustExpired,
            shouldRunAlarmTriggerSync = !isCountdownOnlyAlarm
        )
    }

    /**
     * Central dynamic SRS coordinator implementing the strict "Finish Current Batch First"
     * state machine across Channel A (live/snooze countdown), Channel B (due alert / silent update),
     * AlarmManager exact wakeup scheduling, and 1-hour WorkManager safety net.
     *
     * Serialized via [syncRunner] so concurrent callers (BroadcastReceivers, WorkManager, UI,
     * Repository) never interleave notification or alarm mutations.
     */
    suspend fun syncNotificationsAndAlarm(
        context: Context,
        isAlarmTrigger: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        syncRunner.runExclusive {
            syncNotificationsAndAlarmLocked(
                context = context,
                isAlarmTrigger = isAlarmTrigger,
                nowMillis = nowMillis
            )
        }
    }

    private suspend fun syncNotificationsAndAlarmLocked(
        context: Context,
        isAlarmTrigger: Boolean,
        nowMillis: Long
    ) {
        val appContext = context.applicationContext
        ReviewNotificationHelper.createNotificationChannels(appContext)

        val prefs = ReminderPreferences(appContext)
        val settings = prefs.getSettings()
        val wordDao = AppDatabase.getInstance(appContext).wordDao()

        val totalWordCount = wordDao.getTotalWordCount()
        val dueWords = wordDao.getDueWordsOnce(nowMillis)
        val dueCount = dueWords.size
        val rawEarliestNextReviewAt = wordDao.getEarliestUpcomingReviewAt(nowMillis)
        val upcomingBatchWords = if (rawEarliestNextReviewAt != null) {
            wordDao.getUpcomingBatchWordsOnce(
                targetTime = rawEarliestNextReviewAt,
                windowMillis = UPCOMING_BATCH_WINDOW_MILLIS
            )
        } else {
            emptyList()
        }
        val upcomingTimestamps = upcomingBatchWords.map { it.srsProgress.nextReviewAt }

        val plan = computeSyncPlan(
            nowMillis = nowMillis,
            totalWordCount = totalWordCount,
            dueCount = dueCount,
            earliestNextReviewAt = rawEarliestNextReviewAt,
            upcomingReviewTimestamps = upcomingTimestamps,
            upcomingBatchCount = upcomingBatchWords.size,
            settings = settings,
            lastAlertTimestamp = prefs.getLastAlertTimestamp(),
            snoozeUntilMillis = prefs.getSnoozeUntilMillis(),
            isDueAlertActive = ReviewNotificationHelper.isDueAlertNotificationActive(appContext),
            isReviewingInForeground = StudySessionState.isReviewingInForeground,
            isAlarmTrigger = isAlarmTrigger
        )

        if (plan.shouldClearSnooze) {
            prefs.clearSnoozeUntil()
        }
        if (plan.shouldResetAlertCooldown) {
            prefs.clearLastAlertTimestamp()
        }

        // Step 1: Apply Channel B (Due Alert) action
        when (plan.alertAction) {
            AlertNotificationAction.CANCEL -> {
                ReviewNotificationHelper.cancelReviewNotification(appContext)
            }
            AlertNotificationAction.POST_LOUD -> {
                ReviewNotificationHelper.showDueWordNotification(
                    context = appContext,
                    forceDemoIfEmpty = false,
                    silentUpdate = false,
                    nowMillis = nowMillis
                )
            }
            AlertNotificationAction.UPDATE_SILENT -> {
                ReviewNotificationHelper.showDueWordNotification(
                    context = appContext,
                    forceDemoIfEmpty = false,
                    silentUpdate = true,
                    nowMillis = nowMillis
                )
            }
            AlertNotificationAction.NONE -> Unit
        }

        // Step 2: Apply Channel A (Live / Snooze Countdown) action
        when (val countdown = plan.countdownAction) {
            CountdownNotificationAction.Cancel -> {
                ReviewNotificationHelper.cancelLiveCountdownNotification(appContext)
            }
            CountdownNotificationAction.ShowEmptyState -> {
                ReviewNotificationHelper.updateLiveCountdownNotification(
                    context = appContext,
                    totalWordCount = 0,
                    dueCount = 0,
                    priorityDueWord = null,
                    earliestNextReviewAt = null,
                    upcomingBatchCount = 0,
                    nowMillis = nowMillis
                )
            }
            is CountdownNotificationAction.ShowUpcomingCountdown -> {
                ReviewNotificationHelper.updateLiveCountdownNotification(
                    context = appContext,
                    totalWordCount = totalWordCount,
                    dueCount = 0,
                    priorityDueWord = null,
                    earliestNextReviewAt = countdown.targetMillis,
                    upcomingBatchCount = countdown.batchCount,
                    nowMillis = nowMillis
                )
            }
            is CountdownNotificationAction.ShowSnoozeCountdown -> {
                ReviewNotificationHelper.showSnoozeCountdownNotification(
                    context = appContext,
                    snoozeUntilMillis = countdown.snoozeUntilMillis,
                    dueCount = countdown.dueCount
                )
            }
        }

        // Step 3: Schedule or cancel exact alarms strictly according to plan
        val normalizedEarliest = rawEarliestNextReviewAt?.let { normalizeToSecondBoundary(it) }
        val alertPayload = plan.nextAlertAlarmTargetMillis?.let { target ->
            buildPayloadForTarget(
                targetMillis = target,
                dueWords = dueWords,
                upcomingBatchWords = upcomingBatchWords,
                normalizedEarliestNextReviewAt = normalizedEarliest
            )
        }
        val countdownPayload = plan.nextCountdownAlarmTargetMillis?.let { target ->
            buildPayloadForTarget(
                targetMillis = target,
                dueWords = dueWords,
                upcomingBatchWords = upcomingBatchWords,
                normalizedEarliestNextReviewAt = normalizedEarliest
            )
        }

        scheduleOrCancelExactAlarms(
            context = appContext,
            prefs = prefs,
            alertPayload = alertPayload,
            countdownPayload = countdownPayload
        )

        // Step 4: Maintain periodic WorkManager safety net (every 1 hour)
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
            dueWords.isNotEmpty() && includesUpcomingBatch -> dueWords + upcomingBatchWords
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
            "🔥 Có $projectedCount từ đến Thời điểm vàng!" to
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
     * Decoupled silent countdown-refresh target timestamp:
     * - While `dueCount > 0` and snoozed: aligned to `snoozeUntilMillis`.
     * - While `dueCount > 0` and NOT snoozed: `null` (countdown canceled until batch is finished).
     * - When `dueCount == 0`: aligned to smart-batched `earliestNextReviewAt`.
     */
    internal fun computeNextCountdownAlarmTimestamp(
        nowMillis: Long = 0L,
        dueCount: Int,
        earliestNextReviewAt: Long?,
        settings: ReminderSettings,
        snoozeUntilMillis: Long = 0L,
        upcomingReviewTimestamps: List<Long> = listOfNotNull(earliestNextReviewAt)
    ): Long? {
        return computeSyncPlan(
            nowMillis = nowMillis,
            totalWordCount = 1,
            dueCount = dueCount,
            earliestNextReviewAt = earliestNextReviewAt,
            upcomingReviewTimestamps = upcomingReviewTimestamps,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = snoozeUntilMillis,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false
        ).nextCountdownAlarmTargetMillis
    }

    /**
     * Loud Channel B alert target timestamp (delegates to [computeSyncPlan]):
     * - When `dueCount > 0` and snoozed: single alarm at `snoozeUntilMillis`.
     * - When `dueCount > 0` and NOT snoozed: `null` outside Quiet Hours (NEVER schedules future
     *   chime alarms while an unfinished review batch exists); Quiet Hours end if due during sleep.
     * - When `dueCount == 0`: single alarm at smart-batched `earliestNextReviewAt` (deferred past
     *   Quiet Hours only when `settings.quietHoursEnabled` is `true`).
     */
    internal fun computeNextAlertAlarmTimestamp(
        nowMillis: Long,
        dueCount: Int,
        earliestNextReviewAt: Long?,
        lastNotifiedAt: Long,
        settings: ReminderSettings,
        snoozeUntilMillis: Long = 0L,
        upcomingReviewTimestamps: List<Long> = listOfNotNull(earliestNextReviewAt),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        return computeSyncPlan(
            nowMillis = nowMillis,
            totalWordCount = 1,
            dueCount = dueCount,
            earliestNextReviewAt = earliestNextReviewAt,
            upcomingReviewTimestamps = upcomingReviewTimestamps,
            settings = settings,
            lastAlertTimestamp = lastNotifiedAt,
            snoozeUntilMillis = snoozeUntilMillis,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            timeZone = timeZone
        ).nextAlertAlarmTargetMillis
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
        snoozeUntilMillis: Long = 0L,
        upcomingReviewTimestamps: List<Long> = listOfNotNull(earliestNextReviewAt),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val plan = computeSyncPlan(
            nowMillis = nowMillis,
            totalWordCount = 1,
            dueCount = dueCount,
            earliestNextReviewAt = earliestNextReviewAt,
            upcomingReviewTimestamps = upcomingReviewTimestamps,
            settings = settings,
            lastAlertTimestamp = lastNotifiedAt,
            snoozeUntilMillis = snoozeUntilMillis,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            timeZone = timeZone
        )
        return listOfNotNull(
            plan.nextAlertAlarmTargetMillis,
            plan.nextCountdownAlarmTargetMillis
        ).minOrNull()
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
