package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsSchedulerTest {

    private val fixedNow = 1_700_000_000_000L

    private fun newProgress(
        repetitions: Int = 0,
        easeFactor: Float = 2.5f,
        intervalDays: Int = 0,
        rememberCount: Int = 0,
        forgetCount: Int = 0
    ) = SrsProgressEntity(
        wordId = 1L,
        repetitions = repetitions,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        nextReviewAt = fixedNow,
        lastReviewedAt = null,
        rememberCount = rememberCount,
        forgetCount = forgetCount
    )

    @Test
    fun `forgot shortens reminder delay as forgetCount grows and clamps ease factor`() {
        val firstForgot = SrsScheduler.schedule(
            newProgress(repetitions = 3, easeFactor = 2.5f, intervalDays = 10),
            ReviewRating.AGAIN,
            fixedNow
        )
        assertEquals(1, firstForgot.forgetCount)
        assertEquals(0, firstForgot.repetitions)
        assertEquals(2.25f, firstForgot.easeFactor, 0.001f)
        assertEquals(fixedNow + SrsScheduler.TEN_MINUTES_MS, firstForgot.nextReviewAt)

        val secondForgot = SrsScheduler.schedule(firstForgot, ReviewRating.AGAIN, fixedNow)
        assertEquals(2, secondForgot.forgetCount)
        assertEquals(2.0f, secondForgot.easeFactor, 0.001f)
        assertEquals(fixedNow + SrsScheduler.FIVE_MINUTES_MS, secondForgot.nextReviewAt)

        val thirdForgot = SrsScheduler.schedule(
            secondForgot.copy(easeFactor = 1.4f),
            ReviewRating.AGAIN,
            fixedNow
        )
        assertEquals(3, thirdForgot.forgetCount)
        assertEquals(SrsScheduler.MIN_EASE_FACTOR, thirdForgot.easeFactor, 0.001f)
        assertEquals(fixedNow + SrsScheduler.THREE_MINUTES_MS, thirdForgot.nextReviewAt)
    }

    @Test
    fun `high-remember progression expands intervals faster 1d then 4d then scaled by retentionRatio`() {
        val first = SrsScheduler.schedule(newProgress(), ReviewRating.GOOD, fixedNow)
        assertEquals(1, first.rememberCount)
        assertEquals(1, first.repetitions)
        assertEquals(1, first.intervalDays)
        assertEquals(2.6f, first.easeFactor, 0.001f)
        assertEquals(fixedNow + SrsScheduler.ONE_DAY_MS, first.nextReviewAt)

        val t2 = fixedNow + SrsScheduler.ONE_DAY_MS
        val second = SrsScheduler.schedule(first, ReviewRating.GOOD, t2)
        assertEquals(2, second.rememberCount)
        assertEquals(2, second.repetitions)
        assertEquals(4, second.intervalDays)
        assertEquals(2.7f, second.easeFactor, 0.001f)
        assertEquals(t2 + 4 * SrsScheduler.ONE_DAY_MS, second.nextReviewAt)

        val t3 = t2 + 4 * SrsScheduler.ONE_DAY_MS
        val third = SrsScheduler.schedule(second, ReviewRating.GOOD, t3)
        assertEquals(3, third.rememberCount)
        assertEquals(3, third.repetitions)
        assertEquals(2.8f, third.easeFactor, 0.001f)
        // ratio = (3+1)/(0+1) -> coerced 1.4f; 4 * 2.8 * 1.4 = 15.68 -> 16 days
        assertEquals(16, third.intervalDays)
        assertEquals(t3 + 16 * SrsScheduler.ONE_DAY_MS, third.nextReviewAt)
    }

    @Test
    fun `high-forget word gets short intraday reinforcement on remembered before scaling up`() {
        val heavilyForgotten = newProgress(
            repetitions = 0,
            easeFactor = 1.75f,
            intervalDays = 0,
            rememberCount = 0,
            forgetCount = 3
        )

        // First remember on forgetCount == 3 -> 4 hours
        val firstRemember = SrsScheduler.schedule(heavilyForgotten, ReviewRating.GOOD, fixedNow)
        assertEquals(1, firstRemember.rememberCount)
        assertEquals(1, firstRemember.repetitions)
        assertEquals(0, firstRemember.intervalDays)
        assertEquals(fixedNow + SrsScheduler.FOUR_HOURS_MS, firstRemember.nextReviewAt)

        // Second remember (forgetCount 3 > rememberCount 2) -> short 1-day reinforcement
        val t2 = fixedNow + SrsScheduler.FOUR_HOURS_MS
        val secondRemember = SrsScheduler.schedule(firstRemember, ReviewRating.GOOD, t2)
        assertEquals(2, secondRemember.rememberCount)
        assertEquals(2, secondRemember.repetitions)
        assertEquals(1, secondRemember.intervalDays)
        assertEquals(t2 + SrsScheduler.ONE_DAY_MS, secondRemember.nextReviewAt)

        // Mildly forgotten (forgetCount == 2, rememberCount == 0) -> 12 hours on first remember
        val mildlyForgotten = newProgress(
            repetitions = 0,
            easeFactor = 2.0f,
            intervalDays = 0,
            rememberCount = 0,
            forgetCount = 2
        )
        val recoverMild = SrsScheduler.schedule(mildlyForgotten, ReviewRating.GOOD, fixedNow)
        assertEquals(fixedNow + SrsScheduler.TWELVE_HOURS_MS, recoverMild.nextReviewAt)
    }

    @Test
    fun `high-remember word gets much longer interval than high-forget word at same repetition`() {
        val strongWord = newProgress(
            repetitions = 2,
            easeFactor = 2.6f,
            intervalDays = 4,
            rememberCount = 5,
            forgetCount = 0
        )
        val weakWord = newProgress(
            repetitions = 2,
            easeFactor = 1.8f,
            intervalDays = 4,
            rememberCount = 1,
            forgetCount = 4
        )

        val strongNext = SrsScheduler.schedule(strongWord, ReviewRating.GOOD, fixedNow)
        val weakNext = SrsScheduler.schedule(weakWord, ReviewRating.GOOD, fixedNow)

        assertTrue(strongNext.intervalDays > weakNext.intervalDays * 2)
    }

    @Test
    fun `previewSwipeIntervals returns Vietnamese short and stamp labels`() {
        val struggling = newProgress(
            repetitions = 0,
            easeFactor = 1.75f,
            intervalDays = 0,
            rememberCount = 0,
            forgetCount = 3
        )
        val strugglingPreview = SrsScheduler.previewSwipeIntervals(struggling, fixedNow)
        assertEquals("3p", strugglingPreview.forgotShort)
        assertEquals("+3 phút", strugglingPreview.forgotLong)
        assertEquals("4g", strugglingPreview.rememberedShort)
        assertEquals("+4 giờ", strugglingPreview.rememberedLong)

        val strongSecondReview = newProgress(
            repetitions = 1,
            easeFactor = 2.6f,
            intervalDays = 1,
            rememberCount = 2,
            forgetCount = 0
        )
        val strongPreview = SrsScheduler.previewSwipeIntervals(strongSecondReview, fixedNow)
        assertEquals("10p", strongPreview.forgotShort)
        assertEquals("+10 phút", strongPreview.forgotLong)
        assertEquals("4n", strongPreview.rememberedShort)
        assertEquals("+4 ngày", strongPreview.rememberedLong)
    }

    @Test
    fun `isStruggling flags words with forgetCount at least 2 and greater than rememberCount`() {
        assertFalse(SrsScheduler.isStruggling(newProgress(rememberCount = 0, forgetCount = 1)))
        assertFalse(SrsScheduler.isStruggling(newProgress(rememberCount = 2, forgetCount = 2)))
        assertTrue(SrsScheduler.isStruggling(newProgress(rememberCount = 1, forgetCount = 2)))
        assertTrue(SrsScheduler.isStruggling(newProgress(rememberCount = 2, forgetCount = 5)))
    }
}
