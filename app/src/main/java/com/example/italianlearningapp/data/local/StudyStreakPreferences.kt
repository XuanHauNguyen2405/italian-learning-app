package com.example.italianlearningapp.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.TimeZone

data class StudyStreakState(
    val currentStreak: Int = 0,
    val reviewedTodayCount: Int = 0,
    val lastReviewDayKey: Long = -1L
)

class StudyStreakPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _streakState = MutableStateFlow(readState())
    val streakState: StateFlow<StudyStreakState> = _streakState.asStateFlow()

    fun refresh(nowMillis: Long = System.currentTimeMillis()) {
        _streakState.value = readState(nowMillis)
    }

    fun recordReviewCompleted(nowMillis: Long = System.currentTimeMillis()): StudyStreakState {
        val todayDayNumber = localDayNumber(nowMillis)
        val storedLastDay = prefs.getLong(KEY_LAST_REVIEW_DAY, -1L)
        val storedStreak = prefs.getInt(KEY_STREAK_COUNT, 0)
        val storedTodayCount = prefs.getInt(KEY_TODAY_COUNT, 0)

        val newStreak: Int
        val newTodayCount: Int

        when {
            storedLastDay == todayDayNumber -> {
                newStreak = maxOf(1, storedStreak)
                newTodayCount = storedTodayCount + 1
            }

            storedLastDay == todayDayNumber - 1L -> {
                newStreak = maxOf(1, storedStreak) + 1
                newTodayCount = 1
            }

            else -> {
                newStreak = 1
                newTodayCount = 1
            }
        }

        prefs.edit {
            putInt(KEY_STREAK_COUNT, newStreak)
            putLong(KEY_LAST_REVIEW_DAY, todayDayNumber)
            putInt(KEY_TODAY_COUNT, newTodayCount)
        }

        val updated = StudyStreakState(
            currentStreak = newStreak,
            reviewedTodayCount = newTodayCount,
            lastReviewDayKey = todayDayNumber
        )
        _streakState.value = updated
        return updated
    }

    private fun readState(nowMillis: Long = System.currentTimeMillis()): StudyStreakState {
        val todayDayNumber = localDayNumber(nowMillis)
        val storedLastDay = prefs.getLong(KEY_LAST_REVIEW_DAY, -1L)
        val storedStreak = prefs.getInt(KEY_STREAK_COUNT, 0)
        val storedTodayCount = prefs.getInt(KEY_TODAY_COUNT, 0)

        val effectiveStreak = when {
            storedLastDay == todayDayNumber -> storedStreak
            storedLastDay == todayDayNumber - 1L -> storedStreak
            else -> 0
        }
        val effectiveTodayCount = if (storedLastDay == todayDayNumber) storedTodayCount else 0

        return StudyStreakState(
            currentStreak = effectiveStreak,
            reviewedTodayCount = effectiveTodayCount,
            lastReviewDayKey = storedLastDay
        )
    }

    companion object {
        private const val PREFS_NAME = "italian_study_streak_prefs"
        private const val KEY_STREAK_COUNT = "streak_count"
        private const val KEY_LAST_REVIEW_DAY = "last_review_day"
        private const val KEY_TODAY_COUNT = "today_review_count"
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

        internal fun localDayNumber(
            nowMillis: Long,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val calendar = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val offset = timeZone.getOffset(calendar.timeInMillis)
            return (calendar.timeInMillis + offset) / MILLIS_PER_DAY
        }
    }
}
