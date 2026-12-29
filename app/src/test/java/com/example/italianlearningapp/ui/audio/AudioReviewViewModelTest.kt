package com.example.italianlearningapp.ui.audio

import com.example.italianlearningapp.audio.AndroidAudioReviewSpeaker
import com.example.italianlearningapp.audio.AudioReviewSpeaker
import com.example.italianlearningapp.audio.AudioSpeechTextNormalizer
import com.example.italianlearningapp.audio.TtsAvailability
import com.example.italianlearningapp.data.local.ReviewLogDao
import com.example.italianlearningapp.data.local.ReviewLogEntity
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.FsrsState
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderPreferencesDailyQuotaTest.InMemoryReminderStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class AudioReviewViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedNowMillis = 1_765_000_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleWord(
        id: Long,
        italian: String,
        article: String? = "il",
        meaningVi: String = "nghĩa $id",
        exampleIt: String = "Uso $italian ogni giorno.",
        exampleVi: String = "Tôi dùng $italian mỗi ngày.",
        fsrsState: Int = FsrsState.REVIEW,
        nextReviewAt: Long = fixedNowMillis + 86_400_000L,
        forgetCount: Int = 0
    ): WordWithDetails = WordWithDetails(
        word = WordEntity(
            id = id,
            italianWord = italian,
            article = article,
            partOfSpeech = "sostantivo",
            meaningVi = meaningVi,
            examplesJson = """[{"italian":"$exampleIt","vietnamese":"$exampleVi"}]"""
        ),
        verbConjugation = null,
        srsProgress = SrsProgressEntity(
            wordId = id,
            repetitions = 2,
            intervalDays = 5,
            nextReviewAt = nextReviewAt,
            rememberCount = 2,
            forgetCount = forgetCount,
            fsrsState = fsrsState
        )
    )

    @Test
    fun `VI_TO_IT full cycle transitions cleanly through all AudioPhases to COMPLETED`() =
        runTest(testDispatcher) {
            val words = listOf(
                sampleWord(
                    id = 1L,
                    italian = "impasto",
                    article = "il", // normalized to l'impasto
                    meaningVi = "bột nhào",
                    exampleIt = "Ho preparato l'impasto per la pizza.",
                    exampleVi = "Tôi đã chuẩn bị bột nhào."
                ),
                sampleWord(
                    id = 2L,
                    italian = "studente",
                    article = "il", // normalized to lo studente
                    meaningVi = "sinh viên",
                    exampleIt = "Lo studente studia italiano.",
                    exampleVi = "Sinh viên học tiếng Ý."
                )
            )
            val speaker = FakeAudioReviewSpeaker(
                availability = TtsAvailability(italianAvailable = true, vietnameseAvailable = true),
                speakDurationMs = 200L
            )
            val dao = RecordingWordDao(words)
            val logDao = RecordingReviewLogDao()
            val prefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = TimeZone.getTimeZone("UTC"),
                clockMillisProvider = { fixedNowMillis }
            )
            prefs.setAudioThinkPauseSeconds(3)
            prefs.setAudioSpeechRate(0.90f)
            prefs.setAudioIncludeExample(true)

            val viewModel = AudioReviewViewModel(
                repository = WordRepository(wordDao = dao, reviewLogDao = logDao),
                speaker = speaker,
                reminderPreferences = prefs,
                clockMillisProvider = { fixedNowMillis },
                random = Random(42)
            )

            val observedPhases = mutableListOf<AudioPhase>()
            val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { state ->
                    if (observedPhases.lastOrNull() != state.phase) {
                        observedPhases += state.phase
                    }
                }
            }

            viewModel.initializeSession()
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.queue.size)
            assertEquals(AudioPhase.IDLE, viewModel.uiState.value.phase)

            viewModel.togglePlayPause()
            advanceUntilIdle()

            collectorJob.cancel()

            // Verify complete phase sequence for Card 1 -> Card 2 -> COMPLETED
            val expectedSequence = listOf(
                AudioPhase.IDLE,
                AudioPhase.SPEAKING_PROMPT,
                AudioPhase.THINKING_PAUSE,
                AudioPhase.SPEAKING_ANSWER,
                AudioPhase.SPEAKING_EXAMPLE,
                AudioPhase.TRANSITION_PAUSE,
                AudioPhase.SPEAKING_PROMPT,
                AudioPhase.THINKING_PAUSE,
                AudioPhase.SPEAKING_ANSWER,
                AudioPhase.SPEAKING_EXAMPLE,
                AudioPhase.TRANSITION_PAUSE,
                AudioPhase.COMPLETED
            )
            assertEquals(expectedSequence, observedPhases)
            assertEquals(AudioPhase.COMPLETED, viewModel.uiState.value.phase)
            assertFalse(viewModel.uiState.value.isPlaying)

            // Verify spoken utterances include vi-VN prompt, repeated normalized it-IT noun+article, and it-IT example
            assertEquals(8, speaker.spokenCalls.size)
            assertEquals("bột nhào" to AndroidAudioReviewSpeaker.LOCALE_VI, speaker.spokenCalls[0].text to speaker.spokenCalls[0].localeTag)
            assertEquals("l'impasto" to AndroidAudioReviewSpeaker.LOCALE_IT, speaker.spokenCalls[1].text to speaker.spokenCalls[1].localeTag)
            assertEquals("l'impasto" to AndroidAudioReviewSpeaker.LOCALE_IT, speaker.spokenCalls[2].text to speaker.spokenCalls[2].localeTag)
            assertEquals("Ho preparato l'impasto per la pizza." to AndroidAudioReviewSpeaker.LOCALE_IT, speaker.spokenCalls[3].text to speaker.spokenCalls[3].localeTag)
            assertEquals("lo studente" to AndroidAudioReviewSpeaker.LOCALE_IT, speaker.spokenCalls[5].text to speaker.spokenCalls[5].localeTag)
        }

    @Test
    fun `pause resume and next previous cancel in-flight speech cleanly and never hang`() =
        runTest(testDispatcher) {
            val words = listOf(
                sampleWord(1L, "casa", article = "la", meaningVi = "ngôi nhà"),
                sampleWord(2L, "libro", article = "il", meaningVi = "quyển sách"),
                sampleWord(3L, "tempo", article = "il", meaningVi = "thời gian")
            )
            val speaker = FakeAudioReviewSpeaker(
                availability = TtsAvailability(italianAvailable = true, vietnameseAvailable = true),
                speakDurationMs = 1_000L
            )
            val viewModel = AudioReviewViewModel(
                repository = WordRepository(wordDao = RecordingWordDao(words)),
                speaker = speaker,
                clockMillisProvider = { fixedNowMillis }
            )

            viewModel.initializeSession()
            advanceUntilIdle()

            // Start playback and interrupt mid-speech with Pause
            viewModel.togglePlayPause()
            runCurrent()
            advanceTimeBy(300L)
            runCurrent()
            assertEquals(AudioPhase.SPEAKING_PROMPT, viewModel.uiState.value.phase)
            assertTrue(viewModel.uiState.value.isPlaying)

            viewModel.togglePlayPause()
            runCurrent()
            assertEquals(AudioPhase.PAUSED, viewModel.uiState.value.phase)
            assertFalse(viewModel.uiState.value.isPlaying)
            assertTrue(speaker.stopCallCount >= 1)
            assertTrue(speaker.cancelledSpeakCount >= 1)

            // Resume and immediately skip to next card mid-speech
            viewModel.togglePlayPause()
            runCurrent()
            advanceTimeBy(250L)
            runCurrent()
            viewModel.nextCard()
            runCurrent()
            assertEquals(1, viewModel.uiState.value.currentIndex)
            assertTrue(viewModel.uiState.value.isPlaying)

            // Go back to previous card mid-speech and let the remaining queue complete without hanging
            advanceTimeBy(250L)
            runCurrent()
            viewModel.previousCard()
            runCurrent()
            assertEquals(0, viewModel.uiState.value.currentIndex)
            assertTrue(viewModel.uiState.value.isPlaying)

            advanceUntilIdle()
            assertEquals(AudioPhase.COMPLETED, viewModel.uiState.value.phase)
            assertFalse(viewModel.uiState.value.isPlaying)
        }

    @Test
    fun `markRepeatLater appends current card once at the end of the session queue`() =
        runTest(testDispatcher) {
            val words = listOf(
                sampleWord(1L, "difficile", article = null, meaningVi = "khó khăn"),
                sampleWord(2L, "facile", article = null, meaningVi = "dễ dàng")
            )
            val speaker = FakeAudioReviewSpeaker(
                availability = TtsAvailability(italianAvailable = true, vietnameseAvailable = true),
                speakDurationMs = 100L
            )
            val viewModel = AudioReviewViewModel(
                repository = WordRepository(wordDao = RecordingWordDao(words)),
                speaker = speaker,
                clockMillisProvider = { fixedNowMillis }
            )

            viewModel.initializeSession()
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.queue.size)

            // Mark first card for repeat later twice -> should append exactly once
            viewModel.markRepeatLater()
            viewModel.markRepeatLater()

            val queue = viewModel.uiState.value.queue
            assertEquals(3, queue.size)
            assertEquals(1L, queue.last().wordWithDetails.word.id)
            assertTrue(queue.last().isRepeatCopy)
            assertTrue(viewModel.uiState.value.isCurrentCardMarkedRepeat)

            // Playing through should drill all 3 items cleanly (including the repeated card at index 2)
            viewModel.togglePlayPause()
            advanceUntilIdle()
            assertEquals(AudioPhase.COMPLETED, viewModel.uiState.value.phase)
            val spokenItalianTexts = speaker.spokenCalls
                .filter { it.localeTag == AndroidAudioReviewSpeaker.LOCALE_IT && it.text == "difficile" }
            // Repeated twice per card occurrence x 2 occurrences = 4 spoken Italian answers
            assertEquals(4, spokenItalianTexts.size)
        }

    @Test
    fun `missing vi-VN TTS degrades gracefully without throwing or freezing`() =
        runTest(testDispatcher) {
            val words = listOf(
                sampleWord(1L, "caffè", article = "il", meaningVi = "cà phê")
            )
            val speaker = FakeAudioReviewSpeaker(
                availability = TtsAvailability(italianAvailable = true, vietnameseAvailable = false),
                speakDurationMs = 150L
            )
            val viewModel = AudioReviewViewModel(
                repository = WordRepository(wordDao = RecordingWordDao(words)),
                speaker = speaker,
                clockMillisProvider = { fixedNowMillis }
            )

            viewModel.initializeSession()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.showMissingViTtsNotice)

            viewModel.togglePlayPause()
            advanceUntilIdle()

            assertEquals(AudioPhase.COMPLETED, viewModel.uiState.value.phase)
            assertFalse(viewModel.uiState.value.isPlaying)
            // Must never attempt vi-VN speech when vi-VN voice is unavailable, but still speaks it-IT
            assertTrue(speaker.spokenCalls.none { it.localeTag == AndroidAudioReviewSpeaker.LOCALE_VI })
            assertTrue(speaker.spokenCalls.any { it.localeTag == AndroidAudioReviewSpeaker.LOCALE_IT && it.text == "il caffè" })
        }

    @Test
    fun `audio focus loss pauses active session and SRS progress, daily quota, and review_logs stay untouched`() =
        runTest(testDispatcher) {
            val words = listOf(
                sampleWord(1L, "treno", article = "il", meaningVi = "tàu hỏa", fsrsState = FsrsState.LEARNING),
                sampleWord(2L, "stazione", article = "la", meaningVi = "nhà ga", fsrsState = FsrsState.REVIEW)
            )
            val dao = RecordingWordDao(words)
            val logDao = RecordingReviewLogDao()
            val prefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = TimeZone.getTimeZone("UTC"),
                clockMillisProvider = { fixedNowMillis }
            )
            val speaker = FakeAudioReviewSpeaker(
                availability = TtsAvailability(italianAvailable = true, vietnameseAvailable = true),
                speakDurationMs = 500L
            )
            val viewModel = AudioReviewViewModel(
                repository = WordRepository(wordDao = dao, reviewLogDao = logDao),
                speaker = speaker,
                reminderPreferences = prefs,
                clockMillisProvider = { fixedNowMillis }
            )

            viewModel.initializeSession()
            advanceUntilIdle()

            // Start playback, trigger simulated incoming call (audio focus loss), verify immediate pause
            viewModel.togglePlayPause()
            runCurrent()
            advanceTimeBy(150L)
            runCurrent()
            speaker.simulateAudioFocusLoss()
            runCurrent()
            assertEquals(AudioPhase.PAUSED, viewModel.uiState.value.phase)
            assertFalse(viewModel.uiState.value.isPlaying)

            // Resume and complete full audio session
            viewModel.togglePlayPause()
            advanceUntilIdle()
            assertEquals(AudioPhase.COMPLETED, viewModel.uiState.value.phase)

            // Strict SRS isolation verification
            assertEquals(0, dao.srsUpdateCount)
            assertEquals(0, logDao.insertedLogs.size)
            assertTrue(prefs.getSettings(fixedNowMillis).dailyReviewedWordIds.isEmpty())
        }

    @Test
    fun `AudioSpeechTextNormalizer cleans grammar tags and formats full noun with article`() {
        val impasto = WordEntity(
            id = 1L,
            italianWord = "impasto (m.)",
            article = "il",
            partOfSpeech = "sostantivo",
            meaningVi = "bột nhào"
        )
        assertEquals("l'impasto", AudioSpeechTextNormalizer.buildSpokenItalianWord(impasto))
        assertEquals(
            "sono andato a casa",
            AudioSpeechTextNormalizer.normalizeForSpeech("**sono andato/a** (passato prossimo) a _casa_")
        )
    }

    @Test
    fun `ReminderPreferences persists all audio review settings cleanly`() {
        val storage = InMemoryReminderStorage()
        val prefs = ReminderPreferences(
            storage = storage,
            timeZone = TimeZone.getTimeZone("UTC"),
            clockMillisProvider = { fixedNowMillis }
        )

        // Defaults
        val defaults = prefs.getSettings(fixedNowMillis)
        assertEquals("VI_TO_IT", defaults.audioReviewDirection)
        assertEquals(4, defaults.audioThinkPauseSeconds)
        assertEquals(0.90f, defaults.audioSpeechRate, 0.001f)
        assertTrue(defaults.audioIncludeExample)

        // Mutations persist across fresh instance
        prefs.setAudioReviewDirection("IT_TO_VI")
        prefs.setAudioThinkPauseSeconds(7)
        prefs.setAudioSpeechRate(0.75f)
        prefs.setAudioIncludeExample(false)

        val reloaded = ReminderPreferences(
            storage = storage,
            timeZone = TimeZone.getTimeZone("UTC"),
            clockMillisProvider = { fixedNowMillis }
        ).getSettings(fixedNowMillis)
        assertEquals("IT_TO_VI", reloaded.audioReviewDirection)
        assertEquals(7, reloaded.audioThinkPauseSeconds)
        assertEquals(0.75f, reloaded.audioSpeechRate, 0.001f)
        assertFalse(reloaded.audioIncludeExample)
    }

    private data class SpokenCall(
        val text: String,
        val localeTag: String,
        val speechRate: Float
    )

    private class FakeAudioReviewSpeaker(
        private val availability: TtsAvailability,
        private val speakDurationMs: Long = 100L
    ) : AudioReviewSpeaker {
        val spokenCalls = mutableListOf<SpokenCall>()
        var stopCallCount = 0
        var releaseCallCount = 0
        var cancelledSpeakCount = 0
        private var focusLostListener: (() -> Unit)? = null

        override suspend fun checkAvailability(): TtsAvailability = availability

        override suspend fun speak(
            text: String,
            localeTag: String,
            speechRate: Float
        ): Boolean {
            spokenCalls += SpokenCall(text, localeTag, speechRate)
            return try {
                delay(speakDurationMs)
                true
            } catch (ce: CancellationException) {
                cancelledSpeakCount += 1
                throw ce
            }
        }

        override fun setOnAudioFocusLostListener(listener: (() -> Unit)?) {
            focusLostListener = listener
        }

        fun simulateAudioFocusLoss() {
            focusLostListener?.invoke()
        }

        override fun stop() {
            stopCallCount += 1
        }

        override fun release() {
            releaseCallCount += 1
        }
    }

    private class RecordingWordDao(initialWords: List<WordWithDetails>) : WordDao {
        private val wordsFlow = MutableStateFlow(initialWords)
        var srsUpdateCount = 0

        override fun getAllWords(): Flow<List<WordWithDetails>> = wordsFlow

        override suspend fun getAllWordsOnce(): List<WordWithDetails> = wordsFlow.value

        override fun getDueWords(now: Long): Flow<List<WordWithDetails>> =
            wordsFlow.map { list -> list.filter { it.srsProgress.nextReviewAt <= now } }

        override suspend fun getDueWordsOnce(now: Long): List<WordWithDetails> =
            wordsFlow.value.filter { it.srsProgress.nextReviewAt <= now }

        override fun observeDueCount(now: Long): Flow<Int> =
            wordsFlow.map { list -> list.count { it.srsProgress.nextReviewAt <= now } }

        override suspend fun getDueCount(now: Long): Int =
            wordsFlow.value.count { it.srsProgress.nextReviewAt <= now }

        override suspend fun getTotalWordCount(): Int = wordsFlow.value.size

        override suspend fun getEarliestUpcomingReviewAt(now: Long): Long? =
            wordsFlow.value.map { it.srsProgress.nextReviewAt }.filter { it > now }.minOrNull()

        override suspend fun getUpcomingBatchCount(targetTime: Long, windowMillis: Long): Int =
            wordsFlow.value.count { it.srsProgress.nextReviewAt in targetTime..(targetTime + windowMillis) }

        override suspend fun getUpcomingBatchWordsOnce(
            targetTime: Long,
            windowMillis: Long
        ): List<WordWithDetails> =
            wordsFlow.value.filter { it.srsProgress.nextReviewAt in targetTime..(targetTime + windowMillis) }

        override fun searchWords(query: String): Flow<List<WordWithDetails>> = wordsFlow

        override fun getWordById(wordId: Long): Flow<WordWithDetails?> =
            wordsFlow.map { list -> list.firstOrNull { it.word.id == wordId } }

        override suspend fun insertWord(word: WordEntity): Long = word.id
        override suspend fun updateWord(word: WordEntity) = Unit
        override suspend fun updateEnglishMeaning(wordId: Long, englishMeaning: String): Int = 0
        override suspend fun deleteWordById(wordId: Long) = Unit
        override suspend fun insertVerbConjugation(conjugation: VerbConjugationEntity) = Unit
        override suspend fun deleteVerbConjugationByWordId(wordId: Long) = Unit
        override suspend fun insertSrsProgress(progress: SrsProgressEntity) {
            srsUpdateCount += 1
        }

        override suspend fun updateSrsProgress(progress: SrsProgressEntity) {
            srsUpdateCount += 1
        }

        override suspend fun getSrsProgress(wordId: Long): SrsProgressEntity? =
            wordsFlow.value.firstOrNull { it.word.id == wordId }?.srsProgress

        override suspend fun getAllWordEntitiesOnce(): List<WordEntity> =
            wordsFlow.value.map { it.word }

        override suspend fun getAllSrsProgressOnce(): List<SrsProgressEntity> =
            wordsFlow.value.map { it.srsProgress }

        override suspend fun getAllVerbConjugationsOnce(): List<VerbConjugationEntity> =
            wordsFlow.value.mapNotNull { it.verbConjugation }

        override suspend fun deleteAllWords() = Unit
        override suspend fun deleteAllSrsProgress() = Unit
        override suspend fun deleteAllVerbConjugations() = Unit
    }

    private class RecordingReviewLogDao : ReviewLogDao {
        val insertedLogs = mutableListOf<ReviewLogEntity>()
        private val logsFlow = MutableStateFlow<List<ReviewLogEntity>>(emptyList())

        override suspend fun insert(log: ReviewLogEntity): Long {
            val id = (insertedLogs.size + 1).toLong()
            insertedLogs += log.copy(id = id)
            logsFlow.value = insertedLogs.toList()
            return id
        }

        override suspend fun deleteById(logId: Long) {
            insertedLogs.removeAll { it.id == logId }
            logsFlow.value = insertedLogs.toList()
        }

        override fun observeAllLogs(): Flow<List<ReviewLogEntity>> = logsFlow

        override fun observeLogsSince(sinceMillis: Long): Flow<List<ReviewLogEntity>> =
            logsFlow.map { list -> list.filter { it.reviewedAt >= sinceMillis } }

        override suspend fun getAllLogsOnce(): List<ReviewLogEntity> = insertedLogs.toList()

        override suspend fun insertAll(logs: List<ReviewLogEntity>) {
            insertedLogs.addAll(logs)
            logsFlow.value = insertedLogs.toList()
        }

        override suspend fun deleteAllLogs() {
            insertedLogs.clear()
            logsFlow.value = emptyList()
        }
    }
}
