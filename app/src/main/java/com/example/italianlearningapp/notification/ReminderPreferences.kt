package com.example.italianlearningapp.notification

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.practice.StudyMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class StudySessionOrder(val key: String, val label: String) {
    REVIEWS_FIRST("REVIEWS_FIRST", "Ôn từ cũ trước"),
    MIXED("MIXED", "Xen kẽ"),
    NEW_FIRST("NEW_FIRST", "Từ mới trước");

    companion object {
        fun fromKey(raw: String?): StudySessionOrder =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: REVIEWS_FIRST
    }
}

data class ReminderTime(
    val hour: Int,
    val minute: Int
) {
    fun format(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    fun toMinutesOfDay(): Int = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
}

data class DesiredRetentionPreset(
    val retention: Double,
    val label: String
)

data class ReminderSettings(
    val notificationsEnabled: Boolean = true,
    val liveCountdownEnabled: Boolean = true,
    val kengSoundEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: ReminderTime = DEFAULT_QUIET_START,
    val quietHoursEnd: ReminderTime = DEFAULT_QUIET_END,
    val studyMode: StudyMode = StudyMode.MIXED,
    val dailyReviewLimit: Int = DEFAULT_DAILY_REVIEW_LIMIT,
    val dailyReviewedDate: String = "",
    val dailyReviewedWordIds: Set<Long> = emptySet(),
    val dailyBonusQuota: Int = 0,
    val dailyNewWordLimit: Int = DEFAULT_DAILY_NEW_WORD_LIMIT,
    val dailyIntroducedNewWordIds: Set<Long> = emptySet(),
    val dailyBonusNewWords: Int = 0,
    val studySessionOrder: StudySessionOrder = DEFAULT_STUDY_SESSION_ORDER,
    val desiredRetention: Double = SrsScheduler.DEFAULT_DESIRED_RETENTION,
    val rescueDelayMinutes: Int = DEFAULT_RESCUE_DELAY_MINUTES,
    val requireCorrectionOnTypingError: Boolean = true,
    val atomicSensePrompts: Boolean = true,
    val showEnglishGloss: Boolean = true,
    val audioReviewDirection: String = DEFAULT_AUDIO_REVIEW_DIRECTION,
    val audioThinkPauseSeconds: Int = DEFAULT_AUDIO_THINK_PAUSE_SECONDS,
    val audioSpeechRate: Float = DEFAULT_AUDIO_SPEECH_RATE,
    val audioIncludeExample: Boolean = true,
    val lastBackupAtMillis: Long? = null
) {
    val rescueDelayMillis: Long
        get() = rescueDelayMinutes.coerceAtLeast(1) * 60L * 1000L
    val isDailyLimitUnlimited: Boolean
        get() = dailyReviewLimit <= 0
    val isNewWordLimitUnlimited: Boolean
        get() = dailyNewWordLimit == UNLIMITED_NEW_WORD_LIMIT
    val isNewWordLimitPaused: Boolean
        get() = dailyNewWordLimit == 0

    fun effectiveDailyLimit(): Int {
        return if (dailyReviewLimit <= 0) {
            0
        } else {
            (dailyReviewLimit + dailyBonusQuota.coerceAtLeast(0)).coerceAtLeast(1)
        }
    }

    fun reviewedCountToday(): Int = dailyReviewedWordIds.size

    fun remainingDailyQuota(): Int {
        return if (dailyReviewLimit <= 0) {
            Int.MAX_VALUE
        } else {
            (effectiveDailyLimit() - dailyReviewedWordIds.size).coerceAtLeast(0)
        }
    }

    fun effectiveNewWordLimitToday(): Int {
        return if (isNewWordLimitUnlimited) {
            UNLIMITED_NEW_WORD_LIMIT
        } else {
            (dailyNewWordLimit.coerceAtLeast(0) + dailyBonusNewWords.coerceAtLeast(0)).coerceAtLeast(0)
        }
    }

    fun introducedNewWordCountToday(): Int = dailyIntroducedNewWordIds.size

    fun remainingNewWordQuota(): Int {
        return if (isNewWordLimitUnlimited) {
            Int.MAX_VALUE
        } else {
            (effectiveNewWordLimitToday() - dailyIntroducedNewWordIds.size).coerceAtLeast(0)
        }
    }

    companion object {
        val DEFAULT_QUIET_START = ReminderTime(hour = 23, minute = 0)
        val DEFAULT_QUIET_END = ReminderTime(hour = 7, minute = 30)
        const val UNLIMITED_DAILY_REVIEW_LIMIT = 0
        const val DEFAULT_DAILY_REVIEW_LIMIT = UNLIMITED_DAILY_REVIEW_LIMIT
        val DAILY_LIMIT_PRESETS = listOf(UNLIMITED_DAILY_REVIEW_LIMIT, 50, 100, 150, 200)
        const val UNLIMITED_NEW_WORD_LIMIT = -1
        const val DEFAULT_DAILY_NEW_WORD_LIMIT = 10
        val NEW_WORD_LIMIT_PRESETS = listOf(0, 5, 10, 15, 20, 30, UNLIMITED_NEW_WORD_LIMIT)
        val DEFAULT_STUDY_SESSION_ORDER = StudySessionOrder.REVIEWS_FIRST
        val DESIRED_RETENTION_PRESETS = listOf(
            DesiredRetentionPreset(0.85, "85% (Thư thả)"),
            DesiredRetentionPreset(0.88, "88% (Cân bằng)"),
            DesiredRetentionPreset(0.90, "90% (Chuẩn)"),
            DesiredRetentionPreset(0.92, "92% (Chắc)"),
            DesiredRetentionPreset(0.95, "95% (Rất sát)")
        )
        const val DEFAULT_RESCUE_DELAY_MINUTES = 45
        val RESCUE_DELAY_OPTIONS = listOf(15, 30, 45, 60)
        const val AUDIO_DIRECTION_VI_TO_IT = "VI_TO_IT"
        const val AUDIO_DIRECTION_IT_TO_VI = "IT_TO_VI"
        const val DEFAULT_AUDIO_REVIEW_DIRECTION = AUDIO_DIRECTION_VI_TO_IT
        const val DEFAULT_AUDIO_THINK_PAUSE_SECONDS = 4
        val AUDIO_THINK_PAUSE_OPTIONS = listOf(3, 4, 5, 7)
        const val DEFAULT_AUDIO_SPEECH_RATE = 0.90f
        val AUDIO_SPEECH_RATE_OPTIONS = listOf(0.75f, 0.90f, 1.0f)
    }
}

/**
 * Raw persisted snapshot of today's daily quota state captured before rating a card so Undo can
 * restore the exact pre-review review/new-word counters, date, and temporary bonuses atomically.
 */
data class DailyQuotaSnapshot(
    val date: String,
    val reviewedWordIds: Set<Long>,
    val bonusQuota: Int,
    val introducedNewWordIds: Set<Long> = emptySet(),
    val bonusNewWords: Int = 0
)

internal interface ReminderStorage {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun getInt(key: String, defaultValue: Int): Int
    fun getLong(key: String, defaultValue: Long): Long
    fun getString(key: String, defaultValue: String?): String?
    fun edit(block: ReminderStorageEditor.() -> Unit)
}

internal interface ReminderStorageEditor {
    fun putBoolean(key: String, value: Boolean)
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putString(key: String, value: String?)
    fun remove(key: String)
}

private class SharedPreferencesReminderStorage(
    private val prefs: SharedPreferences
) : ReminderStorage {
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int =
        prefs.getInt(key, defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long =
        prefs.getLong(key, defaultValue)

    override fun getString(key: String, defaultValue: String?): String? =
        prefs.getString(key, defaultValue)

    override fun edit(block: ReminderStorageEditor.() -> Unit) {
        prefs.edit {
            val editor = object : ReminderStorageEditor {
                override fun putBoolean(key: String, value: Boolean) {
                    this@edit.putBoolean(key, value)
                }

                override fun putInt(key: String, value: Int) {
                    this@edit.putInt(key, value)
                }

                override fun putLong(key: String, value: Long) {
                    this@edit.putLong(key, value)
                }

                override fun putString(key: String, value: String?) {
                    this@edit.putString(key, value)
                }

                override fun remove(key: String) {
                    this@edit.remove(key)
                }
            }
            editor.block()
        }
    }
}

class ReminderPreferences internal constructor(
    private val storage: ReminderStorage,
    private val timeZone: TimeZone = TimeZone.getDefault(),
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() }
) {

    constructor(context: Context) : this(
        storage = SharedPreferencesReminderStorage(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    private val _settings = MutableStateFlow(readSettings(clockMillisProvider()))
    val settings: StateFlow<ReminderSettings> = _settings.asStateFlow()

    fun getSettings(nowMillis: Long = clockMillisProvider()): ReminderSettings {
        val current = readSettings(nowMillis)
        _settings.value = current
        return current
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_ENABLED, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun setLiveCountdownEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_LIVE_COUNTDOWN_ENABLED, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun setKengSoundEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_KENG_SOUND_ENABLED, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_QUIET_HOURS_ENABLED, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun setQuietHoursStart(hour: Int, minute: Int) {
        storage.edit {
            putInt(KEY_QUIET_START_HOUR, hour.coerceIn(0, 23))
            putInt(KEY_QUIET_START_MINUTE, minute.coerceIn(0, 59))
        }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun setQuietHoursEnd(hour: Int, minute: Int) {
        storage.edit {
            putInt(KEY_QUIET_END_HOUR, hour.coerceIn(0, 23))
            putInt(KEY_QUIET_END_MINUTE, minute.coerceIn(0, 59))
        }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun getStudyMode(): StudyMode =
        StudyMode.fromKey(storage.getString(KEY_STUDY_MODE, StudyMode.MIXED.key))

    fun setStudyMode(mode: StudyMode) {
        storage.edit { putString(KEY_STUDY_MODE, mode.key) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // Split Daily Limits: New Words/Day vs. Optional Advanced Review Cap
    // -------------------------------------------------------------------------

    fun getDailyReviewLimit(): Int =
        storage.getInt(KEY_DAILY_REVIEW_LIMIT, ReminderSettings.DEFAULT_DAILY_REVIEW_LIMIT)
            .coerceAtLeast(0)

    fun setDailyReviewLimit(limit: Int) {
        val sanitized = limit.coerceAtLeast(0)
        storage.edit {
            putBoolean(KEY_SPLIT_LIMITS_MIGRATED, true)
            putInt(KEY_DAILY_REVIEW_LIMIT, sanitized)
        }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun getDailyNewWordLimit(): Int {
        val raw = storage.getInt(
            KEY_DAILY_NEW_WORD_LIMIT,
            ReminderSettings.DEFAULT_DAILY_NEW_WORD_LIMIT
        )
        return if (raw == ReminderSettings.UNLIMITED_NEW_WORD_LIMIT) {
            ReminderSettings.UNLIMITED_NEW_WORD_LIMIT
        } else {
            raw.coerceAtLeast(0)
        }
    }

    fun setDailyNewWordLimit(limit: Int) {
        val sanitized = if (limit == ReminderSettings.UNLIMITED_NEW_WORD_LIMIT) {
            ReminderSettings.UNLIMITED_NEW_WORD_LIMIT
        } else {
            limit.coerceAtLeast(0)
        }
        storage.edit {
            putBoolean(KEY_SPLIT_LIMITS_MIGRATED, true)
            putInt(KEY_DAILY_NEW_WORD_LIMIT, sanitized)
        }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun getStudySessionOrder(): StudySessionOrder =
        StudySessionOrder.fromKey(
            storage.getString(
                KEY_STUDY_SESSION_ORDER,
                ReminderSettings.DEFAULT_STUDY_SESSION_ORDER.key
            )
        )

    fun setStudySessionOrder(order: StudySessionOrder) {
        storage.edit { putString(KEY_STUDY_SESSION_ORDER, order.key) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // FSRS-6 Desired Retention Setting
    // -------------------------------------------------------------------------

    fun getDesiredRetention(): Double {
        val raw = storage.getString(KEY_DESIRED_RETENTION, null)?.toDoubleOrNull()
        return SrsScheduler.clampDesiredRetention(raw ?: SrsScheduler.DEFAULT_DESIRED_RETENTION)
    }

    fun setDesiredRetention(retention: Double) {
        val clamped = SrsScheduler.clampDesiredRetention(retention)
        storage.edit { putString(KEY_DESIRED_RETENTION, clamped.toString()) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // Short-Term Rescue Delay (v1.4.1)
    // -------------------------------------------------------------------------

    fun getRescueDelayMinutes(): Int {
        val raw = storage.getInt(KEY_RESCUE_DELAY_MINUTES, ReminderSettings.DEFAULT_RESCUE_DELAY_MINUTES)
        return if (raw in ReminderSettings.RESCUE_DELAY_OPTIONS) {
            raw
        } else {
            ReminderSettings.DEFAULT_RESCUE_DELAY_MINUTES
        }
    }

    fun getRescueDelayMillis(): Long = getRescueDelayMinutes() * 60L * 1000L

    fun setRescueDelayMinutes(minutes: Int) {
        val sanitized = if (minutes in ReminderSettings.RESCUE_DELAY_OPTIONS) {
            minutes
        } else {
            ReminderSettings.DEFAULT_RESCUE_DELAY_MINUTES
        }
        storage.edit { putInt(KEY_RESCUE_DELAY_MINUTES, sanitized) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // L3 English Gloss Toggle (v1.4.1)
    // -------------------------------------------------------------------------

    fun isShowEnglishGlossEnabled(): Boolean =
        storage.getBoolean(KEY_SHOW_ENGLISH_GLOSS, true)

    fun setShowEnglishGlossEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_SHOW_ENGLISH_GLOSS, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // Active Error Correction on Typing Exercises
    // -------------------------------------------------------------------------

    fun isRequireCorrectionOnTypingError(): Boolean =
        storage.getBoolean(KEY_REQUIRE_CORRECTION_ON_TYPING_ERROR, true)

    fun setRequireCorrectionOnTypingError(enabled: Boolean) {
        storage.edit { putBoolean(KEY_REQUIRE_CORRECTION_ON_TYPING_ERROR, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // Atomic Sense Prompts for Polysemous Words
    // -------------------------------------------------------------------------

    fun isAtomicSensePromptsEnabled(): Boolean =
        storage.getBoolean(KEY_ATOMIC_SENSE_PROMPTS, true)

    fun setAtomicSensePromptsEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_ATOMIC_SENSE_PROMPTS, enabled) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // Hands-Free Audio Review Preferences (v1.4.0)
    // -------------------------------------------------------------------------

    fun getAudioReviewDirection(): String {
        val raw = storage.getString(
            KEY_AUDIO_REVIEW_DIRECTION,
            ReminderSettings.DEFAULT_AUDIO_REVIEW_DIRECTION
        )
        return when (raw) {
            ReminderSettings.AUDIO_DIRECTION_IT_TO_VI -> ReminderSettings.AUDIO_DIRECTION_IT_TO_VI
            else -> ReminderSettings.AUDIO_DIRECTION_VI_TO_IT
        }
    }

    fun setAudioReviewDirection(direction: String) {
        val sanitized = when (direction) {
            ReminderSettings.AUDIO_DIRECTION_IT_TO_VI -> ReminderSettings.AUDIO_DIRECTION_IT_TO_VI
            else -> ReminderSettings.AUDIO_DIRECTION_VI_TO_IT
        }
        storage.edit { putString(KEY_AUDIO_REVIEW_DIRECTION, sanitized) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun getAudioThinkPauseSeconds(): Int {
        val raw = storage.getInt(
            KEY_AUDIO_THINK_PAUSE_SECONDS,
            ReminderSettings.DEFAULT_AUDIO_THINK_PAUSE_SECONDS
        )
        return if (raw in ReminderSettings.AUDIO_THINK_PAUSE_OPTIONS) {
            raw
        } else {
            ReminderSettings.DEFAULT_AUDIO_THINK_PAUSE_SECONDS
        }
    }

    fun setAudioThinkPauseSeconds(seconds: Int) {
        val sanitized = if (seconds in ReminderSettings.AUDIO_THINK_PAUSE_OPTIONS) {
            seconds
        } else {
            ReminderSettings.DEFAULT_AUDIO_THINK_PAUSE_SECONDS
        }
        storage.edit { putInt(KEY_AUDIO_THINK_PAUSE_SECONDS, sanitized) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun getAudioSpeechRate(): Float {
        val raw = storage.getString(KEY_AUDIO_SPEECH_RATE, null)?.toFloatOrNull()
        return raw?.coerceIn(0.6f, 1.3f) ?: ReminderSettings.DEFAULT_AUDIO_SPEECH_RATE
    }

    fun setAudioSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.3f)
        storage.edit { putString(KEY_AUDIO_SPEECH_RATE, clamped.toString()) }
        _settings.value = readSettings(clockMillisProvider())
    }

    fun isAudioIncludeExample(): Boolean =
        storage.getBoolean(KEY_AUDIO_INCLUDE_EXAMPLE, true)

    fun setAudioIncludeExample(include: Boolean) {
        storage.edit { putBoolean(KEY_AUDIO_INCLUDE_EXAMPLE, include) }
        _settings.value = readSettings(clockMillisProvider())
    }

    // -------------------------------------------------------------------------
    // Local Backup Metadata (v1.4.2) — never exported in JSON preferences
    // -------------------------------------------------------------------------

    fun getLastBackupAtMillis(): Long? =
        storage.getLong(KEY_LAST_BACKUP_AT_MILLIS, 0L).takeIf { it > 0L }

    fun setLastBackupAtMillis(timestampMillis: Long?) {
        storage.edit {
            if (timestampMillis == null || timestampMillis <= 0L) {
                remove(KEY_LAST_BACKUP_AT_MILLIS)
            } else {
                putLong(KEY_LAST_BACKUP_AT_MILLIS, timestampMillis)
            }
        }
        _settings.value = readSettings(clockMillisProvider())
    }

    /**
     * Checks local date rollover, resets daily reviewed IDs and temporary bonus quota if a new
     * day has started, and refreshes [settings].
     */
    fun refreshDailyQuota(nowMillis: Long = clockMillisProvider()): ReminderSettings {
        val current = readSettings(nowMillis)
        _settings.value = current
        return current
    }

    fun effectiveDailyLimitToday(nowMillis: Long = clockMillisProvider()): Int {
        return readSettings(nowMillis).effectiveDailyLimit()
    }

    fun reviewedCountToday(nowMillis: Long = clockMillisProvider()): Int {
        return readSettings(nowMillis).reviewedCountToday()
    }

    fun remainingDailyQuota(nowMillis: Long = clockMillisProvider()): Int {
        return readSettings(nowMillis).remainingDailyQuota()
    }

    fun recordReviewedWordToday(
        wordId: Long,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        if (wordId <= 0L) return refreshDailyQuota(nowMillis)
        val todayKey = ensureCurrentDateState(nowMillis)
        val updatedIds = readStoredReviewedWordIds() + wordId
        storage.edit {
            putString(KEY_DAILY_REVIEWED_DATE, todayKey)
            putString(KEY_DAILY_REVIEWED_WORD_IDS, encodeWordIds(updatedIds))
        }
        val updated = readSettings(nowMillis)
        _settings.value = updated
        return updated
    }

    fun removeReviewedWordToday(
        wordId: Long,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        if (wordId <= 0L) return refreshDailyQuota(nowMillis)
        val todayKey = ensureCurrentDateState(nowMillis)
        val updatedIds = readStoredReviewedWordIds() - wordId
        storage.edit {
            putString(KEY_DAILY_REVIEWED_DATE, todayKey)
            putString(KEY_DAILY_REVIEWED_WORD_IDS, encodeWordIds(updatedIds))
        }
        val updated = readSettings(nowMillis)
        _settings.value = updated
        return updated
    }

    fun addDailyBonusQuota(
        extra: Int = DEFAULT_BONUS_QUOTA,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        val safeExtra = extra.coerceAtLeast(0)
        val todayKey = ensureCurrentDateState(nowMillis)
        if (safeExtra > 0) {
            val currentBonus = storage.getInt(KEY_DAILY_BONUS_QUOTA, 0).coerceAtLeast(0)
            storage.edit {
                putString(KEY_DAILY_REVIEWED_DATE, todayKey)
                putInt(KEY_DAILY_BONUS_QUOTA, currentBonus + safeExtra)
            }
        }
        val updated = readSettings(nowMillis)
        _settings.value = updated
        return updated
    }

    fun effectiveNewWordLimitToday(nowMillis: Long = clockMillisProvider()): Int {
        return readSettings(nowMillis).effectiveNewWordLimitToday()
    }

    fun introducedNewWordCountToday(nowMillis: Long = clockMillisProvider()): Int {
        return readSettings(nowMillis).introducedNewWordCountToday()
    }

    fun remainingNewWordQuota(nowMillis: Long = clockMillisProvider()): Int {
        return readSettings(nowMillis).remainingNewWordQuota()
    }

    fun recordNewWordIntroducedToday(
        wordId: Long,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        if (wordId <= 0L) return refreshDailyQuota(nowMillis)
        val todayKey = ensureCurrentDateState(nowMillis)
        val updatedIds = readStoredIntroducedNewWordIds() + wordId
        storage.edit {
            putString(KEY_DAILY_REVIEWED_DATE, todayKey)
            putString(KEY_DAILY_INTRODUCED_NEW_WORD_IDS, encodeWordIds(updatedIds))
        }
        val updated = readSettings(nowMillis)
        _settings.value = updated
        return updated
    }

    fun removeNewWordIntroducedToday(
        wordId: Long,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        if (wordId <= 0L) return refreshDailyQuota(nowMillis)
        val todayKey = ensureCurrentDateState(nowMillis)
        val updatedIds = readStoredIntroducedNewWordIds() - wordId
        storage.edit {
            putString(KEY_DAILY_REVIEWED_DATE, todayKey)
            putString(KEY_DAILY_INTRODUCED_NEW_WORD_IDS, encodeWordIds(updatedIds))
        }
        val updated = readSettings(nowMillis)
        _settings.value = updated
        return updated
    }

    fun addDailyBonusNewWords(
        extra: Int = DEFAULT_BONUS_NEW_WORDS,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        val safeExtra = extra.coerceAtLeast(0)
        val todayKey = ensureCurrentDateState(nowMillis)
        if (safeExtra > 0) {
            val currentBonus = storage.getInt(KEY_DAILY_BONUS_NEW_WORDS, 0).coerceAtLeast(0)
            storage.edit {
                putString(KEY_DAILY_REVIEWED_DATE, todayKey)
                putInt(KEY_DAILY_BONUS_NEW_WORDS, currentBonus + safeExtra)
            }
        }
        val updated = readSettings(nowMillis)
        _settings.value = updated
        return updated
    }

    fun captureDailyQuotaSnapshot(nowMillis: Long = clockMillisProvider()): DailyQuotaSnapshot {
        val todayKey = ensureCurrentDateState(nowMillis)
        return DailyQuotaSnapshot(
            date = todayKey,
            reviewedWordIds = readStoredReviewedWordIds(),
            bonusQuota = storage.getInt(KEY_DAILY_BONUS_QUOTA, 0).coerceAtLeast(0),
            introducedNewWordIds = readStoredIntroducedNewWordIds(),
            bonusNewWords = storage.getInt(KEY_DAILY_BONUS_NEW_WORDS, 0).coerceAtLeast(0)
        )
    }

    fun restoreDailyQuotaSnapshot(
        snapshot: DailyQuotaSnapshot,
        nowMillis: Long = clockMillisProvider()
    ): ReminderSettings {
        storage.edit {
            putString(KEY_DAILY_REVIEWED_DATE, snapshot.date)
            putString(KEY_DAILY_REVIEWED_WORD_IDS, encodeWordIds(snapshot.reviewedWordIds))
            putInt(KEY_DAILY_BONUS_QUOTA, snapshot.bonusQuota.coerceAtLeast(0))
            putString(
                KEY_DAILY_INTRODUCED_NEW_WORD_IDS,
                encodeWordIds(snapshot.introducedNewWordIds)
            )
            putInt(KEY_DAILY_BONUS_NEW_WORDS, snapshot.bonusNewWords.coerceAtLeast(0))
        }
        val restored = readSettings(nowMillis)
        _settings.value = restored
        return restored
    }

    fun getLastAlertTimestamp(): Long = storage.getLong(KEY_LAST_NOTIFIED_AT, 0L)

    fun setLastAlertTimestamp(timestampMillis: Long) {
        storage.edit { putLong(KEY_LAST_NOTIFIED_AT, timestampMillis) }
    }

    fun clearLastAlertTimestamp() {
        setLastAlertTimestamp(0L)
    }

    fun getLastAlertMinRetrievability(): Double? =
        storage.getString(KEY_LAST_ALERT_MIN_RETRIEVABILITY, null)?.toDoubleOrNull()

    fun setLastAlertMinRetrievability(retrievability: Double?) {
        storage.edit {
            if (retrievability == null) {
                remove(KEY_LAST_ALERT_MIN_RETRIEVABILITY)
            } else {
                putString(KEY_LAST_ALERT_MIN_RETRIEVABILITY, retrievability.coerceIn(0.0, 1.0).toString())
            }
        }
    }

    fun getLastAlertedCardIds(): Set<Long> =
        decodeWordIds(storage.getString(KEY_LAST_ALERTED_CARD_IDS, "").orEmpty())

    fun setLastAlertedCardIds(cardIds: Set<Long>) {
        storage.edit { putString(KEY_LAST_ALERTED_CARD_IDS, encodeWordIds(cardIds)) }
    }

    fun recordAlertFiredState(
        timestampMillis: Long,
        minRetrievability: Double?,
        alertedCardIds: Set<Long>
    ) {
        storage.edit {
            putLong(KEY_LAST_NOTIFIED_AT, timestampMillis)
            if (minRetrievability == null) {
                remove(KEY_LAST_ALERT_MIN_RETRIEVABILITY)
            } else {
                putString(
                    KEY_LAST_ALERT_MIN_RETRIEVABILITY,
                    minRetrievability.coerceIn(0.0, 1.0).toString()
                )
            }
            putString(KEY_LAST_ALERTED_CARD_IDS, encodeWordIds(alertedCardIds))
        }
    }

    fun clearLastAlertState() {
        storage.edit {
            putLong(KEY_LAST_NOTIFIED_AT, 0L)
            remove(KEY_LAST_ALERT_MIN_RETRIEVABILITY)
            putString(KEY_LAST_ALERTED_CARD_IDS, "")
        }
    }

    fun getLastNotifiedAt(): Long = getLastAlertTimestamp()

    fun markNotifiedNow(now: Long = clockMillisProvider()) {
        setLastAlertTimestamp(now)
    }

    fun getSnoozeUntilMillis(): Long = storage.getLong(KEY_SNOOZE_UNTIL_MILLIS, 0L)

    fun setSnoozeUntilMillis(timestampMillis: Long) {
        storage.edit { putLong(KEY_SNOOZE_UNTIL_MILLIS, timestampMillis) }
    }

    fun clearSnoozeUntil() {
        setSnoozeUntilMillis(0L)
    }

    fun getExpectedAlarmTargetMillis(): Long =
        storage.getLong(KEY_EXPECTED_ALARM_TARGET_MILLIS, 0L)

    fun setExpectedAlarmTargetMillis(targetMillis: Long) {
        storage.edit { putLong(KEY_EXPECTED_ALARM_TARGET_MILLIS, targetMillis) }
    }

    fun getExpectedCountdownTargetMillis(): Long =
        storage.getLong(KEY_EXPECTED_COUNTDOWN_TARGET_MILLIS, 0L)

    fun setExpectedCountdownTargetMillis(targetMillis: Long) {
        storage.edit { putLong(KEY_EXPECTED_COUNTDOWN_TARGET_MILLIS, targetMillis) }
    }

    fun hasCompletedPermissionOnboarding(): Boolean =
        storage.getBoolean(KEY_HAS_COMPLETED_PERMISSION_ONBOARDING, false)

    fun setHasCompletedPermissionOnboarding(completed: Boolean) {
        storage.edit { putBoolean(KEY_HAS_COMPLETED_PERMISSION_ONBOARDING, completed) }
    }

    fun hasCleanedDuplicateArticles(): Boolean =
        storage.getBoolean(KEY_HAS_CLEANED_DUPLICATE_ARTICLES, false)

    fun setHasCleanedDuplicateArticles(cleaned: Boolean) {
        storage.edit { putBoolean(KEY_HAS_CLEANED_DUPLICATE_ARTICLES, cleaned) }
    }

    fun getArticleCleanupVersion(): Int = storage.getInt(
        KEY_ARTICLE_CLEANUP_VERSION,
        if (hasCleanedDuplicateArticles()) 1 else 0
    )

    fun needsArticleCleanup(): Boolean =
        getArticleCleanupVersion() < CURRENT_ARTICLE_CLEANUP_VERSION

    fun markArticleCleanupCompleted(version: Int = CURRENT_ARTICLE_CLEANUP_VERSION) {
        storage.edit {
            putInt(KEY_ARTICLE_CLEANUP_VERSION, version)
            putBoolean(KEY_HAS_CLEANED_DUPLICATE_ARTICLES, true)
        }
    }

    private fun ensureSplitLimitsMigrated() {
        if (storage.getBoolean(KEY_SPLIT_LIMITS_MIGRATED, false)) return
        val legacyLimit = storage.getInt(KEY_DAILY_REVIEW_LIMIT, -1)
        val hasStoredNewLimit = storage.getInt(KEY_DAILY_NEW_WORD_LIMIT, Int.MIN_VALUE) != Int.MIN_VALUE
        storage.edit {
            if (legacyLimit > 0) {
                // One-time migration from legacy combined daily cap -> uncapped FSRS due reviews
                // with a sensible 10 new words/day limit.
                putInt(KEY_DAILY_REVIEW_LIMIT, ReminderSettings.UNLIMITED_DAILY_REVIEW_LIMIT)
            }
            if (!hasStoredNewLimit) {
                putInt(KEY_DAILY_NEW_WORD_LIMIT, ReminderSettings.DEFAULT_DAILY_NEW_WORD_LIMIT)
            }
            putBoolean(KEY_SPLIT_LIMITS_MIGRATED, true)
        }
    }

    private fun ensureCurrentDateState(nowMillis: Long): String {
        val todayKey = localDateKey(nowMillis, timeZone)
        val storedDate = storage.getString(KEY_DAILY_REVIEWED_DATE, null)
        if (storedDate != todayKey) {
            storage.edit {
                putString(KEY_DAILY_REVIEWED_DATE, todayKey)
                putString(KEY_DAILY_REVIEWED_WORD_IDS, "")
                putInt(KEY_DAILY_BONUS_QUOTA, 0)
                putString(KEY_DAILY_INTRODUCED_NEW_WORD_IDS, "")
                putInt(KEY_DAILY_BONUS_NEW_WORDS, 0)
            }
        }
        return todayKey
    }

    private fun readStoredReviewedWordIds(): Set<Long> {
        val raw = storage.getString(KEY_DAILY_REVIEWED_WORD_IDS, "").orEmpty()
        return decodeWordIds(raw)
    }

    private fun readStoredIntroducedNewWordIds(): Set<Long> {
        val raw = storage.getString(KEY_DAILY_INTRODUCED_NEW_WORD_IDS, "").orEmpty()
        return decodeWordIds(raw)
    }

    private fun readSettings(nowMillis: Long): ReminderSettings {
        ensureSplitLimitsMigrated()
        val todayKey = ensureCurrentDateState(nowMillis)

        val enabled = storage.getBoolean(KEY_ENABLED, true)
        val liveCountdown = storage.getBoolean(KEY_LIVE_COUNTDOWN_ENABLED, true)
        val kengSound = storage.getBoolean(KEY_KENG_SOUND_ENABLED, true)
        val quietHoursEnabled = storage.getBoolean(KEY_QUIET_HOURS_ENABLED, false)
        val startHour = storage.getInt(
            KEY_QUIET_START_HOUR,
            ReminderSettings.DEFAULT_QUIET_START.hour
        ).coerceIn(0, 23)
        val startMinute = storage.getInt(
            KEY_QUIET_START_MINUTE,
            ReminderSettings.DEFAULT_QUIET_START.minute
        ).coerceIn(0, 59)
        val endHour = storage.getInt(
            KEY_QUIET_END_HOUR,
            ReminderSettings.DEFAULT_QUIET_END.hour
        ).coerceIn(0, 23)
        val endMinute = storage.getInt(
            KEY_QUIET_END_MINUTE,
            ReminderSettings.DEFAULT_QUIET_END.minute
        ).coerceIn(0, 59)

        val studyMode = StudyMode.fromKey(storage.getString(KEY_STUDY_MODE, StudyMode.MIXED.key))
        val dailyLimit = storage.getInt(
            KEY_DAILY_REVIEW_LIMIT,
            ReminderSettings.DEFAULT_DAILY_REVIEW_LIMIT
        ).coerceAtLeast(0)
        val reviewedIds = readStoredReviewedWordIds()
        val bonusQuota = storage.getInt(KEY_DAILY_BONUS_QUOTA, 0).coerceAtLeast(0)
        val dailyNewWordLimit = getDailyNewWordLimit()
        val introducedNewWordIds = readStoredIntroducedNewWordIds()
        val bonusNewWords = storage.getInt(KEY_DAILY_BONUS_NEW_WORDS, 0).coerceAtLeast(0)
        val studySessionOrder = getStudySessionOrder()
        val desiredRetention = getDesiredRetention()
        val rescueDelayMinutes = getRescueDelayMinutes()
        val requireCorrectionOnTypingError = isRequireCorrectionOnTypingError()
        val atomicSensePrompts = isAtomicSensePromptsEnabled()
        val showEnglishGloss = isShowEnglishGlossEnabled()
        val audioReviewDirection = getAudioReviewDirection()
        val audioThinkPauseSeconds = getAudioThinkPauseSeconds()
        val audioSpeechRate = getAudioSpeechRate()
        val audioIncludeExample = isAudioIncludeExample()
        val lastBackupAtMillis = getLastBackupAtMillis()

        return ReminderSettings(
            notificationsEnabled = enabled,
            liveCountdownEnabled = liveCountdown,
            kengSoundEnabled = kengSound,
            quietHoursEnabled = quietHoursEnabled,
            quietHoursStart = ReminderTime(hour = startHour, minute = startMinute),
            quietHoursEnd = ReminderTime(hour = endHour, minute = endMinute),
            studyMode = studyMode,
            dailyReviewLimit = dailyLimit,
            dailyReviewedDate = todayKey,
            dailyReviewedWordIds = reviewedIds,
            dailyBonusQuota = bonusQuota,
            dailyNewWordLimit = dailyNewWordLimit,
            dailyIntroducedNewWordIds = introducedNewWordIds,
            dailyBonusNewWords = bonusNewWords,
            studySessionOrder = studySessionOrder,
            desiredRetention = desiredRetention,
            rescueDelayMinutes = rescueDelayMinutes,
            requireCorrectionOnTypingError = requireCorrectionOnTypingError,
            atomicSensePrompts = atomicSensePrompts,
            showEnglishGloss = showEnglishGloss,
            audioReviewDirection = audioReviewDirection,
            audioThinkPauseSeconds = audioThinkPauseSeconds,
            audioSpeechRate = audioSpeechRate,
            audioIncludeExample = audioIncludeExample,
            lastBackupAtMillis = lastBackupAtMillis
        )
    }

    companion object {
        private const val PREFS_NAME = "italian_srs_reminder_prefs"
        private const val KEY_ENABLED = "notifications_enabled"
        private const val KEY_LIVE_COUNTDOWN_ENABLED = "live_countdown_enabled"
        private const val KEY_KENG_SOUND_ENABLED = "keng_sound_enabled"
        private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        private const val KEY_QUIET_START_HOUR = "quiet_start_hour"
        private const val KEY_QUIET_START_MINUTE = "quiet_start_minute"
        private const val KEY_QUIET_END_HOUR = "quiet_end_hour"
        private const val KEY_QUIET_END_MINUTE = "quiet_end_minute"
        private const val KEY_LAST_NOTIFIED_AT = "last_notified_at"
        private const val KEY_LAST_ALERT_MIN_RETRIEVABILITY = "last_alert_min_retrievability"
        private const val KEY_LAST_ALERTED_CARD_IDS = "last_alerted_card_ids"
        private const val KEY_SNOOZE_UNTIL_MILLIS = "snooze_until_millis"
        private const val KEY_EXPECTED_ALARM_TARGET_MILLIS = "expected_alarm_target_millis"
        private const val KEY_EXPECTED_COUNTDOWN_TARGET_MILLIS = "expected_countdown_target_millis"
        private const val KEY_HAS_COMPLETED_PERMISSION_ONBOARDING =
            "has_completed_permission_onboarding"
        private const val KEY_STUDY_MODE = "study_mode"
        private const val KEY_DAILY_REVIEW_LIMIT = "daily_review_limit"
        private const val KEY_DAILY_REVIEWED_DATE = "daily_reviewed_date"
        private const val KEY_DAILY_REVIEWED_WORD_IDS = "daily_reviewed_word_ids"
        private const val KEY_DAILY_BONUS_QUOTA = "daily_bonus_quota"
        private const val KEY_DAILY_NEW_WORD_LIMIT = "daily_new_word_limit"
        private const val KEY_DAILY_INTRODUCED_NEW_WORD_IDS = "daily_introduced_new_word_ids"
        private const val KEY_DAILY_BONUS_NEW_WORDS = "daily_bonus_new_words"
        private const val KEY_STUDY_SESSION_ORDER = "study_session_order"
        private const val KEY_SPLIT_LIMITS_MIGRATED = "split_limits_migrated"
        private const val KEY_DESIRED_RETENTION = "fsrs_desired_retention"
        private const val KEY_RESCUE_DELAY_MINUTES = "rescue_delay_minutes"
        private const val KEY_SHOW_ENGLISH_GLOSS = "show_english_gloss"
        private const val KEY_REQUIRE_CORRECTION_ON_TYPING_ERROR =
            "require_correction_on_typing_error"
        private const val KEY_ATOMIC_SENSE_PROMPTS = "atomic_sense_prompts"
        private const val KEY_AUDIO_REVIEW_DIRECTION = "audio_review_direction"
        private const val KEY_AUDIO_THINK_PAUSE_SECONDS = "audio_think_pause_seconds"
        private const val KEY_AUDIO_SPEECH_RATE = "audio_speech_rate"
        private const val KEY_AUDIO_INCLUDE_EXAMPLE = "audio_include_example"
        private const val KEY_LAST_BACKUP_AT_MILLIS = "last_backup_at_millis"
        private const val KEY_HAS_CLEANED_DUPLICATE_ARTICLES =
            "has_cleaned_duplicate_articles"
        private const val KEY_ARTICLE_CLEANUP_VERSION =
            "article_cleanup_version"
        const val CURRENT_ARTICLE_CLEANUP_VERSION = 2
        const val DEFAULT_BONUS_QUOTA = 10
        const val DEFAULT_BONUS_NEW_WORDS = 5

        internal fun encodeWordIds(ids: Set<Long>): String {
            if (ids.isEmpty()) return ""
            return ids.asSequence().filter { it > 0L }.sorted().joinToString(",")
        }

        internal fun decodeWordIds(raw: String): Set<Long> {
            if (raw.isBlank()) return emptySet()
            return raw.split(',')
                .mapNotNull { token -> token.trim().toLongOrNull()?.takeIf { it > 0L } }
                .toSet()
        }

        /**
         * Returns the system-local calendar date key formatted as `YYYY-MM-DD` (API 24+ safe).
         */
        fun localDateKey(
            nowMillis: Long,
            timeZone: TimeZone = TimeZone.getDefault()
        ): String {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val day = cal.get(Calendar.DAY_OF_MONTH)
            return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        }

        /**
         * Returns the exact timestamp of the next local midnight (`00:00:00.000` tomorrow).
         */
        fun nextLocalMidnightMillis(
            nowMillis: Long,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }

        /**
         * Returns the next eligible review timestamp after today's daily quota is exhausted:
         * next local midnight, deferred past Quiet Hours end if Quiet Hours are enabled.
         */
        fun nextEligibleDailyResetMillis(
            nowMillis: Long,
            settings: ReminderSettings,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val nextMidnight = nextLocalMidnightMillis(nowMillis, timeZone)
            return if (settings.quietHoursEnabled) {
                SrsNotificationCoordinator.deferOutsideQuietHours(
                    timestampMillis = nextMidnight,
                    quietStart = settings.quietHoursStart,
                    quietEnd = settings.quietHoursEnd,
                    timeZone = timeZone
                )
            } else {
                nextMidnight
            }
        }
    }
}
