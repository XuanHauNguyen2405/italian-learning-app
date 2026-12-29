package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiRateLimitStatus
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GenderForms
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.data.repository.AddAiWordResult
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.MasteryEvaluator
import com.example.italianlearningapp.domain.MemoryLevel
import com.example.italianlearningapp.domain.RetentionAnalytics
import com.example.italianlearningapp.domain.RetentionAnalyticsSummary
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.hasPrepositionGuide
import com.example.italianlearningapp.domain.isEligibleForConjugation
import com.example.italianlearningapp.domain.isFullyEnriched
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.domain.senseCount
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.notification.StudySessionOrder
import com.example.italianlearningapp.ui.dashboard.formatLiveCountdownDuration
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

enum class NotebookFilter(val label: String) {
    ALL("Tất cả"),
    DUE("Cần ôn"),
    INCOMPLETE("Chưa đủ nghĩa"),
    COMPLETE("Đủ nghĩa"),
    LEVEL_1("Cấp 1"),
    LEVEL_2("Cấp 2"),
    LEVEL_3("Cấp 3"),
    LEVEL_4("Cấp 4"),
    LEVEL_5("Cấp 5"),
    VERBS("Động từ (Verbo)");

    fun toMemoryLevelOrNull(): MemoryLevel? = when (this) {
        LEVEL_1 -> MemoryLevel.LEVEL_1
        LEVEL_2 -> MemoryLevel.LEVEL_2
        LEVEL_3 -> MemoryLevel.LEVEL_3
        LEVEL_4 -> MemoryLevel.LEVEL_4
        LEVEL_5 -> MemoryLevel.LEVEL_5
        else -> null
    }

    companion object {
        fun fromMemoryLevel(level: MemoryLevel): NotebookFilter = when (level) {
            MemoryLevel.LEVEL_1 -> LEVEL_1
            MemoryLevel.LEVEL_2 -> LEVEL_2
            MemoryLevel.LEVEL_3 -> LEVEL_3
            MemoryLevel.LEVEL_4 -> LEVEL_4
            MemoryLevel.LEVEL_5 -> LEVEL_5
        }
    }
}

data class RelatedSuggestionUiItem(
    val suggestion: RelatedWordSuggestion,
    val alreadyExists: Boolean,
    val autoQueued: Boolean = false
)

data class RelatedSuggestionsPrompt(
    val sourceWord: String,
    val items: List<RelatedSuggestionUiItem>
)

data class RelatedQueueProgress(
    val currentWord: String,
    val processedCount: Int,
    val totalCount: Int,
    val cooldownRemainingSeconds: Int? = null
)

data class BatchEnrichmentState(
    val isRunning: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentWord: String = "",
    val currentWordId: Long? = null,
    val succeededCount: Int = 0,
    val failedCount: Int = 0,
    val rateLimitWaitSeconds: Int = 0
)

data class DueScheduleSnapshot(
    val dueWords: List<WordWithDetails>,
    val dueCount: Int,
    val nextReviewAt: Long?,
    val nextBatchCount: Int
)

data class CountdownTickerUiState(
    val targetReviewAt: Long? = null,
    val remainingMillis: Long = 0L,
    val formattedCountdown: String = "",
    val nextBatchCount: Int = 0,
    val isDailyGoalCountdown: Boolean = false
)

data class RescueCountdownUiState(
    val targetDueAt: Long? = null,
    val remainingMillis: Long = 0L,
    val formattedCountdown: String = "",
    val rescueCount: Int = 0
)

/**
 * Precomputed flat UI model for Notebook list cards so scrolling never runs JSON decoding,
 * mastery evaluation, or `System.currentTimeMillis()` inside Compose row composition.
 */
data class NotebookWordUiModel(
    val wordId: Long,
    val wordWithDetails: WordWithDetails,
    val displayWord: String,
    val meaningVi: String,
    val englishMeaning: String,
    val partOfSpeech: String,
    val cefrLevel: String,
    val memoryLevel: MemoryLevel,
    val progressLabel: String,
    val isFullyMastered: Boolean,
    val isCappedAtLevel4: Boolean,
    val isDue: Boolean,
    val dueLabel: String,
    val isEnriched: Boolean,
    val senseCount: Int,
    val hasPrepositionGuide: Boolean,
    val isConjugationEligible: Boolean,
    val genderForms: GenderForms?
)

data class HomeUiState(
    val searchQuery: String = "",
    val selectedFilter: NotebookFilter = NotebookFilter.ALL,
    val quickAddInput: String = "",
    val isGeneratingWord: Boolean = false,
    val showMissingApiKeyDialog: Boolean = false,
    val words: List<WordWithDetails> = emptyList(),
    val notebookItems: List<NotebookWordUiModel> = emptyList(),
    val dueWords: List<WordWithDetails> = emptyList(),
    val rescueWords: List<WordWithDetails> = emptyList(),
    val dueRescueCount: Int = 0,
    val upcomingRescueCount: Int = 0,
    val earliestRescueDueAt: Long? = null,
    val wordsByNormalizedKey: Map<String, WordWithDetails> = emptyMap(),
    val totalCount: Int = 0,
    val dueCount: Int = 0,
    val dueReviewCount: Int = 0,
    val totalDueReviewCount: Int = 0,
    val totalDueCount: Int = 0,
    val deferredBacklogCount: Int = 0,
    val availableNewCount: Int = 0,
    val totalAvailableNewCount: Int = 0,
    val dailyReviewLimit: Int = ReminderSettings.DEFAULT_DAILY_REVIEW_LIMIT,
    val effectiveDailyLimit: Int = ReminderSettings.DEFAULT_DAILY_REVIEW_LIMIT,
    val reviewedTodayCount: Int = 0,
    val remainingDailyQuota: Int = Int.MAX_VALUE,
    val isDailyGoalReached: Boolean = false,
    val dailyNewWordLimit: Int = ReminderSettings.DEFAULT_DAILY_NEW_WORD_LIMIT,
    val effectiveNewWordLimit: Int = ReminderSettings.DEFAULT_DAILY_NEW_WORD_LIMIT,
    val introducedNewTodayCount: Int = 0,
    val remainingNewWordQuota: Int = ReminderSettings.DEFAULT_DAILY_NEW_WORD_LIMIT,
    val isNewWordGoalReached: Boolean = false,
    val isNewWordLimitPaused: Boolean = false,
    val isNewWordLimitUnlimited: Boolean = false,
    val studySessionOrder: StudySessionOrder = ReminderSettings.DEFAULT_STUDY_SESSION_ORDER,
    val nextDailyResetAt: Long? = null,
    val masteredCount: Int = 0,
    val incompleteCount: Int = 0,
    val completeCount: Int = 0,
    val levelCounts: Map<MemoryLevel, Int> = MemoryLevel.entries.associateWith { 0 },
    val earliestUpcomingReviewAt: Long? = null,
    val nextBatchCount: Int = 0,
    val relatedSuggestionsPrompt: RelatedSuggestionsPrompt? = null,
    val relatedQueueProgress: RelatedQueueProgress? = null,
    val queuedRelatedNormalizedKeys: Set<String> = emptySet(),
    val batchEnrichmentState: BatchEnrichmentState = BatchEnrichmentState(),
    val enrichingWordIds: Set<Long> = emptySet(),
    val facetsByWordId: Map<Long, Map<String, WordFacetEntity>> = emptyMap(),
    val englishGlossMissingCount: Int = 0,
    val englishBackfillState: BatchEnrichmentState = BatchEnrichmentState(),
    val showEnglishGloss: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class HomeViewModel(
    private val repository: WordRepository,
    private val reminderPreferences: ReminderPreferences? = null,
    private val autoAddLemmaProvider: () -> Boolean = { true },
    private val onDailyQuotaChanged: () -> Unit = {},
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
    private val timeZone: TimeZone = TimeZone.getDefault(),
    private val tickerIntervalMs: Long = 1_000L,
    computationDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(NotebookFilter.ALL)
    private val _quickAddInput = MutableStateFlow("")
    private val _isGeneratingWord = MutableStateFlow(false)
    private val _showMissingApiKeyDialog = MutableStateFlow(false)
    private val _relatedSuggestionsPrompt = MutableStateFlow<RelatedSuggestionsPrompt?>(null)
    private val _relatedQueueProgress = MutableStateFlow<RelatedQueueProgress?>(null)
    private val _queuedRelatedNormalizedKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _batchEnrichmentState = MutableStateFlow(BatchEnrichmentState())
    private val _englishBackfillState = MutableStateFlow(BatchEnrichmentState())
    private val _enrichingWordIds = MutableStateFlow<Set<Long>>(emptySet())
    private val allFacetsFlow: Flow<Map<Long, Map<String, WordFacetEntity>>> =
        repository.observeAllFacets().map { facets ->
            facets.groupBy { it.wordId }.mapValues { (_, list) ->
                list.associateBy { it.facetKey }
            }
        }

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    // In-memory session tracker for newly added word IDs eligible for Early Retrieval Primer
    private val _recentlyAddedWordIds = MutableStateFlow<List<Long>>(emptyList())
    val recentlyAddedWordIds: StateFlow<List<Long>> = _recentlyAddedWordIds.asStateFlow()

    fun dismissRecentlyAddedPrimer() {
        _recentlyAddedWordIds.value = emptyList()
    }

    fun clearRecentlyAddedPrimer() {
        _recentlyAddedWordIds.value = emptyList()
    }

    private fun recordNewlyAddedWordId(wordId: Long) {
        if (wordId <= 0L) return
        val current = _recentlyAddedWordIds.value
        if (wordId !in current) {
            _recentlyAddedWordIds.value = current + wordId
        }
    }

    // Sequential background importer queue (token-aware pacing, triggerRelatedFlow = false)
    private val pendingRelatedQueue = ArrayDeque<String>()
    private var relatedQueueJob: Job? = null
    private var batchEnrichmentJob: Job? = null
    private var englishBackfillJob: Job? = null
    private var batchTotalCount = 0
    private var batchProcessedCount = 0
    private var batchAddedCount = 0

    private val _manualNowRefresh = MutableStateFlow(0L)

    /** Visible to JVM tests to prove full vocabulary aggregations do not re-run on 1s ticks. */
    @Volatile
    internal var aggregationRunCount: Int = 0
        private set

    fun refreshNow() {
        reminderPreferences?.refreshDailyQuota(clockMillisProvider())
        _manualNowRefresh.value += 1L
    }

    fun addDailyBonusQuota(extra: Int = ReminderPreferences.DEFAULT_BONUS_QUOTA) {
        reminderPreferences?.addDailyBonusQuota(
            extra = extra,
            nowMillis = clockMillisProvider()
        )
        onDailyQuotaChanged()
        _manualNowRefresh.value += 1L
    }

    fun addDailyBonusNewWords(extra: Int = ReminderPreferences.DEFAULT_BONUS_NEW_WORDS) {
        reminderPreferences?.addDailyBonusNewWords(
            extra = extra,
            nowMillis = clockMillisProvider()
        )
        onDailyQuotaChanged()
        _manualNowRefresh.value += 1L
    }

    private val searchedWordsFlow = _searchQuery
        .debounce { query -> if (query.isBlank()) 0L else 150L }
        .distinctUntilChanged()
        .flatMapLatest { query ->
            repository.searchWords(query)
        }

    private val allWordsFlow = repository.getAllWords()

    private val reminderSettingsFlow: Flow<ReminderSettings> =
        reminderPreferences?.settings ?: MutableStateFlow(ReminderSettings())

    /**
     * Zero-tick due-boundary clock for [uiState]: emits immediately on DB change, quota change,
     * or [refreshNow] (`ON_RESUME`), then sleeps cleanly until the exact earliest boundary
     * (`nextReviewAt` or next daily reset rollover) so `dueCount` flips at `00:00` without
     * recomputing vocabulary lists every second.
     */
    private val scheduleEvaluationFlow: Flow<Pair<Long, ReminderSettings>> = combine(
        allWordsFlow,
        reminderSettingsFlow,
        _manualNowRefresh
    ) { allWords, settings, _ -> allWords to settings }
        .flatMapLatest { (allWords, settings) ->
            flow {
                while (true) {
                    val now = clockMillisProvider()
                    val freshSettings = reminderPreferences?.refreshDailyQuota(now) ?: settings
                    emit(now to freshSettings)

                    val nextReviewAt = allWords
                        .asSequence()
                        .map { it.srsProgress.nextReviewAt }
                        .filter { it > now }
                        .minOrNull()
                    val isReviewQuotaExhausted = !freshSettings.isDailyLimitUnlimited &&
                        freshSettings.remainingDailyQuota() == 0
                    val isNewQuotaExhausted = !freshSettings.isNewWordLimitUnlimited &&
                        !freshSettings.isNewWordLimitPaused &&
                        freshSettings.remainingNewWordQuota() == 0
                    val nextRolloverAt = if (isReviewQuotaExhausted || isNewQuotaExhausted) {
                        ReminderPreferences.nextLocalMidnightMillis(now, timeZone)
                    } else {
                        null
                    }
                    val nextBoundary = listOfNotNull(nextReviewAt, nextRolloverAt).minOrNull()
                        ?: break
                    val waitMs = (nextBoundary - now).coerceAtLeast(1L)
                    delay(waitMs)
                }
            }
        }

    private val relatedUiFlow = combine(
        _relatedSuggestionsPrompt,
        _relatedQueueProgress,
        _queuedRelatedNormalizedKeys
    ) { prompt, progress, queuedKeys ->
        Triple(prompt, progress, queuedKeys)
    }

    private val enrichmentUiFlow = combine(
        _batchEnrichmentState,
        _enrichingWordIds,
        allFacetsFlow,
        _englishBackfillState
    ) { batchState, enrichingIds, facetsMap, englishBackfill ->
        Quadruple(batchState, enrichingIds, facetsMap, englishBackfill)
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    val uiState: StateFlow<HomeUiState> = combine(
        _searchQuery,
        _selectedFilter,
        _quickAddInput,
        _isGeneratingWord,
        _showMissingApiKeyDialog,
        searchedWordsFlow,
        allWordsFlow,
        relatedUiFlow,
        enrichmentUiFlow,
        scheduleEvaluationFlow
    ) { values ->
        aggregationRunCount++
        val searchQuery = values[0] as String
        val selectedFilter = values[1] as NotebookFilter
        val quickAddInput = values[2] as String
        val isGenerating = values[3] as Boolean
        val showMissingApiKey = values[4] as Boolean
        @Suppress("UNCHECKED_CAST")
        val searchedWords = values[5] as List<WordWithDetails>
        @Suppress("UNCHECKED_CAST")
        val allWords = values[6] as List<WordWithDetails>
        @Suppress("UNCHECKED_CAST")
        val relatedTriple = values[7] as Triple<RelatedSuggestionsPrompt?, RelatedQueueProgress?, Set<String>>
        @Suppress("UNCHECKED_CAST")
        val enrichmentQuad = values[8] as Quadruple<
            BatchEnrichmentState,
            Set<Long>,
            Map<Long, Map<String, WordFacetEntity>>,
            BatchEnrichmentState
            >
        @Suppress("UNCHECKED_CAST")
        val evaluationPair = values[9] as Pair<Long, ReminderSettings>
        val now = evaluationPair.first
        val reminderSettings = evaluationPair.second
        val facetsByWordId = enrichmentQuad.third

        val levelCounts = MemoryLevel.countByLevel(
            words = allWords,
            facetsByWordId = facetsByWordId
        )
        val filteredWords = applyFilter(
            words = searchedWords,
            filter = selectedFilter,
            now = now,
            facetsByWordId = facetsByWordId
        )
        val remainingReviewQuota = reminderSettings.remainingDailyQuota()
        val remainingNewQuota = reminderSettings.remainingNewWordQuota()
        val reviewLanes = DailyReviewQueueSelector.selectReviewLanes(
            allWords = allWords,
            remainingQuota = remainingReviewQuota,
            nowMillis = now,
            remainingNewWordQuota = remainingNewQuota
        )
        val regularReviewWords = allWords.filter {
            !DailyReviewQueueSelector.isRescueWord(it.srsProgress) &&
                !DailyReviewQueueSelector.isNewWord(it.srsProgress)
        }
        val dueSchedule = computeDueSchedule(allWords = regularReviewWords, nowMillis = now)
        val isDailyGoalReached = !reminderSettings.isDailyLimitUnlimited && remainingReviewQuota == 0
        val isNewWordLimitPaused = reminderSettings.isNewWordLimitPaused
        val isNewWordLimitUnlimited = reminderSettings.isNewWordLimitUnlimited
        val isNewWordGoalReached = !isNewWordLimitUnlimited &&
            !isNewWordLimitPaused &&
            remainingNewQuota == 0
        val nextDailyResetAt = if (isDailyGoalReached || isNewWordGoalReached) {
            ReminderPreferences.nextLocalMidnightMillis(now, timeZone)
        } else {
            null
        }
        val completeCount = allWords.count { it.word.isFullyEnriched() }
        val incompleteCount = allWords.size - completeCount
        val englishGlossMissingCount = allWords.count { it.word.englishMeaning.isBlank() }
        val normalizedMap = LinkedHashMap<String, WordWithDetails>(allWords.size)
        for (item in allWords) {
            val key = WordRepository.normalizeItalianWordKey(item.word.italianWord)
            if (key.isNotEmpty() && !normalizedMap.containsKey(key)) {
                normalizedMap[key] = item
            }
        }
        val notebookItems = filteredWords.map { item ->
            val word = item.word
            val mastery = MasteryEvaluator.evaluate(item, facetsByWordId[word.id].orEmpty())
            val isDue = item.srsProgress.nextReviewAt <= now
            val dueLabel = if (isDue) {
                "Đến hạn"
            } else {
                val remainingDays = max(
                    1,
                    ((item.srsProgress.nextReviewAt - now).toDouble() / SrsScheduler.ONE_DAY_MS).roundToInt()
                )
                "Còn ${remainingDays}n"
            }
            val displayWord = ItalianWordFormatter.formatWithArticle(
                article = word.article,
                word = word.italianWord
            ).ifEmpty { word.italianWord }
            NotebookWordUiModel(
                wordId = word.id,
                wordWithDetails = item,
                displayWord = displayWord,
                meaningVi = word.meaningVi,
                englishMeaning = word.englishMeaning,
                partOfSpeech = word.partOfSpeech,
                cefrLevel = word.cefrLevel,
                memoryLevel = mastery.effectiveMemoryLevel,
                progressLabel = mastery.progressLabel,
                isFullyMastered = mastery.isFullyMastered,
                isCappedAtLevel4 = mastery.isCappedAtLevel4,
                isDue = isDue,
                dueLabel = dueLabel,
                isEnriched = word.isFullyEnriched(),
                senseCount = word.senseCount(),
                hasPrepositionGuide = word.hasPrepositionGuide(),
                isConjugationEligible = item.isEligibleForConjugation(),
                genderForms = resolveGenderForms(word)
            )
        }

        HomeUiState(
            searchQuery = searchQuery,
            selectedFilter = selectedFilter,
            quickAddInput = quickAddInput,
            isGeneratingWord = isGenerating,
            showMissingApiKeyDialog = showMissingApiKey,
            words = filteredWords,
            notebookItems = notebookItems,
            dueWords = reviewLanes.regularDueWords,
            rescueWords = reviewLanes.rescueWords,
            dueRescueCount = reviewLanes.dueRescueWords.size,
            upcomingRescueCount = reviewLanes.upcomingRescueWords.size,
            earliestRescueDueAt = reviewLanes.earliestRescueDueAt,
            wordsByNormalizedKey = normalizedMap,
            totalCount = allWords.size,
            dueCount = reviewLanes.regularDueWords.size,
            dueReviewCount = reviewLanes.dueReviewWords.size,
            totalDueReviewCount = reviewLanes.totalDueReviewCount,
            totalDueCount = reviewLanes.totalRegularDueCount,
            deferredBacklogCount = reviewLanes.deferredBacklogCount,
            availableNewCount = reviewLanes.availableNewWords.size,
            totalAvailableNewCount = reviewLanes.totalAvailableNewCount,
            dailyReviewLimit = reminderSettings.dailyReviewLimit,
            effectiveDailyLimit = reminderSettings.effectiveDailyLimit(),
            reviewedTodayCount = reminderSettings.reviewedCountToday(),
            remainingDailyQuota = remainingReviewQuota,
            isDailyGoalReached = isDailyGoalReached,
            dailyNewWordLimit = reminderSettings.dailyNewWordLimit,
            effectiveNewWordLimit = reminderSettings.effectiveNewWordLimitToday(),
            introducedNewTodayCount = reminderSettings.introducedNewWordCountToday(),
            remainingNewWordQuota = remainingNewQuota,
            isNewWordGoalReached = isNewWordGoalReached,
            isNewWordLimitPaused = isNewWordLimitPaused,
            isNewWordLimitUnlimited = isNewWordLimitUnlimited,
            studySessionOrder = reminderSettings.studySessionOrder,
            nextDailyResetAt = nextDailyResetAt,
            masteredCount = levelCounts[MemoryLevel.LEVEL_5] ?: 0,
            incompleteCount = incompleteCount,
            completeCount = completeCount,
            levelCounts = levelCounts,
            earliestUpcomingReviewAt = dueSchedule.nextReviewAt,
            nextBatchCount = dueSchedule.nextBatchCount,
            relatedSuggestionsPrompt = relatedTriple.first,
            relatedQueueProgress = relatedTriple.second,
            queuedRelatedNormalizedKeys = relatedTriple.third,
            batchEnrichmentState = enrichmentQuad.first,
            enrichingWordIds = enrichmentQuad.second,
            facetsByWordId = facetsByWordId,
            englishGlossMissingCount = englishGlossMissingCount,
            englishBackfillState = enrichmentQuad.fourth,
            showEnglishGloss = reminderSettings.showEnglishGloss
        )
    }
        .flowOn(computationDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HomeUiState()
        )

    /**
     * Lightweight isolated 1-second rescue countdown ticker collected ONLY by the Dashboard
     * Rescue Waiting banner while forgotten words are on their 15-minute cooldown.
     */
    val rescueCountdownState: StateFlow<RescueCountdownUiState> = combine(
        uiState.map { state ->
            if (state.dueRescueCount == 0 &&
                state.upcomingRescueCount > 0 &&
                state.earliestRescueDueAt != null
            ) {
                state.earliestRescueDueAt to state.rescueWords.size
            } else {
                null to 0
            }
        }.distinctUntilChanged(),
        _manualNowRefresh
    ) { pair, _ -> pair }
        .flatMapLatest { (targetDueAt, rescueCount) ->
            if (targetDueAt == null || rescueCount <= 0) {
                flowOf(RescueCountdownUiState())
            } else {
                flow {
                    while (true) {
                        val now = clockMillisProvider()
                        val remaining = (targetDueAt - now).coerceAtLeast(0L)
                        emit(
                            RescueCountdownUiState(
                                targetDueAt = targetDueAt,
                                remainingMillis = remaining,
                                formattedCountdown = formatLiveCountdownDuration(remaining),
                                rescueCount = rescueCount
                            )
                        )
                        if (remaining <= 0L) {
                            break
                        }
                        delay(tickerIntervalMs)
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = RescueCountdownUiState()
        )

    /**
     * Separate Room-driven FSRS True Retention & exercise-accuracy stream completely decoupled
     * from the 1-second countdown tickers and vocabulary list aggregations.
     */
    val retentionSummaryState: StateFlow<RetentionAnalyticsSummary> = combine(
        repository.observeAllReviewLogs(),
        reminderSettingsFlow.map { it.desiredRetention }.distinctUntilChanged()
    ) { logs, desiredRetention ->
        RetentionAnalytics.compute(
            logs = logs,
            desiredRetention = desiredRetention,
            nowMillis = clockMillisProvider(),
            timeZone = timeZone
        )
    }
        .flowOn(computationDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = RetentionAnalyticsSummary(
                desiredRetention = reminderPreferences?.getDesiredRetention()
                    ?: SrsScheduler.DEFAULT_DESIRED_RETENTION
            )
        )

    /**
     * Lightweight isolated 1-second countdown ticker collected ONLY by the Dashboard countdown
     * pill. Never triggers [uiState] vocabulary/stats recomputation or unrelated UI recomposition.
     */
    val countdownState: StateFlow<CountdownTickerUiState> = combine(
        uiState.map { state ->
            when {
                state.isDailyGoalReached && state.totalCount > 0 && state.nextDailyResetAt != null -> {
                    val tomorrowCount = if (state.deferredBacklogCount > 0) {
                        val cap = state.dailyReviewLimit.takeIf { it > 0 } ?: Int.MAX_VALUE
                        minOf(state.deferredBacklogCount, cap)
                    } else {
                        state.nextBatchCount
                    }
                    Triple(state.nextDailyResetAt, tomorrowCount, true)
                }
                state.dueReviewCount == 0 && state.totalCount > 0 && state.earliestUpcomingReviewAt != null -> {
                    Triple(state.earliestUpcomingReviewAt, state.nextBatchCount, false)
                }
                else -> Triple(null, 0, false)
            }
        }.distinctUntilChanged(),
        _manualNowRefresh
    ) { targetTriple, _ -> targetTriple }
        .flatMapLatest { (targetReviewAt, nextBatchCount, isDailyGoalCountdown) ->
            if (targetReviewAt == null) {
                flowOf(CountdownTickerUiState())
            } else {
                flow {
                    while (true) {
                        val now = clockMillisProvider()
                        val remaining = (targetReviewAt - now).coerceAtLeast(0L)
                        emit(
                            CountdownTickerUiState(
                                targetReviewAt = targetReviewAt,
                                remainingMillis = remaining,
                                formattedCountdown = formatLiveCountdownDuration(remaining),
                                nextBatchCount = nextBatchCount,
                                isDailyGoalCountdown = isDailyGoalCountdown
                            )
                        )
                        if (remaining <= 0L) {
                            break
                        }
                        delay(tickerIntervalMs)
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = CountdownTickerUiState()
        )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: NotebookFilter) {
        _selectedFilter.value = filter
    }

    fun filterByMemoryLevel(level: MemoryLevel) {
        _searchQuery.value = ""
        _selectedFilter.value = NotebookFilter.fromMemoryLevel(level)
    }

    fun onQuickAddInputChange(input: String) {
        _quickAddInput.value = input
    }

    fun generateWordWithAi(triggerRelatedFlow: Boolean = true) {
        val rawInput = _quickAddInput.value.trim()
        if (rawInput.isEmpty() || _isGeneratingWord.value) return

        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            return
        }

        viewModelScope.launch {
            _isGeneratingWord.value = true
            val result = repository.addWordWithAi(
                inputWord = rawInput,
                triggerRelatedFlow = triggerRelatedFlow
            )
            _isGeneratingWord.value = false

            result.onSuccess { outcome ->
                when (outcome) {
                    is AddAiWordResult.Created -> {
                        _quickAddInput.value = ""
                        recordNewlyAddedWordId(outcome.savedWord.id)
                        val displayWord = ItalianWordFormatter.formatWithArticle(
                            article = outcome.savedWord.article,
                            word = outcome.savedWord.italianWord
                        ).ifEmpty { outcome.savedWord.italianWord }
                        _snackbarEvents.emit("Đã tạo flashcard cho \"$displayWord\"!")

                        if (outcome.triggerRelatedFlow && outcome.relatedWords.isNotEmpty()) {
                            handlePostCreationRelatedFlow(
                                sourceWord = outcome.savedWord.italianWord,
                                relatedWords = outcome.relatedWords
                            )
                        }
                    }

                    is AddAiWordResult.AlreadyExists -> {
                        _quickAddInput.value = ""
                        val existing = outcome.existingWord.word
                        val displayWord = ItalianWordFormatter.formatWithArticle(
                            article = existing.article,
                            word = existing.italianWord
                        ).ifEmpty { existing.italianWord }
                        _snackbarEvents.emit("Từ \"$displayWord\" đã có trong sổ từ của bạn")
                    }
                }
            }.onFailure { error ->
                handleAiError(error)
            }
        }
    }

    private suspend fun handlePostCreationRelatedFlow(
        sourceWord: String,
        relatedWords: List<RelatedWordSuggestion>
    ) {
        val existingMap = repository.getNormalizedExistingWordsMap()
        val autoLemmaEnabled = autoAddLemmaProvider()

        var autoQueuedLemmaKey: String? = null
        val autoLemmaCandidate = if (autoLemmaEnabled) {
            relatedWords.firstOrNull { suggestion ->
                suggestion.relationType.equals("lemma", ignoreCase = true) &&
                    !existingMap.containsKey(WordRepository.normalizeItalianWordKey(suggestion.word))
            }
        } else {
            null
        }

        if (autoLemmaCandidate != null) {
            autoQueuedLemmaKey = WordRepository.normalizeItalianWordKey(autoLemmaCandidate.word)
            enqueueRelatedWords(listOf(autoLemmaCandidate.word))
        }

        val taggedItems = relatedWords.mapNotNull { suggestion ->
            val key = WordRepository.normalizeItalianWordKey(suggestion.word)
            if (key == autoQueuedLemmaKey) {
                return@mapNotNull null
            }
            RelatedSuggestionUiItem(
                suggestion = suggestion,
                alreadyExists = existingMap.containsKey(key),
                autoQueued = false
            )
        }

        val hasRemainingUnsaved = taggedItems.any { !it.alreadyExists }
        if (hasRemainingUnsaved) {
            _relatedSuggestionsPrompt.value = RelatedSuggestionsPrompt(
                sourceWord = sourceWord,
                items = taggedItems
            )
        }
    }

    fun dismissRelatedSuggestionsPrompt() {
        _relatedSuggestionsPrompt.value = null
    }

    fun confirmRelatedSuggestions(selectedWords: List<String>) {
        _relatedSuggestionsPrompt.value = null
        if (selectedWords.isNotEmpty()) {
            enqueueRelatedWords(selectedWords)
        }
    }

    fun enqueueRelatedWord(suggestion: RelatedWordSuggestion) {
        enqueueRelatedWords(listOf(suggestion.word))
    }

    fun enqueueRelatedWords(words: List<String>) {
        if (words.isEmpty()) return
        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            return
        }

        val existingKeys = uiState.value.wordsByNormalizedKey.keys
        val currentQueued = _queuedRelatedNormalizedKeys.value.toMutableSet()
        var newlyEnqueued = 0

        for (rawWord in words) {
            val cleaned = rawWord.trim()
            val key = WordRepository.normalizeItalianWordKey(cleaned)
            if (key.isEmpty() || existingKeys.contains(key) || currentQueued.contains(key)) {
                continue
            }
            pendingRelatedQueue.addLast(cleaned)
            currentQueued.add(key)
            newlyEnqueued++
        }

        if (newlyEnqueued == 0) return

        batchTotalCount += newlyEnqueued
        _queuedRelatedNormalizedKeys.value = currentQueued

        if (relatedQueueJob?.isActive != true) {
            relatedQueueJob = viewModelScope.launch {
                processRelatedQueueSequentially()
            }
        }
    }

    private suspend fun processRelatedQueueSequentially() {
        try {
            while (pendingRelatedQueue.isNotEmpty()) {
                val nextWord = pendingRelatedQueue.removeFirst()
                val normalizedKey = WordRepository.normalizeItalianWordKey(nextWord)
                batchProcessedCount++
                val totalForDisplay = batchTotalCount.coerceAtLeast(batchProcessedCount)

                val cooldownSeconds = computeCooldownSeconds(
                    status = repository.getLatestAiRateLimitStatus(),
                    nowMillis = System.currentTimeMillis()
                )
                if (cooldownSeconds > 0) {
                    for (remainingSec in cooldownSeconds downTo 1) {
                        _relatedQueueProgress.value = RelatedQueueProgress(
                            currentWord = nextWord,
                            processedCount = batchProcessedCount,
                            totalCount = totalForDisplay,
                            cooldownRemainingSeconds = remainingSec
                        )
                        delay(1_000L)
                    }
                    repository.clearAiRateLimitStatus()
                }

                _relatedQueueProgress.value = RelatedQueueProgress(
                    currentWord = nextWord,
                    processedCount = batchProcessedCount,
                    totalCount = totalForDisplay,
                    cooldownRemainingSeconds = null
                )

                val result = repository.addWordWithAi(
                    inputWord = nextWord,
                    triggerRelatedFlow = false
                )

                result.onSuccess { outcome ->
                    if (outcome is AddAiWordResult.Created) {
                        batchAddedCount++
                        recordNewlyAddedWordId(outcome.savedWord.id)
                    }
                }.onFailure { error ->
                    handleAiError(error)
                }

                _queuedRelatedNormalizedKeys.value =
                    _queuedRelatedNormalizedKeys.value - normalizedKey

                if (pendingRelatedQueue.isNotEmpty()) {
                    val needsImmediateCooldown = computeCooldownSeconds(
                        status = repository.getLatestAiRateLimitStatus(),
                        nowMillis = System.currentTimeMillis()
                    ) > 0
                    if (!needsImmediateCooldown) {
                        delay(RELATED_QUEUE_DELAY_MS)
                    }
                }
            }

            if (batchAddedCount > 0) {
                val label = if (batchAddedCount == 1) {
                    "Đã thêm 1 từ liên quan vào Sổ từ!"
                } else {
                    "Đã thêm $batchAddedCount từ liên quan vào Sổ từ!"
                }
                _snackbarEvents.emit(label)
            }
        } finally {
            _relatedQueueProgress.value = null
            _queuedRelatedNormalizedKeys.value = emptySet()
            batchTotalCount = 0
            batchProcessedCount = 0
            batchAddedCount = 0
        }
    }

    fun dismissMissingApiKeyDialog() {
        _showMissingApiKeyDialog.value = false
    }

    fun previewReEnrichWordWithAi(
        existing: WordWithDetails,
        contextNote: String? = null,
        onComplete: (Result<WordWithDetails>) -> Unit
    ) {
        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            onComplete(
                Result.failure(
                    IllegalStateException("Chưa có AI_API_KEY. Vào Cài đặt để nhập API Key.")
                )
            )
            return
        }

        viewModelScope.launch {
            _enrichingWordIds.value = _enrichingWordIds.value + existing.word.id
            try {
                val result = repository.previewReEnrichWordWithAi(existing, contextNote)
                result.onFailure { error -> handleAiError(error) }
                onComplete(result)
            } finally {
                _enrichingWordIds.value = _enrichingWordIds.value - existing.word.id
            }
        }
    }

    fun applyReEnrichPreview(
        existing: WordWithDetails,
        preview: WordWithDetails,
        onComplete: (WordWithDetails) -> Unit = {}
    ) {
        viewModelScope.launch {
            val saved = repository.applyEnrichedWordPreservingSrs(existing, preview)
            _snackbarEvents.emit("Đã cập nhật nghĩa mới cho \"${saved.word.italianWord}\" (giữ nguyên lịch SRS)!")
            onComplete(saved)
        }
    }

    fun enrichExistingWordWithAi(
        existing: WordWithDetails,
        onComplete: (Result<WordWithDetails>) -> Unit
    ) {
        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            onComplete(
                Result.failure(
                    IllegalStateException("Chưa có AI_API_KEY. Vào Cài đặt để nhập API Key.")
                )
            )
            return
        }

        viewModelScope.launch {
            _enrichingWordIds.value = _enrichingWordIds.value + existing.word.id
            try {
                val result = repository.enrichExistingWordWithAi(existing)
                result.onSuccess { enriched ->
                    val count = runCatching {
                        AiDictionaryService.defaultJson()
                            .decodeFromString<List<WordSense>>(enriched.word.sensesJson)
                            .size
                    }.getOrDefault(0)
                    val suffix = if (count > 0) " ($count trường nghĩa)" else ""
                    _snackbarEvents.emit("Đã cập nhật \"${enriched.word.italianWord}\"$suffix!")
                }.onFailure { error ->
                    handleAiError(error)
                }
                onComplete(result)
            } finally {
                _enrichingWordIds.value = _enrichingWordIds.value - existing.word.id
            }
        }
    }

    /**
     * Enriches a single incomplete word directly from the Notebook list or conjugation prompt
     * without losing its Room ID or SRS progress.
     */
    fun enrichSingleWord(
        wordId: Long,
        onComplete: (Result<WordWithDetails>) -> Unit = {}
    ) {
        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            onComplete(
                Result.failure(
                    IllegalStateException("Chưa có AI_API_KEY. Vào Cài đặt để nhập API Key.")
                )
            )
            return
        }
        if (_enrichingWordIds.value.contains(wordId)) return

        viewModelScope.launch {
            val target = repository.getAllWordsOnce().firstOrNull { it.word.id == wordId }
            if (target == null) {
                onComplete(Result.failure(IllegalStateException("Không tìm thấy từ trong sổ từ.")))
                return@launch
            }
            enrichExistingWordWithAi(target, onComplete)
        }
    }

    /**
     * Sequentially enriches all words where `!word.isFullyEnriched()`, preserving all SRS
     * progress, never triggering the related-words popup, and applying Groq token-aware pacing.
     */
    fun enrichAllIncompleteWords() {
        if (batchEnrichmentJob?.isActive == true) return
        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            return
        }

        batchEnrichmentJob = viewModelScope.launch {
            val targets = repository.getAllWordsOnce().filter { !it.word.isFullyEnriched() }
            if (targets.isEmpty()) {
                _snackbarEvents.emit("Tất cả từ vựng đều đã cập nhật đủ trường nghĩa!")
                return@launch
            }

            val total = targets.size
            var succeeded = 0
            var failed = 0
            var wasCanceled = false
            var missingKeyHit = false

            try {
                for ((index, target) in targets.withIndex()) {
                    val wordText = target.word.italianWord
                    val wordId = target.word.id

                    // Pause cleanly if Groq remaining tokens dropped below 2,500
                    val preCooldown = computeCooldownSeconds(
                        status = repository.getLatestAiRateLimitStatus(),
                        nowMillis = System.currentTimeMillis()
                    )
                    if (preCooldown > 0) {
                        runBatchCooldownCountdown(
                            seconds = preCooldown,
                            currentIndex = index + 1,
                            totalCount = total,
                            currentWord = wordText,
                            currentWordId = wordId,
                            succeeded = succeeded,
                            failed = failed
                        )
                        repository.clearAiRateLimitStatus()
                    }

                    _batchEnrichmentState.value = BatchEnrichmentState(
                        isRunning = true,
                        currentIndex = index + 1,
                        totalCount = total,
                        currentWord = wordText,
                        currentWordId = wordId,
                        succeededCount = succeeded,
                        failedCount = failed,
                        rateLimitWaitSeconds = 0
                    )

                    val result = repository.enrichExistingWordWithAi(target)
                    var extraRetryCooldown = 0
                    result.onSuccess {
                        succeeded++
                    }.onFailure { error ->
                        val msg = error.message.orEmpty()
                        if (msg.contains("AI_API_KEY", ignoreCase = true) ||
                            msg.contains("GEMINI_API_KEY", ignoreCase = true)
                        ) {
                            missingKeyHit = true
                            _showMissingApiKeyDialog.value = true
                        } else {
                            failed++
                            if (msg.startsWith("Groq đang bận")) {
                                extraRetryCooldown = extractVietnameseWaitSeconds(msg)
                            }
                        }
                    }

                    if (missingKeyHit) break

                    if (index < targets.lastIndex) {
                        val postCooldown = maxOf(
                            extraRetryCooldown,
                            computeCooldownSeconds(
                                status = repository.getLatestAiRateLimitStatus(),
                                nowMillis = System.currentTimeMillis()
                            )
                        )
                        if (postCooldown > 0) {
                            val nextWord = targets[index + 1].word
                            runBatchCooldownCountdown(
                                seconds = postCooldown,
                                currentIndex = index + 2,
                                totalCount = total,
                                currentWord = nextWord.italianWord,
                                currentWordId = nextWord.id,
                                succeeded = succeeded,
                                failed = failed
                            )
                            repository.clearAiRateLimitStatus()
                        } else {
                            delay(RELATED_QUEUE_DELAY_MS)
                        }
                    }
                }
            } catch (e: CancellationException) {
                wasCanceled = true
                throw e
            } finally {
                _batchEnrichmentState.value = BatchEnrichmentState()
                if (!missingKeyHit && (succeeded > 0 || failed > 0 || wasCanceled)) {
                    _snackbarEvents.tryEmit(
                        formatBatchEnrichmentSummary(
                            succeeded = succeeded,
                            failed = failed,
                            total = total,
                            wasCanceled = wasCanceled
                        )
                    )
                }
            }
        }
    }

    fun cancelBatchEnrichment() {
        batchEnrichmentJob?.cancel()
    }

    /**
     * Backfills `englishMeaning` for legacy words in safe batches (`1.5s` pause between calls)
     * without touching SRS progress, review logs, or word facets.
     */
    fun backfillMissingEnglishGlosses(batchLimit: Int = 10) {
        if (englishBackfillJob?.isActive == true) return
        if (!repository.hasAiApiKey()) {
            _showMissingApiKeyDialog.value = true
            return
        }

        englishBackfillJob = viewModelScope.launch {
            val targets = repository.getAllWordsOnce()
                .filter { it.word.englishMeaning.isBlank() }
                .take(batchLimit.coerceIn(1, 50))
            if (targets.isEmpty()) {
                _snackbarEvents.emit("Tất cả từ vựng đều đã có nghĩa tiếng Anh (L3)!")
                return@launch
            }

            val total = targets.size
            var succeeded = 0
            var failed = 0
            var wasCanceled = false
            var missingKeyHit = false

            try {
                for ((index, target) in targets.withIndex()) {
                    _englishBackfillState.value = BatchEnrichmentState(
                        isRunning = true,
                        currentIndex = index + 1,
                        totalCount = total,
                        currentWord = target.word.italianWord,
                        currentWordId = target.word.id,
                        succeededCount = succeeded,
                        failedCount = failed
                    )
                    val result = repository.backfillEnglishGlossForWord(target)
                    result.onSuccess {
                        succeeded++
                    }.onFailure { error ->
                        val msg = error.message.orEmpty()
                        if (msg.contains("AI_API_KEY", ignoreCase = true) ||
                            msg.contains("GEMINI_API_KEY", ignoreCase = true)
                        ) {
                            missingKeyHit = true
                            _showMissingApiKeyDialog.value = true
                        } else {
                            failed++
                        }
                    }
                    if (missingKeyHit) break
                    if (index < targets.lastIndex) {
                        delay(1_500L)
                    }
                }
            } catch (e: CancellationException) {
                wasCanceled = true
                throw e
            } finally {
                _englishBackfillState.value = BatchEnrichmentState()
                if (!missingKeyHit && (succeeded > 0 || failed > 0 || wasCanceled)) {
                    val summary = when {
                        wasCanceled -> "Đã dừng bổ sung EN ($succeeded/$total từ)."
                        failed > 0 -> "Đã bổ sung EN: $succeeded/$total từ ($failed lỗi)."
                        else -> "Đã bổ sung nghĩa tiếng Anh cho $succeeded/$total từ!"
                    }
                    _snackbarEvents.tryEmit(summary)
                }
            }
        }
    }

    fun cancelEnglishBackfill() {
        englishBackfillJob?.cancel()
    }

    private suspend fun runBatchCooldownCountdown(
        seconds: Int,
        currentIndex: Int,
        totalCount: Int,
        currentWord: String,
        currentWordId: Long,
        succeeded: Int,
        failed: Int
    ) {
        for (remainingSec in seconds downTo 1) {
            _batchEnrichmentState.value = BatchEnrichmentState(
                isRunning = true,
                currentIndex = currentIndex,
                totalCount = totalCount,
                currentWord = currentWord,
                currentWordId = currentWordId,
                succeededCount = succeeded,
                failedCount = failed,
                rateLimitWaitSeconds = remainingSec
            )
            delay(1_000L)
        }
    }

    private fun extractVietnameseWaitSeconds(message: String): Int {
        val match = VIETNAMESE_SECONDS_REGEX.find(message)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(3, 35) ?: 10
    }

    fun saveManualWord(
        word: WordEntity,
        existingConjugation: VerbConjugationEntity? = null
    ) {
        viewModelScope.launch {
            if (word.id == 0L) {
                val createdId = repository.addManualWord(word)
                recordNewlyAddedWordId(createdId)
                _snackbarEvents.emit("Đã thêm \"${word.italianWord}\".")
            } else {
                repository.updateWord(
                    word = word,
                    verbConjugation = existingConjugation
                )
                _snackbarEvents.emit("Đã cập nhật \"${word.italianWord}\".")
            }
        }
    }

    fun deleteWord(wordId: Long) {
        viewModelScope.launch {
            repository.deleteWord(wordId)
            _recentlyAddedWordIds.value = _recentlyAddedWordIds.value.filterNot { it == wordId }
            _snackbarEvents.emit("Đã xóa từ khỏi danh sách.")
        }
    }

    fun seedSampleWords() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            SampleData.sampleWordList.forEachIndexed { index, sample ->
                val wordCopy = sample.word.copy(
                    id = 0L,
                    createdAt = now - index * 1_000L
                )
                val conjugationCopy = sample.verbConjugation?.copy(wordId = 0L)
                repository.addManualWord(
                    word = wordCopy,
                    verbConjugation = conjugationCopy,
                    initialNextReviewAt = now
                )
            }
            _snackbarEvents.emit("Đã thêm 3 từ mẫu B1–B2 để học thử!")
        }
    }

    private suspend fun handleAiError(error: Throwable) {
        val message = error.message.orEmpty()
        if (message.contains("AI_API_KEY", ignoreCase = true) ||
            message.contains("GEMINI_API_KEY", ignoreCase = true)
        ) {
            _showMissingApiKeyDialog.value = true
        } else {
            _snackbarEvents.emit(toFriendlyVietnameseError(error))
        }
    }

    private fun applyFilter(
        words: List<WordWithDetails>,
        filter: NotebookFilter,
        now: Long,
        facetsByWordId: Map<Long, Map<String, WordFacetEntity>> = emptyMap()
    ): List<WordWithDetails> {
        return when (filter) {
            NotebookFilter.ALL -> words
            NotebookFilter.DUE -> words.filter { it.srsProgress.nextReviewAt <= now }
            NotebookFilter.INCOMPLETE -> words.filter { !it.word.isFullyEnriched() }
            NotebookFilter.COMPLETE -> words.filter { it.word.isFullyEnriched() }
            NotebookFilter.VERBS -> words.filter {
                it.word.partOfSpeech.equals("verbo", ignoreCase = true)
            }
            NotebookFilter.LEVEL_1,
            NotebookFilter.LEVEL_2,
            NotebookFilter.LEVEL_3,
            NotebookFilter.LEVEL_4,
            NotebookFilter.LEVEL_5 -> {
                val targetLevel = filter.toMemoryLevelOrNull()
                words.filter { item ->
                    MasteryEvaluator.evaluate(
                        item = item,
                        facetStates = facetsByWordId[item.word.id].orEmpty()
                    ).effectiveMemoryLevel == targetLevel
                }
            }
        }
    }

    private fun toFriendlyVietnameseError(error: Throwable): String {
        val message = error.message.orEmpty()
        return when {
            message.contains("AI_API_KEY", ignoreCase = true) ||
                message.contains("GEMINI_API_KEY", ignoreCase = true) ->
                "Chưa có AI_API_KEY. Hãy vào Cài đặt để nhập API key hoặc dùng nút + để tạo thủ công."
            message.startsWith("Groq đang bận") ->
                message
            message.contains("Unable to resolve host", ignoreCase = true) ||
                message.contains("Failed to connect", ignoreCase = true) ||
                message.contains("timeout", ignoreCase = true) ->
                "Không thể kết nối mạng tới máy chủ AI. Vui lòng kiểm tra Wi-Fi/4G và thử lại."
            else ->
                "Không thể tạo từ bằng AI: ${message.ifBlank { "Lỗi không xác định" }}"
        }
    }

    companion object {
        internal const val NEXT_BATCH_WINDOW_MS = 60_000L
        internal const val RELATED_QUEUE_DELAY_MS = 2_500L
        internal const val MIN_REMAINING_TOKENS_THRESHOLD = 2_500
        private const val DEFAULT_COOLDOWN_SECONDS = 15
        private const val MIN_COOLDOWN_SECONDS = 3
        private const val MAX_COOLDOWN_SECONDS = 35
        private const val MAX_RATE_LIMIT_AGE_SECONDS = 60
        private val VIETNAMESE_SECONDS_REGEX = Regex("(\\d+)\\s*giây")

        /**
         * Reactively computes due words, due count, earliest upcoming review timestamp,
         * and the count of words due within [NEXT_BATCH_WINDOW_MS] (60s) of that next review.
         */
        internal fun computeDueSchedule(
            allWords: List<WordWithDetails>,
            nowMillis: Long
        ): DueScheduleSnapshot {
            val dueWords = allWords.filter { it.srsProgress.nextReviewAt <= nowMillis }
            val nextReviewAt = allWords
                .asSequence()
                .map { it.srsProgress.nextReviewAt }
                .filter { it > nowMillis }
                .minOrNull()
            val nextBatchCount = if (nextReviewAt != null) {
                val windowEnd = nextReviewAt + NEXT_BATCH_WINDOW_MS
                allWords.count { word ->
                    val reviewAt = word.srsProgress.nextReviewAt
                    reviewAt in nextReviewAt..windowEnd
                }
            } else {
                0
            }
            return DueScheduleSnapshot(
                dueWords = dueWords,
                dueCount = dueWords.size,
                nextReviewAt = nextReviewAt,
                nextBatchCount = nextBatchCount
            )
        }

        internal fun formatBatchEnrichmentSummary(
            succeeded: Int,
            failed: Int,
            total: Int,
            wasCanceled: Boolean
        ): String = when {
            wasCanceled && failed > 0 ->
                "Đã dừng cập nhật: $succeeded/$total từ ($failed từ lỗi)."
            wasCanceled ->
                "Đã dừng cập nhật: hoàn thành $succeeded/$total từ."
            failed == 0 ->
                "Đã cập nhật đủ nghĩa cho $succeeded/$total từ!"
            else ->
                "Đã cập nhật $succeeded/$total từ ($failed từ lỗi, bấm thử lại sau)."
        }

        /**
         * Returns the number of seconds to pause the related-word background queue when
         * Groq's `x-ratelimit-remaining-tokens` drops below [MIN_REMAINING_TOKENS_THRESHOLD].
         */
        internal fun computeCooldownSeconds(
            status: AiRateLimitStatus,
            nowMillis: Long = System.currentTimeMillis()
        ): Int {
            val remainingTokens = status.remainingTokens ?: return 0
            if (remainingTokens >= MIN_REMAINING_TOKENS_THRESHOLD) return 0

            val elapsedSeconds = ((nowMillis - status.recordedAtMillis).coerceAtLeast(0L) / 1_000L).toInt()
            if (elapsedSeconds >= MAX_RATE_LIMIT_AGE_SECONDS) return 0

            val baseResetSeconds = status.resetAfterSeconds ?: DEFAULT_COOLDOWN_SECONDS
            val remainingReset = baseResetSeconds - elapsedSeconds + 1
            if (remainingReset <= 0) return 0

            return remainingReset.coerceIn(MIN_COOLDOWN_SECONDS, MAX_COOLDOWN_SECONDS)
        }
    }
}
