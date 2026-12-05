package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class ReviewRating(val grade: Int) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4)
}

object FsrsState {
    const val NEW = 0
    const val LEARNING = 1
    const val REVIEW = 2
    const val RELEARNING = 3
}

data class SwipeIntervalPreview(
    val forgotShort: String,
    val forgotLong: String,
    val rememberedShort: String,
    val rememberedLong: String
)

/**
 * Pure Kotlin, offline implementation of the **FSRS-6** (Free Spaced Repetition Scheduler v6)
 * algorithm with mobile-friendly two-phase learning / relearning steps and post-lapse stability
 * preservation.
 */
object SrsScheduler {

    const val MIN_EASE_FACTOR = 1.3f
    const val MAX_EASE_FACTOR = 3.0f
    const val DEFAULT_EASE_FACTOR = 2.5f

    const val DEFAULT_DESIRED_RETENTION = 0.90
    const val MIN_DESIRED_RETENTION = 0.70
    const val MAX_DESIRED_RETENTION = 0.97

    const val MIN_STABILITY = 0.1
    const val MIN_DIFFICULTY = 1.0
    const val MAX_DIFFICULTY = 10.0
    const val MAX_INTERVAL_DAYS = 3650

    const val THREE_MINUTES_MS = 3L * 60L * 1000L
    const val FIVE_MINUTES_MS = 5L * 60L * 1000L
    const val TEN_MINUTES_MS = 10L * 60L * 1000L
    const val RESCUE_BATCH_DELAY_MILLIS = 15L * 60L * 1000L
    const val ONE_HOUR_MS = 60L * 60L * 1000L
    const val FOUR_HOURS_MS = 4L * ONE_HOUR_MS
    const val TWELVE_HOURS_MS = 12L * ONE_HOUR_MS
    const val ONE_DAY_MS = 24L * ONE_HOUR_MS

    const val DEFAULT_COHORT_HOUR = 8
    const val DEFAULT_COHORT_MINUTE = 0

    /**
     * Standard 21 default FSRS-6 model weights:
     * - `w[0]`  (0.2120): Initial stability S0(1) when first rating is AGAIN
     * - `w[1]`  (1.2931): Initial stability S0(2) when first rating is HARD
     * - `w[2]`  (2.3065): Initial stability S0(3) when first rating is GOOD
     * - `w[3]`  (8.2956): Initial stability S0(4) when first rating is EASY
     * - `w[4]`  (6.4133): Initial difficulty baseline intercept D0(1)
     * - `w[5]`  (0.8334): Initial difficulty exponential grade scaling
     * - `w[6]`  (3.0194): Difficulty update delta per grade deviation from GOOD
     * - `w[7]`  (0.0010): Difficulty mean-reversion weight toward D0(4)
     * - `w[8]`  (1.8722): Recall stability log-gain scale (`exp(w[8])`)
     * - `w[9]`  (0.1666): Recall stability power decay exponent (`S^(-w[9])`)
     * - `w[10]` (0.7960): Recall retrievability boost factor (`exp(w[10]*(1-R)) - 1`)
     * - `w[11]` (1.4835): Post-lapse stability base multiplier
     * - `w[12]` (0.0614): Post-lapse difficulty exponent (`D^(-w[12])`)
     * - `w[13]` (0.2629): Post-lapse prior stability exponent (`(S+1)^w[13] - 1`)
     * - `w[14]` (1.6483): Post-lapse retrievability factor (`exp(w[14]*(1-R))`)
     * - `w[15]` (0.6014): HARD penalty multiplier on recall stability gain
     * - `w[16]` (1.8729): EASY bonus multiplier on recall stability gain
     * - `w[17]` (0.5425): Same-day / short-term stability review exponent scale
     * - `w[18]` (0.0912): Same-day / short-term stability grade offset
     * - `w[19]` (0.0658): Same-day / short-term stability damping exponent (`S^(-w[19])`)
     * - `w[20]` (0.1542): Power-law forgetting curve decay exponent
     */
    val W: DoubleArray = doubleArrayOf(
        0.212,
        1.2931,
        2.3065,
        8.2956,
        6.4133,
        0.8334,
        3.0194,
        0.001,
        1.8722,
        0.1666,
        0.796,
        1.4835,
        0.0614,
        0.2629,
        1.6483,
        0.6014,
        1.8729,
        0.5425,
        0.0912,
        0.0658,
        0.1542
    )

    val DECAY: Double = W[20]
    val FACTOR: Double = 0.9.pow(-1.0 / DECAY) - 1.0

    fun clampDesiredRetention(desiredRetention: Double): Double =
        desiredRetention.coerceIn(MIN_DESIRED_RETENTION, MAX_DESIRED_RETENTION)

    /**
     * Power-law forgetting curve: probability of recall after [elapsedDays] at [stability] days.
     * Satisfies `R(0, S) == 1.0` and `R(S, S) == 0.90`.
     */
    fun retrievability(elapsedDays: Double, stability: Double): Double {
        if (stability <= 0.0) return 0.0
        if (elapsedDays <= 0.0) return 1.0
        return (1.0 + FACTOR * elapsedDays / stability).pow(-DECAY).coerceIn(0.0, 1.0)
    }

    /**
     * Inverse forgetting curve: interval in days at which retrievability reaches [desiredRetention].
     * Satisfies `nextInterval(S, 0.90) == S` (within max interval cap).
     */
    fun nextInterval(
        stability: Double,
        desiredRetention: Double = DEFAULT_DESIRED_RETENTION
    ): Double {
        if (stability <= 0.0) return 0.0
        val r = clampDesiredRetention(desiredRetention)
        val raw = (stability / FACTOR) * (r.pow(-1.0 / DECAY) - 1.0)
        return raw.coerceIn(0.0, MAX_INTERVAL_DAYS.toDouble())
    }

    fun initialStability(rating: ReviewRating): Double =
        W[rating.grade - 1].coerceAtLeast(MIN_STABILITY)

    fun initialDifficulty(rating: ReviewRating): Double {
        val g = rating.grade
        return (W[4] - exp(W[5] * (g - 1)) + 1.0).coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
    }

    fun nextDifficulty(currentDifficulty: Double, rating: ReviewRating): Double {
        val d = currentDifficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
        val g = rating.grade
        val deltaD = -W[6] * (g - 3)
        val dLinear = d + deltaD * (10.0 - d) / 9.0
        val d0Easy = initialDifficulty(ReviewRating.EASY)
        return (W[7] * d0Easy + (1.0 - W[7]) * dLinear).coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
    }

    /**
     * Short-term / same-day stability update (`elapsedDays < 1.0`).
     * For `GOOD` and `EASY` (`grade >= 3`), stability never decreases below [stability].
     */
    fun sameDayStability(stability: Double, rating: ReviewRating): Double {
        val s = stability.coerceAtLeast(MIN_STABILITY)
        val g = rating.grade
        var sNext = s * exp(W[17] * (g - 3 + W[18])) * s.pow(-W[19])
        if (g >= ReviewRating.GOOD.grade) {
            sNext = max(sNext, s)
        }
        return sNext.coerceAtLeast(MIN_STABILITY)
    }

    /**
     * Long-term recall stability update (`elapsedDays >= 1.0`, rating in `{HARD, GOOD, EASY}`).
     */
    fun recallStability(
        stability: Double,
        difficulty: Double,
        retrievability: Double,
        rating: ReviewRating
    ): Double {
        val s = stability.coerceAtLeast(MIN_STABILITY)
        val d = difficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
        val r = retrievability.coerceIn(0.0, 1.0)
        val hardPenalty = if (rating == ReviewRating.HARD) W[15] else 1.0
        val easyBonus = if (rating == ReviewRating.EASY) W[16] else 1.0
        val growth = exp(W[8]) *
            (11.0 - d) *
            s.pow(-W[9]) *
            (exp(W[10] * (1.0 - r)) - 1.0) *
            hardPenalty *
            easyBonus
        return (s * (1.0 + growth)).coerceAtLeast(MIN_STABILITY)
    }

    /**
     * Post-lapse stability after forgetting a `REVIEW` card (`AGAIN`).
     * Preserves a calibrated fraction of prior memory stability instead of resetting to day 1.
     */
    fun postLapseStability(
        stability: Double,
        difficulty: Double,
        retrievability: Double
    ): Double {
        val s = stability.coerceAtLeast(MIN_STABILITY)
        val d = difficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
        val r = retrievability.coerceIn(0.0, 1.0)
        val sForgetRaw = W[11] *
            d.pow(-W[12]) *
            ((s + 1.0).pow(W[13]) - 1.0) *
            exp(W[14] * (1.0 - r))
        val sForgetMax = s / exp(W[17] * W[18])
        return min(sForgetRaw, sForgetMax).coerceAtLeast(MIN_STABILITY)
    }

    /**
     * Computes current estimated recall probability `R ∈ [0.0, 1.0]` for [progress] at [nowMillis].
     * Returns `0.0` for brand-new unreviewed cards.
     */
    fun currentRetrievability(
        progress: SrsProgressEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Double {
        val resolved = resolveEffectiveState(progress)
        if (resolved.stability <= 0.0) return 0.0
        val elapsedDays = computeElapsedDays(progress, nowMillis, resolved.stability)
        return retrievability(elapsedDays, resolved.stability)
    }

    /**
     * Flags persistently difficult cards ("Từ khó nhớ" / leeches).
     */
    fun isLeech(progress: SrsProgressEntity): Boolean {
        return progress.lapses >= 4 || (progress.forgetCount >= 4 && progress.fsrsDifficulty >= 8.0)
    }

    fun effectiveStateOf(progress: SrsProgressEntity): Int {
        return resolveEffectiveState(progress).state
    }

    fun isStruggling(progress: SrsProgressEntity): Boolean {
        return isLeech(progress) ||
            (progress.forgetCount >= 2 && progress.forgetCount > progress.rememberCount)
    }

    fun schedule(
        progress: SrsProgressEntity,
        rating: ReviewRating,
        now: Long = System.currentTimeMillis(),
        desiredRetention: Double = DEFAULT_DESIRED_RETENTION
    ): SrsProgressEntity {
        val retention = clampDesiredRetention(desiredRetention)
        val resolved = resolveEffectiveState(progress)
        val outcomes = computeAllRatingOutcomes(
            progress = progress,
            resolved = resolved,
            now = now,
            desiredRetention = retention
        )
        return outcomes.getValue(rating)
    }

    /**
     * Aligns a graduated/remembered `REVIEW` card (`intervalDays >= 1`) to a unified daily cohort
     * anchor on `now + intervalDays` local calendar days:
     * - Uses Quiet Hours end time (`quietHoursEndHour:quietHoursEndMinute`) when Quiet Hours are
     *   enabled, or `08:00` local time otherwise.
     * - Guarantees at least [FOUR_HOURS_MS] from [nowMillis] so late-night reviews never land
     *   minutes away or in the past.
     * - Ensures words remembered in the main session and words recovered from the 15-minute Rescue
     *   Batch on the same day with the same `intervalDays` share one unified cohort timestamp.
     */
    fun alignRememberedCohortTimestamp(
        nowMillis: Long,
        intervalDays: Int,
        quietHoursEnabled: Boolean = false,
        quietHoursEndHour: Int = DEFAULT_COHORT_HOUR,
        quietHoursEndMinute: Int = DEFAULT_COHORT_MINUTE,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (intervalDays <= 0) return nowMillis
        val anchorHour = if (quietHoursEnabled) {
            quietHoursEndHour.coerceIn(0, 23)
        } else {
            DEFAULT_COHORT_HOUR
        }
        val anchorMinute = if (quietHoursEnabled) {
            quietHoursEndMinute.coerceIn(0, 59)
        } else {
            DEFAULT_COHORT_MINUTE
        }
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, intervalDays)
            set(Calendar.HOUR_OF_DAY, anchorHour)
            set(Calendar.MINUTE, anchorMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        while (cal.timeInMillis < nowMillis + FOUR_HOURS_MS) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /**
     * Returns predicted review delay in milliseconds (`nextReviewAt - nowMillis`) for all 4 ratings.
     */
    fun previewIntervals(
        progress: SrsProgressEntity,
        nowMillis: Long = System.currentTimeMillis(),
        desiredRetention: Double = DEFAULT_DESIRED_RETENTION
    ): Map<ReviewRating, Long> {
        val retention = clampDesiredRetention(desiredRetention)
        val resolved = resolveEffectiveState(progress)
        val outcomes = computeAllRatingOutcomes(
            progress = progress,
            resolved = resolved,
            now = nowMillis,
            desiredRetention = retention
        )
        return ReviewRating.entries.associateWith { rating ->
            (outcomes.getValue(rating).nextReviewAt - nowMillis).coerceAtLeast(0L)
        }
    }

    fun previewSwipeIntervals(
        progress: SrsProgressEntity,
        now: Long = System.currentTimeMillis(),
        desiredRetention: Double = DEFAULT_DESIRED_RETENTION
    ): SwipeIntervalPreview {
        val previews = previewIntervals(progress, now, desiredRetention)
        val forgotDuration = previews.getValue(ReviewRating.AGAIN)
        val rememberedDuration = previews.getValue(ReviewRating.GOOD)
        return SwipeIntervalPreview(
            forgotShort = formatRatingIntervalLabel(forgotDuration),
            forgotLong = formatIntervalStampLabel(forgotDuration),
            rememberedShort = formatRatingIntervalLabel(rememberedDuration),
            rememberedLong = formatIntervalStampLabel(rememberedDuration)
        )
    }

    fun formatRatingIntervalLabel(durationMs: Long): String {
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
            days < 30 -> "$days ngày"
            days < 365 -> "${max(1, (days / 30.0).roundToInt())} tháng"
            else -> "${max(1, (days / 365.0).roundToInt())} năm"
        }
    }

    fun formatIntervalStampLabel(durationMs: Long): String {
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

    fun formatStabilityLabel(stabilityDays: Double): String {
        return when {
            stabilityDays <= 0.0 -> "Chưa có"
            stabilityDays < 1.0 -> "< 1 ngày"
            stabilityDays < 30.0 -> {
                val formatted = if (stabilityDays < 10.0) {
                    String.format(Locale.US, "%.1f", stabilityDays)
                } else {
                    "${stabilityDays.roundToInt()}"
                }
                "$formatted ngày"
            }
            stabilityDays < 365.0 -> {
                val months = stabilityDays / 30.0
                val formatted = if (months < 10.0) {
                    String.format(Locale.US, "%.1f", months)
                } else {
                    "${months.roundToInt()}"
                }
                "$formatted tháng"
            }
            else -> {
                val years = stabilityDays / 365.0
                String.format(Locale.US, "%.1f năm", years)
            }
        }
    }

    private data class EffectiveFsrsState(
        val state: Int,
        val stability: Double,
        val difficulty: Double
    )

    private fun resolveEffectiveState(progress: SrsProgressEntity): EffectiveFsrsState {
        // Explicit FSRS state already initialized
        if (progress.fsrsStability > 0.0 && progress.fsrsDifficulty > 0.0) {
            val state = when (progress.fsrsState) {
                FsrsState.LEARNING, FsrsState.REVIEW, FsrsState.RELEARNING -> progress.fsrsState
                else -> if (progress.intervalDays > 0 || progress.repetitions > 0) {
                    FsrsState.REVIEW
                } else {
                    FsrsState.LEARNING
                }
            }
            return EffectiveFsrsState(
                state = state,
                stability = progress.fsrsStability.coerceAtLeast(MIN_STABILITY),
                difficulty = progress.fsrsDifficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
            )
        }

        // Graceful fallback for unbackfilled in-memory legacy progress entities
        if (progress.repetitions > 0 || progress.intervalDays > 0) {
            val fallbackStability = max(progress.intervalDays.toDouble(), 0.5)
            val fallbackDifficulty = (11.0 - (progress.easeFactor.toDouble() - 1.3) * 4.0)
                .coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
            return EffectiveFsrsState(
                state = FsrsState.REVIEW,
                stability = fallbackStability,
                difficulty = fallbackDifficulty
            )
        }

        return EffectiveFsrsState(
            state = FsrsState.NEW,
            stability = 0.0,
            difficulty = 0.0
        )
    }

    private fun computeElapsedDays(
        progress: SrsProgressEntity,
        now: Long,
        effectiveStability: Double
    ): Double {
        val lastReviewedAt = progress.lastReviewedAt
            ?: if (effectiveStability > 0.0) {
                val inferredDays = max(progress.intervalDays.toDouble(), effectiveStability)
                progress.nextReviewAt - (inferredDays * ONE_DAY_MS).roundToLong()
            } else {
                return 0.0
            }
        val elapsedMs = (now - lastReviewedAt).coerceAtLeast(0L)
        return elapsedMs.toDouble() / ONE_DAY_MS.toDouble()
    }

    private fun difficultyToLegacyEase(difficulty: Double): Float {
        return (1.3 + (11.0 - difficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)) / 4.0)
            .toFloat()
            .coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
    }

    /**
     * Computes all 4 rating outcomes together so monotonic interval ordering
     * (`AGAIN < HARD <= GOOD <= EASY`) is guaranteed identically across [schedule] and
     * [previewIntervals].
     */
    private fun computeAllRatingOutcomes(
        progress: SrsProgressEntity,
        resolved: EffectiveFsrsState,
        now: Long,
        desiredRetention: Double
    ): Map<ReviewRating, SrsProgressEntity> {
        return when (resolved.state) {
            FsrsState.NEW -> computeNewOutcomes(progress, now, desiredRetention)
            FsrsState.LEARNING -> computeLearningOutcomes(progress, resolved, now, desiredRetention)
            FsrsState.REVIEW -> computeReviewOutcomes(progress, resolved, now, desiredRetention)
            FsrsState.RELEARNING -> computeRelearningOutcomes(progress, resolved, now, desiredRetention)
            else -> computeNewOutcomes(progress, now, desiredRetention)
        }
    }

    private fun computeNewOutcomes(
        progress: SrsProgressEntity,
        now: Long,
        desiredRetention: Double
    ): Map<ReviewRating, SrsProgressEntity> {
        val sAgain = initialStability(ReviewRating.AGAIN)
        val dAgain = initialDifficulty(ReviewRating.AGAIN)
        val againEntity = progress.copy(
            repetitions = 0,
            easeFactor = difficultyToLegacyEase(dAgain),
            intervalDays = 0,
            nextReviewAt = now + TEN_MINUTES_MS,
            lastReviewedAt = now,
            forgetCount = progress.forgetCount + 1,
            fsrsStability = sAgain,
            fsrsDifficulty = dAgain,
            fsrsState = FsrsState.LEARNING
        )

        val sHard = initialStability(ReviewRating.HARD)
        val dHard = initialDifficulty(ReviewRating.HARD)
        val sGood = initialStability(ReviewRating.GOOD)
        val dGood = initialDifficulty(ReviewRating.GOOD)
        val sEasy = initialStability(ReviewRating.EASY)
        val dEasy = initialDifficulty(ReviewRating.EASY)

        val hardRawDays = max(0.5, nextInterval(sHard, desiredRetention))
        val goodRawDays = max(1, nextInterval(sGood, desiredRetention).roundToInt())
            .coerceAtMost(MAX_INTERVAL_DAYS)
        val easyRawDays = max(1, nextInterval(sEasy, desiredRetention).roundToInt())
            .coerceAtMost(MAX_INTERVAL_DAYS)

        val hardIsIntraday = hardRawDays < 1.0
        val hardDaysInt = if (hardIsIntraday) 0 else hardRawDays.roundToInt().coerceIn(1, MAX_INTERVAL_DAYS)
        val goodDays = if (!hardIsIntraday && goodRawDays < hardDaysInt) {
            hardDaysInt
        } else {
            goodRawDays
        }
        val easyDays = if (easyRawDays <= goodDays) {
            min(MAX_INTERVAL_DAYS, goodDays + 1)
        } else {
            easyRawDays
        }

        val hardDelayMs = if (hardIsIntraday) {
            (hardRawDays * ONE_DAY_MS).roundToLong().coerceAtLeast(TWELVE_HOURS_MS)
        } else {
            hardDaysInt * ONE_DAY_MS
        }

        val hardEntity = progress.copy(
            repetitions = if (hardIsIntraday) 0 else 1,
            easeFactor = difficultyToLegacyEase(dHard),
            intervalDays = hardDaysInt,
            nextReviewAt = now + hardDelayMs,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sHard,
            fsrsDifficulty = dHard,
            fsrsState = if (hardIsIntraday) FsrsState.LEARNING else FsrsState.REVIEW
        )

        val goodEntity = progress.copy(
            repetitions = 1,
            easeFactor = difficultyToLegacyEase(dGood),
            intervalDays = goodDays,
            nextReviewAt = now + goodDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sGood,
            fsrsDifficulty = dGood,
            fsrsState = FsrsState.REVIEW
        )

        val easyEntity = progress.copy(
            repetitions = 1,
            easeFactor = difficultyToLegacyEase(dEasy),
            intervalDays = easyDays,
            nextReviewAt = now + easyDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sEasy,
            fsrsDifficulty = dEasy,
            fsrsState = FsrsState.REVIEW
        )

        return mapOf(
            ReviewRating.AGAIN to againEntity,
            ReviewRating.HARD to hardEntity,
            ReviewRating.GOOD to goodEntity,
            ReviewRating.EASY to easyEntity
        )
    }

    private fun computeLearningOutcomes(
        progress: SrsProgressEntity,
        resolved: EffectiveFsrsState,
        now: Long,
        desiredRetention: Double
    ): Map<ReviewRating, SrsProgressEntity> {
        val s = resolved.stability
        val d = resolved.difficulty
        val elapsedDays = computeElapsedDays(progress, now, s)
        val rNow = retrievability(elapsedDays, s)

        val sAgain = if (elapsedDays < 1.0) {
            sameDayStability(s, ReviewRating.AGAIN)
        } else {
            postLapseStability(s, d, rNow)
        }
        val dAgain = nextDifficulty(d, ReviewRating.AGAIN)
        val againEntity = progress.copy(
            repetitions = 0,
            easeFactor = difficultyToLegacyEase(dAgain),
            intervalDays = 0,
            nextReviewAt = now + TEN_MINUTES_MS,
            lastReviewedAt = now,
            forgetCount = progress.forgetCount + 1,
            fsrsStability = sAgain,
            fsrsDifficulty = dAgain,
            fsrsState = FsrsState.LEARNING
        )

        fun nextS(rating: ReviewRating): Double {
            return if (elapsedDays < 1.0) {
                sameDayStability(s, rating)
            } else {
                recallStability(s, d, rNow, rating)
            }
        }

        val sHard = nextS(ReviewRating.HARD)
        val dHard = nextDifficulty(d, ReviewRating.HARD)
        val sGood = nextS(ReviewRating.GOOD)
        val dGood = nextDifficulty(d, ReviewRating.GOOD)
        val sEasy = nextS(ReviewRating.EASY)
        val dEasy = nextDifficulty(d, ReviewRating.EASY)

        val hardRawDays = max(0.5, nextInterval(sHard, desiredRetention))
        val goodRawDays = max(1, nextInterval(sGood, desiredRetention).roundToInt())
            .coerceAtMost(MAX_INTERVAL_DAYS)
        val easyRawDays = max(1, nextInterval(sEasy, desiredRetention).roundToInt())
            .coerceAtMost(MAX_INTERVAL_DAYS)

        val hardIsIntraday = hardRawDays < 1.0
        val hardDaysInt = if (hardIsIntraday) 0 else hardRawDays.roundToInt().coerceIn(1, MAX_INTERVAL_DAYS)
        val goodDays = if (!hardIsIntraday && goodRawDays < hardDaysInt) {
            hardDaysInt
        } else {
            goodRawDays
        }
        val easyDays = if (easyRawDays <= goodDays) {
            min(MAX_INTERVAL_DAYS, goodDays + 1)
        } else {
            easyRawDays
        }

        val hardDelayMs = if (hardIsIntraday) {
            (hardRawDays * ONE_DAY_MS).roundToLong().coerceAtLeast(TWELVE_HOURS_MS)
        } else {
            hardDaysInt * ONE_DAY_MS
        }

        val hardEntity = progress.copy(
            repetitions = if (hardIsIntraday) 0 else max(1, progress.repetitions + 1),
            easeFactor = difficultyToLegacyEase(dHard),
            intervalDays = hardDaysInt,
            nextReviewAt = now + hardDelayMs,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sHard,
            fsrsDifficulty = dHard,
            fsrsState = if (hardIsIntraday) FsrsState.LEARNING else FsrsState.REVIEW
        )

        val goodEntity = progress.copy(
            repetitions = max(1, progress.repetitions + 1),
            easeFactor = difficultyToLegacyEase(dGood),
            intervalDays = goodDays,
            nextReviewAt = now + goodDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sGood,
            fsrsDifficulty = dGood,
            fsrsState = FsrsState.REVIEW
        )

        val easyEntity = progress.copy(
            repetitions = max(1, progress.repetitions + 1),
            easeFactor = difficultyToLegacyEase(dEasy),
            intervalDays = easyDays,
            nextReviewAt = now + easyDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sEasy,
            fsrsDifficulty = dEasy,
            fsrsState = FsrsState.REVIEW
        )

        return mapOf(
            ReviewRating.AGAIN to againEntity,
            ReviewRating.HARD to hardEntity,
            ReviewRating.GOOD to goodEntity,
            ReviewRating.EASY to easyEntity
        )
    }

    private fun computeReviewOutcomes(
        progress: SrsProgressEntity,
        resolved: EffectiveFsrsState,
        now: Long,
        desiredRetention: Double
    ): Map<ReviewRating, SrsProgressEntity> {
        val s = resolved.stability
        val d = resolved.difficulty
        val elapsedDays = computeElapsedDays(progress, now, s)
        val rNow = retrievability(elapsedDays, s)

        // AGAIN on a REVIEW card -> post-lapse stability preservation + RELEARNING step (10 min)
        val sForget = postLapseStability(s, d, rNow)
        val dAgain = nextDifficulty(d, ReviewRating.AGAIN)
        val againEntity = progress.copy(
            repetitions = 0,
            easeFactor = difficultyToLegacyEase(dAgain),
            intervalDays = 0,
            nextReviewAt = now + TEN_MINUTES_MS,
            lastReviewedAt = now,
            forgetCount = progress.forgetCount + 1,
            fsrsStability = sForget,
            fsrsDifficulty = dAgain,
            fsrsState = FsrsState.RELEARNING,
            lapses = progress.lapses + 1
        )

        fun nextS(rating: ReviewRating): Double {
            return if (elapsedDays < 1.0) {
                sameDayStability(s, rating)
            } else {
                recallStability(s, d, rNow, rating)
            }
        }

        val sHard = nextS(ReviewRating.HARD)
        val dHard = nextDifficulty(d, ReviewRating.HARD)
        val sGood = nextS(ReviewRating.GOOD)
        val dGood = nextDifficulty(d, ReviewRating.GOOD)
        val sEasy = nextS(ReviewRating.EASY)
        val dEasy = nextDifficulty(d, ReviewRating.EASY)

        val rawHardDays = nextInterval(sHard, desiredRetention).roundToInt()
            .coerceIn(1, MAX_INTERVAL_DAYS)
        val rawGoodDays = nextInterval(sGood, desiredRetention).roundToInt()
            .coerceIn(1, MAX_INTERVAL_DAYS)
        val rawEasyDays = nextInterval(sEasy, desiredRetention).roundToInt()
            .coerceIn(1, MAX_INTERVAL_DAYS)

        // Guarantee monotonic ordering HARD <= GOOD <= EASY (+1 day nudge when rounded days collide)
        val hardDays = rawHardDays
        val goodDays = if (rawGoodDays <= hardDays && hardDays < MAX_INTERVAL_DAYS) {
            hardDays + 1
        } else {
            max(hardDays, rawGoodDays)
        }
        val easyDays = if (rawEasyDays <= goodDays && goodDays < MAX_INTERVAL_DAYS) {
            goodDays + 1
        } else {
            max(goodDays, rawEasyDays)
        }

        val nextReps = max(1, progress.repetitions + 1)

        val hardEntity = progress.copy(
            repetitions = nextReps,
            easeFactor = difficultyToLegacyEase(dHard),
            intervalDays = hardDays,
            nextReviewAt = now + hardDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sHard,
            fsrsDifficulty = dHard,
            fsrsState = FsrsState.REVIEW
        )

        val goodEntity = progress.copy(
            repetitions = nextReps,
            easeFactor = difficultyToLegacyEase(dGood),
            intervalDays = goodDays,
            nextReviewAt = now + goodDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sGood,
            fsrsDifficulty = dGood,
            fsrsState = FsrsState.REVIEW
        )

        val easyEntity = progress.copy(
            repetitions = nextReps,
            easeFactor = difficultyToLegacyEase(dEasy),
            intervalDays = easyDays,
            nextReviewAt = now + easyDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sEasy,
            fsrsDifficulty = dEasy,
            fsrsState = FsrsState.REVIEW
        )

        return mapOf(
            ReviewRating.AGAIN to againEntity,
            ReviewRating.HARD to hardEntity,
            ReviewRating.GOOD to goodEntity,
            ReviewRating.EASY to easyEntity
        )
    }

    private fun computeRelearningOutcomes(
        progress: SrsProgressEntity,
        resolved: EffectiveFsrsState,
        now: Long,
        desiredRetention: Double
    ): Map<ReviewRating, SrsProgressEntity> {
        val s = resolved.stability
        val d = resolved.difficulty

        // AGAIN in RELEARNING: keep preserved stability, mildly adjust difficulty, do NOT double-count lapses
        val fullAgainD = nextDifficulty(d, ReviewRating.AGAIN)
        val mildAgainD = (d + (fullAgainD - d) * 0.5).coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY)
        val againEntity = progress.copy(
            repetitions = 0,
            easeFactor = difficultyToLegacyEase(mildAgainD),
            intervalDays = 0,
            nextReviewAt = now + TEN_MINUTES_MS,
            lastReviewedAt = now,
            forgetCount = progress.forgetCount + 1,
            fsrsStability = s,
            fsrsDifficulty = mildAgainD,
            fsrsState = FsrsState.RELEARNING
        )

        // HARD / GOOD / EASY graduate back to REVIEW using preserved stability + same-day update
        val sHard = sameDayStability(s, ReviewRating.HARD)
        val dHard = nextDifficulty(d, ReviewRating.HARD)
        val sGood = sameDayStability(s, ReviewRating.GOOD)
        val dGood = nextDifficulty(d, ReviewRating.GOOD)
        val sEasy = sameDayStability(s, ReviewRating.EASY)
        val dEasy = nextDifficulty(d, ReviewRating.EASY)

        val rawHardDays = nextInterval(sHard, desiredRetention).roundToInt()
            .coerceIn(1, MAX_INTERVAL_DAYS)
        val rawGoodDays = nextInterval(sGood, desiredRetention).roundToInt()
            .coerceIn(1, MAX_INTERVAL_DAYS)
        val rawEasyDays = nextInterval(sEasy, desiredRetention).roundToInt()
            .coerceIn(1, MAX_INTERVAL_DAYS)

        val hardDays = rawHardDays
        val goodDays = if (rawGoodDays < hardDays) {
            hardDays
        } else {
            rawGoodDays
        }
        val easyDays = if (rawEasyDays <= goodDays && goodDays < MAX_INTERVAL_DAYS) {
            goodDays + 1
        } else {
            max(goodDays, rawEasyDays)
        }

        val nextReps = max(1, progress.repetitions + 1)

        val hardEntity = progress.copy(
            repetitions = nextReps,
            easeFactor = difficultyToLegacyEase(dHard),
            intervalDays = hardDays,
            nextReviewAt = now + hardDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sHard,
            fsrsDifficulty = dHard,
            fsrsState = FsrsState.REVIEW
        )

        val goodEntity = progress.copy(
            repetitions = nextReps,
            easeFactor = difficultyToLegacyEase(dGood),
            intervalDays = goodDays,
            nextReviewAt = now + goodDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sGood,
            fsrsDifficulty = dGood,
            fsrsState = FsrsState.REVIEW
        )

        val easyEntity = progress.copy(
            repetitions = nextReps,
            easeFactor = difficultyToLegacyEase(dEasy),
            intervalDays = easyDays,
            nextReviewAt = now + easyDays * ONE_DAY_MS,
            lastReviewedAt = now,
            rememberCount = progress.rememberCount + 1,
            fsrsStability = sEasy,
            fsrsDifficulty = dEasy,
            fsrsState = FsrsState.REVIEW
        )

        return mapOf(
            ReviewRating.AGAIN to againEntity,
            ReviewRating.HARD to hardEntity,
            ReviewRating.GOOD to goodEntity,
            ReviewRating.EASY to easyEntity
        )
    }
}
