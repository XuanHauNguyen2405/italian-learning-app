package com.example.italianlearningapp.notification

import android.content.Context
import androidx.core.content.edit
import com.example.italianlearningapp.domain.practice.StudyMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class ReminderTime(
    val hour: Int,
    val minute: Int
) {
    fun format(): String = String.format(Locale.US, "%02d:%02d", hour, minute)

    fun toMinutesOfDay(): Int = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
}

data class ReminderSettings(
    val notificationsEnabled: Boolean = true,
    val liveCountdownEnabled: Boolean = true,
    val kengSoundEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: ReminderTime = DEFAULT_QUIET_START,
    val quietHoursEnd: ReminderTime = DEFAULT_QUIET_END,
    val studyMode: StudyMode = StudyMode.MIXED
) {
    companion object {
        val DEFAULT_QUIET_START = ReminderTime(hour = 23, minute = 0)
        val DEFAULT_QUIET_END = ReminderTime(hour = 7, minute = 30)
    }
}

class ReminderPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<ReminderSettings> = _settings.asStateFlow()

    fun getSettings(): ReminderSettings {
        val current = readSettings()
        _settings.value = current
        return current
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
        _settings.value = readSettings()
    }

    fun setLiveCountdownEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LIVE_COUNTDOWN_ENABLED, enabled) }
        _settings.value = readSettings()
    }

    fun setKengSoundEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_KENG_SOUND_ENABLED, enabled) }
        _settings.value = readSettings()
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_QUIET_HOURS_ENABLED, enabled) }
        _settings.value = readSettings()
    }

    fun setQuietHoursStart(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_QUIET_START_HOUR, hour.coerceIn(0, 23))
            putInt(KEY_QUIET_START_MINUTE, minute.coerceIn(0, 59))
        }
        _settings.value = readSettings()
    }

    fun setQuietHoursEnd(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_QUIET_END_HOUR, hour.coerceIn(0, 23))
            putInt(KEY_QUIET_END_MINUTE, minute.coerceIn(0, 59))
        }
        _settings.value = readSettings()
    }

    fun getStudyMode(): StudyMode =
        StudyMode.fromKey(prefs.getString(KEY_STUDY_MODE, StudyMode.MIXED.key))

    fun setStudyMode(mode: StudyMode) {
        prefs.edit { putString(KEY_STUDY_MODE, mode.key) }
        _settings.value = readSettings()
    }

    fun getLastAlertTimestamp(): Long = prefs.getLong(KEY_LAST_NOTIFIED_AT, 0L)

    fun setLastAlertTimestamp(timestampMillis: Long) {
        prefs.edit { putLong(KEY_LAST_NOTIFIED_AT, timestampMillis) }
    }

    fun clearLastAlertTimestamp() {
        setLastAlertTimestamp(0L)
    }

    fun getLastNotifiedAt(): Long = getLastAlertTimestamp()

    fun markNotifiedNow(now: Long = System.currentTimeMillis()) {
        setLastAlertTimestamp(now)
    }

    fun getSnoozeUntilMillis(): Long = prefs.getLong(KEY_SNOOZE_UNTIL_MILLIS, 0L)

    fun setSnoozeUntilMillis(timestampMillis: Long) {
        prefs.edit { putLong(KEY_SNOOZE_UNTIL_MILLIS, timestampMillis) }
    }

    fun clearSnoozeUntil() {
        setSnoozeUntilMillis(0L)
    }

    fun getExpectedAlarmTargetMillis(): Long =
        prefs.getLong(KEY_EXPECTED_ALARM_TARGET_MILLIS, 0L)

    fun setExpectedAlarmTargetMillis(targetMillis: Long) {
        prefs.edit { putLong(KEY_EXPECTED_ALARM_TARGET_MILLIS, targetMillis) }
    }

    fun getExpectedCountdownTargetMillis(): Long =
        prefs.getLong(KEY_EXPECTED_COUNTDOWN_TARGET_MILLIS, 0L)

    fun setExpectedCountdownTargetMillis(targetMillis: Long) {
        prefs.edit { putLong(KEY_EXPECTED_COUNTDOWN_TARGET_MILLIS, targetMillis) }
    }

    fun hasCompletedPermissionOnboarding(): Boolean =
        prefs.getBoolean(KEY_HAS_COMPLETED_PERMISSION_ONBOARDING, false)

    fun setHasCompletedPermissionOnboarding(completed: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_COMPLETED_PERMISSION_ONBOARDING, completed) }
    }

    fun hasCleanedDuplicateArticles(): Boolean =
        prefs.getBoolean(KEY_HAS_CLEANED_DUPLICATE_ARTICLES, false)

    fun setHasCleanedDuplicateArticles(cleaned: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_CLEANED_DUPLICATE_ARTICLES, cleaned) }
    }

    fun getArticleCleanupVersion(): Int = prefs.getInt(
        KEY_ARTICLE_CLEANUP_VERSION,
        if (hasCleanedDuplicateArticles()) 1 else 0
    )

    fun needsArticleCleanup(): Boolean =
        getArticleCleanupVersion() < CURRENT_ARTICLE_CLEANUP_VERSION

    fun markArticleCleanupCompleted(version: Int = CURRENT_ARTICLE_CLEANUP_VERSION) {
        prefs.edit {
            putInt(KEY_ARTICLE_CLEANUP_VERSION, version)
            putBoolean(KEY_HAS_CLEANED_DUPLICATE_ARTICLES, true)
        }
    }

    private fun readSettings(): ReminderSettings {
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val liveCountdown = prefs.getBoolean(KEY_LIVE_COUNTDOWN_ENABLED, true)
        val kengSound = prefs.getBoolean(KEY_KENG_SOUND_ENABLED, true)
        val quietHoursEnabled = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, false)
        val startHour = prefs.getInt(
            KEY_QUIET_START_HOUR,
            ReminderSettings.DEFAULT_QUIET_START.hour
        ).coerceIn(0, 23)
        val startMinute = prefs.getInt(
            KEY_QUIET_START_MINUTE,
            ReminderSettings.DEFAULT_QUIET_START.minute
        ).coerceIn(0, 59)
        val endHour = prefs.getInt(
            KEY_QUIET_END_HOUR,
            ReminderSettings.DEFAULT_QUIET_END.hour
        ).coerceIn(0, 23)
        val endMinute = prefs.getInt(
            KEY_QUIET_END_MINUTE,
            ReminderSettings.DEFAULT_QUIET_END.minute
        ).coerceIn(0, 59)

        val studyMode = StudyMode.fromKey(prefs.getString(KEY_STUDY_MODE, StudyMode.MIXED.key))

        return ReminderSettings(
            notificationsEnabled = enabled,
            liveCountdownEnabled = liveCountdown,
            kengSoundEnabled = kengSound,
            quietHoursEnabled = quietHoursEnabled,
            quietHoursStart = ReminderTime(hour = startHour, minute = startMinute),
            quietHoursEnd = ReminderTime(hour = endHour, minute = endMinute),
            studyMode = studyMode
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
        private const val KEY_SNOOZE_UNTIL_MILLIS = "snooze_until_millis"
        private const val KEY_EXPECTED_ALARM_TARGET_MILLIS = "expected_alarm_target_millis"
        private const val KEY_EXPECTED_COUNTDOWN_TARGET_MILLIS = "expected_countdown_target_millis"
        private const val KEY_HAS_COMPLETED_PERMISSION_ONBOARDING =
            "has_completed_permission_onboarding"
        private const val KEY_STUDY_MODE = "study_mode"
        private const val KEY_HAS_CLEANED_DUPLICATE_ARTICLES =
            "has_cleaned_duplicate_articles"
        private const val KEY_ARTICLE_CLEANUP_VERSION =
            "article_cleanup_version"
        const val CURRENT_ARTICLE_CLEANUP_VERSION = 2
    }
}
