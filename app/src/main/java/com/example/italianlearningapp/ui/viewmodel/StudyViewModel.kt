package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.local.StudyStreakSnapshot
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.MasteryEvaluator
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.SwipeIntervalPreview
import com.example.italianlearningapp.domain.practice.AnswerGrader
import com.example.italianlearningapp.domain.practice.AtomicSenseSelection
import com.example.italianlearningapp.domain.practice.AtomicSenseSelector
import com.example.italianlearningapp.domain.practice.ExerciseEngine
import com.example.italianlearningapp.domain.practice.GradeResult
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.domain.practice.TypingDiffHelper
import com.example.italianlearningapp.domain.practice.TypingDiffResult
import com.example.italianlearningapp.notification.DailyQuotaSnapshot
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

enum class StudyLaunchMode {
    COMBINED,
    REVIEWS_ONLY,
    NEW_ONLY
}

data class StudyCardItem(
    val wordWithDetails: WordWithDetails,
    val isRequeuedInSession: Boolean = false
)

data class StudyUiState(
    val isLoading: Boolean = true,
    val isPracticeOnly: Boolean = false,
    val isPrimerMode: Boolean = false,
    val isRescueOnly: Boolean = false,
    val launchMode: StudyLaunchMode = StudyLaunchMode.COMBINED,
    val studyMode: StudyMode = StudyMode.MIXED,
    val currentExercise: StudyExercise = StudyExercise.Flashcard,
    val currentSenseSelection: AtomicSenseSelection? = null,
    val atomicSensePrompts: Boolean = true,
    val showEnglishGloss: Boolean = true,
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
    val requireCorrectionOnTypingError: Boolean = true,
    val lastTypingGradeResult: GradeResult? = null,
    val lastWrongTypingInput: String = "",
    val lastTypingDiff: TypingDiffResult? = null,
    val awaitingCorrection: Boolean = false,
    val correctionCompleted: Boolean = false,
    val correctionAttemptError: String? = null,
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
    val previousWordFacets: List<WordFacetEntity> = emptyList(),
    val insertedFacetKeys: Set<Pair<Long, String>> = emptySet(),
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
    private val facetsByWordId = mutableMapOf<Long, Map<String, WordFacetEntity>>()
    private var exerciseRotationIndex: Int = 0
    private var onPrimerCompletedCallback: (() -> Unit)? = null
    private var primerCompletedNotified: Boolean = false

    private data class TypingExerciseSpec(
        val expectedAnswer: String,
        val displayExpected: String,
        val allowWithoutArticle: Boolean,
        val isConjugation: Boolean
    )

    private fun typingSpecFor(exercise: StudyExercise): TypingExerciseSpec? = when (exercise) {
        is StudyExercise.ClozeTyping -> TypingExerciseSpec(
            expectedAnswer = exercise.expectedAnswer,
            displayExpected = exercise.expectedAnswer,
            allowWithoutArticle = true,
            isConjugation = false
        )
        is StudyExercise.DirectTyping -> TypingExerciseSpec(
            expectedAnswer = exercise.expectedAnswer,
            displayExpected = exercise.expectedAnswer,
            allowWithoutArticle = true,
            isConjugation = false
        )
        is StudyExercise.ConjugationTyping -> TypingExerciseSpec(
            expectedAnswer = exercise.expectedAnswer,
            displayExpected = exercise.spokenAnswer,
            allowWithoutArticle = false,
            isConjugation = true
        )
        is StudyExercise.GenderReflex -> TypingExerciseSpec(
            expectedAnswer = exercise.expectedAnswer,
            displayExpected = exercise.expectedAnswer,
            allowWithoutArticle = true,
            isConjugation = false
        )
        is StudyExercise.PrepositionFill -> if (exercise.isTypingInput) {
            TypingExerciseSpec(
                expectedAnswer = exercise.expectedPreposition,
                displayExpected = exercise.expectedPreposition,
                allowWithoutArticle = false,
                isConjugation = false
            )
        } else {
            null
        }
        else -> null
    }

    fun startSession(
        isPracticeOnly: Boolean = false,
        rescueOnly: Boolean = false,
        primerWordIds: List<Long> = emptyList(),
        onPrimerCompleted: (() -> Unit)? = null,
        launchMode: StudyLaunchMode = StudyLaunchMode.COMBINED
    ) {
        viewModelScope.launch {
            val now = clockMillisProvider()
            // Flush any pending rescue alignment from a prior unfinished non-practice session
            if (!_uiState.value.isPracticeOnly && sessionForgottenWordIds.isNotEmpty()) {
                val pending = sessionForgottenWordIds
                sessionForgottenWordIds = emptySet()
                repository.alignRescueBatch(
                    wordIds = pending,
                    targetNextReviewAt = now + currentRescueDelayMillis()
                )
            }

            val isPrimerMode = primerWordIds.isNotEmpty()
            val effectiveIsPracticeOnly = isPracticeOnly || isPrimerMode
            val requestedRescueOnly = !effectiveIsPracticeOnly && rescueOnly
            onPrimerCompletedCallback = if (isPrimerMode) onPrimerCompleted else null
            primerCompletedNotified = false

            _uiState.update {
                it.copy(
                    isLoading = true,
                    isPracticeOnly = effectiveIsPracticeOnly,
                    isPrimerMode = isPrimerMode,
                    isRescueOnly = requestedRescueOnly,
                    launchMode = launchMode
                )
            }
            if (!effectiveIsPracticeOnly) {
                streakPreferences?.refresh(now)
                reminderPreferences?.refreshDailyQuota(now)
            }

            allWordsCache = repository.getAllWordsOnce()
            val savedMode = studyModeProvider()
            val effectiveMode = when {
                isPrimerMode -> StudyMode.MIXED
                effectiveIsPracticeOnly && savedMode == StudyMode.FLASHCARD_ONLY -> StudyMode.MIXED
                else -> savedMode
            }

            val desiredRetention = currentDesiredRetention()
            val requireCorrection = reminderPreferences?.isRequireCorrectionOnTypingError() ?: true
            val atomicEnabled = reminderPreferences?.isAtomicSensePromptsEnabled() ?: true
            val showEnglishGloss = reminderPreferences?.isShowEnglishGlossEnabled() ?: true
            var effectiveRescueOnly = requestedRescueOnly
            val sessionWords = when {
                isPrimerMode -> {
                    val wordsById = allWordsCache.associateBy { it.word.id }
                    primerWordIds.distinct().mapNotNull { id -> wordsById[id] }
                }
                effectiveIsPracticeOnly -> ExerciseEngine.selectQuickPracticeWords(allWordsCache, limit = 5)
                requestedRescueOnly -> {
                    DailyReviewQueueSelector.selectReviewLanes(
                        allWords = allWordsCache,
                        remainingQuota = Int.MAX_VALUE,
                        nowMillis = now,
                        remainingNewWordQuota = 0
                    ).rescueWords
                }
                else -> {
                    val remainingReviewQuota = reminderPreferences?.remainingDailyQuota(now) ?: Int.MAX_VALUE
                    val remainingNewQuota = reminderPreferences?.remainingNewWordQuota(now) ?: Int.MAX_VALUE
                    val sessionOrder = reminderPreferences?.getStudySessionOrder()
                        ?: ReminderSettings.DEFAULT_STUDY_SESSION_ORDER
                    val lanes = DailyReviewQueueSelector.selectReviewLanes(
                        allWords = allWordsCache,
                        remainingQuota = remainingReviewQuota,
                        nowMillis = now,
                        remainingNewWordQuota = remainingNewQuota
                    )
                    when (launchMode) {
                        StudyLaunchMode.REVIEWS_ONLY -> {
                            if (lanes.dueReviewWords.isNotEmpty()) {
                                lanes.dueReviewWords
                            } else if (lanes.dueRescueWords.isNotEmpty()) {
                                effectiveRescueOnly = true
                                lanes.dueRescueWords
                            } else {
                                emptyList()
                            }
                        }
                        StudyLaunchMode.NEW_ONLY -> lanes.availableNewWords
                        StudyLaunchMode.COMBINED -> {
                            val combined = DailyReviewQueueSelector.combineSessionQueue(
                                dueReviewWords = lanes.dueReviewWords,
                                availableNewWords = lanes.availableNewWords,
                                sessionOrder = sessionOrder
                            )
                            if (combined.isNotEmpty()) {
                                combined
                            } else if (lanes.dueRescueWords.isNotEmpty()) {
                                effectiveRescueOnly = true
                                lanes.dueRescueWords
                            } else {
                                emptyList()
                            }
                        }
                    }
                }
            }

            // Single batched query eliminates the N+1 facet lookup loop on session startup.
            facetsByWordId.clear()
            if (sessionWords.isNotEmpty()) {
                val sessionWordIds = sessionWords.mapTo(HashSet(sessionWords.size)) { it.word.id }
                val grouped = repository.getAllFacetsOnce()
                    .filter { it.wordId in sessionWordIds }
                    .groupBy { it.wordId }
                for ((wordId, list) in grouped) {
                    facetsByWordId[wordId] = list.associateBy { it.facetKey }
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
            val (firstExercise, firstSenseSelection) = buildExerciseAndSense(
                target = firstWord,
                mode = effectiveMode,
                isPracticeOnly = effectiveIsPracticeOnly,
                isPrimerMode = isPrimerMode,
                atomicEnabled = atomicEnabled
            )

            _uiState.value = StudyUiState(
                isLoading = false,
                isPracticeOnly = effectiveIsPracticeOnly,
                isPrimerMode = isPrimerMode,
                isRescueOnly = effectiveRescueOnly,
                launchMode = launchMode,
                studyMode = effectiveMode,
                currentExercise = firstExercise,
                currentSenseSelection = firstSenseSelection,
                atomicSensePrompts = atomicEnabled,
                showEnglishGloss = showEnglishGloss,
                dueQueue = queueItems,
                initialTotalCount = queueItems.size,
                completedCount = 0,
                practiceCorrectCount = 0,
                currentStreak = streakPreferences?.streakState?.value?.currentStreak ?: 0,
                isFlipped = false,
                swipePreview = firstPreview,
                ratingPreviews = firstRatingPreviews,
                canUndo = false,
                hasSwipedFirstCard = false,
                requireCorrectionOnTypingError = requireCorrection
            )
        }
    }

    private fun buildExerciseAndSense(
        target: WordWithDetails?,
        mode: StudyMode,
        isPracticeOnly: Boolean,
        isPrimerMode: Boolean,
        atomicEnabled: Boolean
    ): Pair<StudyExercise, AtomicSenseSelection?> {
        if (target == null) return StudyExercise.Flashcard to null
        val exercise = if (isPrimerMode && mode == StudyMode.MIXED) {
            ExerciseEngine.generatePrimerExercise(
                target = target,
                allWords = allWordsCache,
                sessionIndex = exerciseRotationIndex,
                atomicSensePrompts = atomicEnabled
            )
        } else {
            ExerciseEngine.generateExercise(
                target = target,
                allWords = allWordsCache,
                mode = mode,
                isPracticeOnly = isPracticeOnly,
                sessionIndex = exerciseRotationIndex,
                atomicSensePrompts = atomicEnabled,
                facetStates = if (isPracticeOnly) emptyMap() else facetsByWordId[target.word.id].orEmpty()
            )
        }
        val senseSelection = exercise.atomicSenseSelection ?: AtomicSenseSelector.selectSense(
            word = target.word,
            reviewSeed = AtomicSenseSelector.computeReviewSeed(target, cardIndex = exerciseRotationIndex),
            preferWithExample = true,
            atomicEnabled = atomicEnabled
        )
        return exercise to senseSelection
    }

    /**
     * Grades the current typing exercise and, when the attempt is incorrect and active error
     * correction is enabled, enters `awaitingCorrection = true` with a character-level diff so the
     * learner re-types the correct Italian spelling before unlocking the FSRS rating buttons.
     */
    fun submitTypingAnswer(userInput: String): GradeResult? {
        val currentState = _uiState.value
        if (currentState.lastTypingGradeResult != null || userInput.isBlank()) return null
        val spec = typingSpecFor(currentState.currentExercise) ?: return null

        val result = if (spec.isConjugation) {
            AnswerGrader.gradeConjugation(
                userInput = userInput,
                expected = spec.expectedAnswer
            )
        } else {
            AnswerGrader.grade(
                userInput = userInput,
                expected = spec.expectedAnswer,
                allowWithoutArticle = spec.allowWithoutArticle
            )
        }

        val requireCorrection = reminderPreferences?.isRequireCorrectionOnTypingError()
            ?: currentState.requireCorrectionOnTypingError

        if (!result.isPass) {
            val diff = TypingDiffHelper.computeDiff(
                userInput = userInput,
                expected = spec.expectedAnswer,
                isConjugation = spec.isConjugation
            )
            _uiState.update { state ->
                state.copy(
                    requireCorrectionOnTypingError = requireCorrection,
                    lastTypingGradeResult = result,
                    lastWrongTypingInput = userInput.trim(),
                    lastTypingDiff = diff,
                    awaitingCorrection = requireCorrection,
                    correctionCompleted = false,
                    correctionAttemptError = null
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    requireCorrectionOnTypingError = requireCorrection,
                    lastTypingGradeResult = result,
                    lastWrongTypingInput = "",
                    lastTypingDiff = null,
                    awaitingCorrection = false,
                    correctionCompleted = false,
                    correctionAttemptError = null
                )
            }
        }

        return result
    }

    /**
     * Evaluates the learner's active error correction re-typing attempt. Unlocks the rating buttons
     * on exact match, valid gendered compound conjugation, or accent-only tolerance.
     */
    fun submitCorrection(correctionInput: String): GradeResult? {
        val currentState = _uiState.value
        if (!currentState.awaitingCorrection) return null
        val spec = typingSpecFor(currentState.currentExercise) ?: return null

        if (correctionInput.isBlank()) {
            _uiState.update {
                it.copy(correctionAttemptError = "Hãy gõ lại đáp án đúng để chốt trí nhớ.")
            }
            return null
        }

        val result = if (spec.isConjugation) {
            AnswerGrader.gradeConjugation(
                userInput = correctionInput,
                expected = spec.expectedAnswer
            )
        } else {
            AnswerGrader.grade(
                userInput = correctionInput,
                expected = spec.expectedAnswer,
                allowWithoutArticle = spec.allowWithoutArticle
            )
        }

        if (result.isPass) {
            val accentReminder = (result as? GradeResult.AccentWarning)?.let {
                "Chú ý dấu trọng âm: ${it.correctForm}"
            }
            _uiState.update { state ->
                state.copy(
                    awaitingCorrection = false,
                    correctionCompleted = true,
                    correctionAttemptError = accentReminder
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    awaitingCorrection = true,
                    correctionCompleted = false,
                    correctionAttemptError = "Chưa khớp — gõ lại: ${spec.displayExpected}"
                )
            }
        }

        return result
    }

    /**
     * Escape hatch allowing the learner to bypass forced re-typing on the current card and unlock
     * the FSRS rating buttons immediately.
     */
    fun skipCorrection() {
        _uiState.update { state ->
            if (!state.awaitingCorrection) {
                state
            } else {
                state.copy(
                    awaitingCorrection = false,
                    correctionCompleted = false,
                    correctionAttemptError = null
                )
            }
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
        val alignTargetMillis = clockMillisProvider() + currentRescueDelayMillis()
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
            val atomicEnabled = reminderPreferences?.isAtomicSensePromptsEnabled()
                ?: state.atomicSensePrompts
            val (nextExercise, nextSenseSelection) = buildExerciseAndSense(
                target = state.currentWord,
                mode = mode,
                isPracticeOnly = state.isPracticeOnly,
                isPrimerMode = state.isPrimerMode,
                atomicEnabled = atomicEnabled
            )
            state.copy(
                studyMode = mode,
                currentExercise = nextExercise,
                currentSenseSelection = nextSenseSelection,
                atomicSensePrompts = atomicEnabled,
                isFlipped = false,
                lastTypingGradeResult = null,
                lastWrongTypingInput = "",
                lastTypingDiff = null,
                awaitingCorrection = false,
                correctionCompleted = false,
                correctionAttemptError = null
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
        if (currentState.awaitingCorrection) return
        val currentItem = currentState.currentCard ?: return

        viewModelScope.launch {
            val now = clockMillisProvider()
            val wordDetails = currentItem.wordWithDetails
            val atomicEnabled = reminderPreferences?.isAtomicSensePromptsEnabled()
                ?: currentState.atomicSensePrompts

            if (currentState.isPracticeOnly) {
                // Practice-Only / New-Word Primer mode: NEVER modifies Room SRS progress,
                // nextReviewAt, dailyReviewedWordIds, review_logs, or streak.
                exerciseRotationIndex += 1
                val nextQueue = currentState.dueQueue.drop(1)
                val (nextExercise, nextSenseSelection) = buildExerciseAndSense(
                    target = nextQueue.firstOrNull()?.wordWithDetails,
                    mode = currentState.studyMode,
                    isPracticeOnly = true,
                    isPrimerMode = currentState.isPrimerMode,
                    atomicEnabled = atomicEnabled
                )

                _uiState.update { state ->
                    state.copy(
                        dueQueue = nextQueue,
                        currentExercise = nextExercise,
                        currentSenseSelection = nextSenseSelection,
                        atomicSensePrompts = atomicEnabled,
                        completedCount = state.completedCount + 1,
                        practiceCorrectCount = if (rating != ReviewRating.AGAIN) {
                            state.practiceCorrectCount + 1
                        } else {
                            state.practiceCorrectCount
                        },
                        isFlipped = false,
                        canUndo = false,
                        hasSwipedFirstCard = true,
                        lastTypingGradeResult = null,
                        lastWrongTypingInput = "",
                        lastTypingDiff = null,
                        awaitingCorrection = false,
                        correctionCompleted = false,
                        correctionAttemptError = null,
                        showConjugationSheet = false,
                        showAiDialog = false,
                        aiQuestion = "",
                        aiAnswer = null,
                        aiError = null,
                        isAskingAi = false
                    )
                }

                if (currentState.isPrimerMode && nextQueue.isEmpty() && !primerCompletedNotified) {
                    primerCompletedNotified = true
                    onPrimerCompletedCallback?.invoke()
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

            // Update Multi-Faceted Word Mastery ("Nhớ hẳn") on graded normal SRS reviews ONLY
            val wordId = wordDetails.word.id
            val existingWordFacetsList = repository.getFacetsForWord(wordId)
            val existingWordFacetsMap = existingWordFacetsList.associateBy { it.facetKey }
            val targetedFacetKeys = MasteryEvaluator.mapExerciseToFacetKeys(
                exercise = currentState.currentExercise,
                word = wordDetails.word,
                conjugation = wordDetails.verbConjugation
            )
            val updatedFacets = MasteryEvaluator.applyReviewToFacets(
                wordId = wordId,
                facetKeys = targetedFacetKeys,
                existingFacets = existingWordFacetsMap,
                rating = rating,
                nowMillis = now
            )
            val insertedFacetKeys = updatedFacets
                .filter { it.facetKey !in existingWordFacetsMap }
                .map { it.wordId to it.facetKey }
                .toSet()
            if (updatedFacets.isNotEmpty()) {
                repository.upsertFacets(updatedFacets)
                val mergedMap = existingWordFacetsMap.toMutableMap()
                updatedFacets.forEach { mergedMap[it.facetKey] = it }
                facetsByWordId[wordId] = mergedMap
            }

            undoStack.addLast(
                StudyUndoSnapshot(
                    previousProgress = wordDetails.srsProgress,
                    insertedReviewLogId = recorded.reviewLogId,
                    previousWordFacets = existingWordFacetsList,
                    insertedFacetKeys = insertedFacetKeys,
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

            // Rescue Cohort reviews are strictly exempt from all daily quota slots.
            // Unseen NEW words consume the daily new-word limit; due REVIEW words consume only
            // the optional advanced review cap (unlimited by default).
            val isRescueReview = currentState.isRescueOnly ||
                DailyReviewQueueSelector.isRescueWord(wordDetails.srsProgress)
            val isNewWordReview = DailyReviewQueueSelector.isNewWord(wordDetails.srsProgress)
            if (!isRescueReview) {
                if (isNewWordReview) {
                    reminderPreferences?.recordNewWordIntroducedToday(
                        wordId = wordDetails.word.id,
                        nowMillis = now
                    )
                } else {
                    reminderPreferences?.recordReviewedWordToday(
                        wordId = wordDetails.word.id,
                        nowMillis = now
                    )
                }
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

            // When the session finishes naturally, unify all remaining forgotten words into one Rescue Batch
            if (nextQueue.isEmpty() && sessionForgottenWordIds.isNotEmpty()) {
                val pendingRescueIds = sessionForgottenWordIds
                sessionForgottenWordIds = emptySet()
                repository.alignRescueBatch(
                    wordIds = pendingRescueIds,
                    targetNextReviewAt = now + currentRescueDelayMillis()
                )
            }

            val nextWord = nextQueue.firstOrNull()?.wordWithDetails
            val nextPreview = nextWord?.let {
                SrsScheduler.previewSwipeIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().swipePreview
            val nextRatingPreviews = nextWord?.let {
                SrsScheduler.previewIntervals(it.srsProgress, now, desiredRetention)
            } ?: StudyUiState().ratingPreviews
            val (nextExercise, nextSenseSelection) = buildExerciseAndSense(
                target = nextWord,
                mode = currentState.studyMode,
                isPracticeOnly = false,
                isPrimerMode = false,
                atomicEnabled = atomicEnabled
            )

            _uiState.update { state ->
                state.copy(
                    dueQueue = nextQueue,
                    currentExercise = nextExercise,
                    currentSenseSelection = nextSenseSelection,
                    atomicSensePrompts = atomicEnabled,
                    completedCount = nextCompletedCount,
                    currentStreak = updatedStreak,
                    isFlipped = false,
                    swipePreview = nextPreview,
                    ratingPreviews = nextRatingPreviews,
                    canUndo = undoStack.isNotEmpty(),
                    hasSwipedFirstCard = true,
                    lastTypingGradeResult = null,
                    lastWrongTypingInput = "",
                    lastTypingDiff = null,
                    awaitingCorrection = false,
                    correctionCompleted = false,
                    correctionAttemptError = null,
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
            val undoneWordId = snapshot.previousProgress.wordId
            repository.restoreFacets(
                previousFacets = snapshot.previousWordFacets,
                insertedFacetKeys = snapshot.insertedFacetKeys
            )
            if (snapshot.previousWordFacets.isEmpty()) {
                facetsByWordId.remove(undoneWordId)
            } else {
                facetsByWordId[undoneWordId] = snapshot.previousWordFacets.associateBy { it.facetKey }
            }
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
            val atomicEnabled = reminderPreferences?.isAtomicSensePromptsEnabled()
                ?: currentState.atomicSensePrompts
            val (restoredExercise, restoredSenseSelection) = buildExerciseAndSense(
                target = restoredWord,
                mode = currentState.studyMode,
                isPracticeOnly = false,
                isPrimerMode = false,
                atomicEnabled = atomicEnabled
            )

            _uiState.update { state ->
                state.copy(
                    dueQueue = snapshot.previousQueue,
                    currentExercise = restoredExercise,
                    currentSenseSelection = restoredSenseSelection,
                    atomicSensePrompts = atomicEnabled,
                    completedCount = snapshot.previousCompletedCount,
                    currentStreak = restoredStreakState?.currentStreak ?: snapshot.previousStreakCount,
                    isFlipped = false,
                    swipePreview = restoredPreview,
                    ratingPreviews = restoredRatingPreviews,
                    canUndo = undoStack.isNotEmpty(),
                    hasSwipedFirstCard = snapshot.previousHasSwipedFirstCard,
                    lastTypingGradeResult = null,
                    lastWrongTypingInput = "",
                    lastTypingDiff = null,
                    awaitingCorrection = false,
                    correctionCompleted = false,
                    correctionAttemptError = null,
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

    private fun currentRescueDelayMillis(): Long {
        return reminderPreferences?.getRescueDelayMillis()
            ?: (ReminderSettings.DEFAULT_RESCUE_DELAY_MINUTES * 60L * 1000L)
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
