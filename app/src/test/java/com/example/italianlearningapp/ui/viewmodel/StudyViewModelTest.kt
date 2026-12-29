package com.example.italianlearningapp.ui.viewmodel

import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogDao
import com.example.italianlearningapp.data.local.ReviewLogEntity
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
import com.example.italianlearningapp.notification.ReminderSettings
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
                sampleWord(2L, "pane", dueAt = today - 20_000L, repetitions = 1, intervalDays = 0),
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

    @Test
    fun `split daily limits enforce launch modes, new-word quota, and Undo rollback`() =
        runTest(testDispatcher) {
            val today = dayMillis(6)
            val dueReview = sampleWord(1L, "strada", dueAt = today - 20_000L, repetitions = 2, intervalDays = 5).let {
                it.copy(
                    srsProgress = it.srsProgress.copy(
                        lastReviewedAt = today - 5L * SrsScheduler.ONE_DAY_MS,
                        fsrsStability = 5.0,
                        fsrsDifficulty = 5.0,
                        fsrsState = FsrsState.REVIEW
                    )
                )
            }
            val new1 = sampleWord(2L, "ponte", dueAt = today - 10_000L, repetitions = 0, intervalDays = 0).let {
                it.copy(
                    srsProgress = it.srsProgress.copy(
                        lastReviewedAt = null,
                        fsrsState = FsrsState.NEW
                    )
                )
            }
            val new2 = sampleWord(3L, "fiume", dueAt = today - 5_000L, repetitions = 0, intervalDays = 0).let {
                it.copy(
                    srsProgress = it.srsProgress.copy(
                        lastReviewedAt = null,
                        fsrsState = FsrsState.NEW
                    )
                )
            }
            val dao = FakeWordDao(listOf(dueReview, new1, new2))
            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { today }
            )
            reminderPrefs.setDailyNewWordLimit(1)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                reminderPreferences = reminderPrefs,
                clockMillisProvider = { today }
            )

            // REVIEWS_ONLY excludes unseen NEW words
            viewModel.startSession(isPracticeOnly = false, launchMode = StudyLaunchMode.REVIEWS_ONLY)
            advanceUntilIdle()
            assertEquals(listOf(1L), viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })

            // NEW_ONLY honors dailyNewWordLimit = 1
            viewModel.startSession(isPracticeOnly = false, launchMode = StudyLaunchMode.NEW_ONLY)
            advanceUntilIdle()
            assertEquals(listOf(2L), viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })

            // Rate new word GOOD -> consumes new-word quota (NOT review quota)
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(setOf(2L), reminderPrefs.settings.value.dailyIntroducedNewWordIds)
            assertEquals(0, reminderPrefs.remainingNewWordQuota(today))
            assertTrue(reminderPrefs.settings.value.dailyReviewedWordIds.isEmpty())

            // Undo atomically rolls back introduced new-word ID
            viewModel.undoLastSwipe()
            advanceUntilIdle()
            assertTrue(reminderPrefs.settings.value.dailyIntroducedNewWordIds.isEmpty())
            assertEquals(1, reminderPrefs.remainingNewWordQuota(today))
        }

    @Test
    fun `session-end alignment unifies 5 forgotten AGAIN words to one exact sessionEnd plus 15 minutes timestamp`() =
        runTest(testDispatcher) {
            var clock = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 5, 19, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val words = (1L..5L).map { id ->
                sampleWord(
                    id = id,
                    italian = "parola_$id",
                    dueAt = clock - (6 - id) * 60_000L,
                    repetitions = 2,
                    intervalDays = 5
                ).let { item ->
                    item.copy(
                        srsProgress = item.srsProgress.copy(
                            lastReviewedAt = clock - 5L * SrsScheduler.ONE_DAY_MS,
                            fsrsStability = 5.0,
                            fsrsDifficulty = 5.0,
                            fsrsState = FsrsState.REVIEW
                        )
                    )
                }
            }
            val dao = FakeWordDao(words)
            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                clockMillisProvider = { clock },
                timeZone = tz
            )

            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            // First pass: forget all 5 words at staggered timestamps 1 minute apart (they requeue once)
            repeat(5) {
                clock += 60_000L
                viewModel.rateCurrentCard(ReviewRating.AGAIN)
                advanceUntilIdle()
            }

            // Second pass: forget all 5 requeued words again at staggered timestamps; session ends on 5th card
            repeat(5) {
                clock += 60_000L
                viewModel.rateCurrentCard(ReviewRating.AGAIN)
                advanceUntilIdle()
            }

            val expectedUnifiedBatchAt = clock + ReminderSettings.DEFAULT_RESCUE_DELAY_MINUTES * 60_000L
            assertTrue(viewModel.uiState.value.dueQueue.isEmpty())

            for (id in 1L..5L) {
                val progress = dao.getSrsProgress(id)!!
                assertEquals(FsrsState.RELEARNING, progress.fsrsState)
                assertEquals(
                    "Forgotten word $id must align to unified sessionEnd + 45m default rescue delay",
                    expectedUnifiedBatchAt,
                    progress.nextReviewAt
                )
            }
        }

    @Test
    fun `rescue session stays accessible at zero daily quota, does not inflate quota, and graduates into aligned 1-day remembered cohort`() =
        runTest(testDispatcher) {
            val mainSessionTime = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 5, 19, 30, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val rescueSessionTime = mainSessionTime + SrsScheduler.RESCUE_BATCH_DELAY_MILLIS
            var clock = mainSessionTime

            // Remembered word from main session (NEW -> GOOD gives ~2d, or 1d on HARD/REVIEW);
            // use a LEARNING card with stability 0.8 -> GOOD gives intervalDays = 1
            val rememberedWord = sampleWord(1L, "amico", dueAt = mainSessionTime - 10_000L, repetitions = 0, intervalDays = 0).let {
                it.copy(
                    srsProgress = it.srsProgress.copy(
                        lastReviewedAt = mainSessionTime - 2L * SrsScheduler.ONE_DAY_MS,
                        fsrsStability = 0.9,
                        fsrsDifficulty = 6.0,
                        fsrsState = FsrsState.REVIEW
                    )
                )
            }
            val rescueWord = sampleWord(2L, "ricordo", dueAt = mainSessionTime + 5L * 60_000L, repetitions = 0, intervalDays = 0).let {
                it.copy(
                    srsProgress = it.srsProgress.copy(
                        lastReviewedAt = mainSessionTime - 10L * 60_000L,
                        fsrsStability = 0.25,
                        fsrsDifficulty = 6.4,
                        fsrsState = FsrsState.LEARNING
                    )
                )
            }
            val dao = FakeWordDao(listOf(rememberedWord, rescueWord))
            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { clock }
            )
            // Daily limit = 1; already 1/1 reviewed today -> remainingDailyQuota == 0
            reminderPrefs.setDailyReviewLimit(1)
            reminderPrefs.recordReviewedWordToday(999L, mainSessionTime)
            assertEquals(0, reminderPrefs.remainingDailyQuota(mainSessionTime))

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao),
                reminderPreferences = reminderPrefs,
                clockMillisProvider = { clock },
                timeZone = tz
            )

            // Launch rescueOnly session even while waiting on cooldown & with remainingDailyQuota == 0
            clock = rescueSessionTime
            viewModel.startSession(isPracticeOnly = false, rescueOnly = true)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isRescueOnly)
            assertEquals(listOf(2L), viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id })

            // Rate rescue word GOOD -> graduates to REVIEW with aligned 1-day morning cohort timestamp
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()

            val graduated = dao.getSrsProgress(2L)!!
            assertEquals(FsrsState.REVIEW, graduated.fsrsState)
            assertEquals(1, graduated.intervalDays)
            val expectedTomorrowMorningCohort = Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 6, SrsScheduler.DEFAULT_COHORT_HOUR, SrsScheduler.DEFAULT_COHORT_MINUTE, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            assertEquals(expectedTomorrowMorningCohort, graduated.nextReviewAt)

            // Daily quota was NOT inflated by the rescue review
            assertEquals(setOf(999L), reminderPrefs.settings.value.dailyReviewedWordIds)
            assertEquals(1, reminderPrefs.reviewedCountToday(clock))
            assertEquals(0, reminderPrefs.remainingDailyQuota(clock))
        }

    @Test
    fun `normal SRS review inserts review_logs row, Undo deletes that exact row, and Quick Practice inserts zero rows`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val matureWord = sampleWord(1L, "libertà", dueAt = today - 20_000L, article = "la").let { item ->
                item.copy(
                    srsProgress = item.srsProgress.copy(
                        intervalDays = 10,
                        lastReviewedAt = today - 10L * SrsScheduler.ONE_DAY_MS,
                        fsrsStability = 10.0,
                        fsrsDifficulty = 5.0,
                        fsrsState = FsrsState.REVIEW,
                        lapses = 0
                    )
                )
            }
            val secondWord = sampleWord(2L, "mare", dueAt = today - 10_000L, article = "il")
            val wordDao = FakeWordDao(listOf(matureWord, secondWord))
            val reviewLogDao = FakeReviewLogDao()
            val streakPrefs = StudyStreakPreferences(storage = InMemoryStreakStorage(), timeZone = tz)

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = wordDao, reviewLogDao = reviewLogDao),
                streakPreferences = streakPrefs,
                studyModeProvider = { StudyMode.FLASHCARD_ONLY },
                clockMillisProvider = { today },
                timeZone = tz
            )

            // 1. Quick Practice must insert ZERO review_logs rows
            viewModel.startSession(isPracticeOnly = true)
            advanceUntilIdle()
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertTrue("Quick Practice must never insert review_logs", reviewLogDao.currentLogs().isEmpty())

            // 2. Normal SRS session in FLASHCARD_ONLY inserts accurate review_logs rows
            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            // First card in queue (secondWord is NEW/uninitialized so lower R than matureWord)
            val firstWordId = viewModel.uiState.value.currentWord!!.word.id
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()

            assertEquals(1, reviewLogDao.currentLogs().size)
            val firstLog = reviewLogDao.currentLogs().first()
            assertEquals(firstWordId, firstLog.wordId)
            assertEquals(ReviewRating.GOOD.grade, firstLog.rating)
            assertEquals(ExerciseTypeKey.FLASHCARD, firstLog.exerciseType)

            // Rate second card (matureWord in REVIEW state) with AGAIN -> inserts 2nd log with previousState == REVIEW
            assertEquals(1L, viewModel.uiState.value.currentWord!!.word.id)
            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()

            assertEquals(2, reviewLogDao.currentLogs().size)
            val secondLog = reviewLogDao.currentLogs().last()
            assertEquals(1L, secondLog.wordId)
            assertEquals(ReviewRating.AGAIN.grade, secondLog.rating)
            assertEquals(FsrsState.REVIEW, secondLog.previousState)
            assertEquals(FsrsState.RELEARNING, secondLog.newState)
            assertEquals(10.0, secondLog.elapsedDays, 1e-6)
            assertEquals(ExerciseTypeKey.FLASHCARD, secondLog.exerciseType)

            // 3. Undo deletes ONLY the exact 2nd review_logs row while preserving the 1st log
            viewModel.undoLastSwipe()
            advanceUntilIdle()

            assertEquals(1, reviewLogDao.currentLogs().size)
            assertEquals(firstLog.id, reviewLogDao.currentLogs().first().id)
            assertEquals(matureWord.srsProgress, wordDao.getSrsProgress(1L))
        }

    @Test
    fun `logs CONJUGATION_TYPING and PREPOSITION_FILL into review_logs during normal SRS reviews and rolls back cleanly on Undo`() =
        runTest(testDispatcher) {
            val today = dayMillis(5)
            val conjugation = VerbConjugationEntity(
                wordId = 1L,
                verbGroup = "-are",
                auxiliaryVerb = "essere",
                pastParticiple = "andato",
                isIrregular = true,
                tensesJson = """
                    {
                      "presente": {"io":"vado","tu":"vai","lui_lei":"va","noi":"andiamo","voi":"andate","loro":"vanno"},
                      "passato_prossimo": {"io":"sono andato/a","tu":"sei andato/a","lui_lei":"è andato/a","noi":"siamo andati/e","voi":"siete andati/e","loro":"sono andati/e"}
                    }
                """.trimIndent()
            )
            val prepJson = """
                {
                  "contrast_tip": "andare a + città",
                  "usages": [
                    {
                      "preposition": "a",
                      "pattern": "andare a + città",
                      "meaning_vi": "đi tới thành phố",
                      "when_to_use": "Trước tên thành phố",
                      "example_it": "Domani vado a Roma.",
                      "example_vi": "Ngày mai tôi đi Rome."
                    }
                  ]
                }
            """.trimIndent()

            // Create 4 due verb cards with both conjugation & preposition data so session rotation hits both types
            val verbCards = (1L..4L).map { id ->
                WordWithDetails(
                    word = WordEntity(
                        id = id,
                        italianWord = "andare",
                        article = null,
                        partOfSpeech = "verbo",
                        meaningVi = "đi $id",
                        examplesJson = """[{"italian":"Oggi vado al lavoro.","vietnamese":"Hôm nay tôi đi làm."}]""",
                        prepositionGuideJson = prepJson
                    ),
                    verbConjugation = conjugation.copy(wordId = id),
                    srsProgress = SrsProgressEntity(
                        wordId = id,
                        repetitions = 3,
                        easeFactor = 2.5f,
                        intervalDays = 6,
                        nextReviewAt = today - (5L - id) * 10_000L,
                        lastReviewedAt = today - 6L * SrsScheduler.ONE_DAY_MS,
                        rememberCount = 3,
                        forgetCount = 0,
                        fsrsStability = 6.0,
                        fsrsDifficulty = 5.0,
                        fsrsState = FsrsState.REVIEW
                    )
                )
            }

            val wordDao = FakeWordDao(verbCards)
            val reviewLogDao = FakeReviewLogDao()
            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = wordDao, reviewLogDao = reviewLogDao),
                studyModeProvider = { StudyMode.MIXED },
                clockMillisProvider = { today },
                timeZone = tz
            )

            // Quick Practice must never insert review_logs even for grammar exercises
            viewModel.startSession(isPracticeOnly = true)
            advanceUntilIdle()
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertTrue(reviewLogDao.currentLogs().isEmpty())

            // Normal SRS session records actual exerciseType (including CONJUGATION_TYPING / PREPOSITION_FILL)
            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            val seenTypes = mutableListOf<String>()
            repeat(4) {
                val expectedType = ExerciseTypeKey.fromExercise(viewModel.uiState.value.currentExercise)
                seenTypes += expectedType
                viewModel.rateCurrentCard(ReviewRating.GOOD)
                advanceUntilIdle()
            }

            val loggedTypes = reviewLogDao.currentLogs().map { it.exerciseType }
            assertEquals(seenTypes, loggedTypes)
            assertTrue(
                "Expected CONJUGATION_TYPING or PREPOSITION_FILL in logged types, got $loggedTypes",
                ExerciseTypeKey.CONJUGATION_TYPING in loggedTypes || ExerciseTypeKey.PREPOSITION_FILL in loggedTypes
            )

            // Undo removes the exact last inserted grammar review_log row
            viewModel.undoLastSwipe()
            advanceUntilIdle()
            assertEquals(3, reviewLogDao.currentLogs().size)
        }

    @Test
    fun `active error correction gates rating on wrong typing until corrected or skipped and respects toggle and accent warnings`() =
        runTest(testDispatcher) {
            val today = dayMillis(12)
            val word1 = sampleWord(1L, "perché", dueAt = today - 20_000L, article = null)
            val word2 = sampleWord(2L, "cassa", dueAt = today - 10_000L, article = "la")
            val dao = FakeWordDao(listOf(word1, word2))
            val reviewLogDao = FakeReviewLogDao()
            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { today }
            )
            // Default preference is enabled
            assertTrue(reminderPrefs.isRequireCorrectionOnTypingError())

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao, reviewLogDao = reviewLogDao),
                reminderPreferences = reminderPrefs,
                studyModeProvider = { StudyMode.TYPING_ONLY },
                clockMillisProvider = { today },
                timeZone = tz
            )

            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            // 1. Wrong typing submission enters awaitingCorrection = true and blocks rating
            val firstExpected = when (val ex = viewModel.uiState.value.currentExercise) {
                is StudyExercise.ClozeTyping -> ex.expectedAnswer
                is StudyExercise.DirectTyping -> ex.expectedAnswer
                else -> error("Expected typing exercise, got $ex")
            }
            val wrongGrade = viewModel.submitTypingAnswer("sbagliato")
            assertTrue(wrongGrade is com.example.italianlearningapp.domain.practice.GradeResult.Incorrect)
            assertTrue(viewModel.uiState.value.awaitingCorrection)
            assertFalse(viewModel.uiState.value.correctionCompleted)
            assertTrue(viewModel.uiState.value.lastTypingDiff != null)

            // Rating while awaitingCorrection is blocked cleanly
            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()
            assertEquals(0, reviewLogDao.currentLogs().size)
            assertTrue(viewModel.uiState.value.awaitingCorrection)

            // Wrong correction keeps gate locked and shows attempt error
            val failedCorrection = viewModel.submitCorrection("ancora sbagliato")
            assertTrue(failedCorrection is com.example.italianlearningapp.domain.practice.GradeResult.Incorrect)
            assertTrue(viewModel.uiState.value.awaitingCorrection)
            assertTrue(viewModel.uiState.value.correctionAttemptError != null)

            // Typing the correct answer unlocks rating buttons with correctionCompleted = true
            val passedCorrection = viewModel.submitCorrection(firstExpected)
            assertTrue(passedCorrection?.isPass == true)
            assertFalse(viewModel.uiState.value.awaitingCorrection)
            assertTrue(viewModel.uiState.value.correctionCompleted)

            // Rating now succeeds and records review_log normally, and Undo still works atomically
            viewModel.rateCurrentCard(ReviewRating.AGAIN)
            advanceUntilIdle()
            assertEquals(1, reviewLogDao.currentLogs().size)
            assertFalse(viewModel.uiState.value.awaitingCorrection)
            assertFalse(viewModel.uiState.value.correctionCompleted)

            // 2. Next card: wrong typing -> skipCorrection() unlocks immediately
            viewModel.submitTypingAnswer("zzz")
            assertTrue(viewModel.uiState.value.awaitingCorrection)
            viewModel.skipCorrection()
            assertFalse(viewModel.uiState.value.awaitingCorrection)
            assertFalse(viewModel.uiState.value.correctionCompleted)

            // Undo back to first card clears correction state cleanly
            viewModel.undoLastSwipe()
            advanceUntilIdle()
            assertEquals(0, reviewLogDao.currentLogs().size)
            assertFalse(viewModel.uiState.value.awaitingCorrection)
            assertEquals(null, viewModel.uiState.value.lastTypingGradeResult)

            // 3. Accent-only warning skips forced correction even when preference is enabled
            if (firstExpected == "perché") {
                val accentResult = viewModel.submitTypingAnswer("perche")
                assertTrue(accentResult is com.example.italianlearningapp.domain.practice.GradeResult.AccentWarning)
                assertFalse(viewModel.uiState.value.awaitingCorrection)
            }

            // 4. Disabling requireCorrectionOnTypingError skips correction on wrong typing
            reminderPrefs.setRequireCorrectionOnTypingError(false)
            viewModel.startSession(isPracticeOnly = false)
            advanceUntilIdle()

            val disabledWrong = viewModel.submitTypingAnswer("completamente sbagliato")
            assertTrue(disabledWrong is com.example.italianlearningapp.domain.practice.GradeResult.Incorrect)
            assertFalse(viewModel.uiState.value.awaitingCorrection)
            assertTrue(viewModel.uiState.value.lastTypingDiff != null)
        }

    @Test
    fun `new-word primer mode loads only primerWordIds, never mutates SRS quota or review_logs, and triggers completion callback`() =
        runTest(testDispatcher) {
            val today = dayMillis(15)
            val existing1 = sampleWord(1L, "libro", dueAt = today - 30_000L)
            val existing2 = sampleWord(2L, "tempo", dueAt = today - 20_000L)
            val newWordA = sampleWord(10L, "piazza", dueAt = today + 60_000L, article = "la", repetitions = 0, intervalDays = 0)
            val newWordB = sampleWord(11L, "treno", dueAt = today + 60_000L, article = "il", repetitions = 0, intervalDays = 0)
            val dao = FakeWordDao(listOf(existing1, existing2, newWordA, newWordB))
            val reviewLogDao = FakeReviewLogDao()
            val streakPrefs = StudyStreakPreferences(storage = InMemoryStreakStorage(), timeZone = tz)
            val reminderPrefs = ReminderPreferences(
                storage = InMemoryReminderStorage(),
                timeZone = tz,
                clockMillisProvider = { today }
            )

            val originalProgressA = dao.getSrsProgress(10L)!!
            val originalProgressB = dao.getSrsProgress(11L)!!
            var primerClearedCount = 0

            val viewModel = StudyViewModel(
                repository = WordRepository(wordDao = dao, reviewLogDao = reviewLogDao),
                streakPreferences = streakPrefs,
                reminderPreferences = reminderPrefs,
                clockMillisProvider = { today },
                timeZone = tz
            )

            viewModel.startSession(
                isPracticeOnly = true,
                primerWordIds = listOf(10L, 11L),
                onPrimerCompleted = { primerClearedCount += 1 }
            )
            advanceUntilIdle()

            // Strictly scoped to primerWordIds in order
            assertTrue(viewModel.uiState.value.isPrimerMode)
            assertTrue(viewModel.uiState.value.isPracticeOnly)
            assertEquals(
                listOf(10L, 11L),
                viewModel.uiState.value.dueQueue.map { it.wordWithDetails.word.id }
            )
            assertEquals(0, primerClearedCount)

            // Complete first primer card -> not yet completed
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.completedCount)
            assertEquals(0, primerClearedCount)

            // Complete second (final) primer card -> triggers completion callback once
            viewModel.rateCurrentCard(ReviewRating.GOOD)
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.completedCount)
            assertEquals(null, viewModel.uiState.value.currentCard)
            assertEquals(1, primerClearedCount)

            // Strict isolation: zero Room SRS mutations, zero review_logs, zero daily quota, zero streak
            assertEquals(0, dao.srsUpdateCount)
            assertEquals(originalProgressA, dao.getSrsProgress(10L))
            assertEquals(originalProgressB, dao.getSrsProgress(11L))
            assertTrue(reviewLogDao.currentLogs().isEmpty())
            assertEquals(0, reminderPrefs.reviewedCountToday(today))
            assertEquals(0, streakPrefs.streakState.value.currentStreak)
            assertEquals(0, streakPrefs.streakState.value.reviewedTodayCount)
        }

    private class FakeReviewLogDao : ReviewLogDao {
        private var nextId = 1L
        private val logsFlow = MutableStateFlow<List<ReviewLogEntity>>(emptyList())

        fun currentLogs(): List<ReviewLogEntity> = logsFlow.value

        override suspend fun insert(log: ReviewLogEntity): Long {
            val assignedId = if (log.id > 0L) log.id else nextId++
            val saved = log.copy(id = assignedId)
            logsFlow.value = logsFlow.value + saved
            return assignedId
        }

        override suspend fun deleteById(logId: Long) {
            logsFlow.value = logsFlow.value.filterNot { it.id == logId }
        }

        override fun observeLogsSince(sinceMillis: Long): Flow<List<ReviewLogEntity>> =
            logsFlow.map { list ->
                list.filter { it.reviewedAt >= sinceMillis }.sortedByDescending { it.reviewedAt }
            }

        override fun observeAllLogs(): Flow<List<ReviewLogEntity>> =
            logsFlow.map { list -> list.sortedByDescending { it.reviewedAt } }

        override suspend fun getAllLogsOnce(): List<ReviewLogEntity> = logsFlow.value

        override suspend fun insertAll(logs: List<ReviewLogEntity>) {
            logsFlow.value = logsFlow.value + logs
        }

        override suspend fun deleteAllLogs() {
            logsFlow.value = emptyList()
        }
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
