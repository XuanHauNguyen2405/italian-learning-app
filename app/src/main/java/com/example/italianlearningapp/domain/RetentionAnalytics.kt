package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogEntity
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class RetentionInsightStatus {
    INSUFFICIENT_DATA,
    ON_TARGET,
    ABOVE_TARGET,
    BELOW_TARGET
}

data class RetentionWindowStats(
    val trueRetention: Double?,
    val reviewStatePassed: Int,
    val reviewStateTotal: Int,
    val totalReviews: Int
)

data class ExerciseAccuracyStat(
    val exerciseType: String,
    val label: String,
    val passed: Int,
    val total: Int,
    val accuracy: Double
)

data class DailyReviewVolume(
    val dateKey: String,
    val dayLabel: String,
    val isToday: Boolean,
    val reviewCount: Int
)

data class RetentionAnalyticsSummary(
    val last7Days: RetentionWindowStats = RetentionWindowStats(null, 0, 0, 0),
    val last30Days: RetentionWindowStats = RetentionWindowStats(null, 0, 0, 0),
    val allTime: RetentionWindowStats = RetentionWindowStats(null, 0, 0, 0),
    val desiredRetention: Double = SrsScheduler.DEFAULT_DESIRED_RETENTION,
    val primaryTrueRetention: Double? = null,
    val remainingSamplesNeeded: Int = RetentionAnalytics.MIN_TRUE_RETENTION_SAMPLES,
    val insightStatus: RetentionInsightStatus = RetentionInsightStatus.INSUFFICIENT_DATA,
    val insightMessage: String = "Chưa đủ dữ liệu — cần thêm ${RetentionAnalytics.MIN_TRUE_RETENTION_SAMPLES} lượt ôn thẻ đã học.",
    val exerciseAccuracies: List<ExerciseAccuracyStat> = emptyList(),
    val dailyVolumesLast7Days: List<DailyReviewVolume> = emptyList()
)

/**
 * Pure, offline FSRS True Retention & Active Recall accuracy analytics calculator.
 * Uses API 24+ safe [Calendar] / [TimeZone] arithmetic (no `java.time`).
 */
object RetentionAnalytics {

    const val MIN_TRUE_RETENTION_SAMPLES = 5
    const val TARGET_TOLERANCE = 0.03
    const val SEVEN_DAYS_MS = 7L * SrsScheduler.ONE_DAY_MS
    const val THIRTY_DAYS_MS = 30L * SrsScheduler.ONE_DAY_MS

    fun isPassingRating(rating: Int): Boolean = rating >= ReviewRating.HARD.grade

    fun exerciseTypeLabel(exerciseType: String): String = when (exerciseType) {
        ExerciseTypeKey.CONJUGATION_TYPING -> "Chia động từ"
        ExerciseTypeKey.PREPOSITION_FILL -> "Giới từ"
        ExerciseTypeKey.CLOZE_TYPING -> "Điền từ"
        ExerciseTypeKey.DIRECT_TYPING -> "Gõ từ"
        ExerciseTypeKey.ARTICLE_REFLEX -> "Mạo từ"
        ExerciseTypeKey.GENDER_REFLEX -> "Giống"
        ExerciseTypeKey.MULTIPLE_CHOICE -> "Trắc nghiệm"
        ExerciseTypeKey.FLASHCARD -> "Lật thẻ"
        else -> exerciseType
    }

    fun compute(
        logs: List<ReviewLogEntity>,
        desiredRetention: Double = SrsScheduler.DEFAULT_DESIRED_RETENTION,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RetentionAnalyticsSummary {
        val clampedTarget = SrsScheduler.clampDesiredRetention(desiredRetention)
        val since7d = nowMillis - SEVEN_DAYS_MS
        val since30d = nowMillis - THIRTY_DAYS_MS

        val logs7d = logs.filter { it.reviewedAt >= since7d }
        val logs30d = logs.filter { it.reviewedAt >= since30d }

        val stats7d = computeWindowStats(logs7d)
        val stats30d = computeWindowStats(logs30d)
        val statsAll = computeWindowStats(logs)

        // Compare 30-day True Retention (or 7-day / all-time fallback) against FSRS target
        val primaryRetention = stats30d.trueRetention
            ?: stats7d.trueRetention
            ?: statsAll.trueRetention

        val targetPercent = (clampedTarget * 100.0).roundToInt()
        val remainingSamplesNeeded = if (primaryRetention == null) {
            (MIN_TRUE_RETENTION_SAMPLES - statsAll.reviewStateTotal).coerceAtLeast(1)
        } else {
            0
        }

        val (status, message) = if (primaryRetention == null) {
            RetentionInsightStatus.INSUFFICIENT_DATA to
                "Chưa đủ dữ liệu — cần thêm $remainingSamplesNeeded lượt ôn thẻ đã học để tính True Retention."
        } else {
            val delta = primaryRetention - clampedTarget
            when {
                delta > TARGET_TOLERANCE ->
                    RetentionInsightStatus.ABOVE_TARGET to
                        "Cao hơn mục tiêu — bạn có thể hạ nhẹ mức mục tiêu để giảm tải"
                delta < -TARGET_TOLERANCE ->
                    RetentionInsightStatus.BELOW_TARGET to
                        "Thấp hơn mục tiêu — nên tập trung ôn nhóm Từ khó nhớ"
                else ->
                    RetentionInsightStatus.ON_TARGET to
                        "Đang khớp mục tiêu (~${targetPercent}%)"
            }
        }

        val exerciseAccuracies = computeExerciseAccuracies(logs)
        val dailyVolumes = computeDailyVolumesLast7Days(
            logs = logs,
            nowMillis = nowMillis,
            timeZone = timeZone
        )

        return RetentionAnalyticsSummary(
            last7Days = stats7d,
            last30Days = stats30d,
            allTime = statsAll,
            desiredRetention = clampedTarget,
            primaryTrueRetention = primaryRetention,
            remainingSamplesNeeded = remainingSamplesNeeded,
            insightStatus = status,
            insightMessage = message,
            exerciseAccuracies = exerciseAccuracies,
            dailyVolumesLast7Days = dailyVolumes
        )
    }

    /**
     * FSRS True Retention standard: strictly evaluates logs whose card was in `REVIEW` state
     * before the review (`previousState == FsrsState.REVIEW`).
     * Passing ratings: `HARD (2)`, `GOOD (3)`, `EASY (4)`. Failing rating: `AGAIN (1)`.
     * Returns `trueRetention = null` when fewer than [MIN_TRUE_RETENTION_SAMPLES] review-state logs exist.
     */
    fun computeWindowStats(logs: List<ReviewLogEntity>): RetentionWindowStats {
        var reviewStateTotal = 0
        var reviewStatePassed = 0
        for (log in logs) {
            if (log.previousState == FsrsState.REVIEW) {
                reviewStateTotal++
                if (isPassingRating(log.rating)) {
                    reviewStatePassed++
                }
            }
        }
        val trueRetention = if (reviewStateTotal >= MIN_TRUE_RETENTION_SAMPLES) {
            reviewStatePassed.toDouble() / reviewStateTotal.toDouble()
        } else {
            null
        }
        return RetentionWindowStats(
            trueRetention = trueRetention,
            reviewStatePassed = reviewStatePassed,
            reviewStateTotal = reviewStateTotal,
            totalReviews = logs.size
        )
    }

    /**
     * Computes passed vs. total accuracy across all logged reviews grouped by `exerciseType`,
     * sorted from weakest accuracy to strongest so the learner sees weak spots immediately.
     */
    fun computeExerciseAccuracies(logs: List<ReviewLogEntity>): List<ExerciseAccuracyStat> {
        if (logs.isEmpty()) return emptyList()
        val counts = LinkedHashMap<String, Pair<Int, Int>>()
        for (log in logs) {
            val key = log.exerciseType.ifBlank { ExerciseTypeKey.FLASHCARD }
            val (passed, total) = counts[key] ?: (0 to 0)
            val nextPassed = if (isPassingRating(log.rating)) passed + 1 else passed
            counts[key] = nextPassed to (total + 1)
        }
        return counts.entries
            .map { (type, pair) ->
                val (passed, total) = pair
                ExerciseAccuracyStat(
                    exerciseType = type,
                    label = exerciseTypeLabel(type),
                    passed = passed,
                    total = total,
                    accuracy = if (total > 0) passed.toDouble() / total.toDouble() else 0.0
                )
            }
            .sortedWith(
                compareBy<ExerciseAccuracyStat> { it.accuracy }
                    .thenByDescending { it.total }
                    .thenBy { it.exerciseType }
            )
    }

    /**
     * Builds an ordered 7-day local calendar bucket list (oldest day -> today) counting total
     * logged reviews per day.
     */
    fun computeDailyVolumesLast7Days(
        logs: List<ReviewLogEntity>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<DailyReviewVolume> {
        val countsByDateKey = HashMap<String, Int>()
        val scratchCal = Calendar.getInstance(timeZone)
        for (log in logs) {
            val key = formatLocalDateKey(log.reviewedAt, scratchCal)
            countsByDateKey[key] = (countsByDateKey[key] ?: 0) + 1
        }

        val result = ArrayList<DailyReviewVolume>(7)
        for (daysAgo in 6 downTo 0) {
            val dayCal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val key = formatLocalDateKey(dayCal)
            val dayLabel = shortVietnameseDayLabel(dayCal.get(Calendar.DAY_OF_WEEK))
            result += DailyReviewVolume(
                dateKey = key,
                dayLabel = dayLabel,
                isToday = daysAgo == 0,
                reviewCount = countsByDateKey[key] ?: 0
            )
        }
        return result
    }

    internal fun formatLocalDateKey(timestampMillis: Long, cal: Calendar): String {
        cal.timeInMillis = timestampMillis
        return formatLocalDateKey(cal)
    }

    private fun formatLocalDateKey(cal: Calendar): String {
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    private fun shortVietnameseDayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> "T2"
        Calendar.TUESDAY -> "T3"
        Calendar.WEDNESDAY -> "T4"
        Calendar.THURSDAY -> "T5"
        Calendar.FRIDAY -> "T6"
        Calendar.SATURDAY -> "T7"
        Calendar.SUNDAY -> "CN"
        else -> ""
    }
}
