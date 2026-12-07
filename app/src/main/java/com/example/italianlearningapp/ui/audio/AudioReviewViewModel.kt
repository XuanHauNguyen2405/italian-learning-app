package com.example.italianlearningapp.ui.audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.audio.AndroidAudioReviewSpeaker
import com.example.italianlearningapp.audio.AudioReviewSpeaker
import com.example.italianlearningapp.audio.AudioSpeechTextNormalizer
import com.example.italianlearningapp.audio.TtsAvailability
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.practice.AtomicSenseSelection
import com.example.italianlearningapp.domain.practice.AtomicSenseSelector
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class AudioReviewDirection(
    val key: String,
    val label: String,
    val subtitle: String
) {
    VI_TO_IT(
        key = ReminderSettings.AUDIO_DIRECTION_VI_TO_IT,
        label = "Việt → Ý",
        subtitle = "Nghe tiếng Việt, tự nói tiếng Ý"
    ),
    IT_TO_VI(
        key = ReminderSettings.AUDIO_DIRECTION_IT_TO_VI,
        label = "Ý → Việt",
        subtitle = "Nghe tiếng Ý, nhẩm nghĩa Việt"
    );

    companion object {
        fun fromKey(key: String?): AudioReviewDirection {
            return entries.firstOrNull { it.key == key } ?: VI_TO_IT
        }
    }
}

enum class AudioDeckSource(val label: String) {
    NEEDS_REINFORCEMENT("Từ cần củng cố"),
    DUE_TODAY("Đến hạn hôm nay"),
    RANDOM("Ngẫu nhiên")
}

enum class AudioPhase {
    IDLE,
    SPEAKING_PROMPT,
    THINKING_PAUSE,
    SPEAKING_ANSWER,
    SPEAKING_EXAMPLE,
    TRANSITION_PAUSE,
    PAUSED,
    COMPLETED
}

data class AudioReviewCard(
    val wordWithDetails: WordWithDetails,
    val senseSelection: AtomicSenseSelection,
    val displayItalianWord: String,
    val spokenItalianWord: String,
    val vietnameseMeaning: String,
    val exampleItalian: String,
    val exampleVietnamese: String,
    val isRepeatCopy: Boolean = false
)

data class AudioReviewUiState(
    val isLoading: Boolean = true,
    val deckSource: AudioDeckSource = AudioDeckSource.NEEDS_REINFORCEMENT,
    val direction: AudioReviewDirection = AudioReviewDirection.VI_TO_IT,
    val thinkPauseSeconds: Int = ReminderSettings.DEFAULT_AUDIO_THINK_PAUSE_SECONDS,
    val speechRate: Float = ReminderSettings.DEFAULT_AUDIO_SPEECH_RATE,
    val includeExample: Boolean = true,
    val queue: List<AudioReviewCard> = emptyList(),
    val currentIndex: Int = 0,
    val phase: AudioPhase = AudioPhase.IDLE,
    val isPlaying: Boolean = false,
    val thinkRemainingMs: Long = 0L,
    val thinkTotalMs: Long = 0L,
    val ttsAvailability: TtsAvailability? = null,
    val showMissingViTtsNotice: Boolean = false,
    val viNoticeDismissed: Boolean = false,
    val repeatQueuedWordIds: Set<Long> = emptySet(),
    val feedbackBanner: String? = null
) {
    val currentCard: AudioReviewCard?
        get() = queue.getOrNull(currentIndex)

    val totalCount: Int
        get() = queue.size

    val isAnswerRevealed: Boolean
        get() = phase == AudioPhase.SPEAKING_ANSWER ||
            phase == AudioPhase.SPEAKING_EXAMPLE ||
            phase == AudioPhase.TRANSITION_PAUSE ||
            phase == AudioPhase.COMPLETED

    val hasPrevious: Boolean
        get() = currentIndex > 0

    val hasNext: Boolean
        get() = currentIndex < queue.lastIndex

    val isCurrentCardMarkedRepeat: Boolean
        get() = currentCard?.wordWithDetails?.word?.id?.let { it in repeatQueuedWordIds } == true
}

/**
 * Pure hands-free Pimsleur-style Audio Review ViewModel.
 * Strictly isolated from SRS persistence: never mutates `SrsProgressEntity`,
 * never consumes `dailyReviewLimit` / `dailyReviewedWordIds`, and never writes `review_logs`.
 */
class AudioReviewViewModel(
    private val repository: WordRepository,
    private val speaker: AudioReviewSpeaker,
    private val reminderPreferences: ReminderPreferences? = null,
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
    private val random: Random = Random.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(readInitialUiState())
    val uiState: StateFlow<AudioReviewUiState> = _uiState.asStateFlow()

    private var playbackJob: Job? = null
    private var hasLoadedOnce = false

    init {
        speaker.setOnAudioFocusLostListener {
            pausePlayback()
        }
    }

    private fun readInitialUiState(): AudioReviewUiState {
        val settings = reminderPreferences?.getSettings(clockMillisProvider())
        return AudioReviewUiState(
            isLoading = true,
            direction = AudioReviewDirection.fromKey(settings?.audioReviewDirection),
            thinkPauseSeconds = settings?.audioThinkPauseSeconds
                ?: ReminderSettings.DEFAULT_AUDIO_THINK_PAUSE_SECONDS,
            speechRate = settings?.audioSpeechRate
                ?: ReminderSettings.DEFAULT_AUDIO_SPEECH_RATE,
            includeExample = settings?.audioIncludeExample ?: true
        )
    }

    fun initializeSession(forceReload: Boolean = false) {
        if (hasLoadedOnce && !forceReload) return
        hasLoadedOnce = true
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val availability = speaker.checkAvailability()
            val showViNotice = !availability.vietnameseAvailable
            val currentSource = _uiState.value.deckSource
            val cards = loadDeckCards(currentSource)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    queue = cards,
                    currentIndex = 0,
                    phase = AudioPhase.IDLE,
                    isPlaying = false,
                    thinkRemainingMs = 0L,
                    thinkTotalMs = 0L,
                    ttsAvailability = availability,
                    showMissingViTtsNotice = showViNotice && !it.viNoticeDismissed,
                    repeatQueuedWordIds = emptySet(),
                    feedbackBanner = null
                )
            }
        }
    }

    fun selectDeckSource(source: AudioDeckSource) {
        if (_uiState.value.deckSource == source && _uiState.value.queue.isNotEmpty()) return
        cancelActivePlayback()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    deckSource = source,
                    isPlaying = false,
                    phase = AudioPhase.IDLE,
                    thinkRemainingMs = 0L,
                    thinkTotalMs = 0L,
                    feedbackBanner = null
                )
            }
            val cards = loadDeckCards(source)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    queue = cards,
                    currentIndex = 0,
                    phase = AudioPhase.IDLE,
                    isPlaying = false,
                    repeatQueuedWordIds = emptySet()
                )
            }
        }
    }

    fun selectDirection(direction: AudioReviewDirection) {
        if (_uiState.value.direction == direction) return
        reminderPreferences?.setAudioReviewDirection(direction.key)
        val wasPlaying = _uiState.value.isPlaying
        cancelActivePlayback()
        _uiState.update {
            it.copy(
                direction = direction,
                phase = if (wasPlaying) AudioPhase.SPEAKING_PROMPT else AudioPhase.IDLE,
                thinkRemainingMs = 0L,
                thinkTotalMs = 0L,
                feedbackBanner = null
            )
        }
        if (wasPlaying) {
            startPlaybackFrom(_uiState.value.currentIndex)
        }
    }

    fun selectThinkPauseSeconds(seconds: Int) {
        val sanitized = if (seconds in ReminderSettings.AUDIO_THINK_PAUSE_OPTIONS) {
            seconds
        } else {
            ReminderSettings.DEFAULT_AUDIO_THINK_PAUSE_SECONDS
        }
        reminderPreferences?.setAudioThinkPauseSeconds(sanitized)
        _uiState.update { it.copy(thinkPauseSeconds = sanitized) }
    }

    fun selectSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.3f)
        reminderPreferences?.setAudioSpeechRate(clamped)
        _uiState.update { it.copy(speechRate = clamped) }
    }

    fun toggleIncludeExample(include: Boolean) {
        reminderPreferences?.setAudioIncludeExample(include)
        _uiState.update { it.copy(includeExample = include) }
    }

    fun dismissMissingViTtsNotice() {
        _uiState.update {
            it.copy(showMissingViTtsNotice = false, viNoticeDismissed = true)
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.isLoading || state.queue.isEmpty()) return

        if (state.isPlaying) {
            pausePlayback()
            return
        }

        val startIndex = if (state.phase == AudioPhase.COMPLETED || state.currentIndex >= state.queue.size) {
            0
        } else {
            state.currentIndex
        }
        startPlaybackFrom(startIndex)
    }

    fun pausePlayback() {
        cancelActivePlayback()
        _uiState.update { state ->
            if (!state.isPlaying && state.phase == AudioPhase.IDLE) {
                state
            } else {
                state.copy(
                    isPlaying = false,
                    phase = if (state.phase == AudioPhase.COMPLETED) AudioPhase.COMPLETED else AudioPhase.PAUSED,
                    thinkRemainingMs = 0L
                )
            }
        }
    }

    fun stopPlayback() {
        cancelActivePlayback()
        _uiState.update { state ->
            state.copy(
                isPlaying = false,
                phase = if (state.phase == AudioPhase.COMPLETED) AudioPhase.COMPLETED else AudioPhase.IDLE,
                thinkRemainingMs = 0L
            )
        }
    }

    fun nextCard() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val wasPlaying = state.isPlaying
        cancelActivePlayback()

        val nextIdx = state.currentIndex + 1
        if (nextIdx >= state.queue.size) {
            _uiState.update {
                it.copy(
                    currentIndex = state.queue.lastIndex,
                    phase = AudioPhase.COMPLETED,
                    isPlaying = false,
                    thinkRemainingMs = 0L,
                    thinkTotalMs = 0L,
                    feedbackBanner = null
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                currentIndex = nextIdx,
                phase = if (wasPlaying) AudioPhase.SPEAKING_PROMPT else AudioPhase.IDLE,
                isPlaying = wasPlaying,
                thinkRemainingMs = 0L,
                thinkTotalMs = 0L,
                feedbackBanner = null
            )
        }
        if (wasPlaying) {
            startPlaybackFrom(nextIdx)
        }
    }

    fun previousCard() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val wasPlaying = state.isPlaying
        cancelActivePlayback()

        val prevIdx = (state.currentIndex - 1).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                currentIndex = prevIdx,
                phase = if (wasPlaying) AudioPhase.SPEAKING_PROMPT else AudioPhase.IDLE,
                isPlaying = wasPlaying,
                thinkRemainingMs = 0L,
                thinkTotalMs = 0L,
                feedbackBanner = null
            )
        }
        if (wasPlaying) {
            startPlaybackFrom(prevIdx)
        }
    }

    fun replayCurrentCard() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val idx = state.currentIndex.coerceIn(0, state.queue.lastIndex)
        cancelActivePlayback()
        startPlaybackFrom(idx)
    }

    /**
     * Appends the current card once more at the end of the active audio session queue so tricky
     * words get reinforced again inside the same walk/commute (without touching SRS progress).
     */
    fun markRepeatLater() {
        val state = _uiState.value
        val card = state.currentCard ?: return
        val wordId = card.wordWithDetails.word.id
        if (wordId in state.repeatQueuedWordIds) {
            _uiState.update {
                it.copy(feedbackBanner = "Từ '${card.displayItalianWord}' đã được hẹn nhắc lại ở cuối phiên")
            }
            return
        }

        val copy = card.copy(isRepeatCopy = true)
        _uiState.update { current ->
            current.copy(
                queue = current.queue + copy,
                repeatQueuedWordIds = current.repeatQueuedWordIds + wordId,
                feedbackBanner = "Sẽ nhắc lại '${card.displayItalianWord}' ở cuối phiên"
            )
        }
    }

    private fun startPlaybackFrom(startIndex: Int) {
        cancelActivePlayback()
        playbackJob = viewModelScope.launch {
            val availability = _uiState.value.ttsAvailability ?: speaker.checkAvailability().also { avail ->
                _uiState.update {
                    it.copy(
                        ttsAvailability = avail,
                        showMissingViTtsNotice = !avail.vietnameseAvailable && !it.viNoticeDismissed
                    )
                }
            }

            var index = startIndex.coerceAtLeast(0)
            while (isActive) {
                val queue = _uiState.value.queue
                if (index >= queue.size) {
                    _uiState.update {
                        it.copy(
                            phase = AudioPhase.COMPLETED,
                            isPlaying = false,
                            thinkRemainingMs = 0L,
                            thinkTotalMs = 0L
                        )
                    }
                    speaker.stop()
                    return@launch
                }

                val card = queue[index]
                _uiState.update {
                    it.copy(
                        currentIndex = index,
                        isPlaying = true,
                        feedbackBanner = null
                    )
                }

                playSingleCard(card = card, availability = availability)
                index += 1
            }
        }
    }

    private suspend fun playSingleCard(
        card: AudioReviewCard,
        availability: TtsAvailability
    ) {
        val state = _uiState.value
        val rate = state.speechRate
        val thinkMs = state.thinkPauseSeconds * 1_000L

        when (state.direction) {
            AudioReviewDirection.VI_TO_IT -> {
                // Step 1: Prompt in Vietnamese (graceful visual fallback if vi-VN voice missing)
                _uiState.update {
                    it.copy(
                        phase = AudioPhase.SPEAKING_PROMPT,
                        thinkRemainingMs = 0L,
                        thinkTotalMs = thinkMs
                    )
                }
                if (availability.vietnameseAvailable && card.vietnameseMeaning.isNotBlank()) {
                    speaker.speak(
                        text = card.vietnameseMeaning,
                        localeTag = AndroidAudioReviewSpeaker.LOCALE_VI,
                        speechRate = rate
                    )
                } else {
                    // Graceful visual prompt hold when Vietnamese TTS is unavailable
                    delay(VISUAL_FALLBACK_PROMPT_HOLD_MS)
                }

                // Step 2: Live thinking countdown pause for spoken active recall
                runThinkPauseCountdown(thinkMs)

                // Step 3: Reveal & speak Italian answer cleanly, pause 700ms, repeat once clearly
                _uiState.update {
                    it.copy(
                        phase = AudioPhase.SPEAKING_ANSWER,
                        thinkRemainingMs = 0L
                    )
                }
                if (availability.italianAvailable && card.spokenItalianWord.isNotBlank()) {
                    speaker.speak(
                        text = card.spokenItalianWord,
                        localeTag = AndroidAudioReviewSpeaker.LOCALE_IT,
                        speechRate = rate
                    )
                    delay(ANSWER_REPEAT_GAP_MS)
                    speaker.speak(
                        text = card.spokenItalianWord,
                        localeTag = AndroidAudioReviewSpeaker.LOCALE_IT,
                        speechRate = rate
                    )
                } else {
                    delay(VISUAL_FALLBACK_ANSWER_HOLD_MS)
                }
            }

            AudioReviewDirection.IT_TO_VI -> {
                // Step 1: Speak Italian prompt
                _uiState.update {
                    it.copy(
                        phase = AudioPhase.SPEAKING_PROMPT,
                        thinkRemainingMs = 0L,
                        thinkTotalMs = thinkMs
                    )
                }
                if (availability.italianAvailable && card.spokenItalianWord.isNotBlank()) {
                    speaker.speak(
                        text = card.spokenItalianWord,
                        localeTag = AndroidAudioReviewSpeaker.LOCALE_IT,
                        speechRate = rate
                    )
                } else {
                    delay(VISUAL_FALLBACK_PROMPT_HOLD_MS)
                }

                // Step 2: Live thinking countdown pause for comprehension recall
                runThinkPauseCountdown(thinkMs)

                // Step 3: Reveal & speak Vietnamese meaning (if available) + reinforce Italian
                _uiState.update {
                    it.copy(
                        phase = AudioPhase.SPEAKING_ANSWER,
                        thinkRemainingMs = 0L
                    )
                }
                if (availability.vietnameseAvailable && card.vietnameseMeaning.isNotBlank()) {
                    speaker.speak(
                        text = card.vietnameseMeaning,
                        localeTag = AndroidAudioReviewSpeaker.LOCALE_VI,
                        speechRate = rate
                    )
                } else {
                    delay(VISUAL_FALLBACK_ANSWER_HOLD_MS)
                }
                if (availability.italianAvailable && card.spokenItalianWord.isNotBlank()) {
                    delay(ANSWER_REPEAT_GAP_MS)
                    speaker.speak(
                        text = card.spokenItalianWord,
                        localeTag = AndroidAudioReviewSpeaker.LOCALE_IT,
                        speechRate = rate
                    )
                }
            }
        }

        // Step 4: Optional paired Italian example sentence
        if (_uiState.value.includeExample && card.exampleItalian.isNotBlank()) {
            _uiState.update { it.copy(phase = AudioPhase.SPEAKING_EXAMPLE) }
            delay(EXAMPLE_PRE_PAUSE_MS)
            if (availability.italianAvailable) {
                speaker.speak(
                    text = card.exampleItalian,
                    localeTag = AndroidAudioReviewSpeaker.LOCALE_IT,
                    speechRate = _uiState.value.speechRate
                )
            } else {
                delay(VISUAL_FALLBACK_ANSWER_HOLD_MS)
            }
        }

        // Step 5: Short inter-card gap before advancing
        _uiState.update { it.copy(phase = AudioPhase.TRANSITION_PAUSE) }
        delay(INTER_CARD_TRANSITION_MS)
    }

    private suspend fun runThinkPauseCountdown(totalMs: Long) {
        if (totalMs <= 0L) return
        var remaining = totalMs
        _uiState.update {
            it.copy(
                phase = AudioPhase.THINKING_PAUSE,
                thinkTotalMs = totalMs,
                thinkRemainingMs = remaining
            )
        }
        while (remaining > 0L) {
            val step = minOf(COUNTDOWN_TICK_MS, remaining)
            delay(step)
            remaining = (remaining - step).coerceAtLeast(0L)
            _uiState.update { it.copy(thinkRemainingMs = remaining) }
        }
    }

    private suspend fun loadDeckCards(source: AudioDeckSource): List<AudioReviewCard> {
        val now = clockMillisProvider()
        val allWords = repository.getAllWordsOnce()
        if (allWords.isEmpty()) return emptyList()

        val selectedWords = selectWordsForSource(
            allWords = allWords,
            source = source,
            nowMillis = now,
            random = random
        )
        val atomicEnabled = reminderPreferences?.isAtomicSensePromptsEnabled() ?: true

        return selectedWords.mapIndexed { index, item ->
            buildAudioCard(
                item = item,
                cardIndex = index,
                atomicEnabled = atomicEnabled
            )
        }
    }

    private fun cancelActivePlayback() {
        val job = playbackJob
        playbackJob = null
        if (job != null) {
            job.cancel(CancellationException("Audio review playback interrupted"))
        }
        speaker.stop()
    }

    override fun onCleared() {
        cancelActivePlayback()
        speaker.release()
        super.onCleared()
    }

    companion object {
        const val DEFAULT_DECK_LIMIT = 15
        const val COUNTDOWN_TICK_MS = 100L
        const val ANSWER_REPEAT_GAP_MS = 700L
        const val EXAMPLE_PRE_PAUSE_MS = 450L
        const val INTER_CARD_TRANSITION_MS = 1_200L
        const val VISUAL_FALLBACK_PROMPT_HOLD_MS = 1_200L
        const val VISUAL_FALLBACK_ANSWER_HOLD_MS = 1_200L

        private val json = AiDictionaryService.defaultJson()

        /**
         * Pure deterministic deck selector for each [AudioDeckSource].
         */
        internal fun selectWordsForSource(
            allWords: List<WordWithDetails>,
            source: AudioDeckSource,
            nowMillis: Long,
            limit: Int = DEFAULT_DECK_LIMIT,
            random: Random = Random.Default
        ): List<WordWithDetails> {
            if (allWords.isEmpty()) return emptyList()
            return when (source) {
                AudioDeckSource.NEEDS_REINFORCEMENT -> {
                    val reinforcementComparator = compareBy<WordWithDetails> { item ->
                        if (DailyReviewQueueSelector.isRescueWord(item.srsProgress)) 0 else 1
                    }
                        .thenBy { item ->
                            if (SrsScheduler.isLeech(item.srsProgress)) 0 else 1
                        }
                        .thenBy { item ->
                            SrsScheduler.currentRetrievability(item.srsProgress, nowMillis)
                        }
                        .thenByDescending { it.srsProgress.forgetCount }
                        .thenBy { it.word.id }
                    allWords.sortedWith(reinforcementComparator).take(limit)
                }

                AudioDeckSource.DUE_TODAY -> {
                    val lanes = DailyReviewQueueSelector.selectReviewLanes(
                        allWords = allWords,
                        remainingQuota = Int.MAX_VALUE,
                        nowMillis = nowMillis
                    )
                    (lanes.dueRescueWords + lanes.regularDueWords)
                        .distinctBy { it.word.id }
                        .take(limit)
                }

                AudioDeckSource.RANDOM -> {
                    allWords.shuffled(random).take(limit)
                }
            }
        }

        internal fun buildAudioCard(
            item: WordWithDetails,
            cardIndex: Int,
            atomicEnabled: Boolean
        ): AudioReviewCard {
            val word = item.word
            val reviewSeed = AtomicSenseSelector.computeReviewSeed(item, cardIndex = cardIndex)
            val selection = AtomicSenseSelector.selectSense(
                word = word,
                reviewSeed = reviewSeed,
                preferWithExample = true,
                atomicEnabled = atomicEnabled
            )
            val displayItalian = ItalianWordFormatter.formatWithArticle(word.article, word.italianWord)
            val spokenItalian = AudioSpeechTextNormalizer.buildSpokenItalianWord(word)
            val meaning = selection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() }

            var exampleIt = selection.targetSense.exampleIt.trim()
            var exampleVi = selection.targetSense.exampleVi.trim()
            if (exampleIt.isBlank() && !selection.isAtomicActive) {
                val fallback = runCatching {
                    json.decodeFromString<List<BilingualExample>>(word.examplesJson)
                }.getOrDefault(emptyList()).firstOrNull { it.italian.isNotBlank() }
                if (fallback != null) {
                    exampleIt = fallback.italian.trim()
                    exampleVi = fallback.vietnamese.trim()
                }
            }

            return AudioReviewCard(
                wordWithDetails = item,
                senseSelection = selection,
                displayItalianWord = displayItalian,
                spokenItalianWord = spokenItalian,
                vietnameseMeaning = meaning,
                exampleItalian = exampleIt,
                exampleVietnamese = exampleVi
            )
        }
    }
}
