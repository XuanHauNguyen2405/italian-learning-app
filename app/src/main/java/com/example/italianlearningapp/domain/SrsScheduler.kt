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

data class SwipeIntervalPreview(
    val forgotShort: String,
    val forgotLong: String,
    val rememberedShort: String,
    val rememberedLong: String
)

object SrsScheduler {

    const val MIN_EASE_FACTOR = 1.3f
    const val MAX_EASE_FACTOR = 3.0f
    const val DEFAULT_EASE_FACTOR = 2.5f

    const val THREE_MINUTES_MS = 3L * 60L * 1000L
    const val FIVE_MINUTES_MS = 5L * 60L * 1000L
    const val TEN_MINUTES_MS = 10L * 60L * 1000L
    const val ONE_HOUR_MS = 60L * 60L * 1000L
    const val FOUR_HOURS_MS = 4L * ONE_HOUR_MS
    const val TWELVE_HOURS_MS = 12L * ONE_HOUR_MS
    const val ONE_DAY_MS = 24L * ONE_HOUR_MS

    private const val AGAIN_EASE_DELTA = -0.25f
    private const val GOOD_EASE_DELTA = 0.1f
    private const val HARD_EASE_DELTA = -0.15f
    private const val EASY_EASE_DELTA = 0.15f

    fun retentionRatio(rememberCount: Int, forgetCount: Int): Float {
        return ((rememberCount + 1f) / (forgetCount * 1.5f + 1f)).coerceIn(0.35f, 1.4f)
    }

    fun isStruggling(progress: SrsProgressEntity): Boolean {
        return progress.forgetCount >= 2 && progress.forgetCount > progress.rememberCount
    }

    fun schedule(
        progress: SrsProgressEntity,
        rating: ReviewRating,
        now: Long = System.currentTimeMillis()
    ): SrsProgressEntity {
        val currentEase = progress.easeFactor.coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)

        return when (rating) {
            ReviewRating.AGAIN -> {
                val newForgetCount = progress.forgetCount + 1
                val newEaseFactor = max(MIN_EASE_FACTOR, currentEase + AGAIN_EASE_DELTA)
                val delayMs = when {
                    newForgetCount == 1 -> TEN_MINUTES_MS
                    newForgetCount == 2 -> FIVE_MINUTES_MS
                    else -> THREE_MINUTES_MS
                }
                progress.copy(
                    repetitions = 0,
                    easeFactor = newEaseFactor,
                    intervalDays = 0,
                    nextReviewAt = now + delayMs,
                    lastReviewedAt = now,
                    forgetCount = newForgetCount
                )
            }

            ReviewRating.GOOD -> {
                val newRememberCount = progress.rememberCount + 1
                val newRepetitions = progress.repetitions + 1
                val newEaseFactor = (currentEase + GOOD_EASE_DELTA).coerceAtMost(MAX_EASE_FACTOR)
                val ratio = retentionRatio(
                    rememberCount = newRememberCount,
                    forgetCount = progress.forgetCount
                )

                // Weak word (still forgotten more often than remembered): shorter reinforcement
                if (progress.forgetCount > newRememberCount) {
                    when {
                        progress.forgetCount >= 3 && newRepetitions == 1 -> {
                            progress.copy(
                                repetitions = newRepetitions,
                                easeFactor = newEaseFactor,
                                intervalDays = 0,
                                nextReviewAt = now + FOUR_HOURS_MS,
                                lastReviewedAt = now,
                                rememberCount = newRememberCount
                            )
                        }

                        newRepetitions == 1 -> {
                            progress.copy(
                                repetitions = newRepetitions,
                                easeFactor = newEaseFactor,
                                intervalDays = 0,
                                nextReviewAt = now + TWELVE_HOURS_MS,
                                lastReviewedAt = now,
                                rememberCount = newRememberCount
                            )
                        }

                        else -> {
                            val baseDays = when (newRepetitions) {
                                2 -> 2
                                else -> max(1, (max(1, progress.intervalDays) * newEaseFactor).roundToInt())
                            }
                            val newIntervalDays = max(1, (baseDays * ratio).roundToInt())
                            progress.copy(
                                repetitions = newRepetitions,
                                easeFactor = newEaseFactor,
                                intervalDays = newIntervalDays,
                                nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                                lastReviewedAt = now,
                                rememberCount = newRememberCount
                            )
                        }
                    }
                } else {
                    // Well-known / recovering word (rememberCount >= forgetCount): expand faster
                    val newIntervalDays = when (newRepetitions) {
                        1 -> 1
                        2 -> 4
                        else -> {
                            val baseInterval = max(1, progress.intervalDays)
                            max(1, (baseInterval * newEaseFactor * ratio).roundToInt())
                        }
                    }
                    progress.copy(
                        repetitions = newRepetitions,
                        easeFactor = newEaseFactor,
                        intervalDays = newIntervalDays,
                        nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                        lastReviewedAt = now,
                        rememberCount = newRememberCount
                    )
                }
            }

            ReviewRating.HARD -> {
                val newRememberCount = progress.rememberCount + 1
                val newIntervalDays = max(1, (progress.intervalDays * 1.2).roundToInt())
                val newEaseFactor = max(MIN_EASE_FACTOR, currentEase + HARD_EASE_DELTA)
                progress.copy(
                    repetitions = progress.repetitions + 1,
                    easeFactor = newEaseFactor,
                    intervalDays = newIntervalDays,
                    nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                    lastReviewedAt = now,
                    rememberCount = newRememberCount
                )
            }

            ReviewRating.EASY -> {
                val newRememberCount = progress.rememberCount + 1
                val newEaseFactor = (currentEase + EASY_EASE_DELTA).coerceAtMost(MAX_EASE_FACTOR)
                val ratio = retentionRatio(
                    rememberCount = newRememberCount,
                    forgetCount = progress.forgetCount
                )
                val computedInterval = (max(1, progress.intervalDays) * newEaseFactor * ratio * 1.25f).roundToInt()
                val newIntervalDays = if (progress.repetitions == 0) {
                    max(4, computedInterval)
                } else {
                    max(progress.intervalDays + 2, computedInterval)
                }
                progress.copy(
                    repetitions = progress.repetitions + 1,
                    easeFactor = newEaseFactor,
                    intervalDays = newIntervalDays,
                    nextReviewAt = now + newIntervalDays * ONE_DAY_MS,
                    lastReviewedAt = now,
                    rememberCount = newRememberCount
                )
            }
        }
    }

    fun previewSwipeIntervals(
        progress: SrsProgressEntity,
        now: Long = System.currentTimeMillis()
    ): SwipeIntervalPreview {
        val forgotDuration = schedule(progress, ReviewRating.AGAIN, now).nextReviewAt - now
        val rememberedDuration = schedule(progress, ReviewRating.GOOD, now).nextReviewAt - now
        return SwipeIntervalPreview(
            forgotShort = formatIntervalLabel(forgotDuration),
            forgotLong = formatIntervalStampLabel(forgotDuration),
            rememberedShort = formatIntervalLabel(rememberedDuration),
            rememberedLong = formatIntervalStampLabel(rememberedDuration)
        )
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
        if (durationMs < ONE_HOUR_MS) {
            val minutes = max(1L, (durationMs / 60_000.0).roundToInt().toLong())
            return "${minutes}p"
        }
        if (durationMs < ONE_DAY_MS) {
            val hours = max(1L, (durationMs / ONE_HOUR_MS.toDouble()).roundToInt().toLong())
            return "${hours}g"
        }
        val days = max(1, (durationMs.toDouble() / ONE_DAY_MS).roundToInt())
        return when {
            days < 30 -> "${days}n"
            days < 365 -> "${max(1, (days / 30.0).roundToInt())}th"
            else -> "${max(1, (days / 365.0).roundToInt())}năm"
        }
    }

    internal fun formatIntervalStampLabel(durationMs: Long): String {
        if (durationMs < ONE_HOUR_MS) {
            val minutes = max(1L, (durationMs / 60_000.0).roundToInt().toLong())
            return "+$minutes phút"
        }
        if (durationMs < ONE_DAY_MS) {
            val hours = max(1L, (durationMs / ONE_HOUR_MS.toDouble()).roundToInt().toLong())
            return "+$hours giờ"
        }
        val days = max(1, (durationMs.toDouble() / ONE_DAY_MS).roundToInt())
        return when {
            days < 30 -> "+$days ngày"
            days < 365 -> "+${max(1, (days / 30.0).roundToInt())} tháng"
            else -> "+${max(1, (days / 365.0).roundToInt())} năm"
        }
    }
}
