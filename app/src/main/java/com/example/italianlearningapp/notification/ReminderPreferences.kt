package com.example.italianlearningapp.notification

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class ReminderTime(
    val hour: Int,
    val minute: Int
) {
    fun format(): String = String.format(Locale.US, "%02d:%02d", hour, minute)
}

data class ReminderSettings(
    val notificationsEnabled: Boolean = true,
    val slots: List<ReminderTime> = DEFAULT_SLOTS
) {
    companion object {
        val DEFAULT_SLOTS = listOf(
            ReminderTime(hour = 8, minute = 30),
            ReminderTime(hour = 13, minute = 0),
            ReminderTime(hour = 21, minute = 0)
        )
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
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _settings.value = readSettings()
    }

    fun updateSlot(index: Int, hour: Int, minute: Int) {
        if (index !in 0..2) return
        prefs.edit()
            .putInt(keyHour(index), hour.coerceIn(0, 23))
            .putInt(keyMinute(index), minute.coerceIn(0, 59))
            .apply()
        _settings.value = readSettings()
    }

    fun getLastNotifiedAt(): Long = prefs.getLong(KEY_LAST_NOTIFIED_AT, 0L)

    fun markNotifiedNow(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_NOTIFIED_AT, now).apply()
    }

    private fun readSettings(): ReminderSettings {
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val slots = ReminderSettings.DEFAULT_SLOTS.mapIndexed { index, defaultTime ->
            val hour = prefs.getInt(keyHour(index), defaultTime.hour).coerceIn(0, 23)
            val minute = prefs.getInt(keyMinute(index), defaultTime.minute).coerceIn(0, 59)
            ReminderTime(hour = hour, minute = minute)
        }
        return ReminderSettings(
            notificationsEnabled = enabled,
            slots = slots
        )
    }

    companion object {
        private const val PREFS_NAME = "italian_srs_reminder_prefs"
        private const val KEY_ENABLED = "notifications_enabled"
        private const val KEY_LAST_NOTIFIED_AT = "last_notified_at"

        private fun keyHour(index: Int) = "slot_${index}_hour"
        private fun keyMinute(index: Int) = "slot_${index}_minute"
    }
}
