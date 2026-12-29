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
import com.example.italianlearningapp.domain.ReviewRating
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModelUndoTest {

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
        set(2026, Calendar.DECEMBER, day, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sampleWord(id: Long, italian: String, dueAt: Long): WordWithDetails {
        return WordWithDetails(
            word = WordEntity(
                id = id,
                italianWord = italian,
                partOfSpeech = "sostantivo",
                meaningVi = "nghĩa $id"
            ),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = id,
                repetitions = 1,
                easeFactor = 2.5f,
                intervalDays = 1,
                nextReviewAt = dueAt,
                rememberCount = 1,
                forgetCount = 0
            )
        )
    }

    @Test
    fun `undo in normal SRS mode rolls back both SRS progress and first-review streak increment`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val word1 = sampleWord(1L, "casa", dueAt = today - 60_000L)
            val word2 = sampleWord(2L, "libro", dueAt = today - 30_000L)
            val dao = FakeWordDao(listOf(word1, word2))
            val streakStorage = InMemoryStreakStorage()
            val streakPrefs = StudyStreakPreferences(storage = streakStorage, timeZone = tz)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                streakPreferences = streakPrefs,
                clockMillisProvider = { today }
            )

            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            assertEquals(0, viewModel.uiState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)

            // Rate first card GOOD -> SRS progress advances AND streak becomes 1 (todayCount = 1)
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.currentStreak)
            assertEquals(1, streakPrefs.streakState.value.currentStreak)
            assertEquals(1, streakPrefs.streakState.value.reviewedTodayCount)
            assertTrue(dao.getSrsProgress(1L)!!.nextReviewAt > today)
            assertEquals(2, dao.getSrsProgress(1L)!!.rememberCount)
            assertTrue(viewModel.uiState.value.canUndo)

            // Undo -> BOTH SRS progress AND streak + todayCount roll back cleanly to pre-review values
            viewModel.undoLastSwipe()
            advanceUntilIdle()

            assertEquals(word1.srsProgress, dao.getSrsProgress(1L))
            assertEquals(0, viewModel.uiState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)
            assertEquals(-1L, streakPrefs.streakState.value.lastReviewDayKey)
            assertEquals(0, viewModel.uiState.value.completedCount)
            assertEquals(1L, viewModel.uiState.value.currentWord?.word?.id)
            assertFalse(viewModel.uiState.value.canUndo)
        }

    @Test
    fun `undo continuing streak from yesterday restores yesterday day key and previous streak count`() =
        runTest(testDispatcher) {
            val yesterday = dayMillis(4)
            val today = dayMillis(5)
            val yesterdayKey = StudyStreakPreferences.localDayNumber(yesterday, tz)
            val todayKey = StudyStreakPreferences.localDayNumber(today, tz)

            val streakStorage = InMemoryStreakStorage().apply {
                ints["streak_count"] = 4
                longs["last_review_day"] = yesterdayKey
                ints["today_review_count"] = 7
            }
            val streakPrefs = StudyStreakPreferences(storage = streakStorage, timeZone = tz)

            val word1 = sampleWord(1L, "tempo", dueAt = today - 10_000L)
            val word2 = sampleWord(2L, "strada", dueAt = today - 5_000L)
            val dao = FakeWordDao(listOf(word1, word2))

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                streakPreferences = streakPrefs,
                clockMillisProvider = { today }
            )

            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            assertEquals(4, viewModel.uiState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)

            // First review today: streak 4 -> 5, todayCount 0 -> 1
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(5, streakPrefs.streakState.value.currentStreak)
            assertEquals(1, streakPrefs.streakState.value.reviewedTodayCount)
            assertEquals(todayKey, streakPrefs.streakState.value.lastReviewDayKey)

            // Second review today: streak stays 5, todayCount 1 -> 2
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(5, streakPrefs.streakState.value.currentStreak)
            assertEquals(2, streakPrefs.streakState.value.reviewedTodayCount)

            // Undo second review: streak 5, todayCount 2 -> 1
            viewModel.undoLastSwipe()
            advanceUntilIdle()
            assertEquals(5, viewModel.uiState.value.currentStreak)
            assertEquals(5, streakPrefs.streakState.value.currentStreak)
            assertEquals(1, streakPrefs.streakState.value.reviewedTodayCount)
            assertEquals(word2.srsProgress, dao.getSrsProgress(2L))

            // Undo first review: streak 5 -> 4, todayCount 1 -> 0, lastReviewDayKey restored to yesterday
            viewModel.undoLastSwipe()
            advanceUntilIdle()
            assertEquals(4, viewModel.uiState.value.currentStreak)
            assertEquals(4, streakPrefs.streakState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)
            assertEquals(yesterdayKey, streakPrefs.streakState.value.lastReviewDayKey)
            assertEquals(word1.srsProgress, dao.getSrsProgress(1L))
        }

    @Test
    fun `practice-only quick practice leaves SRS progress and streak completely untouched`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val word1 = sampleWord(1L, "mare", dueAt = today + 60_000L)
            val word2 = sampleWord(2L, "sole", dueAt = today + 120_000L)
            val word3 = sampleWord(3L, "luna", dueAt = today + 180_000L)
            val dao = FakeWordDao(listOf(word1, word2, word3))
            val streakPrefs = StudyStreakPreferences(storage = InMemoryStreakStorage(), timeZone = tz)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                streakPreferences = streakPrefs,
                clockMillisProvider = { today }
            )

            viewModel.startSession(isPracticeOnly = true)
            advanceUntilIdle()

            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()

            assertEquals(word1.srsProgress, dao.getSrsProgress(1L))
            assertEquals(0, streakPrefs.streakState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)
            assertEquals(0, viewModel.uiState.value.currentStreak)
            assertFalse(viewModel.uiState.value.canUndo)
            assertEquals(0, dao.srsUpdateCount)
        }

    private class InMemoryStreakStorage : StreakStorage {
        val ints = LinkedHashMap<String, Int>()
        val longs = LinkedHashMap<String, Long>()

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
        override suspend fun updateEnglishMeaning(wordId: Long, englishMeaning: String): Int = 0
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
}
