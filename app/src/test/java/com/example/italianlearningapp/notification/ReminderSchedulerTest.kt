package com.example.italianlearningapp.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderSchedulerTest {

    private val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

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

        // Silent countdown alarm fires right at 01:00 (no negative timer)
        assertEquals(nextWordAt, countdownAlarmAt)
        // Loud keng alert alarm is deferred past Quiet Hours to 07:30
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
    fun `computeNextAlertAlarmTimestamp applies 20-second debounce without blocking 3-minute reminders`() {
        val now = timeAt(26, 10, 0)
        val settings = ReminderSettings(
            notificationsEnabled = true,
            liveCountdownEnabled = false
        )

        // 5 seconds after an alert -> held briefly by the 20-second debounce
        val immediateDuplicateAlarm = SrsNotificationCoordinator.computeNextAlertAlarmTimestamp(
            nowMillis = now,
            dueCount = 1,
            earliestNextReviewAt = now + 5_000L,
            lastNotifiedAt = now,
            settings = settings,
            timeZone = tz
        )
        assertEquals(now + SrsNotificationCoordinator.ALERT_DEBOUNCE_MILLIS, immediateDuplicateAlarm)

        // 3-minute SRS interval -> fires right at 10:03 (never blocked by old 5m/15m cooldown)
        val threeMinuteReviewAt = timeAt(26, 10, 3)
        val threeMinuteAlarm = SrsNotificationCoordinator.computeNextAlertAlarmTimestamp(
            nowMillis = now,
            dueCount = 1,
            earliestNextReviewAt = threeMinuteReviewAt,
            lastNotifiedAt = now,
            settings = settings,
            timeZone = tz
        )
        assertEquals(threeMinuteReviewAt, threeMinuteAlarm)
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

        // Wakes at 01:00 to flip silent Channel A from chronometer to Golden Time;
        // Channel B stays suppressed by Quiet Hours and reschedules for 07:30.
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

        // When target is imminent (< 400ms away), clamp cleanly to now + 100ms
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
}
