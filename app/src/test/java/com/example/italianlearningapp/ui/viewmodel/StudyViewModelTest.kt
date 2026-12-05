package com.example.italianlearningapp.ui.viewmodel

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.StreakStorage
import com.example.italianlearningapp.data.local.StreakStorageEditor
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.FsrsState
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderPreferencesDailyQuotaTest.InMemoryReminderStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun dayMillis(day: Int): Long = Calendar.getInstance(tz).apply {
        set(2026, Calendar.DECEMBER, day, 9, 30, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sampleWord(
        id: Long,
        italian: String,
        dueAt: Long,
        article: String? = "il",
        repetitions: Int = 2,
        intervalDays: Int = 6
    ): WordWithDetails {
        return WordWithDetails(
            word = WordEntity(
                id = id,
                italianWord = italian,
                article = article,
                partOfSpeech = "sostantivo",
                meaningVi = "nghĩa tiếng Việt $id",
                examplesJson = """[{"italian":"Uso $italian ogni giorno.","vietnamese":"Tôi dùng $italian mỗi ngày."}]"""
            ),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = id,
                repetitions = repetitions,
                easeFactor = 2.5f,
                intervalDays = intervalDays,
                nextReviewAt = dueAt,
                rememberCount = 2,
                forgetCount = 0
            )
        )
    }

    @Test
    fun `switching StudyMode mid-session preserves active review queue and regenerates current exercise`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val words = listOf(
                sampleWord(1L, "libro", dueAt = today - 30_000L),
                sampleWord(2L, "tempo", dueAt = today - 20_000L),
                sampleWord(3L, "giorno", dueAt = today - 10_000L),
                sampleWord(4L, "lavoro", dueAt = today - 5_000L)
            )
            val dao = FakeWordDao(words)
            val persistedModes = mutableListOf<StudyMode>()

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                studyModeProvider = { StudyMode.MIXED },
                onStudyModeChanged = { persistedModes += it },
                clockMillisProvider = { today }
            )

            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            // Complete first card so we are mid-session
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()

            val expectedQueueIds = viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id }
            assertEquals(listOf(2L, 3L, 4L), expectedQueueIds)
            assertEquals(4, viewModel.uiState.value.initialTotalCount)
            assertEquals(1, viewModel.uiState.value.completedCount)

            // Switch to FLASHCARD_ONLY mid-session
            viewModel.selectStudyMode(StudyMode.FLASHCARD_ONLY)
            assertEquals(StudyMode.FLASHCARD_ONLY, viewModel.uiState.value.studyMode)
            assertEquals(StudyExercise.Flashcard, viewModel.uiState.value.currentExercise)
            assertEquals(expectedQueueIds, viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })
            assertEquals(1, viewModel.uiState.value.completedCount)
            assertFalse(viewModel.uiState.value.isFlipped)

            // Flip card then switch to TYPING_ONLY -> queue intact, flipped resets, exercise is typing
            viewModel.flipCard()
            assertTrue(viewModel.uiState.value.isFlipped)

            viewModel.selectStudyMode(StudyMode.TYPING_ONLY)
            assertEquals(StudyMode.TYPING_ONLY, viewModel.uiState.value.studyMode)
            assertTrue(
                "Expected typing exercise in TYPING_ONLY mode, got ${viewModel.uiState.value.currentExercise}",
                viewModel.uiState.value.currentExercise is StudyExercise.ClozeTyping ||
                    viewModel.uiState.value.currentExercise is StudyExercise.DirectTyping
            )
            assertEquals(expectedQueueIds, viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })
            assertEquals(4, viewModel.uiState.value.initialTotalCount)
            assertEquals(1, viewModel.uiState.value.completedCount)
            assertFalse(viewModel.uiState.value.isFlipped)

            // Switch back to MIXED -> queue still intact
            viewModel.selectStudyMode(StudyMode.MIXED)
            assertEquals(StudyMode.MIXED, viewModel.uiState.value.studyMode)
            assertEquals(expectedQueueIds, viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })
            assertEquals(
                listOf(StudyMode.FLASHCARD_ONLY, StudyMode.TYPING_ONLY, StudyMode.MIXED),
                persistedModes
            )
        }

    @Test
    fun `normal SRS review and undo restores full FSRS-6 progress fields, queue requeue state, and streak counters atomically`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val word1 = sampleWord(1L, "casa", dueAt = today - 20_000L, article = "la").let { item ->
                item.copy(
                    srsProgress = item.srsProgress.copy(
                        intervalDays = 14,
                        lastReviewedAt = today - 14L * SrsScheduler.ONE_DAY_MS,
                        fsrsStability = 14.0,
                        fsrsDifficulty = 5.2,
                        fsrsState = FsrsState.REVIEW,
                        lapses = 1
                    )
                )
            }
            val word2 = sampleWord(2L, "strada", dueAt = today - 10_000L, article = "la")
            val dao = FakeWordDao(listOf(word1, word2))
            val streakPrefs = StudyStreakPreferences(storage = InMemoryStreakStorage(), timeZone = tz)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                streakPreferences = streakPrefs,
                clockMillisProvider = { today }
            )

            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            // Wait: word2 is uninitialized (R=0.0) while word1 is REVIEW (R≈0.90), so check first card
            val firstCardId = viewModel.uiState.value.currentWord!!.word.id
            val originalFirstProgress = dao.getSrsProgress(firstCardId)!!

            // Rating AGAIN updates FSRS fields (fsrsState, fsrsStability, fsrsDifficulty, lapses), requeues card, increments streak
            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()

            val afterAgainProgress = dao.getSrsProgress(firstCardId)!!
            assertNotEquals(originalFirstProgress, afterAgainProgress)
            assertTrue(viewModel.uiState.value.dueQueue.last().isRequeuedInSession)
            assertEquals(1, streakPrefs.streakState.value.currentStreak)
            assertEquals(1, streakPrefs.streakState.value.reviewedTodayCount)
            assertTrue(viewModel.uiState.value.canUndo)

            // Undo rolls back ALL 4 FSRS fields, requeued item, AND streak/daily-review counters atomically
            viewModel.undoLastSwipe()
            advanceUntilIdle()

            val restoredProgress = dao.getSrsProgress(firstCardId)!!
            assertEquals(originalFirstProgress, restoredProgress)
            assertEquals(originalFirstProgress.fsrsStability, restoredProgress.fsrsStability, 1e-9)
            assertEquals(originalFirstProgress.fsrsDifficulty, restoredProgress.fsrsDifficulty, 1e-9)
            assertEquals(originalFirstProgress.fsrsState, restoredProgress.fsrsState)
            assertEquals(originalFirstProgress.lapses, restoredProgress.lapses)
            assertFalse(viewModel.uiState.value.dueQueue.first().isRequeuedInSession)
            assertEquals(0, viewModel.uiState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)
            assertFalse(viewModel.uiState.value.canUndo)

            // Also verify Undo on the mature REVIEW card (word1) restores lapses, stability, difficulty, and state
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(1L, viewModel.uiState.value.currentWord!!.word.id)

            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()
            val lapsedWord1 = dao.getSrsProgress(1L)!!
            assertEquals(FsrsState.RELEARNING, lapsedWord1.fsrsState)
            assertEquals(2, lapsedWord1.lapses)
            assertTrue(lapsedWord1.fsrsStability < 14.0)

            viewModel.undoLastSwipe()
            advanceUntilIdle()
            val restoredWord1 = dao.getSrsProgress(1L)!!
            assertEquals(word1.srsProgress, restoredWord1)
            assertEquals(14.0, restoredWord1.fsrsStability, 1e-9)
            assertEquals(5.2, restoredWord1.fsrsDifficulty, 1e-9)
            assertEquals(FsrsState.REVIEW, restoredWord1.fsrsState)
            assertEquals(1, restoredWord1.lapses)
        }

    @Test
    fun `Quick Practice isPracticeOnly leaves SRS schedule and streak untouched across full round`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val words = (1L..6L).map { id ->
                sampleWord(
                    id = id,
                    italian = "parola$id",
                    dueAt = today + id * 86_400_000L,
                    article = "la"
                )
            }
            val initialProgressById = words.associate { it.word.id to it.srsProgress }
            val dao = FakeWordDao(words)
            val streakPrefs = StudyStreakPreferences(storage = InMemoryStreakStorage(), timeZone = tz)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                streakPreferences = streakPrefs,
                studyModeProvider = { StudyMode.FLASHCARD_ONLY },
                clockMillisProvider = { today }
            )

            viewModel.startSession(isPracticeOnly = true)
            advanceUntilIdle()

            // Quick practice selects up to 5 words and upgrades FLASHCARD_ONLY to MIXED
            assertEquals(5, viewModel.uiState.value.initialTotalCount)
            assertEquals(StudyMode.MIXED, viewModel.uiState.value.studyMode)

            // Rate all 5 cards (mix of GOOD and AGAIN)
            repeat(5) { index ->
                viewModel.rateCurrentCard(if (index % 2 == 0) ReviewRating.GOOD else ReviewRating.AGAIN)
                advanceUntilIdle()
            }

            assertEquals(5, viewModel.uiState.value.completedCount)
            assertEquals(3, viewModel.uiState.value.practiceCorrectCount)
            assertTrue(viewModel.uiState.value.dueQueue.isEmpty())
            assertEquals(0, dao.srsUpdateCount)
            assertEquals(0, streakPrefs.streakState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)
            for ((id, originalProgress) in initialProgressById) {
                assertEquals(originalProgress, dao.getSrsProgress(id))
            }
        }

    @Test
    fun `daily review quota caps session queue, deduplicates AGAIN requeue, rolls back on Undo, and ignores Quick Practice`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val words = listOf(
                sampleWord(1L, "casa", dueAt = today - 30_000L, repetitions = 4, intervalDays = 14),
                sampleWord(2L, "pane", dueAt = today - 20_000L, repetitions = 0, intervalDays = 0),
                sampleWord(3L, "vino", dueAt = today - 10_000L, repetitions = 1, intervalDays = 2),
                sampleWord(4L, "sole", dueAt = today - 5_000L, repetitions = 2, intervalDays = 6)
            )
            val dao = FakeWordDao(words)
            val streakPrefs = StudyStreakPreferences(storage = InMemoryStreakStorage(), timeZone = tz)
            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { today }
            )
            reminderPrefs.setDailyReviewLimit(2)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                streakPreferences = streakPrefs,
                reminderPreferences = reminderPrefs,
                clockMillisProvider = { today }
            )

            // 1. Quick Practice must NOT consume daily quota
            viewModel.startSession(isPracticeOnly = true)
            advanceUntilIdle()
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(0, reminderPrefs.reviewedCountToday(today))
            assertEquals(2, reminderPrefs.remainingDailyQuota(today))

            // 2. Normal SRS session caps queue to 2 prioritized words (intervalDays 0 -> id 2, intervalDays 2 -> id 3)
            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()
            assertEquals(listOf(2L, 3L), viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })

            // Rate id 2 as AGAIN -> consumes slot 1 (unique id 2) and requeues id 2 at end
            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()
            assertEquals(setOf(2L), reminderPrefs.settings.value.dailyReviewedWordIds)
            assertEquals(1, reminderPrefs.remainingDailyQuota(today))

            // Undo id 2 -> atomically restores dailyReviewedWordIds back to empty!
            viewModel.undoLastSwipe()
            advanceUntilIdle()
            assertTrue(reminderPrefs.settings.value.dailyReviewedWordIds.isEmpty())
            assertEquals(2, reminderPrefs.remainingDailyQuota(today))
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)

            // Rate id 2 AGAIN, then id 3 GOOD, then requeued id 2 GOOD -> total unique reviewed == 2 (no double count)
            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(setOf(2L, 3L), reminderPrefs.settings.value.dailyReviewedWordIds)
            assertEquals(0, reminderPrefs.remainingDailyQuota(today))

            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(setOf(2L, 3L), reminderPrefs.settings.value.dailyReviewedWordIds)
            assertEquals(2, reminderPrefs.reviewedCountToday(today))
            assertEquals(0, reminderPrefs.remainingDailyQuota(today))
        }

    private class InMemoryStreakStorage : StreakStorage {
        private val ints = LinkedHashMap<String, Int>()
        private val longs = LinkedHashMap<String, Long>()

        override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue
        override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
        override fun edit(block: StreakStorageEditor.() -> Unit) {
            val editor = object : StreakStorageEditor {
                override fun putInt(key: String, value: Int) {
                    ints[key] = value
                }

                override fun putLong(key: String, value: Long) {
                    longs[key] = value
                }

                override fun remove(key: String) {
                    ints.remove(key)
                    longs.remove(key)
                }
            }
            editor.block()
        }
    }

    private class FakeWordDao(initialWords: List<WordWithDetails>) : WordDao {
        private val wordsFlow = MutableStateFlow(initialWords)
        var srsUpdateCount: Int = 0

        override fun getDueWords(now: Long): Flow<List<WordWithDetails>> =
            wordsFlow.map { list -> list.filter { it.srsProgress.nextReviewAt <= now } }

        override suspend fun getDueWordsOnce(now: Long): List<WordWithDetails> =
            wordsFlow.value.filter { it.srsProgress.nextReviewAt <= now }

        override fun observeDueCount(now: Long): Flow<Int> = getDueWords(now).map { it.size }
        override suspend fun getDueCount(now: Long): Int = getDueWordsOnce(now).size
        override suspend fun getTotalWordCount(): Int = wordsFlow.value.size
        override suspend fun getEarliestUpcomingReviewAt(now: Long): Long? =
            wordsFlow.value.map { it.srsProgress.nextReviewAt }.filter { it > now }.minOrNull()
        override suspend fun getUpcomingBatchCount(targetTime: Long, windowMillis: Long): Int = 0
        override suspend fun getUpcomingBatchWordsOnce(targetTime: Long, windowMillis: Long): List<WordWithDetails> = emptyList()
        override fun searchWords(query: String): Flow<List<WordWithDetails>> = wordsFlow
        override fun getAllWords(): Flow<List<WordWithDetails>> = wordsFlow
        override suspend fun getAllWordsOnce(): List<WordWithDetails> = wordsFlow.value
        override fun getWordById(wordId: Long): Flow<WordWithDetails?> =
            wordsFlow.map { list -> list.firstOrNull { it.word.id == wordId } }
        override suspend fun insertWord(word: WordEntity): Long = word.id
        override suspend fun updateWord(word: WordEntity) = Unit
        override suspend fun deleteWordById(wordId: Long) = Unit
        override suspend fun insertVerbConjugation(conjugation: VerbConjugationEntity) = Unit
        override suspend fun deleteVerbConjugationByWordId(wordId: Long) = Unit
        override suspend fun insertSrsProgress(progress: SrsProgressEntity) = Unit
        override suspend fun updateSrsProgress(progress: SrsProgressEntity) {
            srsUpdateCount++
            wordsFlow.value = wordsFlow.value.map { item ->
                if (item.word.id == progress.wordId) item.copy(srsProgress = progress) else item
            }
        }

        override suspend fun getSrsProgress(wordId: Long): SrsProgressEntity? =
            wordsFlow.value.firstOrNull { it.word.id == wordId }?.srsProgress
    }
}
