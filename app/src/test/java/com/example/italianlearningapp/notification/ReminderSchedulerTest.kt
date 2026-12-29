package com.example.italianlearningapp.notification

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.FsrsState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger

class ReminderSchedulerTest {

    private val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    @Before
    fun setUp() {
        StudySessionState.reset()
    }

    @After
    fun tearDown() {
        StudySessionState.reset()
    }

    private fun timeAt(day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(tz).apply {
            set(2026, Calendar.NOVEMBER, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `default quiet hours are disabled with 23_00 to 07_30 window and keng sound enabled`() {
        val defaults = ReminderSettings()
        assertFalse(defaults.quietHoursEnabled)
        assertEquals("23:00", defaults.quietHoursStart.format())
        assertEquals("07:30", defaults.quietHoursEnd.format())
        assertTrue(defaults.notificationsEnabled)
        assertTrue(defaults.liveCountdownEnabled)
        assertTrue(defaults.kengSoundEnabled)
    }

    // -------------------------------------------------------------------------
    // (a) dueCount > 0 suppresses countdown & avoids double chime
    // -------------------------------------------------------------------------

    @Test
    fun `dueCount greater than 0 cancels countdown and never schedules future chime alarms`() {
        val now = timeAt(26, 10, 0)
        val futureWordAt = timeAt(26, 10, 3)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 10,
            dueCount = 2,
            earliestNextReviewAt = futureWordAt,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            timeZone = tz
        )

        assertEquals(AlertNotificationAction.POST_LOUD, plan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, plan.countdownAction)
        assertNull(plan.nextAlertAlarmTargetMillis)
        assertNull(plan.nextCountdownAlarmTargetMillis)
        assertFalse(plan.shouldResetAlertCooldown)
    }

    @Test
    fun `dueCount greater than 0 updates existing active notification silently without re-chiming`() {
        val now = timeAt(26, 10, 5)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 10,
            dueCount = 3,
            earliestNextReviewAt = timeAt(26, 10, 20),
            settings = settings,
            lastAlertTimestamp = timeAt(26, 10, 0),
            snoozeUntilMillis = 0L,
            isDueAlertActive = true,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            timeZone = tz
        )

        assertEquals(AlertNotificationAction.UPDATE_SILENT, plan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, plan.countdownAction)
        assertNull(plan.nextAlertAlarmTargetMillis)
        assertNull(plan.nextCountdownAlarmTargetMillis)

        // Fast-path receiver decision also forces silent update when alert is already active
        val fastPath = SrsNotificationCoordinator.evaluateFastPathAlarmDecision(
            nowMillis = now,
            isCountdownOnlyAlarm = false,
            settings = settings,
            lastAlertTimestamp = timeAt(26, 9, 0),
            snoozeUntilMillis = 0L,
            isDueAlertActive = true,
            isReviewingInForeground = false,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.UPDATE_SILENT, fastPath.alertAction)
        assertTrue(fastPath.shouldCancelCountdown)
    }

    @Test
    fun `dueCount greater than 0 enforces 15-minute cooldown before chiming again`() {
        val alertTime = timeAt(26, 10, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        // 5 minutes later (alert was dismissed, still within 15-minute cooldown) -> blocked
        val withinCooldownPlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = alertTime + 5L * 60_000L,
            totalWordCount = 10,
            dueCount = 2,
            earliestNextReviewAt = alertTime + 20L * 60_000L,
            settings = settings,
            lastAlertTimestamp = alertTime,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.NONE, withinCooldownPlan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, withinCooldownPlan.countdownAction)
        assertNull(withinCooldownPlan.nextAlertAlarmTargetMillis)

        // Exactly 15 minutes later -> allowed to alert once again
        val afterCooldownPlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = alertTime + SrsNotificationCoordinator.ALERT_COOLDOWN_MILLIS,
            totalWordCount = 10,
            dueCount = 2,
            earliestNextReviewAt = alertTime + 20L * 60_000L,
            settings = settings,
            lastAlertTimestamp = alertTime,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.POST_LOUD, afterCooldownPlan.alertAction)
    }

    // -------------------------------------------------------------------------
    // (b) Active foreground study session suppresses chime
    // -------------------------------------------------------------------------

    @Test
    fun `StudySessionState isReviewingInForeground is true only when resumed and on study screen`() {
        assertFalse(StudySessionState.isReviewingInForeground)

        StudySessionState.onAppResumed()
        assertFalse(StudySessionState.isReviewingInForeground)

        StudySessionState.onStudyScreenEntered()
        assertTrue(StudySessionState.isReviewingInForeground)

        // Backgrounding the app clears foreground review flag
        StudySessionState.onAppPaused()
        assertFalse(StudySessionState.isReviewingInForeground)

        // Returning to app while still on study screen restores it
        StudySessionState.onAppResumed()
        assertTrue(StudySessionState.isReviewingInForeground)

        // Leaving study screen clears it
        StudySessionState.onStudyScreenExited()
        assertFalse(StudySessionState.isReviewingInForeground)
    }

    @Test
    fun `active foreground study session suppresses alert notification and keng chime completely`() {
        val now = timeAt(26, 10, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 10,
            dueCount = 2,
            earliestNextReviewAt = timeAt(26, 10, 5),
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = true,
            isAlarmTrigger = true,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.CANCEL, plan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, plan.countdownAction)
        assertNull(plan.nextAlertAlarmTargetMillis)

        // Fast-path receiver decision also suppresses chime and skips alarm-trigger sync
        val fastPath = SrsNotificationCoordinator.evaluateFastPathAlarmDecision(
            nowMillis = now,
            isCountdownOnlyAlarm = false,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = true,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.CANCEL, fastPath.alertAction)
        assertFalse(fastPath.shouldRunAlarmTriggerSync)

        // Quiet re-sync right after leaving study screen (isAlarmTrigger = false) does not chime
        val leavePlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now + 30_000L,
            totalWordCount = 10,
            dueCount = 1,
            earliestNextReviewAt = timeAt(26, 10, 5),
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.NONE, leavePlan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, leavePlan.countdownAction)
        assertNull(leavePlan.nextAlertAlarmTargetMillis)
    }

    // -------------------------------------------------------------------------
    // (c) Finishing all due words restarts countdown cleanly & smart batching
    // -------------------------------------------------------------------------

    @Test
    fun `finishing all due words cancels alert resets cooldown and restarts countdown cleanly`() {
        val now = timeAt(26, 10, 0)
        val nextWordAt = timeAt(26, 10, 3) // 3-minute short SRS interval
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 10,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            upcomingReviewTimestamps = listOf(nextWordAt),
            upcomingBatchCount = 1,
            settings = settings,
            lastAlertTimestamp = timeAt(26, 9, 59),
            snoozeUntilMillis = 0L,
            isDueAlertActive = true,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            timeZone = tz
        )

        assertEquals(AlertNotificationAction.CANCEL, plan.alertAction)
        assertEquals(
            CountdownNotificationAction.ShowUpcomingCountdown(
                targetMillis = nextWordAt,
                batchCount = 1
            ),
            plan.countdownAction
        )
        assertEquals(nextWordAt, plan.nextAlertAlarmTargetMillis)
        assertEquals(nextWordAt, plan.nextCountdownAlarmTargetMillis)
        assertTrue(plan.shouldResetAlertCooldown)
    }

    @Test
    fun `smart batching combines words within 5 minutes for intervals longer than 30 minutes`() {
        val now = timeAt(26, 10, 0)
        val firstWordAt = timeAt(26, 11, 0)   // 60 min away (> 30 min)
        val secondWordAt = timeAt(26, 11, 4)  // 4 min after first (within 5-min batch window)
        val farWordAt = timeAt(26, 11, 20)    // 20 min after first (outside 5-min window)

        val batchedTarget = SrsNotificationCoordinator.computeSmartBatchedUpcomingTarget(
            nowMillis = now,
            earliestNextReviewAt = firstWordAt,
            upcomingReviewTimestamps = listOf(firstWordAt, secondWordAt, farWordAt)
        )
        assertEquals(secondWordAt, batchedTarget)

        // Short intervals (<= 30 minutes) are NOT delayed by smart batching
        val shortFirst = timeAt(26, 10, 10)
        val shortSecond = timeAt(26, 10, 13)
        val unbatchedShortTarget = SrsNotificationCoordinator.computeSmartBatchedUpcomingTarget(
            nowMillis = now,
            earliestNextReviewAt = shortFirst,
            upcomingReviewTimestamps = listOf(shortFirst, shortSecond)
        )
        assertEquals(shortFirst, unbatchedShortTarget)
    }

    // -------------------------------------------------------------------------
    // (d) Snooze ("Nhắc sau 30p") defers alert by 30 minutes
    // -------------------------------------------------------------------------

    @Test
    fun `snooze defers due alert by 30 minutes shows snooze countdown and schedules single alarm`() {
        val now = timeAt(26, 10, 0)
        val snoozeUntil = SrsNotificationCoordinator.computeSnoozeUntilMillis(now)
        assertEquals(timeAt(26, 10, 30), snoozeUntil)

        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        // While now < snoozeUntil: alert stays canceled, countdown targets snoozeUntil,
        // and only a single exact alarm at snoozeUntil is scheduled (ignoring earlier future words)
        val snoozedPlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now + 5L * 60_000L,
            totalWordCount = 10,
            dueCount = 3,
            earliestNextReviewAt = now + 10L * 60_000L,
            settings = settings,
            lastAlertTimestamp = now,
            snoozeUntilMillis = snoozeUntil,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.CANCEL, snoozedPlan.alertAction)
        assertEquals(
            CountdownNotificationAction.ShowSnoozeCountdown(
                snoozeUntilMillis = snoozeUntil,
                dueCount = 3
            ),
            snoozedPlan.countdownAction
        )
        assertEquals(snoozeUntil, snoozedPlan.nextAlertAlarmTargetMillis)
        assertEquals(snoozeUntil, snoozedPlan.nextCountdownAlarmTargetMillis)
        assertFalse(snoozedPlan.shouldClearSnooze)

        // Fast-path receiver also respects active snooze
        val earlyFastPath = SrsNotificationCoordinator.evaluateFastPathAlarmDecision(
            nowMillis = now + 10L * 60_000L,
            isCountdownOnlyAlarm = false,
            settings = settings,
            lastAlertTimestamp = now,
            snoozeUntilMillis = snoozeUntil,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.NONE, earlyFastPath.alertAction)
        assertFalse(earlyFastPath.shouldRunAlarmTriggerSync)

        // At snoozeUntil (30 minutes later): snooze clears, countdown cancels, and chime fires ONCE
        val expiredSnoozePlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = snoozeUntil,
            totalWordCount = 10,
            dueCount = 3,
            earliestNextReviewAt = timeAt(26, 11, 0),
            settings = settings,
            lastAlertTimestamp = now,
            snoozeUntilMillis = snoozeUntil,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            timeZone = tz
        )
        assertTrue(expiredSnoozePlan.shouldClearSnooze)
        assertEquals(AlertNotificationAction.POST_LOUD, expiredSnoozePlan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, expiredSnoozePlan.countdownAction)
        assertNull(expiredSnoozePlan.nextAlertAlarmTargetMillis)
    }

    @Test
    fun `completing all reviews automatically clears active snooze and resumes upcoming countdown`() {
        val now = timeAt(26, 10, 10)
        val snoozeUntil = timeAt(26, 10, 30)
        val nextWordAt = timeAt(26, 11, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 10,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            upcomingReviewTimestamps = listOf(nextWordAt),
            upcomingBatchCount = 1,
            settings = settings,
            lastAlertTimestamp = timeAt(26, 10, 0),
            snoozeUntilMillis = snoozeUntil,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            timeZone = tz
        )

        assertTrue(plan.shouldClearSnooze)
        assertTrue(plan.shouldResetAlertCooldown)
        assertEquals(AlertNotificationAction.CANCEL, plan.alertAction)
        assertEquals(
            CountdownNotificationAction.ShowUpcomingCountdown(
                targetMillis = nextWordAt,
                batchCount = 1
            ),
            plan.countdownAction
        )
        assertEquals(nextWordAt, plan.nextAlertAlarmTargetMillis)
    }

    // -------------------------------------------------------------------------
    // Quiet Hours & Existing Coordinator Helpers
    // -------------------------------------------------------------------------

    @Test
    fun `late-night alert fires right at 01_00 when quiet hours are disabled by default`() {
        val now = timeAt(26, 22, 0)
        val nextWordAt = timeAt(27, 1, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true
        )

        val alertAlarmAt = SrsNotificationCoordinator.computeNextAlertAlarmTimestamp(
            nowMillis = now,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            lastNotifiedAt = 0L,
            settings = settings,
            timeZone = tz
        )

        assertEquals(nextWordAt, alertAlarmAt)
    }

    @Test
    fun `decoupled alarms schedule silent countdown during quiet hours while deferring loud alert`() {
        val now = timeAt(26, 22, 0)
        val nextWordAt = timeAt(27, 1, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = true
        )

        val countdownAlarmAt = SrsNotificationCoordinator.computeNextCountdownAlarmTimestamp(
            nowMillis = now,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            settings = settings
        )
        val alertAlarmAt = SrsNotificationCoordinator.computeNextAlertAlarmTimestamp(
            nowMillis = now,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            lastNotifiedAt = 0L,
            settings = settings,
            timeZone = tz
        )

        assertEquals(nextWordAt, countdownAlarmAt)
        assertEquals(timeAt(27, 7, 30), alertAlarmAt)
    }

    @Test
    fun `overnight quiet hours detects late night and early morning correctly`() {
        val start = ReminderTime(23, 0)
        val end = ReminderTime(7, 30)

        assertTrue(SrsNotificationCoordinator.isWithinQuietHours(timeAt(26, 23, 0), start, end, tz))
        assertTrue(SrsNotificationCoordinator.isWithinQuietHours(timeAt(26, 23, 45), start, end, tz))
        assertTrue(SrsNotificationCoordinator.isWithinQuietHours(timeAt(27, 2, 15), start, end, tz))
        assertTrue(SrsNotificationCoordinator.isWithinQuietHours(timeAt(27, 7, 29), start, end, tz))

        assertFalse(SrsNotificationCoordinator.isWithinQuietHours(timeAt(27, 7, 30), start, end, tz))
        assertFalse(SrsNotificationCoordinator.isWithinQuietHours(timeAt(27, 14, 0), start, end, tz))
        assertFalse(SrsNotificationCoordinator.isWithinQuietHours(timeAt(27, 22, 59), start, end, tz))
    }

    @Test
    fun `deferOutsideQuietHours moves late-night timestamp to next morning quiet end`() {
        val start = ReminderTime(23, 0)
        val end = ReminderTime(7, 30)
        val lateNight = timeAt(26, 23, 40)

        val deferred = SrsNotificationCoordinator.deferOutsideQuietHours(lateNight, start, end, tz)
        assertEquals(timeAt(27, 7, 30), deferred)
    }

    @Test
    fun `deferOutsideQuietHours moves early-morning timestamp to same morning quiet end`() {
        val start = ReminderTime(23, 0)
        val end = ReminderTime(7, 30)
        val earlyMorning = timeAt(27, 3, 15)

        val deferred = SrsNotificationCoordinator.deferOutsideQuietHours(earlyMorning, start, end, tz)
        assertEquals(timeAt(27, 7, 30), deferred)
    }

    @Test
    fun `computeNextAlarmTimestamp defers quiet-hour review when live countdown is off`() {
        val now = timeAt(26, 22, 0)
        val nextWordAt = timeAt(27, 1, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = false,
            quietHoursEnabled = true
        )

        val alarmAt = SrsNotificationCoordinator.computeNextAlarmTimestamp(
            nowMillis = now,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            lastNotifiedAt = 0L,
            settings = settings,
            timeZone = tz
        )

        assertEquals(timeAt(27, 7, 30), alarmAt)
    }

    @Test
    fun `computeNextAlarmTimestamp wakes silently at exact due time for live countdown transition`() {
        val now = timeAt(26, 22, 0)
        val nextWordAt = timeAt(27, 1, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = true
        )

        val alarmAt = SrsNotificationCoordinator.computeNextAlarmTimestamp(
            nowMillis = now,
            dueCount = 0,
            earliestNextReviewAt = nextWordAt,
            lastNotifiedAt = 0L,
            settings = settings,
            timeZone = tz
        )

        assertEquals(nextWordAt, alarmAt)
    }

    @Test
    fun `computeNextAlarmTimestamp schedules quiet end wakeup when words become due during sleep`() {
        val now = timeAt(27, 1, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = true
        )

        val alarmAt = SrsNotificationCoordinator.computeNextAlarmTimestamp(
            nowMillis = now,
            dueCount = 3,
            earliestNextReviewAt = null,
            lastNotifiedAt = 0L,
            settings = settings,
            timeZone = tz
        )

        assertEquals(timeAt(27, 7, 30), alarmAt)
    }

    @Test
    fun `computeNextAlarmTimestamp returns null when both toggles disabled`() {
        val now = timeAt(26, 10, 0)
        val settings = ReminderSettings(
            notificationsEnabled = false,
            liveCountdownEnabled = false
        )

        val alarmAt = SrsNotificationCoordinator.computeNextAlarmTimestamp(
            nowMillis = now,
            dueCount = 2,
            earliestNextReviewAt = timeAt(26, 11, 0),
            lastNotifiedAt = 0L,
            settings = settings,
            timeZone = tz
        )

        assertNull(alarmAt)
    }

    @Test
    fun `selectPriorityDueWord prioritizes highest forget minus remember then earliest nextReviewAt`() {
        fun word(id: Long, remember: Int, forget: Int, nextAt: Long) =
            com.example.italianlearningapp.data.local.WordWithDetails(
                word = com.example.italianlearningapp.data.local.WordEntity(
                    id = id,
                    italianWord = "parola$id",
                    partOfSpeech = "sostantivo",
                    meaningVi = "nghĩa $id"
                ),
                verbConjugation = null,
                srsProgress = com.example.italianlearningapp.data.local.SrsProgressEntity(
                    wordId = id,
                    nextReviewAt = nextAt,
                    rememberCount = remember,
                    forgetCount = forget
                )
            )

        val easyOlder = word(id = 1, remember = 5, forget = 0, nextAt = timeAt(26, 8, 0))
        val strugglingLater = word(id = 2, remember = 1, forget = 4, nextAt = timeAt(26, 9, 30))
        val strugglingEarlierTie = word(id = 3, remember = 0, forget = 3, nextAt = timeAt(26, 9, 0))

        val chosen = SrsNotificationCoordinator.selectPriorityDueWord(
            listOf(easyOlder, strugglingLater, strugglingEarlierTie)
        )

        assertEquals(3L, chosen?.word?.id)
    }

    @Test
    fun `computeAlertCooldownMillis uses 5 minutes for struggling due words and 15 minutes otherwise`() {
        fun word(id: Long, remember: Int, forget: Int) =
            com.example.italianlearningapp.data.local.WordWithDetails(
                word = com.example.italianlearningapp.data.local.WordEntity(
                    id = id,
                    italianWord = "parola$id",
                    partOfSpeech = "sostantivo",
                    meaningVi = "nghĩa $id"
                ),
                verbConjugation = null,
                srsProgress = com.example.italianlearningapp.data.local.SrsProgressEntity(
                    wordId = id,
                    nextReviewAt = timeAt(26, 9, 0),
                    rememberCount = remember,
                    forgetCount = forget
                )
            )

        assertEquals(
            SrsNotificationCoordinator.ALERT_COOLDOWN_MILLIS,
            SrsNotificationCoordinator.computeAlertCooldownMillis(listOf(word(1, remember = 3, forget = 1)))
        )
        assertEquals(
            SrsNotificationCoordinator.STRUGGLING_ALERT_COOLDOWN_MILLIS,
            SrsNotificationCoordinator.computeAlertCooldownMillis(
                listOf(word(1, remember = 3, forget = 1), word(2, remember = 1, forget = 3))
            )
        )
    }

    @Test
    fun `normalizeToSecondBoundary rounds to nearest whole second without adding 1s delay`() {
        val base = timeAt(26, 10, 3) // .000ms
        assertEquals(base, SrsNotificationCoordinator.normalizeToSecondBoundary(base))
        assertEquals(base, SrsNotificationCoordinator.normalizeToSecondBoundary(base + 499L))
        assertEquals(base + 1_000L, SrsNotificationCoordinator.normalizeToSecondBoundary(base + 500L))
        assertEquals(base + 1_000L, SrsNotificationCoordinator.normalizeToSecondBoundary(base + 850L))
    }

    @Test
    fun `computeCompensatedTriggerMillis leads targetMillis by 300ms and clamps to now plus 100ms`() {
        val now = timeAt(26, 10, 0)
        val target = now + 10_000L

        assertEquals(
            target - SrsNotificationCoordinator.ALARM_LEAD_COMPENSATION_MS,
            SrsNotificationCoordinator.computeCompensatedTriggerMillis(targetMillis = target, nowMillis = now)
        )

        assertEquals(
            now + SrsNotificationCoordinator.MIN_ALARM_DELAY_MS,
            SrsNotificationCoordinator.computeCompensatedTriggerMillis(targetMillis = now + 200L, nowMillis = now)
        )
    }

    @Test
    fun `computeTestCountdownTargetMillis aligns 10-second test to whole-second boundary`() {
        val base = timeAt(26, 10, 0)
        assertEquals(
            base + 10_000L,
            SrsNotificationCoordinator.computeTestCountdownTargetMillis(base + 347L)
        )
        assertEquals(
            base + 10_000L,
            SrsNotificationCoordinator.computeTestCountdownTargetMillis(base + 999L)
        )
    }

    // -------------------------------------------------------------------------
    // Concurrency & Coalescing Tests (SerialSyncRunner)
    // -------------------------------------------------------------------------

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `SerialSyncRunner serializes overlapping runExclusive and submitCoalesced calls with zero interleaving`() =
        runTest {
            val runner = SrsNotificationCoordinator.SerialSyncRunner(scope = this)
            val activeCount = AtomicInteger(0)
            val maxConcurrent = AtomicInteger(0)
            val executedRuns = mutableListOf<String>()

            val firstRunEntered = CompletableDeferred<Unit>()
            val releaseFirstRun = CompletableDeferred<Unit>()

            // Start an initial coalesced run that blocks until released
            val job1 = runner.submitCoalesced(isAlarmTrigger = false) { isAlarm ->
                val current = activeCount.incrementAndGet()
                maxConcurrent.accumulateAndGet(current, ::maxOf)
                executedRuns += "coalesced:$isAlarm"
                if (!firstRunEntered.isCompleted) {
                    firstRunEntered.complete(Unit)
                    releaseFirstRun.await()
                }
                delay(10L)
                activeCount.decrementAndGet()
            }

            firstRunEntered.await()

            // Fire a burst of overlapping async triggers (one with isAlarmTrigger = true)
            // PLUS a direct runExclusive call while the first run is still in progress.
            val job2 = runner.submitCoalesced(isAlarmTrigger = false) { _ ->
                error("Should reuse running drain loop")
            }
            val job3 = runner.submitCoalesced(isAlarmTrigger = true) { _ ->
                error("Should coalesce into trailing pass")
            }
            val job4 = runner.submitCoalesced(isAlarmTrigger = false) { _ ->
                error("Should preserve pending isAlarmTrigger = true")
            }

            val exclusiveJob = launch(Dispatchers.Default) {
                runner.runExclusive {
                    val current = activeCount.incrementAndGet()
                    maxConcurrent.accumulateAndGet(current, ::maxOf)
                    executedRuns += "exclusive"
                    delay(10L)
                    activeCount.decrementAndGet()
                }
            }

            assertEquals(job1, job2)
            assertEquals(job1, job3)
            assertEquals(job1, job4)

            // Release the first run and wait for all serialized work to complete
            releaseFirstRun.complete(Unit)
            job1.join()
            exclusiveJob.join()

            assertEquals("Coordinator syncs must never overlap", 1, maxConcurrent.get())
            assertEquals(0, activeCount.get())
            // First pass ran with false, burst of 3 triggers coalesced into ONE trailing pass with true,
            // and the direct runExclusive pass also ran serially without interleaving.
            assertEquals(3, executedRuns.size)
            assertEquals("coalesced:false", executedRuns.first())
            assertTrue("Trailing coalesced pass must preserve isAlarmTrigger = true", executedRuns.contains("coalesced:true"))
            assertTrue(executedRuns.contains("exclusive"))
        }

    // -------------------------------------------------------------------------
    // Daily Review Limit alignment (suppress chimes when quota == 0 & cap counts)
    // -------------------------------------------------------------------------

    @Test
    fun `daily quota exhausted suppresses due chime and schedules wakeup at next local midnight`() {
        val now = timeAt(day = 26, hour = 19, minute = 15)
        val expectedMidnight = timeAt(day = 27, hour = 0, minute = 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = false,
            dailyReviewLimit = 20
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 60,
            dueCount = 35,
            earliestNextReviewAt = timeAt(day = 26, hour = 20, minute = 0),
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = true,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            remainingDailyQuota = 0,
            timeZone = tz
        )

        assertEquals(AlertNotificationAction.CANCEL, plan.alertAction)
        assertEquals(expectedMidnight, plan.nextAlertAlarmTargetMillis)
        assertEquals(expectedMidnight, plan.nextCountdownAlarmTargetMillis)
        assertEquals(
            CountdownNotificationAction.ShowUpcomingCountdown(
                targetMillis = expectedMidnight,
                batchCount = 20
            ),
            plan.countdownAction
        )

        val fastPath = SrsNotificationCoordinator.evaluateFastPathAlarmDecision(
            nowMillis = now,
            isCountdownOnlyAlarm = false,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            remainingDailyQuota = 0,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.CANCEL, fastPath.alertAction)
        assertTrue(fastPath.shouldCancelCountdown)
        assertFalse(fastPath.shouldRunAlarmTriggerSync)
    }

    @Test
    fun `daily quota exhausted defers next-day wakeup past Quiet Hours end when enabled`() {
        val now = timeAt(day = 26, hour = 21, minute = 0)
        val expectedQuietEnd = timeAt(day = 27, hour = 7, minute = 30)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = true,
            quietHoursStart = ReminderTime(23, 0),
            quietHoursEnd = ReminderTime(7, 30),
            dailyReviewLimit = 15
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 40,
            dueCount = 8,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            remainingDailyQuota = 0,
            timeZone = tz
        )

        assertEquals(AlertNotificationAction.CANCEL, plan.alertAction)
        assertEquals(expectedQuietEnd, plan.nextAlertAlarmTargetMillis)
        assertEquals(expectedQuietEnd, plan.nextCountdownAlarmTargetMillis)
        assertEquals(
            CountdownNotificationAction.ShowUpcomingCountdown(
                targetMillis = expectedQuietEnd,
                batchCount = 8
            ),
            plan.countdownAction
        )
    }

    @Test
    fun `snooze countdown caps displayed dueCount by remainingDailyQuota`() {
        val now = timeAt(day = 26, hour = 10, minute = 0)
        val snoozeUntil = timeAt(day = 26, hour = 10, minute = 30)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            dailyReviewLimit = 20
        )

        val plan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 50,
            dueCount = 30,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = snoozeUntil,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            remainingDailyQuota = 7,
            timeZone = tz
        )

        assertEquals(
            CountdownNotificationAction.ShowSnoozeCountdown(
                snoozeUntilMillis = snoozeUntil,
                dueCount = 7
            ),
            plan.countdownAction
        )
    }

    // -------------------------------------------------------------------------
    // Rescue Batch Notifications (Exempt from Daily Limit, Obeys Quiet Hours)
    // -------------------------------------------------------------------------

    @Test
    fun `unified rescue batch schedules countdown and fires alert even when remainingDailyQuota is zero`() {
        val now = timeAt(day = 26, hour = 20, minute = 0)
        val rescueTargetAt = timeAt(day = 26, hour = 20, minute = 15)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = false,
            dailyReviewLimit = 20
        )

        // Phase 1: Waiting on 15-minute cooldown while daily quota is 0 (with 15 regular deferred words)
        val waitingPlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = now,
            totalWordCount = 50,
            dueCount = 15,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            remainingDailyQuota = 0,
            dueRescueCount = 0,
            upcomingRescueCount = 5,
            earliestRescueAt = rescueTargetAt,
            timeZone = tz
        )
        assertTrue(waitingPlan.isRescueBatch)
        assertEquals(AlertNotificationAction.CANCEL, waitingPlan.alertAction)
        assertEquals(
            CountdownNotificationAction.ShowUpcomingCountdown(
                targetMillis = rescueTargetAt,
                batchCount = 5,
                isRescueBatch = true
            ),
            waitingPlan.countdownAction
        )
        assertEquals(rescueTargetAt, waitingPlan.nextAlertAlarmTargetMillis)
        assertEquals(rescueTargetAt, waitingPlan.nextCountdownAlarmTargetMillis)

        // Phase 2: 15 minutes later, Rescue Batch alarm fires at remainingDailyQuota == 0
        val duePlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = rescueTargetAt,
            totalWordCount = 50,
            dueCount = 15,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            remainingDailyQuota = 0,
            dueRescueCount = 5,
            upcomingRescueCount = 0,
            earliestRescueAt = null,
            timeZone = tz
        )
        assertTrue(duePlan.isRescueBatch)
        assertEquals(AlertNotificationAction.POST_LOUD, duePlan.alertAction)
        assertEquals(CountdownNotificationAction.Cancel, duePlan.countdownAction)
        assertNull(duePlan.nextAlertAlarmTargetMillis)

        // Fast-path receiver decision also allows isRescueBatch = true when remainingDailyQuota == 0
        val rescueFastPath = SrsNotificationCoordinator.evaluateFastPathAlarmDecision(
            nowMillis = rescueTargetAt,
            isCountdownOnlyAlarm = false,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            remainingDailyQuota = 0,
            isRescueBatch = true,
            timeZone = tz
        )
        assertEquals(AlertNotificationAction.POST_LOUD, rescueFastPath.alertAction)
        assertTrue(rescueFastPath.shouldRunAlarmTriggerSync)

        // Phase 3: All 5 rescue words graduate -> daily limit exhaustion suppresses chimes until midnight
        val postGraduatePlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = rescueTargetAt + 5L * 60_000L,
            totalWordCount = 50,
            dueCount = 15,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = rescueTargetAt,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            remainingDailyQuota = 0,
            dueRescueCount = 0,
            upcomingRescueCount = 0,
            earliestRescueAt = null,
            timeZone = tz
        )
        assertFalse(postGraduatePlan.isRescueBatch)
        assertEquals(AlertNotificationAction.CANCEL, postGraduatePlan.alertAction)
        assertEquals(timeAt(day = 27, hour = 0, minute = 0), postGraduatePlan.nextAlertAlarmTargetMillis)
    }

    @Test
    fun `rescue batch strictly obeys Quiet Hours by deferring audible alarm to quietHoursEnd`() {
        val lateNight = timeAt(day = 26, hour = 23, minute = 10)
        val rescueTargetAt = timeAt(day = 26, hour = 23, minute = 25)
        val expectedQuietEnd = timeAt(day = 27, hour = 7, minute = 30)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = true,
            quietHoursEnabled = true,
            quietHoursStart = ReminderTime(23, 0),
            quietHoursEnd = ReminderTime(7, 30),
            dailyReviewLimit = 20
        )

        // Waiting rescue batch during Quiet Hours: silent countdown targets 23:25, loud alert deferred to 07:30
        val waitingQuietPlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = lateNight,
            totalWordCount = 30,
            dueCount = 5,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = false,
            remainingDailyQuota = 0,
            dueRescueCount = 0,
            upcomingRescueCount = 4,
            earliestRescueAt = rescueTargetAt,
            timeZone = tz
        )
        assertTrue(waitingQuietPlan.isRescueBatch)
        assertEquals(expectedQuietEnd, waitingQuietPlan.nextAlertAlarmTargetMillis)
        assertEquals(rescueTargetAt, waitingQuietPlan.nextCountdownAlarmTargetMillis)

        // Rescue words becoming due inside Quiet Hours: NO loud chime, single wakeup scheduled at 07:30
        val dueQuietPlan = SrsNotificationCoordinator.computeSyncPlan(
            nowMillis = rescueTargetAt,
            totalWordCount = 30,
            dueCount = 5,
            earliestNextReviewAt = null,
            settings = settings,
            lastAlertTimestamp = 0L,
            snoozeUntilMillis = 0L,
            isDueAlertActive = false,
            isReviewingInForeground = false,
            isAlarmTrigger = true,
            remainingDailyQuota = 0,
            dueRescueCount = 4,
            upcomingRescueCount = 0,
            earliestRescueAt = null,
            timeZone = tz
        )
        assertTrue(dueQuietPlan.isRescueBatch)
        assertEquals(AlertNotificationAction.NONE, dueQuietPlan.alertAction)
        assertEquals(expectedQuietEnd, dueQuietPlan.nextAlertAlarmTargetMillis)
    }

    @Test
    fun `adaptive notifications have no daily cap and fold mature cards into near-term rescue alerts`() {
        val now = timeAt(day = 27, hour = 9, minute = 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            quietHoursEnabled = false,
            rescueDelayMinutes = 45
        )
        assertEquals(45, settings.rescueDelayMinutes)
        assertEquals(45L * 60_000L, settings.rescueDelayMillis)

        // 3 spaced urgent alerts fire with zero fixed daily cap
        listOf(0L, 60L, 120L).forEach { offsetMin ->
            val t = now + offsetMin * 60_000L
            val plan = SrsNotificationCoordinator.computeSyncPlan(
                nowMillis = t,
                totalWordCount = 30,
                dueCount = 2,
                earliestNextReviewAt = null,
                settings = settings,
                lastAlertTimestamp = if (offsetMin == 0L) 0L else t - 60L * 60_000L,
                snoozeUntilMillis = 0L,
                isDueAlertActive = false,
                isReviewingInForeground = false,
                isAlarmTrigger = true,
                remainingDailyQuota = 10,
                dueRescueCount = 1,
                upcomingRescueCount = 0,
                earliestRescueAt = null,
                timeZone = tz
            )
            assertEquals("Alert at +${offsetMin}m must fire loudly", AlertNotificationAction.POST_LOUD, plan.alertAction)
        }

        // Mature card (S=30d) due in 30m folds into upcoming rescue alert at 75m (within 2h window)
        val matureCard = WordWithDetails(
            word = WordEntity(id = 99L, italianWord = "tempo", partOfSpeech = "sostantivo", meaningVi = "thời gian"),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = 99L,
                repetitions = 6,
                intervalDays = 30,
                nextReviewAt = now + 30L * 60_000L,
                fsrsStability = 30.0,
                fsrsDifficulty = 5.0,
                fsrsState = FsrsState.REVIEW
            )
        )
        val rescueTarget = now + 75L * 60_000L
        val foldedTarget = SrsNotificationCoordinator.computeDynamicCoalescedTarget(
            nowMillis = now,
            upcomingWords = listOf(matureCard),
            earliestUpcomingRescueAt = rescueTarget
        )
        assertEquals(rescueTarget, foldedTarget)

        // Unanswered alert backoff: suppress tiny 0.005 drop, re-alert on >= 0.025 drop or new urgent ID
        assertFalse(
            SrsNotificationCoordinator.shouldRepeatUnansweredAlert(
                urgentDueCardIds = setOf(1L),
                currentMinRetrievability = 0.875,
                lastAlertedCardIds = setOf(1L),
                lastAlertMinRetrievability = 0.880
            )
        )
        assertTrue(
            SrsNotificationCoordinator.shouldRepeatUnansweredAlert(
                urgentDueCardIds = setOf(1L),
                currentMinRetrievability = 0.850,
                lastAlertedCardIds = setOf(1L),
                lastAlertMinRetrievability = 0.880
            )
        )
        assertTrue(
            SrsNotificationCoordinator.shouldRepeatUnansweredAlert(
                urgentDueCardIds = setOf(1L, 2L),
                currentMinRetrievability = 0.879,
                lastAlertedCardIds = setOf(1L),
                lastAlertMinRetrievability = 0.880
            )
        )
    }

    @Test
    fun `morning due review alert includes optional new words hint when positive`() {
        val sample = WordWithDetails(
            word = WordEntity(id = 77L, italianWord = "caffè", partOfSpeech = "sostantivo", meaningVi = "cà phê"),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = 77L,
                repetitions = 3,
                intervalDays = 7,
                nextReviewAt = timeAt(day = 27, hour = 8, minute = 0),
                fsrsStability = 7.0,
                fsrsDifficulty = 4.5,
                fsrsState = FsrsState.REVIEW
            )
        )

        val (_, bodyWithHint) = ReviewNotificationHelper.buildAlertTitleAndBody(
            details = sample,
            dueCount = 4,
            isDemo = false,
            remainingNewWordsMorningHint = 10
        )
        assertTrue(bodyWithHint.contains("Còn 10 từ mới hôm nay"))

        val (_, bodyNoHint) = ReviewNotificationHelper.buildAlertTitleAndBody(
            details = sample,
            dueCount = 4,
            isDemo = false,
            remainingNewWordsMorningHint = 0
        )
        assertFalse(bodyNoHint.contains("từ mới hôm nay"))
    }
}
