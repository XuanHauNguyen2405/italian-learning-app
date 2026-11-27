package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsSchedulerTest {

    private val fixedNow = 1_700_000_000_000L

    private fun newProgress(
        repetitions: Int = 0,
        easeFactor: Float = 2.5f,
        intervalDays: Int = 0
    ) = SrsProgressEntity(
        wordId = 1L,
        repetitions = repetitions,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        nextReviewAt = fixedNow,
        lastReviewedAt = null
    )

    @Test
    fun `again resets repetitions and schedules 10 minutes later`() {
        val progress = newProgress(repetitions = 3, easeFactor = 2.5f, intervalDays = 15)

        val result = SrsScheduler.schedule(progress, ReviewRating.AGAIN, fixedNow)

        assertEquals(0, result.repetitions)
        assertEquals(0, result.intervalDays)
        assertEquals(fixedNow + SrsScheduler.TEN_MINUTES_MS, result.nextReviewAt)
        assertEquals(fixedNow, result.lastReviewedAt)
    }

    @Test
    fun `hard on new word schedules at least 1 day and lowers ease factor`() {
        val progress = newProgress(repetitions = 0, easeFactor = 2.5f, intervalDays = 0)

        val result = SrsScheduler.schedule(progress, ReviewRating.HARD, fixedNow)

        assertEquals(1, result.repetitions)
        assertEquals(1, result.intervalDays)
        assertEquals(fixedNow + SrsScheduler.ONE_DAY_MS, result.nextReviewAt)
        assertTrue(result.easeFactor < progress.easeFactor)
        assertTrue(result.easeFactor >= SrsScheduler.MIN_EASE_FACTOR)
    }

    @Test
    fun `hard multiplies existing interval by 1_2 and clamps ease factor at 1_3`() {
        val progress = newProgress(repetitions = 2, easeFactor = 1.35f, intervalDays = 10)

        val result = SrsScheduler.schedule(progress, ReviewRating.HARD, fixedNow)

        assertEquals(12, result.intervalDays)
        assertEquals(SrsScheduler.MIN_EASE_FACTOR, result.easeFactor, 0.0001f)
        assertEquals(fixedNow + 12 * SrsScheduler.ONE_DAY_MS, result.nextReviewAt)
    }

    @Test
    fun `good follows standard SM-2 progression 1 day then 6 days then interval times ease`() {
        val first = SrsScheduler.schedule(newProgress(), ReviewRating.GOOD, fixedNow)
        assertEquals(1, first.repetitions)
        assertEquals(1, first.intervalDays)
        assertEquals(fixedNow + SrsScheduler.ONE_DAY_MS, first.nextReviewAt)

        val secondTime = fixedNow + SrsScheduler.ONE_DAY_MS
        val second = SrsScheduler.schedule(first, ReviewRating.GOOD, secondTime)
        assertEquals(2, second.repetitions)
        assertEquals(6, second.intervalDays)
        assertEquals(secondTime + 6 * SrsScheduler.ONE_DAY_MS, second.nextReviewAt)

        val thirdTime = secondTime + 6 * SrsScheduler.ONE_DAY_MS
        val third = SrsScheduler.schedule(second, ReviewRating.GOOD, thirdTime)
        assertEquals(3, third.repetitions)
        assertEquals(15, third.intervalDays) // 6 * 2.5 = 15
        assertEquals(thirdTime + 15 * SrsScheduler.ONE_DAY_MS, third.nextReviewAt)
    }

    @Test
    fun `easy schedules min 4 days on first review and increases ease factor`() {
        val progress = newProgress(repetitions = 0, easeFactor = 2.5f, intervalDays = 0)

        val result = SrsScheduler.schedule(progress, ReviewRating.EASY, fixedNow)

        assertEquals(1, result.repetitions)
        assertEquals(4, result.intervalDays)
        assertEquals(fixedNow + 4 * SrsScheduler.ONE_DAY_MS, result.nextReviewAt)
        assertTrue(result.easeFactor > progress.easeFactor)
    }

    @Test
    fun `easy multiplies interval by easeFactor and 1_3 on mature cards`() {
        val progress = newProgress(repetitions = 2, easeFactor = 2.5f, intervalDays = 6)

        val result = SrsScheduler.schedule(progress, ReviewRating.EASY, fixedNow)

        // 6 * 2.5 * 1.3 = 19.5 -> 20 days
        assertEquals(3, result.repetitions)
        assertEquals(20, result.intervalDays)
        assertTrue(result.easeFactor > progress.easeFactor)
        assertEquals(fixedNow + 20 * SrsScheduler.ONE_DAY_MS, result.nextReviewAt)
    }

    @Test
    fun `previewIntervals returns Vietnamese labels for new and mature progress`() {
        val newCard = newProgress(repetitions = 0, easeFactor = 2.5f, intervalDays = 0)
        val newPreviews = SrsScheduler.previewIntervals(newCard, fixedNow)

        assertEquals("10p", newPreviews[ReviewRating.AGAIN])
        assertEquals("1n", newPreviews[ReviewRating.HARD])
        assertEquals("1n", newPreviews[ReviewRating.GOOD])
        assertEquals("4n", newPreviews[ReviewRating.EASY])

        val secondReviewCard = newProgress(repetitions = 1, easeFactor = 2.5f, intervalDays = 1)
        val secondPreviews = SrsScheduler.previewIntervals(secondReviewCard, fixedNow)

        assertEquals("10p", secondPreviews[ReviewRating.AGAIN])
        assertEquals("1n", secondPreviews[ReviewRating.HARD])
        assertEquals("6n", secondPreviews[ReviewRating.GOOD])
        assertEquals("7n", secondPreviews[ReviewRating.EASY])

        val matureCard = newProgress(repetitions = 3, easeFactor = 2.5f, intervalDays = 15)
        val maturePreviews = SrsScheduler.previewIntervals(matureCard, fixedNow)

        assertEquals("10p", maturePreviews[ReviewRating.AGAIN])
        assertEquals("18n", maturePreviews[ReviewRating.HARD])
        assertEquals("1th", maturePreviews[ReviewRating.GOOD]) // 38 days -> 1th
        assertEquals("2th", maturePreviews[ReviewRating.EASY]) // 49 days -> 2th
    }
}
