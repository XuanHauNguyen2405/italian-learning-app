package com.example.italianlearningapp.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyStoreException
import javax.crypto.AEADBadTagException

class AiConfigPreferencesTest {

    private class InMemoryKeyValueStorage : KeyValueStorage {
        val strings = LinkedHashMap<String, String>()
        val booleans = LinkedHashMap<String, Boolean>()

        override fun getString(key: String): String? = strings[key]

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            booleans[key] ?: defaultValue

        override fun edit(block: KeyValueEditor.() -> Unit) {
            val editor = object : KeyValueEditor {
                override fun putString(key: String, value: String) {
                    strings[key] = value
                }

                override fun putBoolean(key: String, value: Boolean) {
                    booleans[key] = value
                }

                override fun remove(key: String) {
                    strings.remove(key)
                    booleans.remove(key)
                }
            }
            editor.block()
        }
    }

    private class FakeAesGcmCipher(
        private val decryptFailure: (() -> Throwable)? = null
    ) : SecretCipher {
        override fun encrypt(plaintext: String): String {
            val reversed = plaintext.reversed()
            return "${AndroidKeystoreSecretCipher.FORMAT_PREFIX}:ZmFrZV9pdg==:$reversed"
        }

        override fun decrypt(encoded: String): String {
            decryptFailure?.invoke()?.let { throw it }
            val parts = encoded.split(':')
            if (parts.size != 3 || parts[0] != AndroidKeystoreSecretCipher.FORMAT_PREFIX) {
                throw IllegalArgumentException("Malformed ciphertext")
            }
            return parts[2].reversed()
        }
    }

    @Test
    fun `saveApiKey stores encrypted payload and never leaves plaintext key in storage`() {
        val storage = InMemoryKeyValueStorage()
        val prefs = AiConfigPreferences(storage = storage, cipher = FakeAesGcmCipher())

        prefs.saveApiKey("gsk_secret_token_123456")

        assertEquals("gsk_secret_token_123456", prefs.settings.value.userApiKey)
        assertNull(storage.strings[AiConfigPreferences.KEY_LEGACY_API_KEY])
        val storedCiphertext = storage.strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY].orEmpty()
        assertTrue(storedCiphertext.startsWith("${AndroidKeystoreSecretCipher.FORMAT_PREFIX}:"))
        assertFalse(storedCiphertext.contains("gsk_secret_token_123456"))

        // Re-opening preferences decrypts the saved key cleanly
        val reopened = AiConfigPreferences(storage = storage, cipher = FakeAesGcmCipher())
        assertEquals("gsk_secret_token_123456", reopened.settings.value.userApiKey)
    }

    @Test
    fun `legacy plaintext API key is migrated transparently to encrypted storage on first read`() {
        val storage = InMemoryKeyValueStorage().apply {
            strings[AiConfigPreferences.KEY_LEGACY_API_KEY] = "gsk_legacy_plain_987654"
        }

        val prefs = AiConfigPreferences(storage = storage, cipher = FakeAesGcmCipher())

        assertEquals("gsk_legacy_plain_987654", prefs.settings.value.userApiKey)
        assertNull(
            "Legacy plaintext key must be removed after migration",
            storage.strings[AiConfigPreferences.KEY_LEGACY_API_KEY]
        )
        val encrypted = storage.strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY].orEmpty()
        assertTrue(encrypted.startsWith("${AndroidKeystoreSecretCipher.FORMAT_PREFIX}:"))
        assertFalse(encrypted.contains("gsk_legacy_plain_987654"))
    }

    @Test
    fun `corrupted ciphertext or keystore failure recovers gracefully without crashing`() {
        // Case 1: AEADBadTagException
        val storageAead = InMemoryKeyValueStorage().apply {
            strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY] = "enc_v1:aXY=:Y2lwaGVy"
        }
        val prefsAead = AiConfigPreferences(
            storage = storageAead,
            cipher = FakeAesGcmCipher(decryptFailure = { AEADBadTagException("Tag mismatch") })
        )
        assertEquals("", prefsAead.settings.value.userApiKey)
        assertNull(storageAead.strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY])

        // Case 2: KeyStoreException
        val storageKeystore = InMemoryKeyValueStorage().apply {
            strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY] = "enc_v1:aXY=:Y2lwaGVy"
        }
        val prefsKeystore = AiConfigPreferences(
            storage = storageKeystore,
            cipher = FakeAesGcmCipher(decryptFailure = { KeyStoreException("Key invalidated") })
        )
        assertEquals("", prefsKeystore.settings.value.userApiKey)
        assertNull(storageKeystore.strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY])

        // Case 3: Corrupted non-enc_v1 payload
        val storageCorrupt = InMemoryKeyValueStorage().apply {
            strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY] = "not-a-valid-encrypted-blob"
        }
        val prefsCorrupt = AiConfigPreferences(
            storage = storageCorrupt,
            cipher = FakeAesGcmCipher()
        )
        assertEquals("", prefsCorrupt.settings.value.userApiKey)
        assertNull(storageCorrupt.strings[AiConfigPreferences.KEY_ENCRYPTED_API_KEY])
    }

    @Test
    fun `validateBaseUrl allows HTTPS and blank default while rejecting HTTP and malformed URLs`() {
        val defaultRes = AiConfigPreferences.validateBaseUrl("")
        assertTrue(defaultRes.isSuccess)
        assertEquals(AiDictionaryService.BASE_URL, defaultRes.getOrNull())

        val validHttps = AiConfigPreferences.validateBaseUrl("https://api.openai.com/v1")
        assertTrue(validHttps.isSuccess)
        assertEquals("https://api.openai.com/v1/", validHttps.getOrNull())

        val httpRes = AiConfigPreferences.validateBaseUrl("http://api.groq.com/openai/v1/")
        assertTrue(httpRes.isFailure)
        assertTrue(httpRes.exceptionOrNull()?.message.orEmpty().contains("HTTPS"))

        val ftpRes = AiConfigPreferences.validateBaseUrl("ftp://example.com/v1")
        assertTrue(ftpRes.isFailure)

        val malformedRes = AiConfigPreferences.validateBaseUrl("not a url")
        assertTrue(malformedRes.isFailure)

        val embeddedCreds = AiConfigPreferences.validateBaseUrl("https://user:pass@api.example.com/v1/")
        assertTrue(embeddedCreds.isFailure)
    }

    @Test
    fun `saveAll rejects insecure HTTP URL without overwriting existing valid configuration`() {
        val storage = InMemoryKeyValueStorage()
        val prefs = AiConfigPreferences(storage = storage, cipher = FakeAesGcmCipher())

        val initial = prefs.saveAll(
            apiKey = "gsk_valid_key_111",
            modelId = "openai/gpt-oss-120b",
            baseUrl = "https://api.groq.com/openai/v1/"
        )
        assertTrue(initial.isSuccess)

        val rejected = prefs.saveAll(
            apiKey = "gsk_other_key_222",
            modelId = "openai/gpt-oss-20b",
            baseUrl = "http://insecure.example.com/v1/"
        )
        assertTrue(rejected.isFailure)
        assertEquals("gsk_valid_key_111", prefs.settings.value.userApiKey)
        assertEquals("https://api.groq.com/openai/v1/", prefs.settings.value.baseUrl)
    }
}
