package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import kotlin.math.max
import kotlin.math.roundToInt

enum class ReviewRating {
    AGAIN,
    HARD,
    GOOD,
    EASY
}

object SrsScheduler {

    const val MIN_EASE_FACTOR = 1.3f
    const val DEFAULT_EASE_FACTOR = 2.5f
    const val TEN_MINUTES_MS = 10L * 60L * 1000L
    const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    private const val HARD_EASE_DELTA = -0.15f
    private const val EASY_EASE_DELTA = 0.15f

    fun schedule(
        progress: SrsProgressEntity,
        rating: ReviewRating,
        now: Long = System.currentTimeMillis()
    ): SrsProgressEntity {
        val currentEase = progress.easeFactor.coerceAtLeast(MIN_EASE_FACTOR)

        return when (rating) {
            ReviewRating.AGAIN -> {
                progress.copy(
                    repetitions = 0,
                    easeFactor = currentEase,
                    intervalDays = 0,
                    nextReviewAt = now + TEN_MINUTES_MS,
                    lastReviewedAt = now
                )
            }

            ReviewRating.HARD -> {
                val newIntervalDays = max(1, (progress.intervalDays * 1.2).roundToInt())
                val newEaseFactor = max(MIN_EASE_FACTOR, currentEase + HARD_EASE_DELTA)
                progress.copy(
                    repetitions = progress.repetitions + 1,
                    easeFactor = newEaseFactor,
                    intervalDays = newIntervalDays,
                    nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                    lastReviewedAt = now
                )
            }

            ReviewRating.GOOD -> {
                val newIntervalDays = when (progress.repetitions) {
                    0 -> 1
                    1 -> 6
                    else -> max(1, (progress.intervalDays * currentEase).roundToInt())
                }
                progress.copy(
                    repetitions = progress.repetitions + 1,
                    easeFactor = currentEase,
                    intervalDays = newIntervalDays,
                    nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                    lastReviewedAt = now
                )
            }

            ReviewRating.EASY -> {
                val goodBaseline = when (progress.repetitions) {
                    0 -> 3
                    1 -> 6
                    else -> max(1, (progress.intervalDays * currentEase).roundToInt())
                }
                val computedInterval = (progress.intervalDays * currentEase * 1.3f).roundToInt()
                val newIntervalDays = if (progress.repetitions == 0) {
                    max(4, computedInterval)
                } else {
                    max(goodBaseline + 1, computedInterval)
                }
                val newEaseFactor = currentEase + EASY_EASE_DELTA
                progress.copy(
                    repetitions = progress.repetitions + 1,
                    easeFactor = newEaseFactor,
                    intervalDays = newIntervalDays,
                    nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                    lastReviewedAt = now
                )
            }
        }
    }

    fun previewIntervals(
        progress: SrsProgressEntity,
        now: Long = System.currentTimeMillis()
    ): Map<ReviewRating, String> {
        return ReviewRating.entries.associateWith { rating ->
            val updated = schedule(progress, rating, now)
            formatIntervalLabel(updated.nextReviewAt - now)
        }
    }

    internal fun formatIntervalLabel(durationMs: Long): String {
        if (durationMs < ONE_DAY_MS) {
            val minutes = max(1L, durationMs / (60L * 1000L))
            return "${minutes}p"
        }
        val days = max(1, (durationMs.toDouble() / ONE_DAY_MS).roundToInt())
        return when {
            days < 30 -> "${days}n"
            days < 365 -> "${max(1, (days / 30.0).roundToInt())}th"
            else -> "${max(1, (days / 365.0).roundToInt())}năm"
        }
    }
}
