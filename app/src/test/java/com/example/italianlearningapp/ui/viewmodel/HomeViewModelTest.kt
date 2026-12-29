package com.example.italianlearningapp.ui.viewmodel

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.FsrsState
import com.example.italianlearningapp.domain.MemoryLevel
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderPreferencesDailyQuotaTest.InMemoryReminderStorage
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun wordItem(
        id: Long,
        italian: String,
        partOfSpeech: String = "sostantivo",
        nextReviewAt: Long,
        repetitions: Int = 0,
        intervalDays: Int = 0,
        enrichmentVersion: Int = 0,
        sensesJson: String = "[]"
    ): WordWithDetails {
        return WordWithDetails(
            word = WordEntity(
                id = id,
                italianWord = italian,
                partOfSpeech = partOfSpeech,
                meaningVi = "nghĩa $id",
                sensesJson = sensesJson,
                enrichmentVersion = enrichmentVersion
            ),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = id,
                repetitions = repetitions,
                easeFactor = 2.5f,
                intervalDays = intervalDays,
                nextReviewAt = nextReviewAt
            )
        )
    }

    @Test
    fun `dashboard computes memory level counts, enrichment counts, due words, and notebook filters accurately`() =
        runTest(testDispatcher) {
            val now = 1_700_000_000_000L
            val enrichedSense = """[{"partOfSpeech":"verbo","meaningVi":"nói"}]"""
            val words = listOf(
                // Level 1, due, incomplete
                wordItem(
                    id = 1L,
                    italian = "casa",
                    nextReviewAt = now - 60_000L,
                    repetitions = 0,
                    intervalDays = 0
                ),
                // Level 2, due, verb, complete
                wordItem(
                    id = 2L,
                    italian = "parlare",
                    partOfSpeech = "verbo",
                    nextReviewAt = now - 5_000L,
                    repetitions = 1,
                    intervalDays = 2,
                    enrichmentVersion = WordEntity.CURRENT_ENRICHMENT_VERSION,
                    sensesJson = enrichedSense
                ),
                // Level 3, upcoming
                wordItem(
                    id = 3L,
                    italian = "strada",
                    nextReviewAt = now + 30_000L,
                    repetitions = 3,
                    intervalDays = 5
                ),
                // Level 5 (mastered), upcoming, complete
                wordItem(
                    id = 4L,
                    italian = "tempo",
                    nextReviewAt = now + 300_000L,
                    repetitions = 6,
                    intervalDays = 45,
                    enrichmentVersion = WordEntity.CURRENT_ENRICHMENT_VERSION,
                    sensesJson = enrichedSense
                )
            )
            val viewModel = HomeViewModel(
                repository = WordRepository(wordDao = FakeWordDao(words)),
                clockMillisProvider = { now },
                computationDispatcher = testDispatcher
            )

            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect {}
            }
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(4, state.totalCount)
            assertEquals(2, state.dueCount)
            assertEquals(listOf(2L, 1L), state.dueWords.map { it.word.id })
            assertEquals(0, state.masteredCount)
            assertEquals(2, state.completeCount)
            assertEquals(2, state.incompleteCount)
            assertEquals(1, state.levelCounts[MemoryLevel.LEVEL_1])
            assertEquals(1, state.levelCounts[MemoryLevel.LEVEL_2])
            assertEquals(1, state.levelCounts[MemoryLevel.LEVEL_3])
            assertEquals(1, state.levelCounts[MemoryLevel.LEVEL_4])
            assertEquals(0, state.levelCounts[MemoryLevel.LEVEL_5])
            assertEquals(now + 30_000L, state.earliestUpcomingReviewAt)

            // Verify Notebook filters
            viewModel.onFilterChange(NotebookFilter.DUE)
            runCurrent()
            assertEquals(listOf(1L, 2L), viewModel.uiState.value.words.map { it.word.id })

            viewModel.onFilterChange(NotebookFilter.VERBS)
            runCurrent()
            assertEquals(listOf(2L), viewModel.uiState.value.words.map { it.word.id })

            viewModel.onFilterChange(NotebookFilter.LEVEL_4)
            runCurrent()
            assertEquals(listOf(4L), viewModel.uiState.value.words.map { it.word.id })

            viewModel.onFilterChange(NotebookFilter.LEVEL_5)
            runCurrent()
            assertTrue(viewModel.uiState.value.words.isEmpty())

            viewModel.onFilterChange(NotebookFilter.COMPLETE)
            runCurrent()
            assertEquals(listOf(2L, 4L), viewModel.uiState.value.words.map { it.word.id })

            viewModel.onFilterChange(NotebookFilter.INCOMPLETE)
            runCurrent()
            assertEquals(listOf(1L, 3L), viewModel.uiState.value.words.map { it.word.id })

            job.cancel()
        }

    @Test
    fun `isolated 1-second countdown ticker avoids full vocabulary re-aggregation while flipping dueCount at 00_00`() =
        runTest(testDispatcher) {
            val baseNow = 1_700_000_000_000L
            val firstDueAt = baseNow + 4_000L
            val secondDueAt = firstDueAt + 20_000L
            val words = listOf(
                wordItem(id = 1L, italian = "pane", nextReviewAt = firstDueAt, repetitions = 2, intervalDays = 3),
                wordItem(id = 2L, italian = "vino", nextReviewAt = secondDueAt, repetitions = 4, intervalDays = 15)
            )
            var now = baseNow

            val viewModel = HomeViewModel(
                repository = WordRepository(wordDao = FakeWordDao(words)),
                clockMillisProvider = { now },
                tickerIntervalMs = 1_000L,
                computationDispatcher = testDispatcher
            )

            val uiJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect {}
            }
            val tickerJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.countdownState.collect {}
            }
            runCurrent()

            assertEquals(0, viewModel.uiState.value.dueCount)
            assertEquals("00:04", viewModel.countdownState.value.formattedCountdown)
            assertEquals(2, viewModel.countdownState.value.nextBatchCount)
            val baselineAggregations = viewModel.aggregationRunCount
            assertTrue(baselineAggregations >= 1)

            // Advance 3 consecutive 1-second ticks: countdown ticks down, full aggregation count stays flat
            for (elapsedSec in 1..3) {
                now = baseNow + elapsedSec * 1_000L
                advanceTimeBy(1_000L)
                runCurrent()
                assertEquals(0, viewModel.uiState.value.dueCount)
                assertEquals("00:0${4 - elapsedSec}", viewModel.countdownState.value.formattedCountdown)
                assertEquals(
                    "1-second ticker must not trigger full vocabulary re-aggregation on tick $elapsedSec",
                    baselineAggregations,
                    viewModel.aggregationRunCount
                )
            }

            // Cross exact nextReviewAt at 4s -> dueCount flips from 0 to 1 automatically
            now = firstDueAt
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(1, viewModel.uiState.value.dueCount)
            assertEquals(listOf(1L), viewModel.uiState.value.dueWords.map { it.word.id })
            assertEquals(baselineAggregations + 1, viewModel.aggregationRunCount)

            // Calling refreshNow() after jumping past the second word updates dueCount immediately
            now = secondDueAt + 5_000L
            viewModel.refreshNow()
            runCurrent()
            assertEquals(2, viewModel.uiState.value.dueCount)
            assertNull(viewModel.uiState.value.earliestUpcomingReviewAt)

            tickerJob.cancel()
            uiJob.cancel()
        }

    @Test
    fun `daily limit reached shows backlog, unlocks 10 more via bonus quota, and rolls over at midnight`() =
        runTest(testDispatcher) {
            val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
            var now = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 5, 23, 59, 55)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val expectedMidnight = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 6, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { now }
            )
            reminderPrefs.setDailyReviewLimit(2)
            reminderPrefs.recordReviewedWordToday(100L, now)
            reminderPrefs.recordReviewedWordToday(101L, now)

            val overdueWords = (1L..15L).map { id ->
                wordItem(
                    id = id,
                    italian = "parola_$id",
                    nextReviewAt = now - 60_000L,
                    repetitions = ((id % 3) + 1).toInt(),
                    intervalDays = id.toInt()
                )
            }

            var syncTriggeredCount = 0
            val viewModel = HomeViewModel(
                repository = WordRepository(wordDao = FakeWordDao(overdueWords)),
                reminderPreferences = reminderPrefs,
                onDailyQuotaChanged = { syncTriggeredCount++ },
                clockMillisProvider = { now },
                timeZone = tz,
                tickerIntervalMs = 1_000L,
                computationDispatcher = testDispatcher
            )

            val uiJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect {}
            }
            val tickerJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.countdownState.collect {}
            }
            runCurrent()

            // Daily goal reached: 2/2 reviewed, 0 due today, 15 deferred backlog, countdown to midnight
            val reachedState = viewModel.uiState.value
            assertTrue(reachedState.isDailyGoalReached)
            assertEquals(0, reachedState.dueCount)
            assertEquals(15, reachedState.totalDueCount)
            assertEquals(15, reachedState.deferredBacklogCount)
            assertEquals(2, reachedState.reviewedTodayCount)
            assertEquals(2, reachedState.effectiveDailyLimit)
            assertEquals(expectedMidnight, reachedState.nextDailyResetAt)
            assertTrue(viewModel.countdownState.value.isDailyGoalCountdown)
            assertEquals(expectedMidnight, viewModel.countdownState.value.targetReviewAt)

            // Tap "+ Ôn thêm 10 từ" -> immediately unlocks 10 prioritized words, 5 left in backlog
            viewModel.addDailyBonusQuota(10)
            runCurrent()
            val bonusState = viewModel.uiState.value
            assertFalse(bonusState.isDailyGoalReached)
            assertEquals(10, bonusState.dueCount)
            assertEquals(15, bonusState.totalDueCount)
            assertEquals(5, bonusState.deferredBacklogCount)
            assertEquals(12, bonusState.effectiveDailyLimit)
            assertEquals(10, bonusState.remainingDailyQuota)
            assertEquals(1, syncTriggeredCount)

            // Exhaust the extra 10 slots, then cross local midnight -> quota resets cleanly to base limit (2)
            for (wordId in 201L..210L) {
                reminderPrefs.recordReviewedWordToday(wordId, now)
            }
            runCurrent()
            assertTrue(viewModel.uiState.value.isDailyGoalReached)

            now = expectedMidnight
            advanceTimeBy(5_000L)
            runCurrent()

            val nextDayState = viewModel.uiState.value
            assertFalse(nextDayState.isDailyGoalReached)
            assertEquals(0, nextDayState.reviewedTodayCount)
            assertEquals(2, nextDayState.effectiveDailyLimit)
            assertEquals(2, nextDayState.dueCount)
            assertEquals(13, nextDayState.deferredBacklogCount)

            tickerJob.cancel()
            uiJob.cancel()
        }

    @Test
    fun `rescue cohort stays visible at zero daily quota, excludes rescue from backlog, and flips dueRescueCount at 00_00 without re-aggregating on 1s ticks`() =
        runTest(testDispatcher) {
            val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
            val baseNow = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 5, 20, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            var now = baseNow
            val rescueDueAt = baseNow + 3_000L

            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { now }
            )
            reminderPrefs.setDailyReviewLimit(2)
            reminderPrefs.recordReviewedWordToday(501L, now)
            reminderPrefs.recordReviewedWordToday(502L, now)

            val rescueWords = (1L..3L).map { id ->
                wordItem(id = id, italian = "dimenticato_$id", nextReviewAt = rescueDueAt).let { item ->
                    item.copy(
                        srsProgress = item.srsProgress.copy(
                            fsrsState = FsrsState.RELEARNING,
                            fsrsStability = 1.8,
                            fsrsDifficulty = 7.0
                        )
                    )
                }
            }
            val regularDeferred = (10L..14L).map { id ->
                wordItem(
                    id = id,
                    italian = "regolare_$id",
                    nextReviewAt = baseNow - 60_000L,
                    repetitions = 2,
                    intervalDays = 4
                )
            }

            val viewModel = HomeViewModel(
                repository = WordRepository(wordDao = FakeWordDao(rescueWords + regularDeferred)),
                reminderPreferences = reminderPrefs,
                clockMillisProvider = { now },
                timeZone = tz,
                tickerIntervalMs = 1_000L,
                computationDispatcher = testDispatcher
            )

            val uiJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect {}
            }
            val rescueTickerJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.rescueCountdownState.collect {}
            }
            runCurrent()

            val initial = viewModel.uiState.value
            assertTrue(initial.isDailyGoalReached)
            assertEquals(3, initial.rescueWords.size)
            assertEquals(0, initial.dueRescueCount)
            assertEquals(3, initial.upcomingRescueCount)
            assertEquals(rescueDueAt, initial.earliestRescueDueAt)
            // Only the 5 regular words belong to tomorrow's deferred backlog (never the 3 rescue words)
            assertEquals(5, initial.deferredBacklogCount)
            assertEquals("00:03", viewModel.rescueCountdownState.value.formattedCountdown)
            val baselineRuns = viewModel.aggregationRunCount

            // 1s ticks update rescueCountdownState without re-aggregating uiState
            now = baseNow + 1_000L
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals("00:02", viewModel.rescueCountdownState.value.formattedCountdown)
            assertEquals(baselineRuns, viewModel.aggregationRunCount)

            // Crossing rescueDueAt flips dueRescueCount from 0 -> 3 automatically
            now = rescueDueAt
            advanceTimeBy(2_000L)
            runCurrent()
            assertEquals(3, viewModel.uiState.value.dueRescueCount)
            assertEquals(0, viewModel.uiState.value.upcomingRescueCount)
            assertEquals(5, viewModel.uiState.value.deferredBacklogCount)

            rescueTickerJob.cancel()
            uiJob.cancel()
        }

    @Test
    fun `recentlyAddedWordIds tracks newly created words, removes deleted words, and clears on dismiss or primer completion`() =
        runTest(testDispatcher) {
            val dao = FakeWordDao(emptyList())
            val viewModel = HomeViewModel(
                repository = WordRepository(wordDao = dao),
                clockMillisProvider = { 1_770_000_000_000L }
            )

            assertEquals(emptyList<Long>(), viewModel.recentlyAddedWordIds.value)

            // Creating 2 new words appends their IDs in order
            viewModel.saveManualWord(
                WordEntity(
                    id = 0L,
                    italianWord = "stazione",
                    article = "la",
                    partOfSpeech = "sostantivo",
                    meaningVi = "nhà ga"
                )
            )
            viewModel.saveManualWord(
                WordEntity(
                    id = 0L,
                    italianWord = "biglietto",
                    article = "il",
                    partOfSpeech = "sostantivo",
                    meaningVi = "vé"
                )
            )
            runCurrent()
            assertEquals(listOf(100L, 101L), viewModel.recentlyAddedWordIds.value)

            // Updating an existing word does NOT add a duplicate entry
            viewModel.saveManualWord(
                WordEntity(
                    id = 100L,
                    italianWord = "stazione",
                    article = "la",
                    partOfSpeech = "sostantivo",
                    meaningVi = "nhà ga tàu"
                )
            )
            runCurrent()
            assertEquals(listOf(100L, 101L), viewModel.recentlyAddedWordIds.value)

            // Deleting a pending word removes it from recentlyAddedWordIds
            viewModel.deleteWord(100L)
            runCurrent()
            assertEquals(listOf(101L), viewModel.recentlyAddedWordIds.value)

            // Clearing after primer completion empties the pending list
            viewModel.clearRecentlyAddedPrimer()
            assertEquals(emptyList<Long>(), viewModel.recentlyAddedWordIds.value)

            // Dismissing also clears pending list
            viewModel.saveManualWord(
                WordEntity(
                    id = 0L,
                    italianWord = "treno",
                    article = "il",
                    partOfSpeech = "sostantivo",
                    meaningVi = "tàu hỏa"
                )
            )
            runCurrent()
            assertEquals(listOf(102L), viewModel.recentlyAddedWordIds.value)
            viewModel.dismissRecentlyAddedPrimer()
            assertEquals(emptyList<Long>(), viewModel.recentlyAddedWordIds.value)
        }

    private class FakeWordDao(initialWords: List<WordWithDetails>) : WordDao {
        private val wordsFlow = MutableStateFlow(initialWords)
        private var nextWordId = 100L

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
        override suspend fun insertWord(word: WordEntity): Long =
            if (word.id > 0L) word.id else nextWordId++
        override suspend fun updateWord(word: WordEntity) = Unit
        override suspend fun updateEnglishMeaning(wordId: Long, englishMeaning: String): Int {
            var changed = 0
            wordsFlow.value = wordsFlow.value.map { item ->
                if (item.word.id == wordId) {
                    changed++
                    item.copy(word = item.word.copy(englishMeaning = englishMeaning))
                } else {
                    item
                }
            }
            return changed
        }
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
