package com.example.italianlearningapp.data.remote

import android.content.Context
import androidx.core.content.edit
import com.example.italianlearningapp.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiConfigSettings(
    val userApiKey: String = "",
    val modelId: String = GeminiService.MODEL_ID,
    val baseUrl: String = GeminiService.BASE_URL,
    val autoAddLemmaEnabled: Boolean = true
)

class AiConfigPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AiConfigSettings> = _settings.asStateFlow()

    fun saveApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        prefs.edit {
            if (cleaned.isEmpty()) {
                remove(KEY_API_KEY)
            } else {
                putString(KEY_API_KEY, cleaned)
            }
        }
        _settings.value = readSettings()
    }

    fun saveModelId(modelId: String) {
        val cleaned = modelId.trim().ifBlank { GeminiService.MODEL_ID }
        prefs.edit { putString(KEY_MODEL_ID, cleaned) }
        _settings.value = readSettings()
    }

    fun saveBaseUrl(baseUrl: String) {
        val cleaned = baseUrl.trim().ifBlank { GeminiService.BASE_URL }
        prefs.edit { putString(KEY_BASE_URL, cleaned) }
        _settings.value = readSettings()
    }

    fun resetBaseUrl() {
        prefs.edit { remove(KEY_BASE_URL) }
        _settings.value = readSettings()
    }

    fun saveAll(apiKey: String, modelId: String, baseUrl: String) {
        val cleanedKey = apiKey.trim()
        val cleanedModel = modelId.trim().ifBlank { GeminiService.MODEL_ID }
        val cleanedUrl = baseUrl.trim().ifBlank { GeminiService.BASE_URL }
        prefs.edit {
            if (cleanedKey.isEmpty()) {
                remove(KEY_API_KEY)
            } else {
                putString(KEY_API_KEY, cleanedKey)
            }
            putString(KEY_MODEL_ID, cleanedModel)
            putString(KEY_BASE_URL, cleanedUrl)
        }
        _settings.value = readSettings()
    }

    fun getEffectiveApiKey(): String {
        val userKey = _settings.value.userApiKey.trim()
        return userKey.ifBlank { BuildConfig.AI_API_KEY.trim() }
    }

    fun getEffectiveModelId(): String {
        return _settings.value.modelId.trim().ifBlank { GeminiService.MODEL_ID }
    }

    fun getEffectiveBaseUrl(): String {
        return _settings.value.baseUrl.trim().ifBlank { GeminiService.BASE_URL }
    }

    fun setAutoAddLemmaEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_ADD_LEMMA, enabled) }
        _settings.value = readSettings()
    }

    fun isAutoAddLemmaEnabled(): Boolean = _settings.value.autoAddLemmaEnabled

    fun hasConfiguredApiKey(): Boolean = getEffectiveApiKey().isNotBlank()

    private fun readSettings(): AiConfigSettings {
        val userApiKey = prefs.getString(KEY_API_KEY, "").orEmpty().trim()
        val modelId = prefs.getString(KEY_MODEL_ID, GeminiService.MODEL_ID)
            .orEmpty()
            .trim()
            .ifBlank { GeminiService.MODEL_ID }
        val baseUrl = prefs.getString(KEY_BASE_URL, GeminiService.BASE_URL)
            .orEmpty()
            .trim()
            .ifBlank { GeminiService.BASE_URL }
        val autoAddLemmaEnabled = prefs.getBoolean(KEY_AUTO_ADD_LEMMA, true)
        return AiConfigSettings(
            userApiKey = userApiKey,
            modelId = modelId,
            baseUrl = baseUrl,
            autoAddLemmaEnabled = autoAddLemmaEnabled
        )
    }

    companion object {
        private const val PREFS_NAME = "italian_ai_config_prefs"
        private const val KEY_API_KEY = "user_ai_api_key"
        private const val KEY_MODEL_ID = "ai_model_id"
        private const val KEY_BASE_URL = "ai_base_url"
        private const val KEY_AUTO_ADD_LEMMA = "auto_add_lemma_enabled"
    }
}
