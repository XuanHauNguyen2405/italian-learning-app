package com.example.italianlearningapp.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.example.italianlearningapp.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AiConfigSettings(
    val userApiKey: String = "",
    val modelId: String = AiDictionaryService.MODEL_ID,
    val baseUrl: String = AiDictionaryService.BASE_URL,
    val autoAddLemmaEnabled: Boolean = true
)

/**
 * Minimal encryption abstraction so [AiConfigPreferences] can use Android Keystore AES-GCM
 * on devices while remaining 100% unit-testable on the JVM.
 */
interface SecretCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(encoded: String): String
}

/**
 * Lightweight Android Keystore AES-256-GCM cipher (API 24+, no deprecated security-crypto dependency).
 * Encodes ciphertext as `enc_v1:<base64_iv>:<base64_ciphertext>`.
 */
class AndroidKeystoreSecretCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : SecretCipher {

    override fun encrypt(plaintext: String): String {
        return try {
            encryptWithKey(getOrCreateSecretKey(), plaintext)
        } catch (_: GeneralSecurityException) {
            // Keystore entry may have been invalidated (e.g., OEM keystore reset): recreate once.
            deleteKeyIfPresent()
            encryptWithKey(getOrCreateSecretKey(), plaintext)
        } catch (_: KeyStoreException) {
            deleteKeyIfPresent()
            encryptWithKey(getOrCreateSecretKey(), plaintext)
        }
    }

    override fun decrypt(encoded: String): String {
        val parts = encoded.split(':')
        if (parts.size != 3 || parts[0] != FORMAT_PREFIX) {
            throw IllegalArgumentException("Unsupported encrypted key format")
        }
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
        if (iv.isEmpty() || ciphertext.isEmpty()) {
            throw IllegalArgumentException("Corrupted encrypted key payload")
        }
        val secretKey = getExistingSecretKey()
            ?: throw KeyStoreException("AndroidKeyStore key '$keyAlias' not found")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val decryptedBytes = cipher.doFinal(ciphertext)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    private fun encryptWithKey(secretKey: SecretKey, plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
        val encodedCiphertext = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$FORMAT_PREFIX:$encodedIv:$encodedCiphertext"
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun deleteKeyIfPresent() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "italian_srs_ai_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
        const val FORMAT_PREFIX = "enc_v1"
    }
}

internal interface KeyValueStorage {
    fun getString(key: String): String?
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun edit(block: KeyValueEditor.() -> Unit)
}

internal interface KeyValueEditor {
    fun putString(key: String, value: String)
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}

private class SharedPreferencesKeyValueStorage(
    private val prefs: SharedPreferences
) : KeyValueStorage {

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun edit(block: KeyValueEditor.() -> Unit) {
        prefs.edit {
            val editor = object : KeyValueEditor {
                override fun putString(key: String, value: String) {
                    this@edit.putString(key, value)
                }

                override fun putBoolean(key: String, value: Boolean) {
                    this@edit.putBoolean(key, value)
                }

                override fun remove(key: String) {
                    this@edit.remove(key)
                }
            }
            editor.block()
        }
    }
}

class AiConfigPreferences internal constructor(
    private val storage: KeyValueStorage,
    private val cipher: SecretCipher
) {

    constructor(context: Context) : this(
        storage = SharedPreferencesKeyValueStorage(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ),
        cipher = AndroidKeystoreSecretCipher()
    )

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AiConfigSettings> = _settings.asStateFlow()

    fun saveApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        persistApiKey(cleaned)
        _settings.value = readSettings()
    }

    fun saveModelId(modelId: String) {
        val cleaned = modelId.trim().ifBlank { AiDictionaryService.MODEL_ID }
        storage.edit { putString(KEY_MODEL_ID, cleaned) }
        _settings.value = readSettings()
    }

    fun saveBaseUrl(baseUrl: String): Result<String> {
        val validated = validateBaseUrl(baseUrl).getOrElse { return Result.failure(it) }
        storage.edit { putString(KEY_BASE_URL, validated) }
        _settings.value = readSettings()
        return Result.success(validated)
    }

    fun resetBaseUrl() {
        storage.edit { remove(KEY_BASE_URL) }
        _settings.value = readSettings()
    }

    fun saveAll(apiKey: String, modelId: String, baseUrl: String): Result<Unit> {
        val validatedUrl = validateBaseUrl(baseUrl).getOrElse { return Result.failure(it) }
        val cleanedKey = apiKey.trim()
        val cleanedModel = modelId.trim().ifBlank { AiDictionaryService.MODEL_ID }
        persistApiKey(cleanedKey)
        storage.edit {
            putString(KEY_MODEL_ID, cleanedModel)
            putString(KEY_BASE_URL, validatedUrl)
        }
        _settings.value = readSettings()
        return Result.success(Unit)
    }

    fun getEffectiveApiKey(): String {
        val userKey = _settings.value.userApiKey.trim()
        return userKey.ifBlank { BuildConfig.AI_API_KEY.trim() }
    }

    fun getEffectiveModelId(): String {
        return _settings.value.modelId.trim().ifBlank { AiDictionaryService.MODEL_ID }
    }

    fun getEffectiveBaseUrl(): String {
        val raw = _settings.value.baseUrl.trim()
        return validateBaseUrl(raw).getOrElse { AiDictionaryService.BASE_URL }
    }

    fun setAutoAddLemmaEnabled(enabled: Boolean) {
        storage.edit { putBoolean(KEY_AUTO_ADD_LEMMA, enabled) }
        _settings.value = readSettings()
    }

    fun isAutoAddLemmaEnabled(): Boolean = _settings.value.autoAddLemmaEnabled

    fun hasConfiguredApiKey(): Boolean = getEffectiveApiKey().isNotBlank()

    private fun persistApiKey(cleanedKey: String) {
        if (cleanedKey.isEmpty()) {
            clearStoredApiKeys()
            return
        }
        val encrypted = runCatching { cipher.encrypt(cleanedKey) }.getOrNull()
        if (encrypted.isNullOrBlank()) {
            // Never silently fall back to storing plaintext credentials if encryption fails.
            clearStoredApiKeys()
            return
        }
        storage.edit {
            putString(KEY_ENCRYPTED_API_KEY, encrypted)
            remove(KEY_LEGACY_API_KEY)
        }
    }

    private fun clearStoredApiKeys() {
        storage.edit {
            remove(KEY_ENCRYPTED_API_KEY)
            remove(KEY_LEGACY_API_KEY)
        }
    }

    private fun readApiKey(): String {
        val encrypted = storage.getString(KEY_ENCRYPTED_API_KEY).orEmpty().trim()
        if (encrypted.isNotEmpty()) {
            return try {
                cipher.decrypt(encrypted).trim()
            } catch (_: Exception) {
                // Gracefully recover from AEADBadTagException / KeyStoreException / corrupted data
                clearStoredApiKeys()
                ""
            }
        }

        // Seamless migration from legacy plaintext storage on first read
        val legacyPlaintext = storage.getString(KEY_LEGACY_API_KEY).orEmpty().trim()
        if (legacyPlaintext.isNotEmpty()) {
            val migratedEncrypted = runCatching { cipher.encrypt(legacyPlaintext) }.getOrNull()
            if (!migratedEncrypted.isNullOrBlank()) {
                storage.edit {
                    putString(KEY_ENCRYPTED_API_KEY, migratedEncrypted)
                    remove(KEY_LEGACY_API_KEY)
                }
                return legacyPlaintext
            } else {
                clearStoredApiKeys()
                return ""
            }
        }

        return ""
    }

    private fun readSettings(): AiConfigSettings {
        val userApiKey = readApiKey()
        val modelId = storage.getString(KEY_MODEL_ID)
            .orEmpty()
            .trim()
            .ifBlank { AiDictionaryService.MODEL_ID }
        val storedBaseUrl = storage.getString(KEY_BASE_URL).orEmpty().trim()
        val baseUrl = if (storedBaseUrl.isBlank()) {
            AiDictionaryService.BASE_URL
        } else {
            validateBaseUrl(storedBaseUrl).getOrElse { AiDictionaryService.BASE_URL }
        }
        val autoAddLemmaEnabled = storage.getBoolean(KEY_AUTO_ADD_LEMMA, true)
        return AiConfigSettings(
            userApiKey = userApiKey,
            modelId = modelId,
            baseUrl = baseUrl,
            autoAddLemmaEnabled = autoAddLemmaEnabled
        )
    }

    companion object {
        const val PREFS_NAME = "italian_ai_config_prefs"
        internal const val KEY_LEGACY_API_KEY = "user_ai_api_key"
        internal const val KEY_ENCRYPTED_API_KEY = "user_ai_api_key_enc"
        internal const val KEY_MODEL_ID = "ai_model_id"
        internal const val KEY_BASE_URL = "ai_base_url"
        internal const val KEY_AUTO_ADD_LEMMA = "auto_add_lemma_enabled"

        /**
         * Validates a user-configured OpenAI-compatible AI Base URL.
         * Only valid `https://` URLs without embedded credentials are permitted so API keys
         * are never transmitted over unencrypted HTTP. Blank input defaults to [AiDictionaryService.BASE_URL].
         */
        fun validateBaseUrl(rawUrl: String): Result<String> {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) {
                return Result.success(AiDictionaryService.BASE_URL)
            }
            val lower = trimmed.lowercase()
            if (lower.startsWith("http://")) {
                return Result.failure(
                    IllegalArgumentException(
                        "Base URL không an toàn: chỉ chấp nhận giao thức HTTPS (bắt đầu bằng https://)."
                    )
                )
            }
            if (!lower.startsWith("https://")) {
                return Result.failure(
                    IllegalArgumentException(
                        "Base URL không hợp lệ: vui lòng sử dụng địa chỉ HTTPS (bắt đầu bằng https://)."
                    )
                )
            }
            val parsed = trimmed.toHttpUrlOrNull()
                ?: return Result.failure(
                    IllegalArgumentException(
                        "Base URL không hợp lệ. Vui lòng kiểm tra lại định dạng https://..."
                    )
                )
            if (parsed.scheme != "https" || parsed.host.isBlank()) {
                return Result.failure(
                    IllegalArgumentException(
                        "Base URL không hợp lệ: chỉ chấp nhận tên miền HTTPS hợp lệ."
                    )
                )
            }
            if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
                return Result.failure(
                    IllegalArgumentException(
                        "Base URL không được chứa thông tin đăng nhập trong đường dẫn."
                    )
                )
            }
            val normalized = parsed.toString().let { if (it.endsWith("/")) it else "$it/" }
            return Result.success(normalized)
        }
    }
}
