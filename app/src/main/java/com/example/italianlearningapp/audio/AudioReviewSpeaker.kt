package com.example.italianlearningapp.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Snapshot of offline TTS voice readiness for Italian (`it-IT`) and Vietnamese (`vi-VN`).
 */
data class TtsAvailability(
    val italianAvailable: Boolean,
    val vietnameseAvailable: Boolean,
    val engineReady: Boolean = italianAvailable || vietnameseAvailable
)

/**
 * Pure TTS speaker abstraction so the Audio Review state machine and ViewModel remain 100%
 * JVM unit-testable without real Android `TextToSpeech` or `AudioManager`.
 */
interface AudioReviewSpeaker {
    suspend fun checkAvailability(): TtsAvailability

    suspend fun speak(
        text: String,
        localeTag: String,
        speechRate: Float
    ): Boolean

    fun setOnAudioFocusLostListener(listener: (() -> Unit)?) = Unit

    fun stop()

    fun release()
}

/**
 * Pure text normalizer for spoken Italian/Vietnamese prompts:
 * - strips Markdown formatting (`*`, `_`, `` ` ``, `#`, `~`)
 * - removes parenthetical grammar annotations like `(m.)`, `(f.)`, `(sostantivo)`, `(pl.)`
 * - expands full Italian noun + definite/indefinite article via [ItalianWordFormatter]
 */
object AudioSpeechTextNormalizer {
    private val MARKDOWN_CHARS_REGEX = Regex("[*_`#~\\[\\]]+")
    private val PARENTHETICAL_TAG_REGEX = Regex("\\s*\\([^)]*\\)")
    private val SLASH_GENDER_ENDING_REGEX = Regex("([\\p{L}]+)/[aAeEiIoO]\\b")
    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

    fun normalizeForSpeech(rawText: String): String {
        if (rawText.isBlank()) return ""
        return rawText
            .replace(PARENTHETICAL_TAG_REGEX, " ")
            .replace(SLASH_GENDER_ENDING_REGEX, "$1")
            .replace(MARKDOWN_CHARS_REGEX, "")
            .replace('’', '\'')
            .replace(MULTI_WHITESPACE_REGEX, " ")
            .trim()
    }

    fun buildSpokenItalianWord(word: WordEntity): String {
        val formatted = ItalianWordFormatter.formatWithArticle(
            article = word.article,
            word = word.italianWord
        )
        return normalizeForSpeech(formatted)
    }
}

/**
 * Production Android implementation wrapping [TextToSpeech] + [AudioManager] audio focus.
 * Bridges [UtteranceProgressListener] to suspending coroutines with a timeout safety guard
 * so a stalled device TTS engine can never hang the hands-free playback loop.
 */
class AndroidAudioReviewSpeaker(
    context: Context
) : AudioReviewSpeaker {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val initLock = Any()
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var initDeferred: CompletableDeferred<Boolean>? = null
    @Volatile
    private var isReleased = false

    @Volatile
    private var onAudioFocusLostListener: (() -> Unit)? = null

    @Volatile
    private var hasAudioFocus = false
    private var focusRequest: AudioFocusRequest? = null

    private val pendingUtterances = ConcurrentHashMap<String, CancellableContinuation<Boolean>>()

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = false
                stopTtsOnly()
                onAudioFocusLostListener?.invoke()
            }
        }
    }

    override fun setOnAudioFocusLostListener(listener: (() -> Unit)?) {
        onAudioFocusLostListener = listener
    }

    private suspend fun ensureInitialized(): Boolean {
        if (isReleased) return false
        val deferred = synchronized(initLock) {
            if (isReleased) return false
            initDeferred?.let { return@synchronized it }
            val created = CompletableDeferred<Boolean>()
            initDeferred = created
            try {
                val engine = TextToSpeech(appContext) { status ->
                    val success = status == TextToSpeech.SUCCESS && !isReleased
                    created.complete(success)
                }
                engine.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            completeUtterance(utteranceId, true)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            completeUtterance(utteranceId, false)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            completeUtterance(utteranceId, false)
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            completeUtterance(utteranceId, false)
                        }
                    }
                )
                tts = engine
            } catch (_: Throwable) {
                created.complete(false)
            }
            created
        }
        return withTimeoutOrNull(INIT_TIMEOUT_MS) { deferred.await() } == true
    }

    override suspend fun checkAvailability(): TtsAvailability {
        val ready = ensureInitialized()
        val engine = tts
        if (!ready || engine == null || isReleased) {
            return TtsAvailability(
                italianAvailable = false,
                vietnameseAvailable = false,
                engineReady = false
            )
        }
        val itAvail = isLocaleAvailable(engine, Locale.forLanguageTag(LOCALE_IT)) ||
            isLocaleAvailable(engine, Locale.ITALIAN)
        val viAvail = isLocaleAvailable(engine, Locale.forLanguageTag(LOCALE_VI)) ||
            isLocaleAvailable(engine, Locale.forLanguageTag("vi"))
        return TtsAvailability(
            italianAvailable = itAvail,
            vietnameseAvailable = viAvail,
            engineReady = true
        )
    }

    override suspend fun speak(
        text: String,
        localeTag: String,
        speechRate: Float
    ): Boolean {
        val cleaned = AudioSpeechTextNormalizer.normalizeForSpeech(text)
        if (cleaned.isBlank() || isReleased) return false
        if (!ensureInitialized()) return false
        val engine = tts ?: return false

        val locale = resolveLocale(engine, localeTag) ?: return false
        if (!requestAudioFocus()) return false

        val utteranceId = UUID.randomUUID().toString()
        val timeoutMs = computeSpeakTimeoutMs(cleaned, speechRate)

        val completed = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Boolean> { cont ->
                pendingUtterances[utteranceId] = cont
                cont.invokeOnCancellation {
                    pendingUtterances.remove(utteranceId)
                    runCatching { engine.stop() }
                }

                val langResult = runCatching { engine.setLanguage(locale) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                    langResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    completeUtterance(utteranceId, false)
                    return@suspendCancellableCoroutine
                }

                runCatching {
                    engine.setSpeechRate(speechRate.coerceIn(0.5f, 1.5f))
                }
                val speakStatus = runCatching {
                    engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                }.getOrDefault(TextToSpeech.ERROR)

                if (speakStatus != TextToSpeech.SUCCESS) {
                    completeUtterance(utteranceId, false)
                }
            }
        }

        if (completed == null) {
            // Timed out waiting for a stalled TTS engine; flush cleanly so loop never hangs.
            pendingUtterances.remove(utteranceId)
            runCatching { engine.stop() }
            return false
        }
        return completed
    }

    override fun stop() {
        stopTtsOnly()
        abandonAudioFocus()
    }

    override fun release() {
        isReleased = true
        onAudioFocusLostListener = null
        stopTtsOnly()
        abandonAudioFocus()
        synchronized(initLock) {
            runCatching { tts?.shutdown() }
            tts = null
            initDeferred?.complete(false)
            initDeferred = null
        }
    }

    private fun stopTtsOnly() {
        runCatching { tts?.stop() }
        val keys = pendingUtterances.keys.toList()
        keys.forEach { id -> completeUtterance(id, false) }
    }

    private fun completeUtterance(utteranceId: String?, result: Boolean) {
        if (utteranceId == null) return
        val cont = pendingUtterances.remove(utteranceId) ?: return
        if (cont.isActive) {
            cont.resume(result)
        }
    }

    private fun resolveLocale(engine: TextToSpeech, localeTag: String): Locale? {
        val primary = Locale.forLanguageTag(localeTag)
        if (isLocaleAvailable(engine, primary)) return primary
        val fallback = when {
            localeTag.startsWith("it", ignoreCase = true) -> Locale.ITALIAN
            localeTag.startsWith("vi", ignoreCase = true) -> Locale.forLanguageTag("vi")
            else -> null
        }
        return if (fallback != null && isLocaleAvailable(engine, fallback)) fallback else null
    }

    private fun isLocaleAvailable(engine: TextToSpeech, locale: Locale): Boolean {
        val status = runCatching { engine.isLanguageAvailable(locale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        return status >= TextToSpeech.LANG_AVAILABLE
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        if (hasAudioFocus) return true
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
            focusRequest = req
            manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        hasAudioFocus = granted
        return granted
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (!hasAudioFocus && focusRequest == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { req ->
                runCatching { manager.abandonAudioFocusRequest(req) }
            }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { manager.abandonAudioFocus(audioFocusChangeListener) }
        }
        hasAudioFocus = false
    }

    companion object {
        const val LOCALE_IT = "it-IT"
        const val LOCALE_VI = "vi-VN"
        private const val INIT_TIMEOUT_MS = 8_000L

        internal fun computeSpeakTimeoutMs(text: String, speechRate: Float): Long {
            val safeRate = speechRate.coerceIn(0.5f, 1.5f)
            val estimatedMs = ((text.length * 140L) / safeRate).toLong() + 6_000L
            return estimatedMs.coerceIn(8_000L, 25_000L)
        }
    }
}
