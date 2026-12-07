package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RetentionAnalyticsTest {

    private val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    private fun localTimeMillis(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        Calendar.getInstance(tz).apply {
            set(year, month, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun logEntry(
        id: Long = 0,
        wordId: Long = 1L,
        reviewedAt: Long,
        rating: Int = ReviewRating.GOOD.grade,
        previousState: Int = FsrsState.REVIEW,
        newState: Int = FsrsState.REVIEW,
        exerciseType: String = ExerciseTypeKey.FLASHCARD
    ) = ReviewLogEntity(
        id = id,
        wordId = wordId,
        reviewedAt = reviewedAt,
        rating = rating,
        previousState = previousState,
        newState = newState,
        elapsedDays = 3.0,
        scheduledDays = 7.0,
        stabilityAfter = 7.0,
        difficultyAfter = 5.0,
        exerciseType = exerciseType
    )

    @Test
    fun `true retention strictly filters previousState REVIEW and excludes NEW LEARNING RELEARNING`() {
        val now = localTimeMillis(2026, Calendar.DECEMBER, 5)
        val logs = listOf(
            // Non-REVIEW states (must be excluded from True Retention numerator & denominator)
            logEntry(reviewedAt = now - 10_000L, rating = ReviewRating.AGAIN.grade, previousState = FsrsState.NEW),
            logEntry(reviewedAt = now - 20_000L, rating = ReviewRating.AGAIN.grade, previousState = FsrsState.LEARNING),
            logEntry(reviewedAt = now - 30_000L, rating = ReviewRating.AGAIN.grade, previousState = FsrsState.RELEARNING),
            // 5 REVIEW-state logs: HARD, GOOD, EASY pass (3); AGAIN fails (2) -> 3/5 = 0.60
            logEntry(reviewedAt = now - 40_000L, rating = ReviewRating.HARD.grade, previousState = FsrsState.REVIEW),
            logEntry(reviewedAt = now - 50_000L, rating = ReviewRating.GOOD.grade, previousState = FsrsState.REVIEW),
            logEntry(reviewedAt = now - 60_000L, rating = ReviewRating.EASY.grade, previousState = FsrsState.REVIEW),
            logEntry(reviewedAt = now - 70_000L, rating = ReviewRating.AGAIN.grade, previousState = FsrsState.REVIEW),
            logEntry(reviewedAt = now - 80_000L, rating = ReviewRating.AGAIN.grade, previousState = FsrsState.REVIEW)
        )

        val summary = RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = 0.90,
            nowMillis = now,
            timeZone = tz
        )

        assertEquals(8, summary.last7Days.totalReviews)
        assertEquals(5, summary.last7Days.reviewStateTotal)
        assertEquals(3, summary.last7Days.reviewStatePassed)
        assertNotNull(summary.last7Days.trueRetention)
        assertEquals(0.60, summary.last7Days.trueRetention!!, 1e-6)
        assertEquals(0.60, summary.primaryTrueRetention!!, 1e-6)
        assertEquals(0, summary.remainingSamplesNeeded)
        assertEquals(RetentionInsightStatus.BELOW_TARGET, summary.insightStatus)
        assertTrue(summary.insightMessage.contains("Thấp hơn mục tiêu"))
    }

    @Test
    fun `returns null true retention and remainingSamplesNeeded when fewer than 5 review-state logs exist`() {
        val now = localTimeMillis(2026, Calendar.DECEMBER, 5)
        val logs = listOf(
            logEntry(reviewedAt = now - 10_000L, rating = ReviewRating.GOOD.grade, previousState = FsrsState.REVIEW),
            logEntry(reviewedAt = now - 20_000L, rating = ReviewRating.GOOD.grade, previousState = FsrsState.REVIEW),
            logEntry(reviewedAt = now - 30_000L, rating = ReviewRating.GOOD.grade, previousState = FsrsState.NEW),
            logEntry(reviewedAt = now - 40_000L, rating = ReviewRating.GOOD.grade, previousState = FsrsState.LEARNING)
        )

        val summary = RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = 0.90,
            nowMillis = now,
            timeZone = tz
        )

        assertNull(summary.last7Days.trueRetention)
        assertNull(summary.last30Days.trueRetention)
        assertNull(summary.allTime.trueRetention)
        assertNull(summary.primaryTrueRetention)
        assertEquals(3, summary.remainingSamplesNeeded)
        assertEquals(RetentionInsightStatus.INSUFFICIENT_DATA, summary.insightStatus)
        assertTrue(summary.insightMessage.contains("3 lượt ôn"))
    }

    @Test
    fun `computes 7d 30d and all-time windows independently and matches ON_TARGET and ABOVE_TARGET insights`() {
        val now = localTimeMillis(2026, Calendar.DECEMBER, 5)
        val logs = buildList {
            // 5 logs inside last 7 days: 5/5 = 100%
            repeat(5) { idx ->
                add(
                    logEntry(
                        reviewedAt = now - (idx + 1) * SrsScheduler.ONE_DAY_MS,
                        rating = ReviewRating.GOOD.grade,
                        previousState = FsrsState.REVIEW
                    )
                )
            }
            // 5 logs between 8 and 30 days ago: 4/5 -> 30d total is 9/10 = 90%
            repeat(4) { idx ->
                add(
                    logEntry(
                        reviewedAt = now - (10L + idx) * SrsScheduler.ONE_DAY_MS,
                        rating = ReviewRating.GOOD.grade,
                        previousState = FsrsState.REVIEW
                    )
                )
            }
            add(
                logEntry(
                    reviewedAt = now - 20L * SrsScheduler.ONE_DAY_MS,
                    rating = ReviewRating.AGAIN.grade,
                    previousState = FsrsState.REVIEW
                )
            )
            // 5 older logs > 30 days ago: 1/5 -> allTime total is 10/15 = 66.7%
            add(
                logEntry(
                    reviewedAt = now - 45L * SrsScheduler.ONE_DAY_MS,
                    rating = ReviewRating.EASY.grade,
                    previousState = FsrsState.REVIEW
                )
            )
            repeat(4) { idx ->
                add(
                    logEntry(
                        reviewedAt = now - (50L + idx) * SrsScheduler.ONE_DAY_MS,
                        rating = ReviewRating.AGAIN.grade,
                        previousState = FsrsState.REVIEW
                    )
                )
            }
        }

        val summaryAt90 = RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = 0.90,
            nowMillis = now,
            timeZone = tz
        )
        assertEquals(1.0, summaryAt90.last7Days.trueRetention!!, 1e-6)
        assertEquals(0.90, summaryAt90.last30Days.trueRetention!!, 1e-6)
        assertEquals(10.0 / 15.0, summaryAt90.allTime.trueRetention!!, 1e-6)
        // Primary metric uses 30-day window -> 90% vs 90% target = ON_TARGET
        assertEquals(0.90, summaryAt90.primaryTrueRetention!!, 1e-6)
        assertEquals(RetentionInsightStatus.ON_TARGET, summaryAt90.insightStatus)
        assertTrue(summaryAt90.insightMessage.contains("~90%"))

        // Same 90% 30-day retention against 85% desired target -> delta +5% > 3% tolerance => ABOVE_TARGET
        val summaryAt85 = RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = 0.85,
            nowMillis = now,
            timeZone = tz
        )
        assertEquals(RetentionInsightStatus.ABOVE_TARGET, summaryAt85.insightStatus)
        assertTrue(summaryAt85.insightMessage.contains("Cao hơn mục tiêu"))
    }

    @Test
    fun `computes per-exercise accuracy sorted weakest-first and 7-day local calendar buckets`() {
        val now = localTimeMillis(2026, Calendar.DECEMBER, 5, hour = 15) // Saturday
        val twoDaysAgo = localTimeMillis(2026, Calendar.DECEMBER, 3, hour = 9) // Thursday
        val sixDaysAgo = localTimeMillis(2026, Calendar.NOVEMBER, 29, hour = 21) // Sunday
        val eightDaysAgo = localTimeMillis(2026, Calendar.NOVEMBER, 27, hour = 11) // Outside 7d window

        val logs = listOf(
            // ARTICLE_REFLEX: 1/2 = 50%
            logEntry(reviewedAt = now, rating = ReviewRating.AGAIN.grade, exerciseType = ExerciseTypeKey.ARTICLE_REFLEX),
            logEntry(reviewedAt = now - 1_000L, rating = ReviewRating.GOOD.grade, exerciseType = ExerciseTypeKey.ARTICLE_REFLEX),
            // CLOZE_TYPING: 2/3 = 66.7%
            logEntry(reviewedAt = twoDaysAgo, rating = ReviewRating.GOOD.grade, exerciseType = ExerciseTypeKey.CLOZE_TYPING),
            logEntry(reviewedAt = twoDaysAgo + 1_000L, rating = ReviewRating.HARD.grade, exerciseType = ExerciseTypeKey.CLOZE_TYPING),
            logEntry(reviewedAt = twoDaysAgo + 2_000L, rating = ReviewRating.AGAIN.grade, exerciseType = ExerciseTypeKey.CLOZE_TYPING),
            // FLASHCARD: 2/2 = 100%
            logEntry(reviewedAt = sixDaysAgo, rating = ReviewRating.GOOD.grade, exerciseType = ExerciseTypeKey.FLASHCARD),
            logEntry(reviewedAt = eightDaysAgo, rating = ReviewRating.EASY.grade, exerciseType = ExerciseTypeKey.FLASHCARD)
        )

        val summary = RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = 0.90,
            nowMillis = now,
            timeZone = tz
        )

        // Sorted weakest -> strongest
        assertEquals(
            listOf(
                ExerciseTypeKey.ARTICLE_REFLEX,
                ExerciseTypeKey.CLOZE_TYPING,
                ExerciseTypeKey.FLASHCARD
            ),
            summary.exerciseAccuracies.map { it.exerciseType }
        )
        assertEquals(listOf("Mạo từ", "Điền từ", "Lật thẻ"), summary.exerciseAccuracies.map { it.label })
        assertEquals(0.5, summary.exerciseAccuracies[0].accuracy, 1e-6)
        assertEquals(2.0 / 3.0, summary.exerciseAccuracies[1].accuracy, 1e-6)
        assertEquals(1.0, summary.exerciseAccuracies[2].accuracy, 1e-6)

        // Verify all 8 exercise labels (including Step 2/5 ConjugationTyping & PrepositionFill)
        assertEquals("Chia động từ", RetentionAnalytics.exerciseTypeLabel(ExerciseTypeKey.CONJUGATION_TYPING))
        assertEquals("Giới từ", RetentionAnalytics.exerciseTypeLabel(ExerciseTypeKey.PREPOSITION_FILL))
        assertEquals("Gõ từ", RetentionAnalytics.exerciseTypeLabel(ExerciseTypeKey.DIRECT_TYPING))
        assertEquals("Giống", RetentionAnalytics.exerciseTypeLabel(ExerciseTypeKey.GENDER_REFLEX))
        assertEquals("Trắc nghiệm", RetentionAnalytics.exerciseTypeLabel(ExerciseTypeKey.MULTIPLE_CHOICE))

        // Verify 7-day calendar buckets: Nov 29 .. Dec 5
        assertEquals(7, summary.dailyVolumesLast7Days.size)
        assertEquals("2026-11-29", summary.dailyVolumesLast7Days[0].dateKey)
        assertEquals("CN", summary.dailyVolumesLast7Days[0].dayLabel)
        assertEquals(1, summary.dailyVolumesLast7Days[0].reviewCount)
        assertFalse(summary.dailyVolumesLast7Days[0].isToday)

        assertEquals("2026-12-03", summary.dailyVolumesLast7Days[4].dateKey)
        assertEquals("T5", summary.dailyVolumesLast7Days[4].dayLabel)
        assertEquals(3, summary.dailyVolumesLast7Days[4].reviewCount)

        assertEquals("2026-12-05", summary.dailyVolumesLast7Days[6].dateKey)
        assertEquals("T7", summary.dailyVolumesLast7Days[6].dayLabel)
        assertEquals(2, summary.dailyVolumesLast7Days[6].reviewCount)
        assertTrue(summary.dailyVolumesLast7Days[6].isToday)
    }

    @Test
    fun `aggregates CONJUGATION_TYPING and PREPOSITION_FILL accuracy rows cleanly`() {
        val now = localTimeMillis(2026, Calendar.DECEMBER, 5)
        val logs = listOf(
            // CONJUGATION_TYPING: 1/2 = 50%
            logEntry(reviewedAt = now - 1_000L, rating = ReviewRating.AGAIN.grade, exerciseType = ExerciseTypeKey.CONJUGATION_TYPING),
            logEntry(reviewedAt = now - 2_000L, rating = ReviewRating.GOOD.grade, exerciseType = ExerciseTypeKey.CONJUGATION_TYPING),
            // PREPOSITION_FILL: 3/4 = 75%
            logEntry(reviewedAt = now - 3_000L, rating = ReviewRating.GOOD.grade, exerciseType = ExerciseTypeKey.PREPOSITION_FILL),
            logEntry(reviewedAt = now - 4_000L, rating = ReviewRating.HARD.grade, exerciseType = ExerciseTypeKey.PREPOSITION_FILL),
            logEntry(reviewedAt = now - 5_000L, rating = ReviewRating.EASY.grade, exerciseType = ExerciseTypeKey.PREPOSITION_FILL),
            logEntry(reviewedAt = now - 6_000L, rating = ReviewRating.AGAIN.grade, exerciseType = ExerciseTypeKey.PREPOSITION_FILL)
        )

        val summary = RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = 0.90,
            nowMillis = now,
            timeZone = tz
        )

        assertEquals(2, summary.exerciseAccuracies.size)
        assertEquals(ExerciseTypeKey.CONJUGATION_TYPING, summary.exerciseAccuracies[0].exerciseType)
        assertEquals("Chia động từ", summary.exerciseAccuracies[0].label)
        assertEquals(1, summary.exerciseAccuracies[0].passed)
        assertEquals(2, summary.exerciseAccuracies[0].total)
        assertEquals(0.50, summary.exerciseAccuracies[0].accuracy, 1e-6)

        assertEquals(ExerciseTypeKey.PREPOSITION_FILL, summary.exerciseAccuracies[1].exerciseType)
        assertEquals("Giới từ", summary.exerciseAccuracies[1].label)
        assertEquals(3, summary.exerciseAccuracies[1].passed)
        assertEquals(4, summary.exerciseAccuracies[1].total)
        assertEquals(0.75, summary.exerciseAccuracies[1].accuracy, 1e-6)
    }
}
