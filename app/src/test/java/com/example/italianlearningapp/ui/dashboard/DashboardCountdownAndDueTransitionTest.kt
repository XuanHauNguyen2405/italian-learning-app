package com.example.italianlearningapp.ui.dashboard

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardCountdownAndDueTransitionTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun wordAt(id: Long, italian: String, nextReviewAt: Long): WordWithDetails {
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
                intervalDays = 1,
                lastReviewedAt = nextReviewAt - 86_400_000L,
                nextReviewAt = nextReviewAt,
                fsrsState = com.example.italianlearningapp.domain.FsrsState.REVIEW
            )
        )
    }

    // -------------------------------------------------------------------------
    // Countdown Formatting Tests
    // -------------------------------------------------------------------------

    @Test
    fun `formatLiveCountdownDuration formats days HH MM SS when remaining is at least 24 hours`() {
        val exactOneDay = 24L * 3_600_000L
        assertEquals("1 ngày 00:00:00", formatLiveCountdownDuration(exactOneDay))

        val twoDaysPlus = (2L * 24L * 3_600L + 3L * 3_600L + 5L * 60L + 9L) * 1_000L
        assertEquals("2 ngày 03:05:09", formatLiveCountdownDuration(twoDaysPlus))
    }

    @Test
    fun `formatLiveCountdownDuration formats HH MM SS when remaining is between 1 hour and 24 hours`() {
        val oneHourTwelveFortyFive = (1L * 3_600L + 12L * 60L + 45L) * 1_000L
        assertEquals("01:12:45", formatLiveCountdownDuration(oneHourTwelveFortyFive))

        val exactOneHour = 3_600_000L
        assertEquals("01:00:00", formatLiveCountdownDuration(exactOneHour))
    }

    @Test
    fun `formatLiveCountdownDuration formats MM SS when remaining is under 1 hour`() {
        val fourFiftyNine = (4L * 60L + 59L) * 1_000L
        assertEquals("04:59", formatLiveCountdownDuration(fourFiftyNine))

        assertEquals("00:01", formatLiveCountdownDuration(1_000L))
        assertEquals("00:01", formatLiveCountdownDuration(450L))
        assertEquals("00:00", formatLiveCountdownDuration(0L))
        assertEquals("00:00", formatLiveCountdownDuration(-3_000L))
    }

    // -------------------------------------------------------------------------
    // Reactive Due Schedule Calculation Tests
    // -------------------------------------------------------------------------

    @Test
    fun `computeDueSchedule flips dueCount from 0 to positive as nowMillis crosses nextReviewAt`() {
        val baseNow = 1_700_000_000_000L
        val firstDueAt = baseNow + 5_000L
        val secondBatchWordAt = firstDueAt + 30_000L // within 60-second batch window
        val laterWordAt = firstDueAt + 10L * 60_000L // outside 60-second batch window

        val words = listOf(
            wordAt(1L, "casa", firstDueAt),
            wordAt(2L, "libro", secondBatchWordAt),
            wordAt(3L, "tempo", laterWordAt)
        )

        // Before firstDueAt: completed state with countdown to firstDueAt and batch size 2
        val before = HomeViewModel.computeDueSchedule(words, nowMillis = baseNow)
        assertEquals(0, before.dueCount)
        assertTrue(before.dueWords.isEmpty())
        assertEquals(firstDueAt, before.nextReviewAt)
        assertEquals(2, before.nextBatchCount)

        // Right at firstDueAt: dueCount automatically becomes 1
        val atFirst = HomeViewModel.computeDueSchedule(words, nowMillis = firstDueAt)
        assertEquals(1, atFirst.dueCount)
        assertEquals(listOf(1L), atFirst.dueWords.map { it.word.id })
        assertEquals(secondBatchWordAt, atFirst.nextReviewAt)
        assertEquals(1, atFirst.nextBatchCount)

        // Past all words: all 3 are due and nextReviewAt is null
        val afterAll = HomeViewModel.computeDueSchedule(words, nowMillis = laterWordAt + 1_000L)
        assertEquals(3, afterAll.dueCount)
        assertNull(afterAll.nextReviewAt)
        assertEquals(0, afterAll.nextBatchCount)
    }

    @Test
    fun `HomeViewModel uiState automatically flips from completed to due-ready without DB emission`() =
        runTest(testDispatcher) {
            val baseNow = 1_700_000_000_000L
            val nextReviewAt = baseNow + 3_000L
            val words = listOf(
                wordAt(1L, "cibo", nextReviewAt),
                wordAt(2L, "acqua", nextReviewAt + 40_000L)
            )
            val fakeDao = FakeWordDao(words)
            var currentClock = baseNow

            val viewModel = HomeViewModel(
                repository = WordRepository(wordDao = fakeDao),
                clockMillisProvider = { currentClock },
                tickerIntervalMs = 1_000L,
                computationDispatcher = testDispatcher
            )

            val uiStateCollectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect {}
            }
            val countdownCollectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.countdownState.collect {}
            }

            runCurrent()

            // Initially at baseNow: completed state with 3s remaining & 2 words in next batch
            assertEquals(0, viewModel.uiState.value.dueCount)
            assertEquals(nextReviewAt, viewModel.uiState.value.earliestUpcomingReviewAt)
            assertEquals(2, viewModel.uiState.value.nextBatchCount)
            assertEquals("00:03", viewModel.countdownState.value.formattedCountdown)
            val initialAggregations = viewModel.aggregationRunCount

            // Tick 1 second -> isolated countdownState becomes 00:02, uiState does NOT recompute!
            currentClock = baseNow + 1_000L
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(0, viewModel.uiState.value.dueCount)
            assertEquals("00:02", viewModel.countdownState.value.formattedCountdown)
            assertEquals(
                "1-second countdown ticks must NOT re-run full uiState vocabulary aggregations",
                initialAggregations,
                viewModel.aggregationRunCount
            )

            // Tick another second -> countdownState becomes 00:01, uiState STILL does NOT recompute!
            currentClock = baseNow + 2_000L
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(0, viewModel.uiState.value.dueCount)
            assertEquals("00:01", viewModel.countdownState.value.formattedCountdown)
            assertEquals(initialAggregations, viewModel.aggregationRunCount)

            // Cross exact nextReviewAt (3s total) -> dueCount automatically flips to 1 without DB emission!
            currentClock = nextReviewAt
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(1, viewModel.uiState.value.dueCount)
            assertEquals(listOf(1L), viewModel.uiState.value.dueWords.map { it.word.id })
            assertEquals(initialAggregations + 1, viewModel.aggregationRunCount)

            // Simulate ON_RESUME refreshNow() jumping past second word without waiting for ticker
            currentClock = nextReviewAt + 45_000L
            viewModel.refreshNow()
            runCurrent()
            assertEquals(2, viewModel.uiState.value.dueCount)
            assertNull(viewModel.uiState.value.earliestUpcomingReviewAt)

            countdownCollectorJob.cancel()
            uiStateCollectorJob.cancel()
        }

    private class FakeWordDao(initialWords: List<WordWithDetails>) : WordDao {
        private val wordsFlow = MutableStateFlow(initialWords)

        override fun getDueWords(now: Long): Flow<List<WordWithDetails>> =
            wordsFlow.map { list -> list.filter { it.srsProgress.nextReviewAt <= now } }

        override suspend fun getDueWordsOnce(now: Long): List<WordWithDetails> =
            wordsFlow.value.filter { it.srsProgress.nextReviewAt <= now }

        override fun observeDueCount(now: Long): Flow<Int> =
            getDueWords(now).map { it.size }

        override suspend fun getDueCount(now: Long): Int = getDueWordsOnce(now).size

        override suspend fun getTotalWordCount(): Int = wordsFlow.value.size

        override suspend fun getEarliestUpcomingReviewAt(now: Long): Long? =
            wordsFlow.value.map { it.srsProgress.nextReviewAt }.filter { it > now }.minOrNull()

        override suspend fun getUpcomingBatchCount(targetTime: Long, windowMillis: Long): Int =
            getUpcomingBatchWordsOnce(targetTime, windowMillis).size

        override suspend fun getUpcomingBatchWordsOnce(
            targetTime: Long,
            windowMillis: Long
        ): List<WordWithDetails> = wordsFlow.value.filter {
            it.srsProgress.nextReviewAt in targetTime..(targetTime + windowMillis)
        }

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
        override suspend fun updateSrsProgress(progress: SrsProgressEntity) = Unit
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
