package com.example.italianlearningapp.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class ItalianTtsManager(
    context: Context?,
    private val isPreview: Boolean = false
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        if (!isPreview && context != null) {
            tts = TextToSpeech(context.applicationContext, this).apply {
                setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                        }
                    }
                )
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val result = engine.setLanguage(Locale.ITALIAN)
            _isReady.value = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
        } else {
            _isReady.value = false
        }
    }

    fun speakWord(word: String, article: String? = null) {
        speak(text = combineWordWithArticle(word, article), speechRate = NORMAL_SPEECH_RATE)
    }

    fun speakWordSlow(word: String, article: String? = null) {
        speakSlow(combineWordWithArticle(word, article))
    }

    fun speakSlow(text: String) {
        speak(text = text.trim(), speechRate = SLOW_SPEECH_RATE)
    }

    fun speakSentence(sentence: String) {
        speak(text = sentence.trim(), speechRate = NORMAL_SPEECH_RATE)
    }

    private fun combineWordWithArticle(word: String, article: String?): String = buildString {
        if (!article.isNullOrBlank()) {
            append(article.trim())
            if (!article.trim().endsWith("'")) {
                append(' ')
            }
        }
        append(word.trim())
    }

    companion object {
        const val NORMAL_SPEECH_RATE = 1.0f
        const val SLOW_SPEECH_RATE = 0.75f
    }

    fun speak(text: String, speechRate: Float = 0.95f) {
        if (isPreview || !_isReady.value || text.isBlank()) return
        val engine = tts ?: return
        engine.setSpeechRate(speechRate)
        engine.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            UUID.randomUUID().toString()
        )
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        _isReady.value = false
        _isSpeaking.value = false
    }
}

@Composable
fun rememberItalianTtsManager(): ItalianTtsManager {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val manager = remember(context, isPreview) {
        ItalianTtsManager(
            context = if (isPreview) null else context,
            isPreview = isPreview
        )
    }
    DisposableEffect(manager) {
        onDispose {
            manager.shutdown()
        }
    }
    return manager
}
