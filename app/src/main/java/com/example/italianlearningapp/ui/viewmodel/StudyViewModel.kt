package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.local.StudyStreakSnapshot
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.SwipeIntervalPreview
import com.example.italianlearningapp.domain.practice.ExerciseEngine
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.notification.DailyQuotaSnapshot
import com.example.italianlearningapp.notification.ReminderPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

data class StudyCardItem(
    val wordWithDetails: WordWithDetails,
    val isRequeuedInSession: Boolean = false
)

data class StudyUiState(
    val isLoading: Boolean = true,
    val isPracticeOnly: Boolean = false,
    val isRescueOnly: Boolean = false,
    val studyMode: StudyMode = StudyMode.MIXED,
    val currentExercise: StudyExercise = StudyExercise.Flashcard,
    val dueQueue: List<StudyCardItem> = emptyList(),
    val initialTotalCount: Int = 0,
    val completedCount: Int = 0,
    val practiceCorrectCount: Int = 0,
    val currentStreak: Int = 0,
    val isFlipped: Boolean = false,
    val swipePreview: SwipeIntervalPreview = SwipeIntervalPreview(
        forgotShort = "10p",
        forgotLong = "+10 phút",
        rememberedShort = "2 ngày",
        rememberedLong = "+2 ngày"
    ),
    val ratingPreviews: Map<ReviewRating, Long> = mapOf(
        ReviewRating.AGAIN to SrsScheduler.TEN_MINUTES_MS,
        ReviewRating.HARD to SrsScheduler.ONE_DAY_MS,
        ReviewRating.GOOD to 2L * SrsScheduler.ONE_DAY_MS,
        ReviewRating.EASY to 8L * SrsScheduler.ONE_DAY_MS
    ),
    val canUndo: Boolean = false,
    val hasSwipedFirstCard: Boolean = false,
    val showConjugationSheet: Boolean = false,
    val showAiDialog: Boolean = false,
    val showMissingApiKeyDialog: Boolean = false,
    val aiQuestion: String = "",
    val aiAnswer: String? = null,
    val aiError: String? = null,
    val isAskingAi: Boolean = false
) {
    val currentCard: StudyCardItem?
        get() = dueQueue.firstOrNull()

    val currentWord: WordWithDetails?
        get() = currentCard?.wordWithDetails
}

private data class StudyUndoSnapshot(
    val previousProgress: SrsProgressEntity,
    val insertedReviewLogId: Long?,
    val previousStreakSnapshot: StudyStreakSnapshot?,
    val previousQuotaSnapshot: DailyQuotaSnapshot?,
    val previousStreakCount: Int,
    val previousQueue: List<StudyCardItem>,
    val previousRequeuedWordIds: Set<Long>,
    val previousSessionForgottenWordIds: Set<Long>,
    val previousCompletedCount: Int,
    val previousHasSwipedFirstCard: Boolean,
    val previousExerciseRotationIndex: Int
)

class StudyViewModel(
    private val repository: WordRepository,
    private val streakPreferences: StudyStreakPreferences? = null,
    private val reminderPreferences: ReminderPreferences? = null,
    private val studyModeProvider: () -> StudyMode = { StudyMode.MIXED },
    private val onStudyModeChanged: (StudyMode) -> Unit = {},
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
    private val timeZone: TimeZone = TimeZone.getDefault()
) : ViewModel() {

    private val _uiState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<StudyUndoSnapshot>()
    private var requeuedWordIds = emptySet<Long>()
    private var sessionForgottenWordIds = emptySet<Long>()
    private var allWordsCache: List<WordWithDetails> = emptyList()
    private var exerciseRotationIndex: Int = 0

    fun startSession(
        isPracticeOnly: Boolean = false,
        rescueOnly: Boolean = false
    ) {
        viewModelScope.launch {
            val now = clockMillisProvider()
            // Flush any pending rescue alignment from a prior unfinished non-practice session
            if (!_uiState.value.isPracticeOnly && sessionForgottenWordIds.isNotEmpty()) {
                val pending = sessionForgottenWordIds
                sessionForgottenWordIds = emptySet()
                repository.alignRescueBatch(
                    wordIds = pending,
                    targetNextReviewAt = now + SrsScheduler.RESCUE_BATCH_DELAY_MILLIS
                )
            }

            val requestedRescueOnly = !isPracticeOnly && rescueOnly
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isPracticeOnly = isPracticeOnly,
                    isRescueOnly = requestedRescueOnly
                )
            }
            if (!isPracticeOnly) {
                streakPreferences?.refresh(now)
                reminderPreferences?.refreshDailyQuota(now)
            }

            allWordsCache = repository.getAllWordsOnce()
            val savedMode = studyModeProvider()
            val effectiveMode = if (isPracticeOnly && savedMode == StudyMode.FLASHCARD_ONLY) {
                StudyMode.MIXED
            } else {
                savedMode
            }

            val desiredRetention = currentDesiredRetention()
            var effectiveRescueOnly = requestedRescueOnly
            val sessionWords = when {
                isPracticeOnly -> ExerciseEngine.selectQuickPracticeWords(allWordsCache, limit = 5)
                requestedRescueOnly -> {
                    DailyReviewQueueSelector.selectReviewLanes(
                        allWords = allWordsCache,
                        remainingQuota = Int.MAX_VALUE,
                        nowMillis = now
                    ).rescueWords
                }
                else -> {
                    val remainingQuota = reminderPreferences?.remainingDailyQuota(now) ?: Int.MAX_VALUE
                    val lanes = DailyReviewQueueSelector.selectReviewLanes(
                        allWords = allWordsCache,
                        remainingQuota = remainingQuota,
                        nowMillis = now
                    )
                    if (lanes.regularDueWords.isNotEmpty()) {
                        lanes.regularDueWords
                    } else if (lanes.dueRescueWords.isNotEmpty()) {
                        effectiveRescueOnly = true
                        lanes.dueRescueWords
                    } else {
                        emptyList()
                    }
                }
            }

            undoStack.clear()
            requeuedWordIds = emptySet()
            sessionForgottenWordIds = emptySet()
            exerciseRotationIndex = 0

            val queueItems = sessionWords.map { StudyCardItem(wordWithDetails = it) }
            val firstWord = queueItems.firstOrNull()?.wordWithDetails
            val firstPreview = firstWord?.let {
                SrsScheduler.previewSwipeIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().swipePreview
            val firstRatingPreviews = firstWord?.let {
                SrsScheduler.previewIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().ratingPreviews
            val firstExercise = firstWord?.let {
                ExerciseEngine.generateExercise(
                    target = it,
                    allWords = allWordsCache,
                    mode = effectiveMode,
                    isPracticeOnly = isPracticeOnly,
                    sessionIndex = exerciseRotationIndex
                )
            } ?: StudyExercise.Flashcard

            _uiState.value = StudyUiState(
                isLoading = false,
                isPracticeOnly = isPracticeOnly,
                isRescueOnly = effectiveRescueOnly,
                studyMode = effectiveMode,
                currentExercise = firstExercise,
                dueQueue = queueItems,
                initialTotalCount = queueItems.size,
                completedCount = 0,
                practiceCorrectCount = 0,
                currentStreak = streakPreferences?.streakState?.value?.currentStreak ?: 0,
                isFlipped = false,
                swipePreview = firstPreview,
                ratingPreviews = firstRatingPreviews,
                canUndo = false,
                hasSwipedFirstCard = false
            )
        }
    }

    /**
     * Aligns any `LEARNING` / `RELEARNING` words forgotten during the active normal SRS session
     * to a single unified near-term Rescue Batch timestamp (`now + 15 minutes`). Safe to invoke
     * repeatedly on session completion, back navigation, or `ON_PAUSE`.
     */
    fun finalizeSessionIfNeeded() {
        val currentState = _uiState.value
        if (currentState.isPracticeOnly) return
        val pendingIds = sessionForgottenWordIds
        if (pendingIds.isEmpty()) return

        sessionForgottenWordIds = emptySet()
        val alignTargetMillis = clockMillisProvider() + SrsScheduler.RESCUE_BATCH_DELAY_MILLIS
        viewModelScope.launch {
            repository.alignRescueBatch(
                wordIds = pendingIds,
                targetNextReviewAt = alignTargetMillis
            )
        }
    }

    fun selectStudyMode(mode: StudyMode) {
        onStudyModeChanged(mode)
        _uiState.update { state ->
            val currentWord = state.currentWord
            val nextExercise = if (currentWord != null) {
                ExerciseEngine.generateExercise(
                    target = currentWord,
                    allWords = allWordsCache,
                    mode = mode,
                    isPracticeOnly = state.isPracticeOnly,
                    sessionIndex = exerciseRotationIndex
                )
            } else {
                StudyExercise.Flashcard
            }
            state.copy(
                studyMode = mode,
                currentExercise = nextExercise,
                isFlipped = false
            )
        }
    }

    fun flipCard() {
        _uiState.update { state ->
            if (state.currentWord == null) state else state.copy(isFlipped = !state.isFlipped)
        }
    }

    fun rateCurrentCard(rating: ReviewRating) {
        val currentState = _uiState.value
        val currentItem = currentState.currentCard ?: return

        viewModelScope.launch {
            val now = clockMillisProvider()
            val wordDetails = currentItem.wordWithDetails

            if (currentState.isPracticeOnly) {
                // Practice-Only mode: NEVER modifies Room SRS progress, nextReviewAt, or streak.
                exerciseRotationIndex += 1
                val nextQueue = currentState.dueQueue.drop(1)
                val nextExercise = nextQueue.firstOrNull()?.wordWithDetails?.let { nextWord ->
                    ExerciseEngine.generateExercise(
                        target = nextWord,
                        allWords = allWordsCache,
                        mode = currentState.studyMode,
                        isPracticeOnly = true,
                        sessionIndex = exerciseRotationIndex
                    )
                } ?: StudyExercise.Flashcard

                _uiState.update { state ->
                    state.copy(
                        dueQueue = nextQueue,
                        currentExercise = nextExercise,
                        completedCount = state.completedCount + 1,
                        practiceCorrectCount = if (rating != ReviewRating.AGAIN) {
                            state.practiceCorrectCount + 1
                        } else {
                            state.practiceCorrectCount
                        },
                        isFlipped = false,
                        canUndo = false,
                        hasSwipedFirstCard = true,
                        showConjugationSheet = false,
                        showAiDialog = false,
                        aiQuestion = "",
                        aiAnswer = null,
                        aiError = null,
                        isAskingAi = false
                    )
                }
                return@launch
            }

            // Capture pre-review snapshots before mutating Room, streak, or daily quota
            val preReviewStreakSnapshot = streakPreferences?.captureSnapshot()
            val preReviewQuotaSnapshot = reminderPreferences?.captureDailyQuotaSnapshot(now)
            val preReviewRequeuedIds = requeuedWordIds
            val preReviewForgottenIds = sessionForgottenWordIds

            val settings = reminderPreferences?.getSettings(now)
            val desiredRetention = settings?.desiredRetention
                ?: SrsScheduler.DEFAULT_DESIRED_RETENTION
            val exerciseTypeKey = ExerciseTypeKey.fromExercise(currentState.currentExercise)
            val recorded = repository.recordReviewWithLog(
                progress = wordDetails.srsProgress,
                rating = rating,
                now = now,
                desiredRetention = desiredRetention,
                alignRememberedToDayCohort = true,
                quietHoursEnabled = settings?.quietHoursEnabled ?: false,
                quietHoursEndHour = settings?.quietHoursEnd?.hour ?: SrsScheduler.DEFAULT_COHORT_HOUR,
                quietHoursEndMinute = settings?.quietHoursEnd?.minute ?: SrsScheduler.DEFAULT_COHORT_MINUTE,
                timeZone = timeZone,
                exerciseType = exerciseTypeKey
            )
            val updatedProgress = recorded.updatedProgress

            undoStack.addLast(
                StudyUndoSnapshot(
                    previousProgress = wordDetails.srsProgress,
                    insertedReviewLogId = recorded.reviewLogId,
                    previousStreakSnapshot = preReviewStreakSnapshot,
                    previousQuotaSnapshot = preReviewQuotaSnapshot,
                    previousStreakCount = currentState.currentStreak,
                    previousQueue = currentState.dueQueue,
                    previousRequeuedWordIds = preReviewRequeuedIds,
                    previousSessionForgottenWordIds = preReviewForgottenIds,
                    previousCompletedCount = currentState.completedCount,
                    previousHasSwipedFirstCard = currentState.hasSwipedFirstCard,
                    previousExerciseRotationIndex = exerciseRotationIndex
                )
            )
            exerciseRotationIndex += 1

            // Rescue Cohort reviews are strictly exempt from daily review quota slots
            val isRescueReview = currentState.isRescueOnly ||
                DailyReviewQueueSelector.isRescueWord(wordDetails.srsProgress)
            if (!isRescueReview) {
                reminderPreferences?.recordReviewedWordToday(
                    wordId = wordDetails.word.id,
                    nowMillis = now
                )
            }

            // Track words still in LEARNING/RELEARNING after rating AGAIN for unified session-end batching
            sessionForgottenWordIds = if (
                rating == ReviewRating.AGAIN ||
                DailyReviewQueueSelector.isRescueWord(updatedProgress)
            ) {
                sessionForgottenWordIds + wordDetails.word.id
            } else {
                sessionForgottenWordIds - wordDetails.word.id
            }

            val updatedStreak = streakPreferences?.recordReviewCompleted(now)?.currentStreak
                ?: currentState.currentStreak

            val shouldRequeue = rating == ReviewRating.AGAIN &&
                wordDetails.word.id !in requeuedWordIds

            val remainingQueue = currentState.dueQueue.drop(1)
            val nextQueue = if (shouldRequeue) {
                requeuedWordIds = requeuedWordIds + wordDetails.word.id
                remainingQueue + StudyCardItem(
                    wordWithDetails = wordDetails.copy(srsProgress = updatedProgress),
                    isRequeuedInSession = true
                )
            } else {
                remainingQueue
            }

            val nextCompletedCount = if (shouldRequeue) {
                currentState.completedCount
            } else {
                currentState.completedCount + 1
            }

            // When the session finishes naturally, unify all remaining forgotten words into one 15-min Rescue Batch
            if (nextQueue.isEmpty() && sessionForgottenWordIds.isNotEmpty()) {
                val pendingRescueIds = sessionForgottenWordIds
                sessionForgottenWordIds = emptySet()
                repository.alignRescueBatch(
                    wordIds = pendingRescueIds,
                    targetNextReviewAt = now + SrsScheduler.RESCUE_BATCH_DELAY_MILLIS
                )
            }

            val nextWord = nextQueue.firstOrNull()?.wordWithDetails
            val nextPreview = nextWord?.let {
                SrsScheduler.previewSwipeIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().swipePreview
            val nextRatingPreviews = nextWord?.let {
                SrsScheduler.previewIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().ratingPreviews
            val nextExercise = nextWord?.let {
                ExerciseEngine.generateExercise(
                    target = it,
                    allWords = allWordsCache,
                    mode = currentState.studyMode,
                    isPracticeOnly = false,
                    sessionIndex = exerciseRotationIndex
                )
            } ?: StudyExercise.Flashcard

            _uiState.update { state ->
                state.copy(
                    dueQueue = nextQueue,
                    currentExercise = nextExercise,
                    completedCount = nextCompletedCount,
                    currentStreak = updatedStreak,
                    isFlipped = false,
                    swipePreview = nextPreview,
                    ratingPreviews = nextRatingPreviews,
                    canUndo = undoStack.isNotEmpty(),
                    hasSwipedFirstCard = true,
                    showConjugationSheet = false,
                    showAiDialog = false,
                    aiQuestion = "",
                    aiAnswer = null,
                    aiError = null,
                    isAskingAi = false
                )
            }
        }
    }

    fun undoLastSwipe() {
        val currentState = _uiState.value
        if (currentState.isPracticeOnly) return
        val snapshot = undoStack.removeLastOrNull() ?: return
        viewModelScope.launch {
            val now = clockMillisProvider()
            val desiredRetention = currentDesiredRetention()
            repository.restoreSrsProgress(
                progress = snapshot.previousProgress,
                reviewLogIdToDelete = snapshot.insertedReviewLogId
            )
            val restoredStreakState = snapshot.previousStreakSnapshot?.let { streakSnap ->
                streakPreferences?.restoreSnapshot(streakSnap, now)
            }
            snapshot.previousQuotaSnapshot?.let { quotaSnap ->
                reminderPreferences?.restoreDailyQuotaSnapshot(quotaSnap, now)
            }
            requeuedWordIds = snapshot.previousRequeuedWordIds
            sessionForgottenWordIds = snapshot.previousSessionForgottenWordIds
            exerciseRotationIndex = snapshot.previousExerciseRotationIndex

            val restoredWord = snapshot.previousQueue.firstOrNull()?.wordWithDetails
            val restoredPreview = restoredWord?.let {
                SrsScheduler.previewSwipeIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().swipePreview
            val restoredRatingPreviews = restoredWord?.let {
                SrsScheduler.previewIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().ratingPreviews
            val restoredExercise = restoredWord?.let {
                ExerciseEngine.generateExercise(
                    target = it,
                    allWords = allWordsCache,
                    mode = currentState.studyMode,
                    isPracticeOnly = false,
                    sessionIndex = exerciseRotationIndex
                )
            } ?: StudyExercise.Flashcard

            _uiState.update { state ->
                state.copy(
                    dueQueue = snapshot.previousQueue,
                    currentExercise = restoredExercise,
                    completedCount = snapshot.previousCompletedCount,
                    currentStreak = restoredStreakState?.currentStreak ?: snapshot.previousStreakCount,
                    isFlipped = false,
                    swipePreview = restoredPreview,
                    ratingPreviews = restoredRatingPreviews,
                    canUndo = undoStack.isNotEmpty(),
                    hasSwipedFirstCard = snapshot.previousHasSwipedFirstCard,
                    showConjugationSheet = false,
                    showAiDialog = false,
                    aiQuestion = "",
                    aiAnswer = null,
                    aiError = null,
                    isAskingAi = false
                )
            }
        }
    }

    private fun currentDesiredRetention(): Double {
        return reminderPreferences?.getDesiredRetention()
            ?: SrsScheduler.DEFAULT_DESIRED_RETENTION
    }

    fun openConjugationSheet() {
        _uiState.update { it.copy(showConjugationSheet = true) }
    }

    fun closeConjugationSheet() {
        _uiState.update { it.copy(showConjugationSheet = false) }
    }

    fun openAiDialog() {
        if (!repository.hasAiApiKey()) {
            _uiState.update { it.copy(showMissingApiKeyDialog = true) }
            return
        }
        _uiState.update {
            it.copy(
                showAiDialog = true,
                aiError = null
            )
        }
    }

    fun closeAiDialog() {
        _uiState.update {
            it.copy(
                showAiDialog = false,
                isAskingAi = false
            )
        }
    }

    fun dismissMissingApiKeyDialog() {
        _uiState.update { it.copy(showMissingApiKeyDialog = false) }
    }

    fun onAiQuestionChange(question: String) {
        _uiState.update { it.copy(aiQuestion = question, aiError = null) }
    }

    fun submitAiQuestion(presetQuestion: String? = null) {
        val state = _uiState.value
        val current = state.currentWord ?: return
        val questionToAsk = (presetQuestion ?: state.aiQuestion).trim()
        if (questionToAsk.isEmpty() || state.isAskingAi) return

        if (!repository.hasAiApiKey()) {
            _uiState.update {
                it.copy(
                    showAiDialog = false,
                    showMissingApiKeyDialog = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiQuestion = questionToAsk,
                    isAskingAi = true,
                    aiError = null
                )
            }

            val result = repository.askAiAboutWord(
                word = current.word.italianWord,
                contextMeaning = current.word.meaningVi,
                question = questionToAsk
            )

            result.onSuccess { answer ->
                _uiState.update {
                    it.copy(
                        isAskingAi = false,
                        aiAnswer = answer,
                        aiError = null
                    )
                }
            }.onFailure { error ->
                val message = error.message.orEmpty()
                if (message.contains("AI_API_KEY", ignoreCase = true) ||
                    message.contains("GEMINI_API_KEY", ignoreCase = true)
                ) {
                    _uiState.update {
                        it.copy(
                            isAskingAi = false,
                            showAiDialog = false,
                            showMissingApiKeyDialog = true
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isAskingAi = false,
                            aiError = message.ifBlank { "Không thể kết nối AI." }
                        )
                    }
                }
            }
        }
    }
}
