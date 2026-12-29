package com.example.italianlearningapp.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderPreferencesDailyQuotaTest {

    private val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    private fun timeAt(day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `default review limit is unlimited (0) and default new word limit is 10`() {
        val now = timeAt(day = 5, hour = 10)
        val prefs = ReminderPreferences(
            storage = InMemoryReminderStorage(),
            timeZone = tz,
            clockMillisProvider = { now }
        )

        assertEquals(0, prefs.getDailyReviewLimit())
        assertEquals(0, prefs.effectiveDailyLimitToday())
        assertEquals(0, prefs.reviewedCountToday())
        assertEquals(Int.MAX_VALUE, prefs.remainingDailyQuota())
        assertTrue(prefs.settings.value.isDailyLimitUnlimited)

        assertEquals(10, prefs.getDailyNewWordLimit())
        assertEquals(10, prefs.effectiveNewWordLimitToday(now))
        assertEquals(0, prefs.introducedNewWordCountToday(now))
        assertEquals(10, prefs.remainingNewWordQuota(now))
        assertFalse(prefs.settings.value.isNewWordLimitUnlimited)
        assertFalse(prefs.settings.value.isNewWordLimitPaused)

        // Setting explicit review safety cap activates review cap
        prefs.setDailyReviewLimit(50)
        assertEquals(50, prefs.getDailyReviewLimit())
        assertEquals(50, prefs.effectiveDailyLimitToday())
        assertEquals(50, prefs.remainingDailyQuota())
        assertFalse(prefs.settings.value.isDailyLimitUnlimited)

        // Setting new-word limit to -1 means unlimited; 0 means paused
        prefs.setDailyNewWordLimit(ReminderSettings.UNLIMITED_NEW_WORD_LIMIT)
        assertTrue(prefs.settings.value.isNewWordLimitUnlimited)
        assertEquals(Int.MAX_VALUE, prefs.remainingNewWordQuota(now))

        prefs.setDailyNewWordLimit(0)
        assertTrue(prefs.settings.value.isNewWordLimitPaused)
        assertEquals(0, prefs.remainingNewWordQuota(now))
    }

    @Test
    fun `one-time split limits migration converts legacy combined cap to unlimited reviews and 10 new words`() {
        val now = timeAt(day = 5, hour = 10)
        val storage = InMemoryReminderStorage()
        storage.edit {
            putInt("daily_review_limit", 20)
        }

        val migrated = ReminderPreferences(
            storage = storage,
            timeZone = tz,
            clockMillisProvider = { now }
        )

        assertEquals(0, migrated.getDailyReviewLimit())
        assertTrue(migrated.settings.value.isDailyLimitUnlimited)
        assertEquals(10, migrated.getDailyNewWordLimit())
        assertEquals(StudySessionOrder.REVIEWS_FIRST, migrated.getStudySessionOrder())

        // After migration flag is set, an explicit advanced review cap stays persisted across reloads
        migrated.setDailyReviewLimit(100)
        val reloaded = ReminderPreferences(
            storage = storage,
            timeZone = tz,
            clockMillisProvider = { now }
        )
        assertEquals(100, reloaded.getDailyReviewLimit())
    }

    @Test
    fun `new word tracking supports bonus quota, date rollover, and Undo snapshot restore`() {
        var now = timeAt(day = 5, hour = 14)
        val prefs = ReminderPreferences(
            storage = InMemoryReminderStorage(),
            timeZone = tz,
            clockMillisProvider = { now }
        )
        prefs.setDailyNewWordLimit(2)

        val beforeFirst = prefs.captureDailyQuotaSnapshot(now)
        prefs.recordNewWordIntroducedToday(10L, now)
        prefs.recordNewWordIntroducedToday(10L, now) // deduplicated
        assertEquals(1, prefs.introducedNewWordCountToday(now))
        assertEquals(1, prefs.remainingNewWordQuota(now))

        val beforeSecond = prefs.captureDailyQuotaSnapshot(now)
        prefs.recordNewWordIntroducedToday(11L, now)
        assertEquals(2, prefs.introducedNewWordCountToday(now))
        assertEquals(0, prefs.remainingNewWordQuota(now))

        // Undo restores exact pre-word-11 snapshot
        prefs.restoreDailyQuotaSnapshot(beforeSecond, now)
        assertEquals(setOf(10L), prefs.settings.value.dailyIntroducedNewWordIds)
        assertEquals(1, prefs.remainingNewWordQuota(now))

        // Bonus +5 unlocks today only
        prefs.recordNewWordIntroducedToday(11L, now)
        prefs.addDailyBonusNewWords(5, now)
        assertEquals(7, prefs.effectiveNewWordLimitToday(now))
        assertEquals(5, prefs.remainingNewWordQuota(now))

        // Rollover resets introduced IDs & bonus while preserving base limit (2)
        now = timeAt(day = 6, hour = 0, minute = 5)
        val rolled = prefs.refreshDailyQuota(now)
        assertTrue(rolled.dailyIntroducedNewWordIds.isEmpty())
        assertEquals(0, rolled.dailyBonusNewWords)
        assertEquals(2, rolled.dailyNewWordLimit)
        assertEquals(2, prefs.remainingNewWordQuota(now))

        // Full snapshot restore from before first
        prefs.restoreDailyQuotaSnapshot(beforeFirst, now)
        assertTrue(prefs.settings.value.dailyIntroducedNewWordIds.isEmpty())
        assertEquals(0, prefs.settings.value.dailyBonusNewWords)
    }

    @Test
    fun `recording same wordId multiple times deduplicates AGAIN requeues and supports Undo snapshot restore`() {
        val now = timeAt(day = 5, hour = 14)
        val prefs = ReminderPreferences(
            storage = InMemoryReminderStorage(),
            timeZone = tz,
            clockMillisProvider = { now }
        )
        prefs.setDailyReviewLimit(10)

        val beforeFirstSnapshot = prefs.captureDailyQuotaSnapshot(now)
        prefs.recordReviewedWordToday(wordId = 101L, nowMillis = now)
        assertEquals(1, prefs.reviewedCountToday(now))
        assertEquals(9, prefs.remainingDailyQuota(now))

        // Re-rating the same word (e.g., requeued AGAIN card) does NOT consume a second slot
        val beforeSecondRatingSameWord = prefs.captureDailyQuotaSnapshot(now)
        prefs.recordReviewedWordToday(wordId = 101L, nowMillis = now)
        assertEquals(1, prefs.reviewedCountToday(now))
        assertEquals(9, prefs.remainingDailyQuota(now))

        // Rating a second distinct word consumes slot 2
        val beforeWord102 = prefs.captureDailyQuotaSnapshot(now)
        prefs.recordReviewedWordToday(wordId = 102L, nowMillis = now)
        assertEquals(2, prefs.reviewedCountToday(now))
        assertEquals(8, prefs.remainingDailyQuota(now))

        // Undo word 102 restores exact set {101L}
        prefs.restoreDailyQuotaSnapshot(beforeWord102, nowMillis = now)
        assertEquals(setOf(101L), prefs.settings.value.dailyReviewedWordIds)
        assertEquals(1, prefs.reviewedCountToday(now))
        assertEquals(9, prefs.remainingDailyQuota(now))

        // Direct remove helper works cleanly
        prefs.removeReviewedWordToday(101L, nowMillis = now)
        assertEquals(0, prefs.reviewedCountToday(now))

        // Restoring earlier snapshots restores exact state
        prefs.restoreDailyQuotaSnapshot(beforeSecondRatingSameWord, nowMillis = now)
        assertEquals(setOf(101L), prefs.settings.value.dailyReviewedWordIds)
        prefs.restoreDailyQuotaSnapshot(beforeFirstSnapshot, nowMillis = now)
        assertTrue(prefs.settings.value.dailyReviewedWordIds.isEmpty())
        assertEquals(10, prefs.remainingDailyQuota(now))
    }

    @Test
    fun `date rollover resets dailyReviewedWordIds and temporary dailyBonusQuota while preserving dailyReviewLimit`() {
        var now = timeAt(day = 5, hour = 21)
        val prefs = ReminderPreferences(
            storage = InMemoryReminderStorage(),
            timeZone = tz,
            clockMillisProvider = { now }
        )
        prefs.setDailyReviewLimit(2)
        prefs.recordReviewedWordToday(1L, now)
        prefs.recordReviewedWordToday(2L, now)
        assertEquals(0, prefs.remainingDailyQuota(now))

        // Add +10 bonus for today only -> effective limit 12, remaining 10, base limit still 2
        prefs.addDailyBonusQuota(extra = 10, nowMillis = now)
        assertEquals(2, prefs.getDailyReviewLimit())
        assertEquals(12, prefs.effectiveDailyLimitToday(now))
        assertEquals(10, prefs.remainingDailyQuota(now))
        assertEquals("2026-12-05", prefs.settings.value.dailyReviewedDate)

        // Advance clock past midnight into next calendar day
        now = timeAt(day = 6, hour = 0, minute = 1)
        val rolled = prefs.refreshDailyQuota(now)

        assertEquals("2026-12-06", rolled.dailyReviewedDate)
        assertTrue(rolled.dailyReviewedWordIds.isEmpty())
        assertEquals(0, rolled.dailyBonusQuota)
        assertEquals(2, rolled.dailyReviewLimit)
        assertEquals(2, prefs.effectiveDailyLimitToday(now))
        assertEquals(2, prefs.remainingDailyQuota(now))
    }

    @Test
    fun `nextEligibleDailyResetMillis returns next midnight or end of quiet hours tomorrow`() {
        val evening = timeAt(day = 5, hour = 20, minute = 30)
        val expectedMidnight = timeAt(day = 6, hour = 0, minute = 0)
        val expectedQuietEnd = timeAt(day = 6, hour = 7, minute = 30)

        val noQuietSettings = ReminderSettings(quietHoursEnabled = false)
        assertEquals(
            expectedMidnight,
            ReminderPreferences.nextEligibleDailyResetMillis(evening, noQuietSettings, tz)
        )

        val quietSettings = ReminderSettings(
            quietHoursEnabled = true,
            quietHoursStart = ReminderTime(23, 0),
            quietHoursEnd = ReminderTime(7, 30)
        )
        assertEquals(
            expectedQuietEnd,
            ReminderPreferences.nextEligibleDailyResetMillis(evening, quietSettings, tz)
        )
    }

    @Test
    fun `desiredRetention defaults to 0_90, persists selected preset, and clamps outside 0_70 to 0_97`() {
        val now = timeAt(day = 5, hour = 11)
        val storage = InMemoryReminderStorage()
        val prefs = ReminderPreferences(
            storage = storage,
            timeZone = tz,
            clockMillisProvider = { now }
        )

        assertEquals(0.88, prefs.getDesiredRetention(), 1e-6)
        assertEquals(0.88, prefs.settings.value.desiredRetention, 1e-6)

        prefs.setDesiredRetention(0.95)
        assertEquals(0.95, prefs.getDesiredRetention(), 1e-6)
        assertEquals(0.95, prefs.settings.value.desiredRetention, 1e-6)

        // Clamps above upper bound
        prefs.setDesiredRetention(0.995)
        assertEquals(0.97, prefs.getDesiredRetention(), 1e-6)

        // Clamps below lower bound
        prefs.setDesiredRetention(0.50)
        assertEquals(0.70, prefs.getDesiredRetention(), 1e-6)

        // Survives reload from same backing storage
        prefs.setDesiredRetention(0.85)
        val reloaded = ReminderPreferences(
            storage = storage,
            timeZone = tz,
            clockMillisProvider = { now }
        )
        assertEquals(0.85, reloaded.getDesiredRetention(), 1e-6)
    }

    internal class InMemoryReminderStorage : ReminderStorage {
        private val booleans = mutableMapOf<String, Boolean>()
        private val ints = mutableMapOf<String, Int>()
        private val longs = mutableMapOf<String, Long>()
        private val strings = mutableMapOf<String, String?>()

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            booleans[key] ?: defaultValue

        override fun getInt(key: String, defaultValue: Int): Int =
            ints[key] ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long =
            longs[key] ?: defaultValue

        override fun getString(key: String, defaultValue: String?): String? =
            strings[key] ?: defaultValue

        override fun edit(block: ReminderStorageEditor.() -> Unit) {
            val editor = object : ReminderStorageEditor {
                override fun putBoolean(key: String, value: Boolean) {
                    booleans[key] = value
                }

                override fun putInt(key: String, value: Int) {
                    ints[key] = value
                }

                override fun putLong(key: String, value: Long) {
                    longs[key] = value
                }

                override fun putString(key: String, value: String?) {
                    strings[key] = value
                }

                override fun remove(key: String) {
                    booleans.remove(key)
                    ints.remove(key)
                    longs.remove(key)
                    strings.remove(key)
                }
            }
            editor.block()
        }
    }
}
