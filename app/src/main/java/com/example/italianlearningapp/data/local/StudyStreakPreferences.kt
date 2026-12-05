package com.example.italianlearningapp.data.local

import android.content.Context
import android.content.SharedPreferences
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

/**
 * Raw persisted snapshot of [StudyStreakPreferences] captured before a review so an Undo
 * operation can atomically roll back both streak count and daily review counter.
 */
data class StudyStreakSnapshot(
    val streakCount: Int,
    val lastReviewDayKey: Long,
    val reviewedTodayCount: Int
)

internal interface StreakStorage {
    fun getInt(key: String, defaultValue: Int): Int
    fun getLong(key: String, defaultValue: Long): Long
    fun edit(block: StreakStorageEditor.() -> Unit)
}

internal interface StreakStorageEditor {
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun remove(key: String)
}

private class SharedPreferencesStreakStorage(
    private val prefs: SharedPreferences
) : StreakStorage {
    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)
    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)
    override fun edit(block: StreakStorageEditor.() -> Unit) {
        prefs.edit {
            val editor = object : StreakStorageEditor {
                override fun putInt(key: String, value: Int) {
                    this@edit.putInt(key, value)
                }

                override fun putLong(key: String, value: Long) {
                    this@edit.putLong(key, value)
                }

                override fun remove(key: String) {
                    this@edit.remove(key)
                }
            }
            editor.block()
        }
    }
}

class StudyStreakPreferences internal constructor(
    private val storage: StreakStorage,
    private val timeZone: TimeZone = TimeZone.getDefault()
) {

    constructor(context: Context) : this(
        storage = SharedPreferencesStreakStorage(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    private val _streakState = MutableStateFlow(readState())
    val streakState: StateFlow<StudyStreakState> = _streakState.asStateFlow()

    fun refresh(nowMillis: Long = System.currentTimeMillis()) {
        _streakState.value = readState(nowMillis)
    }

    fun captureSnapshot(): StudyStreakSnapshot {
        return StudyStreakSnapshot(
            streakCount = storage.getInt(KEY_STREAK_COUNT, 0),
            lastReviewDayKey = storage.getLong(KEY_LAST_REVIEW_DAY, -1L),
            reviewedTodayCount = storage.getInt(KEY_TODAY_COUNT, 0)
        )
    }

    fun restoreSnapshot(
        snapshot: StudyStreakSnapshot,
        nowMillis: Long = System.currentTimeMillis()
    ): StudyStreakState {
        storage.edit {
            if (snapshot.lastReviewDayKey < 0L && snapshot.streakCount <= 0 && snapshot.reviewedTodayCount <= 0) {
                remove(KEY_STREAK_COUNT)
                remove(KEY_LAST_REVIEW_DAY)
                remove(KEY_TODAY_COUNT)
            } else {
                putInt(KEY_STREAK_COUNT, snapshot.streakCount.coerceAtLeast(0))
                putLong(KEY_LAST_REVIEW_DAY, snapshot.lastReviewDayKey)
                putInt(KEY_TODAY_COUNT, snapshot.reviewedTodayCount.coerceAtLeast(0))
            }
        }
        val restored = readState(nowMillis)
        _streakState.value = restored
        return restored
    }

    fun recordReviewCompleted(nowMillis: Long = System.currentTimeMillis()): StudyStreakState {
        val todayDayNumber = localDayNumber(nowMillis, timeZone)
        val storedLastDay = storage.getLong(KEY_LAST_REVIEW_DAY, -1L)
        val storedStreak = storage.getInt(KEY_STREAK_COUNT, 0)
        val storedTodayCount = storage.getInt(KEY_TODAY_COUNT, 0)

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

        storage.edit {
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
        val todayDayNumber = localDayNumber(nowMillis, timeZone)
        val storedLastDay = storage.getLong(KEY_LAST_REVIEW_DAY, -1L)
        val storedStreak = storage.getInt(KEY_STREAK_COUNT, 0)
        val storedTodayCount = storage.getInt(KEY_TODAY_COUNT, 0)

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
