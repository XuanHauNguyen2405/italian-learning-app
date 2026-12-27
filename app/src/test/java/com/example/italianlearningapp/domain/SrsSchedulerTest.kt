package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SrsSchedulerTest {

    private val fixedNow = 1_700_000_000_000L

    private fun progress(
        repetitions: Int = 0,
        easeFactor: Float = 2.5f,
        intervalDays: Int = 0,
        nextReviewAt: Long = fixedNow,
        lastReviewedAt: Long? = null,
        rememberCount: Int = 0,
        forgetCount: Int = 0,
        fsrsStability: Double = 0.0,
        fsrsDifficulty: Double = 0.0,
        fsrsState: Int = FsrsState.NEW,
        lapses: Int = 0
    ) = SrsProgressEntity(
        wordId = 1L,
        repetitions = repetitions,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        nextReviewAt = nextReviewAt,
        lastReviewedAt = lastReviewedAt,
        rememberCount = rememberCount,
        forgetCount = forgetCount,
        fsrsStability = fsrsStability,
        fsrsDifficulty = fsrsDifficulty,
        fsrsState = fsrsState,
        lapses = lapses
    )

    @Test
    fun `retrievability and nextInterval satisfy FSRS-6 boundary identities`() {
        assertEquals(0.0, SrsScheduler.retrievability(elapsedDays = 5.0, stability = 0.0), 1e-9)
        assertEquals(1.0, SrsScheduler.retrievability(elapsedDays = 0.0, stability = 10.0), 1e-9)
        assertEquals(1.0, SrsScheduler.retrievability(elapsedDays = -2.0, stability = 10.0), 1e-9)

        val stabilities = listOf(0.5, 2.3065, 10.0, 60.0, 250.0)
        for (s in stabilities) {
            assertEquals(
                "R(S, S) must equal 0.90 for stability $s",
                0.90,
                SrsScheduler.retrievability(elapsedDays = s, stability = s),
                1e-6
            )
            assertEquals(
                "nextInterval(S, 0.90) must equal S for stability $s",
                s,
                SrsScheduler.nextInterval(stability = s, desiredRetention = 0.90),
                1e-6
            )
        }
    }

    @Test
    fun `monotonic rating ordering holds across NEW, LEARNING, REVIEW, and RELEARNING states`() {
        val states = listOf(
            "NEW" to progress(),
            "LEARNING" to SrsScheduler.schedule(progress(), ReviewRating.AGAIN, fixedNow),
            "REVIEW" to progress(
                repetitions = 3,
                intervalDays = 10,
                lastReviewedAt = fixedNow - 10L * SrsScheduler.ONE_DAY_MS,
                rememberCount = 3,
                fsrsStability = 10.0,
                fsrsDifficulty = 5.0,
                fsrsState = FsrsState.REVIEW
            ),
            "RELEARNING" to progress(
                repetitions = 0,
                intervalDays = 0,
                lastReviewedAt = fixedNow - SrsScheduler.TEN_MINUTES_MS,
                rememberCount = 4,
                forgetCount = 1,
                fsrsStability = 3.2,
                fsrsDifficulty = 6.8,
                fsrsState = FsrsState.RELEARNING,
                lapses = 1
            )
        )

        for ((label, state) in states) {
            val previews = SrsScheduler.previewIntervals(state, fixedNow, 0.90)
            val againMs = previews.getValue(ReviewRating.AGAIN)
            val hardMs = previews.getValue(ReviewRating.HARD)
            val goodMs = previews.getValue(ReviewRating.GOOD)
            val easyMs = previews.getValue(ReviewRating.EASY)

            assertTrue("$label: AGAIN ($againMs) < HARD ($hardMs)", againMs < hardMs)
            assertTrue("$label: HARD ($hardMs) <= GOOD ($goodMs)", hardMs <= goodMs)
            assertTrue("$label: GOOD ($goodMs) <= EASY ($easyMs)", goodMs <= easyMs)

            // previewIntervals must match schedule() exactly for all 4 ratings
            for (rating in ReviewRating.entries) {
                val scheduled = SrsScheduler.schedule(state, rating, fixedNow, 0.90)
                assertEquals(
                    "$label/$rating preview must match schedule()",
                    scheduled.nextReviewAt - fixedNow,
                    previews.getValue(rating)
                )
            }
        }
    }

    @Test
    fun `mature 60-day card preserves post-lapse stability through RELEARNING and graduates above 1 day`() {
        val matureCard = progress(
            repetitions = 6,
            intervalDays = 60,
            lastReviewedAt = fixedNow - 60L * SrsScheduler.ONE_DAY_MS,
            rememberCount = 6,
            forgetCount = 0,
            fsrsStability = 60.0,
            fsrsDifficulty = 5.0,
            fsrsState = FsrsState.REVIEW,
            lapses = 0
        )

        // Step 1: Forget mature card -> enters 10-minute RELEARNING with preserved post-lapse stability
        val lapsed = SrsScheduler.schedule(matureCard, ReviewRating.AGAIN, fixedNow, 0.90)
        assertEquals(FsrsState.RELEARNING, lapsed.fsrsState)
        assertEquals(1, lapsed.lapses)
        assertEquals(1, lapsed.forgetCount)
        assertEquals(0, lapsed.intervalDays)
        assertEquals(fixedNow + SrsScheduler.TEN_MINUTES_MS, lapsed.nextReviewAt)
        assertTrue(
            "Expected post-lapse stability > 1.5 days for 60d card, got ${lapsed.fsrsStability}",
            lapsed.fsrsStability > 1.5 && lapsed.fsrsStability < 60.0
        )

        // Step 2: Forget again inside RELEARNING -> stays RELEARNING, does NOT double-count lapses
        val tRelearnMiss = fixedNow + SrsScheduler.TEN_MINUTES_MS
        val lapsedAgain = SrsScheduler.schedule(lapsed, ReviewRating.AGAIN, tRelearnMiss, 0.90)
        assertEquals(FsrsState.RELEARNING, lapsedAgain.fsrsState)
        assertEquals(1, lapsedAgain.lapses)
        assertEquals(2, lapsedAgain.forgetCount)
        assertEquals(tRelearnMiss + SrsScheduler.TEN_MINUTES_MS, lapsedAgain.nextReviewAt)

        // Step 3: Recall in RELEARNING -> graduates back to REVIEW well above 1 day and < 60 days
        val tGraduate = tRelearnMiss + SrsScheduler.TEN_MINUTES_MS
        val graduated = SrsScheduler.schedule(lapsedAgain, ReviewRating.GOOD, tGraduate, 0.90)
        assertEquals(FsrsState.REVIEW, graduated.fsrsState)
        assertTrue(
            "Expected graduated interval > 1 day and < 60 days, got ${graduated.intervalDays}",
            graduated.intervalDays in 2..59
        )
        assertEquals(tGraduate + graduated.intervalDays * SrsScheduler.ONE_DAY_MS, graduated.nextReviewAt)
    }

    @Test
    fun `desiredRetention sensitivity yields shorter intervals at 0_95 than at 0_85 and clamps extremes`() {
        val reviewCard = progress(
            repetitions = 3,
            intervalDays = 10,
            lastReviewedAt = fixedNow - 10L * SrsScheduler.ONE_DAY_MS,
            rememberCount = 3,
            fsrsStability = 10.0,
            fsrsDifficulty = 5.0,
            fsrsState = FsrsState.REVIEW
        )

        val highRetention = SrsScheduler.schedule(reviewCard, ReviewRating.GOOD, fixedNow, 0.95)
        val defaultRetention = SrsScheduler.schedule(reviewCard, ReviewRating.GOOD, fixedNow, 0.90)
        val lightRetention = SrsScheduler.schedule(reviewCard, ReviewRating.GOOD, fixedNow, 0.85)

        assertTrue(
            "Expected 0.95 (${highRetention.intervalDays}d) < 0.90 (${defaultRetention.intervalDays}d)",
            highRetention.intervalDays < defaultRetention.intervalDays
        )
        assertTrue(
            "Expected 0.90 (${defaultRetention.intervalDays}d) < 0.85 (${lightRetention.intervalDays}d)",
            defaultRetention.intervalDays < lightRetention.intervalDays
        )

        // Clamping checks outside [0.70, 0.97]
        assertEquals(
            SrsScheduler.nextInterval(20.0, 0.70),
            SrsScheduler.nextInterval(20.0, 0.20),
            1e-9
        )
        assertEquals(
            SrsScheduler.nextInterval(20.0, 0.97),
            SrsScheduler.nextInterval(20.0, 0.999),
            1e-9
        )
    }

    @Test
    fun `difficulty mean-reverts toward D0(EASY) on GOOD and stays clamped within 1 to 10`() {
        val d0Easy = SrsScheduler.initialDifficulty(ReviewRating.EASY)
        assertEquals(SrsScheduler.MIN_DIFFICULTY, d0Easy, 1e-6)

        // On GOOD (grade 3), deltaD == 0 so difficulty mean-reverts slightly toward D0(4)
        val startHigh = 9.0
        val afterGood = SrsScheduler.nextDifficulty(startHigh, ReviewRating.GOOD)
        assertTrue(
            "Expected slight mean reversion downward from $startHigh, got $afterGood",
            afterGood < startHigh && afterGood > 8.9
        )

        // Extreme repeated AGAIN stays clamped <= 10.0
        var dUp = 5.0
        repeat(20) { dUp = SrsScheduler.nextDifficulty(dUp, ReviewRating.AGAIN) }
        assertTrue(dUp in SrsScheduler.MIN_DIFFICULTY..SrsScheduler.MAX_DIFFICULTY)

        // Extreme repeated EASY stays clamped >= 1.0
        var dDown = 5.0
        repeat(20) { dDown = SrsScheduler.nextDifficulty(dDown, ReviewRating.EASY) }
        assertTrue(dDown in SrsScheduler.MIN_DIFFICULTY..SrsScheduler.MAX_DIFFICULTY)
    }

    @Test
    fun `isLeech and isStruggling flag persistently difficult words accurately`() {
        assertFalse(SrsScheduler.isLeech(progress(lapses = 3, forgetCount = 3, fsrsDifficulty = 7.5)))
        assertTrue(SrsScheduler.isLeech(progress(lapses = 4, forgetCount = 4, fsrsDifficulty = 6.0)))
        assertTrue(SrsScheduler.isLeech(progress(lapses = 2, forgetCount = 4, fsrsDifficulty = 8.0)))
        assertFalse(SrsScheduler.isLeech(progress(lapses = 2, forgetCount = 4, fsrsDifficulty = 7.9)))

        assertFalse(SrsScheduler.isStruggling(progress(rememberCount = 0, forgetCount = 1)))
        assertFalse(SrsScheduler.isStruggling(progress(rememberCount = 2, forgetCount = 2)))
        assertTrue(SrsScheduler.isStruggling(progress(rememberCount = 1, forgetCount = 2)))
        assertTrue(SrsScheduler.isStruggling(progress(lapses = 4, rememberCount = 10, forgetCount = 4)))
    }

    @Test
    fun `Vietnamese interval and stability formatting produces concise readable labels`() {
        assertEquals("10p", SrsScheduler.formatRatingIntervalLabel(SrsScheduler.TEN_MINUTES_MS))
        assertEquals("12g", SrsScheduler.formatRatingIntervalLabel(SrsScheduler.TWELVE_HOURS_MS))
        assertEquals("1 ngày", SrsScheduler.formatRatingIntervalLabel(SrsScheduler.ONE_DAY_MS))
        assertEquals("5 ngày", SrsScheduler.formatRatingIntervalLabel(5L * SrsScheduler.ONE_DAY_MS))
        assertEquals("2 tháng", SrsScheduler.formatRatingIntervalLabel(60L * SrsScheduler.ONE_DAY_MS))
        assertEquals("1 năm", SrsScheduler.formatRatingIntervalLabel(365L * SrsScheduler.ONE_DAY_MS))

        assertEquals("< 1 ngày", SrsScheduler.formatStabilityLabel(0.5))
        assertEquals("4.5 ngày", SrsScheduler.formatStabilityLabel(4.5))
        assertEquals("14 ngày", SrsScheduler.formatStabilityLabel(14.2))
        assertEquals("2.0 tháng", SrsScheduler.formatStabilityLabel(60.0))
    }

    @Test
    fun `alignRememberedCohortTimestamp merges main-session and rescued words into one clean morning cohort`() {
        val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        fun localTime(day: Int, hour: Int, minute: Int): Long = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val mainSessionTime = localTime(day = 5, hour = 19, minute = 42)
        val rescueSessionTime = localTime(day = 5, hour = 20, minute = 11)
        val expectedDefaultCohort = localTime(day = 6, hour = 8, minute = 0)
        val expectedQuietEndCohort = localTime(day = 6, hour = 7, minute = 30)

        // Default (Quiet Hours off): both align to tomorrow 08:00
        assertEquals(
            expectedDefaultCohort,
            SrsScheduler.alignRememberedCohortTimestamp(
                nowMillis = mainSessionTime,
                intervalDays = 1,
                quietHoursEnabled = false,
                timeZone = tz
            )
        )
        assertEquals(
            expectedDefaultCohort,
            SrsScheduler.alignRememberedCohortTimestamp(
                nowMillis = rescueSessionTime,
                intervalDays = 1,
                quietHoursEnabled = false,
                timeZone = tz
            )
        )

        // Quiet Hours enabled (end 07:30): both align to tomorrow 07:30
        assertEquals(
            expectedQuietEndCohort,
            SrsScheduler.alignRememberedCohortTimestamp(
                nowMillis = rescueSessionTime,
                intervalDays = 1,
                quietHoursEnabled = true,
                quietHoursEndHour = 7,
                quietHoursEndMinute = 30,
                timeZone = tz
            )
        )
    }

    @Test
    fun `default desiredRetention is 0_88 and NEW or LEARNING HARD enforces 1-day floor`() {
        assertEquals(0.88, SrsScheduler.DEFAULT_DESIRED_RETENTION, 1e-9)

        val newCard = progress()
        val newHard = SrsScheduler.schedule(newCard, ReviewRating.HARD, fixedNow)
        assertEquals(FsrsState.REVIEW, newHard.fsrsState)
        assertTrue("NEW->HARD intervalDays must be >= 1, got ${newHard.intervalDays}", newHard.intervalDays >= 1)
        assertTrue(
            "NEW->HARD delay must be >= 24h",
            newHard.nextReviewAt - fixedNow >= SrsScheduler.ONE_DAY_MS
        )

        val learningCard = SrsScheduler.schedule(newCard, ReviewRating.AGAIN, fixedNow)
        val learningHard = SrsScheduler.schedule(learningCard, ReviewRating.HARD, fixedNow + SrsScheduler.TEN_MINUTES_MS)
        assertEquals(FsrsState.REVIEW, learningHard.fsrsState)
        assertTrue(
            "LEARNING->HARD intervalDays must be >= 1, got ${learningHard.intervalDays}",
            learningHard.intervalDays >= 1
        )
        assertTrue(
            "LEARNING->HARD delay must be >= 24h",
            learningHard.nextReviewAt - (fixedNow + SrsScheduler.TEN_MINUTES_MS) >= SrsScheduler.ONE_DAY_MS
        )
    }
}
