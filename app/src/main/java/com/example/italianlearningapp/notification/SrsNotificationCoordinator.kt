package com.example.italianlearningapp.notification

import android.content.Context
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.SrsScheduler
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

data class NotificationSyncPlan(
    val alertAction: AlertNotificationAction,
    val countdownAction: CountdownNotificationAction,
    val nextAlertAlarmTargetMillis: Long?,
    val nextCountdownAlarmTargetMillis: Long?,
    val shouldClearSnooze: Boolean,
    val shouldResetAlertCooldown: Boolean,
    val isRescueBatch: Boolean = false
)

data class FastPathAlarmDecision(
    val alertAction: AlertNotificationAction,
    val shouldCancelCountdown: Boolean,
    val shouldClearSnooze: Boolean,
    val shouldRunAlarmTriggerSync: Boolean
)

/**
 * Mutex-serialized coordinator implementing the strict "Finish Current Batch First" SRS
 * notification state machine. Delegates notification rendering to [ReviewNotificationRenderer]
 * and exact alarm / WorkManager scheduling to [ReviewAlarmScheduler].
 */
object SrsNotificationCoordinator {

    // Intent extras pre-packaged when scheduling alarms for zero-latency firing in BroadcastReceiver
    const val EXTRA_TARGET_MILLIS = "extra_target_millis"
    const val EXTRA_DUE_COUNT = "extra_due_count"
    const val EXTRA_WORD_TITLE = "extra_word_title"
    const val EXTRA_WORD_BODY = "extra_word_body"
    const val EXTRA_WORD_ID = "extra_word_id"
    const val EXTRA_IS_TEST = "extra_is_test"
    const val EXTRA_IS_RESCUE_BATCH = "extra_is_rescue_batch"

    // Cooldown, snooze, and adaptive coalescing windows (NO fixed daily notification cap)
    const val ALERT_DEBOUNCE_MILLIS = 20L * 1000L
    const val STRUGGLING_ALERT_COOLDOWN_MILLIS = 5L * 60L * 1000L
    const val ALERT_COOLDOWN_MILLIS = 15L * 60L * 1000L
    const val SNOOZE_DURATION_MILLIS = 30L * 60L * 1000L
    const val SMART_BATCH_MIN_INTERVAL_MILLIS = 30L * 60L * 1000L
    const val SMART_BATCH_WINDOW_MILLIS = 18L * 60L * 1000L
    const val FRAGILE_STABILITY_THRESHOLD_DAYS = 3.0
    const val MATURE_FOLD_WINDOW_MILLIS = 2L * 60L * 60L * 1000L
    const val RETRIEVABILITY_DROP_THRESHOLD = 0.025
    const val UPCOMING_BATCH_WINDOW_MILLIS = 18L * 60L * 1000L

    // Re-exported scheduler timing constants for compatibility with existing callers & tests
    const val ALARM_LEAD_COMPENSATION_MS = ReviewAlarmScheduler.ALARM_LEAD_COMPENSATION_MS
    const val MIN_ALARM_DELAY_MS = ReviewAlarmScheduler.MIN_ALARM_DELAY_MS
    internal const val COINCIDENT_ALARM_TOLERANCE_MS = ReviewAlarmScheduler.COINCIDENT_ALARM_TOLERANCE_MS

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
        return ReviewAlarmScheduler.canScheduleExactAlarms(context)
    }

    internal fun normalizeToSecondBoundary(rawTargetMillis: Long): Long {
        return ReviewAlarmScheduler.normalizeToSecondBoundary(rawTargetMillis)
    }

    internal fun computeTestCountdownTargetMillis(nowMillis: Long): Long {
        return ReviewAlarmScheduler.computeTestCountdownTargetMillis(nowMillis)
    }

    internal fun computeCompensatedTriggerMillis(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return ReviewAlarmScheduler.computeCompensatedTriggerMillis(targetMillis, nowMillis)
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
        ReviewNotificationRenderer.ensureChannels(appContext)
        if (!ReviewNotificationRenderer.hasNotificationPermission(appContext)) {
            return null
        }

        val targetMillis = ReviewAlarmScheduler.computeTestCountdownTargetMillis(nowMillis)
        ReviewNotificationRenderer.showTestCountdown(
            context = appContext,
            targetMillis = targetMillis
        )
        val payload = ReviewNotificationRenderer.buildTestPayload(targetMillis)
        ReviewAlarmScheduler.scheduleTestCountdownAlarm(
            context = appContext,
            payload = payload,
            nowMillis = nowMillis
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
     * Checks whether an unanswered active alert warrants a follow-up audible alert:
     * - Returns `true` when a **new** rescue cohort or fragile card (`fsrsStability < 3.0`)
     *   newly crosses due (its ID is absent from [lastAlertedCardIds]), OR
     * - When the worst pending card's live FSRS-6 retrievability drops by at least
     *   [RETRIEVABILITY_DROP_THRESHOLD] (2.5 percentage points) below [lastAlertMinRetrievability].
     *
     * Never uses a fixed timer or hardcoded daily notification cap.
     */
    internal fun shouldRepeatUnansweredAlert(
        urgentDueCardIds: Set<Long>,
        currentMinRetrievability: Double?,
        lastAlertedCardIds: Set<Long>,
        lastAlertMinRetrievability: Double?
    ): Boolean {
        if (urgentDueCardIds.any { it !in lastAlertedCardIds }) {
            return true
        }
        if (currentMinRetrievability != null && lastAlertMinRetrievability != null) {
            return (lastAlertMinRetrievability - currentMinRetrievability) >= RETRIEVABILITY_DROP_THRESHOLD
        }
        return false
    }

    /**
     * Dynamic adaptive coalescing for upcoming review alerts:
     * - Fragile due cards (`fsrsStability < 3.0` days): cluster within a 15–20 minute window
     *   ([SMART_BATCH_WINDOW_MILLIS] = 18 min).
     * - Mature due cards (`fsrsStability >= 3.0` days): if a rescue cohort or fragile card is
     *   already scheduled within ~2 hours ([MATURE_FOLD_WINDOW_MILLIS]), fold the mature cards
     *   into that upcoming alert instead of buzzing separately.
     */
    internal fun computeDynamicCoalescedTarget(
        nowMillis: Long,
        upcomingWords: List<WordWithDetails>,
        earliestUpcomingRescueAt: Long? = null
    ): Long? {
        if (upcomingWords.isEmpty()) {
            return earliestUpcomingRescueAt?.let { normalizeToSecondBoundary(it) }
        }
        val fragileWords = upcomingWords.filter {
            it.srsProgress.fsrsStability < FRAGILE_STABILITY_THRESHOLD_DAYS
        }
        val matureWords = upcomingWords.filter {
            it.srsProgress.fsrsStability >= FRAGILE_STABILITY_THRESHOLD_DAYS
        }

        val earliestFragileAt = fragileWords.minOfOrNull { it.srsProgress.nextReviewAt }
        val earliestMatureAt = matureWords.minOfOrNull { it.srsProgress.nextReviewAt }

        val anchorUrgentAt = listOfNotNull(earliestUpcomingRescueAt, earliestFragileAt).minOrNull()

        // If mature cards are due first, fold them into an upcoming rescue/fragile alert within ~2h
        if (earliestMatureAt != null &&
            anchorUrgentAt != null &&
            anchorUrgentAt >= earliestMatureAt &&
            (anchorUrgentAt - earliestMatureAt) <= MATURE_FOLD_WINDOW_MILLIS
        ) {
            val fragileCluster = if (earliestFragileAt != null && earliestFragileAt == anchorUrgentAt) {
                computeSmartBatchedUpcomingTarget(
                    nowMillis = nowMillis,
                    earliestNextReviewAt = earliestFragileAt,
                    upcomingReviewTimestamps = fragileWords.map { it.srsProgress.nextReviewAt }
                ) ?: anchorUrgentAt
            } else {
                anchorUrgentAt
            }
            return normalizeToSecondBoundary(fragileCluster)
        }

        val earliest = upcomingWords.minOfOrNull { it.srsProgress.nextReviewAt } ?: return null
        return computeSmartBatchedUpcomingTarget(
            nowMillis = nowMillis,
            earliestNextReviewAt = earliest,
            upcomingReviewTimestamps = upcomingWords.map { it.srsProgress.nextReviewAt }
        )
    }

    /**
     * Smart batching for Case B (`dueCount == 0`):
     * If the earliest upcoming review is more than 30 minutes away and additional words become due
     * within the coalescing window ([SMART_BATCH_WINDOW_MILLIS]) after it, batch them together at
     * the latest timestamp in that window so the user gets one combined review notification.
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
        remainingDailyQuota: Int = Int.MAX_VALUE,
        dueRescueCount: Int = 0,
        upcomingRescueCount: Int = 0,
        earliestRescueAt: Long? = null,
        urgentDueCardIds: Set<Long> = emptySet(),
        currentMinRetrievability: Double? = null,
        lastAlertedCardIds: Set<Long> = emptySet(),
        lastAlertMinRetrievability: Double? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): NotificationSyncPlan {
        val isDailyLimitExhausted = !settings.isDailyLimitUnlimited && remainingDailyQuota <= 0
        val allowUnansweredFollowUp = isDueAlertActive && shouldRepeatUnansweredAlert(
            urgentDueCardIds = urgentDueCardIds,
            currentMinRetrievability = currentMinRetrievability,
            lastAlertedCardIds = lastAlertedCardIds,
            lastAlertMinRetrievability = lastAlertMinRetrievability
        )

        // Case R1: Forgotten / Rescue Batch words are already due — checked BEFORE daily quota
        // exhaustion so forgotten words are never locked behind tomorrow's rollover, while still
        // respecting Foreground Study suppression, Snooze, and Quiet Hours.
        if (dueRescueCount > 0) {
            if (snoozeUntilMillis > nowMillis) {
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
                        dueCount = dueRescueCount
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
                    shouldResetAlertCooldown = false,
                    isRescueBatch = true
                )
            }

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
                isDueAlertActive && allowUnansweredFollowUp -> AlertNotificationAction.POST_LOUD
                isDueAlertActive -> AlertNotificationAction.UPDATE_SILENT
                isAlarmTrigger && cooldownPassed -> AlertNotificationAction.POST_LOUD
                else -> AlertNotificationAction.NONE
            }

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
                shouldResetAlertCooldown = false,
                isRescueBatch = true
            )
        }

        // Case R2: Forgotten / Rescue Batch words are waiting on their 15-minute cooldown and no
        // regular due words are currently eligible (either regular dueCount == 0 OR daily quota
        // is already exhausted). Schedule ONE unified batch alarm (obeying Quiet Hours).
        if (upcomingRescueCount > 0 &&
            earliestRescueAt != null &&
            (isDailyLimitExhausted || dueCount == 0)
        ) {
            val normalizedRescueAt = normalizeToSecondBoundary(earliestRescueAt)
            val countdownAction = if (settings.liveCountdownEnabled) {
                CountdownNotificationAction.ShowUpcomingCountdown(
                    targetMillis = normalizedRescueAt,
                    batchCount = upcomingRescueCount,
                    isRescueBatch = true
                )
            } else {
                CountdownNotificationAction.Cancel
            }
            val alertAlarmAt = if (settings.notificationsEnabled) {
                if (settings.quietHoursEnabled) {
                    normalizeToSecondBoundary(
                        deferOutsideQuietHours(
                            timestampMillis = normalizedRescueAt,
                            quietStart = settings.quietHoursStart,
                            quietEnd = settings.quietHoursEnd,
                            timeZone = timeZone
                        )
                    )
                } else {
                    normalizedRescueAt
                }
            } else {
                null
            }
            val countdownAlarmAt = if (settings.liveCountdownEnabled) normalizedRescueAt else null

            return NotificationSyncPlan(
                alertAction = AlertNotificationAction.CANCEL,
                countdownAction = countdownAction,
                nextAlertAlarmTargetMillis = alertAlarmAt,
                nextCountdownAlarmTargetMillis = countdownAlarmAt,
                shouldClearSnooze = snoozeUntilMillis > 0L,
                shouldResetAlertCooldown = lastAlertTimestamp > 0L,
                isRescueBatch = true
            )
        }

        // Case 0: Daily review goal reached — suppress Channel B due alerts & "keng" chimes even
        // when Room still has overdue words; schedule next wakeup for next eligible daily reset.
        if (isDailyLimitExhausted) {
            val nextEligibleResetAt = normalizeToSecondBoundary(
                ReminderPreferences.nextEligibleDailyResetMillis(
                    nowMillis = nowMillis,
                    settings = settings,
                    timeZone = timeZone
                )
            )
            if (dueCount > 0) {
                val tomorrowBatchCount = minOf(
                    dueCount,
                    settings.dailyReviewLimit.coerceAtLeast(1)
                )
                val countdownAction = if (settings.liveCountdownEnabled) {
                    CountdownNotificationAction.ShowUpcomingCountdown(
                        targetMillis = nextEligibleResetAt,
                        batchCount = tomorrowBatchCount
                    )
                } else {
                    CountdownNotificationAction.Cancel
                }
                val alertAlarmAt = if (settings.notificationsEnabled) nextEligibleResetAt else null
                val countdownAlarmAt = if (settings.liveCountdownEnabled) nextEligibleResetAt else null
                return NotificationSyncPlan(
                    alertAction = AlertNotificationAction.CANCEL,
                    countdownAction = countdownAction,
                    nextAlertAlarmTargetMillis = alertAlarmAt,
                    nextCountdownAlarmTargetMillis = countdownAlarmAt,
                    shouldClearSnooze = snoozeUntilMillis > 0L,
                    shouldResetAlertCooldown = lastAlertTimestamp > 0L
                )
            }

            val batchedUpcoming = computeSmartBatchedUpcomingTarget(
                nowMillis = nowMillis,
                earliestNextReviewAt = earliestNextReviewAt,
                upcomingReviewTimestamps = upcomingReviewTimestamps
            )
            if (batchedUpcoming != null) {
                val eligibleTarget = maxOf(batchedUpcoming, nextEligibleResetAt)
                val alertAlarmAt = if (settings.notificationsEnabled) {
                    if (settings.quietHoursEnabled) {
                        normalizeToSecondBoundary(
                            deferOutsideQuietHours(
                                timestampMillis = eligibleTarget,
                                quietStart = settings.quietHoursStart,
                                quietEnd = settings.quietHoursEnd,
                                timeZone = timeZone
                            )
                        )
                    } else {
                        eligibleTarget
                    }
                } else {
                    null
                }
                val countdownAction = if (settings.liveCountdownEnabled) {
                    CountdownNotificationAction.ShowUpcomingCountdown(
                        targetMillis = eligibleTarget,
                        batchCount = minOf(
                            upcomingBatchCount.coerceAtLeast(1),
                            settings.dailyReviewLimit.coerceAtLeast(1)
                        )
                    )
                } else {
                    CountdownNotificationAction.Cancel
                }
                val countdownAlarmAt = if (settings.liveCountdownEnabled) eligibleTarget else null
                return NotificationSyncPlan(
                    alertAction = AlertNotificationAction.CANCEL,
                    countdownAction = countdownAction,
                    nextAlertAlarmTargetMillis = alertAlarmAt,
                    nextCountdownAlarmTargetMillis = countdownAlarmAt,
                    shouldClearSnooze = snoozeUntilMillis > 0L,
                    shouldResetAlertCooldown = lastAlertTimestamp > 0L
                )
            }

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

        val cappedDueCount = minOf(dueCount, remainingDailyQuota)

        // Case A-Snoozed: Due words exist, but user explicitly snoozed ("Nhắc sau 30p")
        if (cappedDueCount > 0 && snoozeUntilMillis > nowMillis) {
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
                    dueCount = cappedDueCount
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

        // Case A: Unfinished review batch exists (cappedDueCount > 0)
        // Strict rule: cancel any countdown notification and NEVER schedule another chime alarm
        // for future words until the user finishes the current batch.
        if (cappedDueCount > 0) {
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
                isDueAlertActive && allowUnansweredFollowUp -> AlertNotificationAction.POST_LOUD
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
                    batchCount = minOf(upcomingBatchCount.coerceAtLeast(1), remainingDailyQuota)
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
        remainingDailyQuota: Int = Int.MAX_VALUE,
        isRescueBatch: Boolean = false,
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

        // Daily review goal reached suppresses regular due alerts & chimes (Rescue Batch is exempt)
        if (!isRescueBatch && !settings.isDailyLimitUnlimited && remainingDailyQuota <= 0) {
            return FastPathAlarmDecision(
                alertAction = AlertNotificationAction.CANCEL,
                shouldCancelCountdown = true,
                shouldClearSnooze = snoozeUntilMillis > 0L,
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
        ReviewNotificationRenderer.ensureChannels(appContext)

        val prefs = ReminderPreferences(appContext)
        val settings = prefs.refreshDailyQuota(nowMillis)
        val remainingDailyQuota = settings.remainingDailyQuota()
        val wordDao = AppDatabase.getInstance(appContext).wordDao()

        val allWords = wordDao.getAllWordsOnce()
        val totalWordCount = allWords.size
        val lanes = DailyReviewQueueSelector.selectReviewLanes(
            allWords = allWords,
            remainingQuota = remainingDailyQuota,
            nowMillis = nowMillis,
            remainingNewWordQuota = settings.remainingNewWordQuota()
        )
        // Due/upcoming alert scheduling tracks REVIEW & RESCUE words ONLY — unseen NEW words
        // never spam push alerts and remainingNewWordQuota == 0 never suppresses due reviews.
        val regularDueWords = allWords.filter {
            !DailyReviewQueueSelector.isRescueWord(it.srsProgress) &&
                !DailyReviewQueueSelector.isNewWord(it.srsProgress) &&
                it.srsProgress.nextReviewAt <= nowMillis
        }
        val regularUpcomingWords = allWords.filter {
            !DailyReviewQueueSelector.isRescueWord(it.srsProgress) &&
                !DailyReviewQueueSelector.isNewWord(it.srsProgress) &&
                it.srsProgress.nextReviewAt > nowMillis
        }
        val rawEarliestNextReviewAt = computeDynamicCoalescedTarget(
            nowMillis = nowMillis,
            upcomingWords = regularUpcomingWords,
            earliestUpcomingRescueAt = lanes.earliestUpcomingRescueAt
        )
        val upcomingBatchWords = if (rawEarliestNextReviewAt != null) {
            val windowEnd = rawEarliestNextReviewAt + UPCOMING_BATCH_WINDOW_MILLIS
            regularUpcomingWords.filter { it.srsProgress.nextReviewAt in 0L..windowEnd }
        } else {
            emptyList()
        }
        val upcomingTimestamps = upcomingBatchWords.map { it.srsProgress.nextReviewAt }

        val pendingDueForMetrics = lanes.dueRescueWords + regularDueWords
        val urgentDueCardIds = buildSet {
            lanes.dueRescueWords.forEach { add(it.word.id) }
            regularDueWords.filter {
                it.srsProgress.fsrsStability < FRAGILE_STABILITY_THRESHOLD_DAYS
            }.forEach { add(it.word.id) }
        }
        val currentMinRetrievability = pendingDueForMetrics
            .filter { it.srsProgress.fsrsStability > 0.0 }
            .minOfOrNull { SrsScheduler.currentRetrievability(it.srsProgress, nowMillis) }
        val lastAlertedCardIds = prefs.getLastAlertedCardIds()
        val lastAlertMinRetrievability = prefs.getLastAlertMinRetrievability()

        val plan = computeSyncPlan(
            nowMillis = nowMillis,
            totalWordCount = totalWordCount,
            dueCount = regularDueWords.size,
            earliestNextReviewAt = rawEarliestNextReviewAt,
            upcomingReviewTimestamps = upcomingTimestamps,
            upcomingBatchCount = upcomingBatchWords.size,
            settings = settings,
            lastAlertTimestamp = prefs.getLastAlertTimestamp(),
            snoozeUntilMillis = prefs.getSnoozeUntilMillis(),
            isDueAlertActive = ReviewNotificationRenderer.isDueAlertActive(appContext),
            isReviewingInForeground = StudySessionState.isReviewingInForeground,
            isAlarmTrigger = isAlarmTrigger,
            remainingDailyQuota = remainingDailyQuota,
            dueRescueCount = lanes.dueRescueWords.size,
            upcomingRescueCount = lanes.upcomingRescueWords.size,
            earliestRescueAt = lanes.earliestUpcomingRescueAt,
            urgentDueCardIds = urgentDueCardIds,
            currentMinRetrievability = currentMinRetrievability,
            lastAlertedCardIds = lastAlertedCardIds,
            lastAlertMinRetrievability = lastAlertMinRetrievability
        )

        if (plan.shouldClearSnooze) {
            prefs.clearSnoozeUntil()
        }
        if (plan.shouldResetAlertCooldown) {
            prefs.clearLastAlertState()
        }
        if (plan.alertAction == AlertNotificationAction.POST_LOUD) {
            prefs.recordAlertFiredState(
                timestampMillis = nowMillis,
                minRetrievability = currentMinRetrievability,
                alertedCardIds = pendingDueForMetrics.map { it.word.id }.toSet()
            )
        }

        // Step 1 & 2: Render Channel B (Due Alert) and Channel A (Countdown)
        ReviewNotificationRenderer.applyPlan(
            context = appContext,
            plan = plan,
            totalWordCount = totalWordCount,
            nowMillis = nowMillis
        )

        // Step 3: Schedule or cancel exact alarms strictly according to plan
        val normalizedEarliest = rawEarliestNextReviewAt?.let { normalizeToSecondBoundary(it) }
        val todayDateKey = ReminderPreferences.localDateKey(nowMillis)
        val alertPayload = plan.nextAlertAlarmTargetMillis?.let { target ->
            if (plan.isRescueBatch) {
                ReviewNotificationRenderer.buildRescuePayloadForTarget(
                    targetMillis = target,
                    rescueWords = lanes.rescueWords,
                    priorityWordSelector = ::selectPriorityDueWord
                )
            } else {
                val targetDateKey = ReminderPreferences.localDateKey(target)
                val payloadCap = when {
                    settings.isDailyLimitUnlimited -> Int.MAX_VALUE
                    targetDateKey != todayDateKey -> settings.dailyReviewLimit.coerceAtLeast(1)
                    else -> remainingDailyQuota.coerceAtLeast(1)
                }
                val prioritizedDue = DailyReviewQueueSelector.selectForToday(
                    dueWords = regularDueWords,
                    remainingQuota = payloadCap,
                    nowMillis = nowMillis
                ).todayDueWords
                ReviewNotificationRenderer.buildPayloadForTarget(
                    targetMillis = target,
                    dueWords = prioritizedDue,
                    upcomingBatchWords = upcomingBatchWords,
                    normalizedEarliestNextReviewAt = normalizedEarliest,
                    dailyCap = payloadCap,
                    priorityWordSelector = ::selectPriorityDueWord
                )
            }
        }
        val countdownPayload = plan.nextCountdownAlarmTargetMillis?.let { target ->
            if (plan.isRescueBatch) {
                ReviewNotificationRenderer.buildRescuePayloadForTarget(
                    targetMillis = target,
                    rescueWords = lanes.rescueWords,
                    priorityWordSelector = ::selectPriorityDueWord
                )
            } else {
                val targetDateKey = ReminderPreferences.localDateKey(target)
                val payloadCap = when {
                    settings.isDailyLimitUnlimited -> Int.MAX_VALUE
                    targetDateKey != todayDateKey -> settings.dailyReviewLimit.coerceAtLeast(1)
                    else -> remainingDailyQuota.coerceAtLeast(1)
                }
                val prioritizedDue = DailyReviewQueueSelector.selectForToday(
                    dueWords = regularDueWords,
                    remainingQuota = payloadCap,
                    nowMillis = nowMillis
                ).todayDueWords
                ReviewNotificationRenderer.buildPayloadForTarget(
                    targetMillis = target,
                    dueWords = prioritizedDue,
                    upcomingBatchWords = upcomingBatchWords,
                    normalizedEarliestNextReviewAt = normalizedEarliest,
                    dailyCap = payloadCap,
                    priorityWordSelector = ::selectPriorityDueWord
                )
            }
        }

        ReviewAlarmScheduler.scheduleOrCancelExactAlarms(
            context = appContext,
            prefs = prefs,
            alertPayload = alertPayload,
            countdownPayload = countdownPayload,
            nowMillis = nowMillis
        )

        // Step 4: Maintain periodic WorkManager safety net (every 1 hour)
        ReviewAlarmScheduler.syncFallbackWorker(
            context = appContext,
            enabled = settings.notificationsEnabled || settings.liveCountdownEnabled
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
}
