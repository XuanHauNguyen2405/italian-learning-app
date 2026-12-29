package com.example.italianlearningapp.data.repository

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogDao
import com.example.italianlearningapp.data.local.ReviewLogEntity
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetDao
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GeminiFlashcardResponse
import com.example.italianlearningapp.data.remote.GenderForms
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.FsrsState
import com.example.italianlearningapp.domain.MasteryEvaluator
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.TimeZone

data class RecordedReviewResult(
    val updatedProgress: SrsProgressEntity,
    val reviewLogId: Long?
)

sealed interface AddAiWordResult {
    data class Created(
        val wordId: Long,
        val savedWord: WordEntity,
        val relatedWords: List<RelatedWordSuggestion>,
        val triggerRelatedFlow: Boolean
    ) : AddAiWordResult

    data class AlreadyExists(
        val existingWord: WordWithDetails
    ) : AddAiWordResult
}

class WordRepository(
    private val wordDao: WordDao,
    private val reviewLogDao: ReviewLogDao? = null,
    private val wordFacetDao: WordFacetDao? = null,
    private val aiDictionaryService: AiDictionaryService = AiDictionaryService(),
    private val json: Json = AiDictionaryService.defaultJson(),
    private val onWordsChanged: (() -> Unit)? = null,
    private val onReviewCompleted: (() -> Unit)? = null
) {

    private val wordInsertMutex = Mutex()

    fun getDueWords(now: Long = System.currentTimeMillis()): Flow<List<WordWithDetails>> =
        wordDao.getDueWords(now)

    suspend fun getDueWordsOnce(now: Long = System.currentTimeMillis()): List<WordWithDetails> =
        wordDao.getDueWordsOnce(now)

    fun observeDueCount(now: Long = System.currentTimeMillis()): Flow<Int> =
        wordDao.observeDueCount(now)

    suspend fun getDueCount(now: Long = System.currentTimeMillis()): Int =
        wordDao.getDueCount(now)

    suspend fun getEarliestUpcomingReviewAt(now: Long = System.currentTimeMillis()): Long? =
        wordDao.getEarliestUpcomingReviewAt(now)

    suspend fun getUpcomingBatchCount(
        targetTime: Long,
        windowMillis: Long = 15L * 60L * 1000L
    ): Int = wordDao.getUpcomingBatchCount(targetTime = targetTime, windowMillis = windowMillis)

    fun getAllWords(): Flow<List<WordWithDetails>> =
        wordDao.getAllWords()

    suspend fun getAllWordsOnce(): List<WordWithDetails> =
        wordDao.getAllWordsOnce()

    fun searchWords(query: String): Flow<List<WordWithDetails>> =
        if (query.isBlank()) wordDao.getAllWords() else wordDao.searchWords(query.trim())

    fun getWordById(wordId: Long): Flow<WordWithDetails?> =
        wordDao.getWordById(wordId)

    /**
     * Returns all saved words indexed by article-stripped lowercase key so duplicate checks
     * treat "la frequenza" and "frequenza" (or "l'acqua" and "acqua") as identical.
     */
    suspend fun getNormalizedExistingWordsMap(): Map<String, WordWithDetails> {
        val all = wordDao.getAllWordsOnce()
        val map = LinkedHashMap<String, WordWithDetails>(all.size)
        for (item in all) {
            val key = normalizeItalianWordKey(item.word.italianWord)
            if (key.isNotEmpty() && !map.containsKey(key)) {
                map[key] = item
            }
        }
        return map
    }

    suspend fun findExistingWordByNormalizedName(rawWord: String): WordWithDetails? {
        val targetKey = normalizeItalianWordKey(rawWord)
        if (targetKey.isEmpty()) return null
        return wordDao.getAllWordsOnce().firstOrNull {
            normalizeItalianWordKey(it.word.italianWord) == targetKey
        }
    }

    suspend fun addWordWithAi(
        inputWord: String,
        now: Long = System.currentTimeMillis(),
        triggerRelatedFlow: Boolean = true
    ): Result<AddAiWordResult> {
        val (_, normalizedInput) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = inputWord,
            rawArticle = null
        )
        val lookupWord = normalizedInput.ifEmpty { inputWord.trim() }
        if (lookupWord.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập từ tiếng Ý cần thêm."))
        }

        // Check existing vocabulary BEFORE calling remote AI so duplicates cost zero tokens
        // and never reset existing SRS progress.
        val existingBeforeAi = findExistingWordByNormalizedName(lookupWord)
        if (existingBeforeAi != null) {
            return Result.success(AddAiWordResult.AlreadyExists(existingWord = existingBeforeAi))
        }

        return aiDictionaryService.generateFlashcard(lookupWord).mapCatching { generated ->
            val sanitizedRelated = sanitizeRelatedWords(
                rawRelated = generated.relatedWords,
                sourceWord = generated.italianWord.trim().ifEmpty { lookupWord },
                explicitLemma = generated.lemma
            )
            val wordEntity = generated.toWordEntity(
                createdAt = now,
                sanitizedRelatedWords = sanitizedRelated
            )
            val conjugationEntity = generated.toVerbConjugationEntityOrNull()

            // Serialize DB duplicate check + insertion to guard against concurrent submissions
            // or AI returning a normalized headword that already exists in Room.
            wordInsertMutex.withLock {
                val existingAfterAi = findExistingWordByNormalizedName(wordEntity.italianWord)
                    ?: findExistingWordByNormalizedName(lookupWord)
                if (existingAfterAi != null) {
                    return@withLock AddAiWordResult.AlreadyExists(existingWord = existingAfterAi)
                }

                val wordId = wordDao.insertWordWithDetails(
                    word = wordEntity,
                    verbConjugation = conjugationEntity,
                    initialNextReviewAt = now
                )
                onWordsChanged?.invoke()
                AddAiWordResult.Created(
                    wordId = wordId,
                    savedWord = wordEntity.copy(id = wordId),
                    relatedWords = sanitizedRelated,
                    triggerRelatedFlow = triggerRelatedFlow
                )
            }
        }
    }

    /**
     * Re-generates dictionary + AI multi-sense, preposition guide, gender forms & related_words data
     * for an already-saved word while strictly preserving its Room ID, createdAt timestamp,
     * and entire SRS progress row.
     */
    suspend fun enrichExistingWordWithAi(
        existing: WordWithDetails,
        contextNote: String? = null
    ): Result<WordWithDetails> {
        return previewReEnrichWordWithAi(existing, contextNote).mapCatching { preview ->
            applyEnrichedWordPreservingSrs(existing, preview)
        }
    }

    /**
     * Fetches Wiktionary + EN-first AI enrichment for [existing] and returns a preview
     * [WordWithDetails] WITHOUT persisting to Room or touching SRS, review logs, or facets.
     */
    suspend fun previewReEnrichWordWithAi(
        existing: WordWithDetails,
        contextNote: String? = null
    ): Result<WordWithDetails> {
        val (existingCleanArticle, existingCleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = existing.word.italianWord,
            rawArticle = existing.word.article
        )
        val lookupWord = existingCleanWord.ifEmpty { existing.word.italianWord.trim() }
        return aiDictionaryService.generateFlashcard(
            inputWord = lookupWord,
            contextNote = contextNote
        ).mapCatching { generated ->
            val sanitizedRelated = sanitizeRelatedWords(
                rawRelated = generated.relatedWords,
                sourceWord = lookupWord,
                explicitLemma = generated.lemma
            )
            val enrichedWord = generated.toWordEntity(
                createdAt = existing.word.createdAt,
                existingId = existing.word.id,
                preserveItalianWord = lookupWord,
                fallbackArticle = existingCleanArticle,
                sanitizedRelatedWords = sanitizedRelated
            )
            val enrichedConjugation = generated.toVerbConjugationEntityOrNull()
                ?.copy(wordId = existing.word.id)
                ?: existing.verbConjugation
            WordWithDetails(
                word = enrichedWord,
                verbConjugation = enrichedConjugation,
                srsProgress = existing.srsProgress
            )
        }
    }

    /**
     * Persists a previewed AI re-enrichment while strictly preserving Room ID, `createdAt`,
     * `SrsProgressEntity`, `review_logs`, and `word_facets`.
     */
    suspend fun applyEnrichedWordPreservingSrs(
        existing: WordWithDetails,
        preview: WordWithDetails
    ): WordWithDetails {
        val updatedWord = preview.word.copy(
            id = existing.word.id,
            createdAt = existing.word.createdAt
        )
        val updatedConjugation = preview.verbConjugation?.copy(wordId = existing.word.id)
            ?: existing.verbConjugation
        wordDao.updateWordWithDetails(
            word = updatedWord,
            verbConjugation = updatedConjugation
        )
        onWordsChanged?.invoke()
        return WordWithDetails(
            word = updatedWord,
            verbConjugation = updatedConjugation,
            srsProgress = existing.srsProgress
        )
    }

    suspend fun backfillEnglishGlossForWord(existing: WordWithDetails): Result<WordWithDetails> {
        return enrichExistingWordWithAi(existing, contextNote = null)
    }

    suspend fun generateEnglishGlossBatch(
        items: List<com.example.italianlearningapp.data.remote.EnglishGlossBatchInput>
    ): Result<List<com.example.italianlearningapp.data.remote.EnglishGlossBatchResult>> =
        aiDictionaryService.generateEnglishGlossBatch(items)

    /**
     * Atomically updates ONLY `words.englishMeaning` for the supplied word IDs without touching
     * `meaningVi`, examples, senses, `SrsProgressEntity`, `review_logs`, or `word_facets`.
     */
    suspend fun applyEnglishGlossBatch(updates: Map<Long, String>): Int {
        if (updates.isEmpty()) return 0
        val updatedCount = wordDao.updateEnglishMeaningsBatch(updates)
        if (updatedCount > 0) {
            onWordsChanged?.invoke()
        }
        return updatedCount
    }

    /**
     * One-time safe non-destructive cleanup pass that strips duplicated/embedded articles
     * (e.g. `"il il cibo"` -> article `"il"`, word `"cibo"`) and repairs phonologically wrong
     * articles (e.g. `article = "il", italianWord = "impasto"` -> `article = "l'"`) in-place
     * while keeping all SRS progress intact.
     */
    suspend fun cleanupDuplicateArticles(): Int {
        val allWords = wordDao.getAllWordsOnce()
        var fixedCount = 0
        for (item in allWords) {
            val word = item.word
            val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
                rawWord = word.italianWord,
                rawArticle = word.article
            )
            if (cleanWord.isNotEmpty() &&
                (cleanWord != word.italianWord || cleanArticle != word.article)
            ) {
                wordDao.updateWord(
                    word.copy(
                        italianWord = cleanWord,
                        article = cleanArticle
                    )
                )
                fixedCount++
            }
        }
        if (fixedCount > 0) {
            onWordsChanged?.invoke()
        }
        return fixedCount
    }

    suspend fun addManualWord(
        word: WordEntity,
        verbConjugation: VerbConjugationEntity? = null,
        initialNextReviewAt: Long = System.currentTimeMillis()
    ): Long {
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        val normalizedWord = word.copy(
            italianWord = cleanWord.ifEmpty { word.italianWord.trim() },
            article = cleanArticle
        )
        val wordId = wordDao.insertWordWithDetails(
            word = normalizedWord,
            verbConjugation = verbConjugation,
            initialNextReviewAt = initialNextReviewAt
        )
        onWordsChanged?.invoke()
        return wordId
    }

    suspend fun updateWord(
        word: WordEntity,
        verbConjugation: VerbConjugationEntity? = null
    ) {
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        val normalizedWord = word.copy(
            italianWord = cleanWord.ifEmpty { word.italianWord.trim() },
            article = cleanArticle
        )
        wordDao.updateWordWithDetails(word = normalizedWord, verbConjugation = verbConjugation)
        onWordsChanged?.invoke()
    }

    suspend fun deleteWord(wordId: Long) {
        wordDao.deleteWordById(wordId)
        onWordsChanged?.invoke()
    }

    fun observeAllReviewLogs(): Flow<List<ReviewLogEntity>> =
        reviewLogDao?.observeAllLogs() ?: flowOf(emptyList())

    fun observeReviewLogsSince(sinceMillis: Long): Flow<List<ReviewLogEntity>> =
        reviewLogDao?.observeLogsSince(sinceMillis) ?: flowOf(emptyList())

    // -------------------------------------------------------------------------
    // Multi-Faceted Word Mastery ("Nhớ hẳn") — word_facets persistence
    // -------------------------------------------------------------------------

    fun observeAllFacets(): Flow<List<WordFacetEntity>> =
        wordFacetDao?.observeAllFacets() ?: flowOf(emptyList())

    suspend fun getAllFacetsOnce(): List<WordFacetEntity> =
        wordFacetDao?.getAllFacetsOnce().orEmpty()

    fun observeFacetsForWord(wordId: Long): Flow<List<WordFacetEntity>> =
        wordFacetDao?.observeFacetsForWord(wordId) ?: flowOf(emptyList())

    suspend fun getFacetsForWord(wordId: Long): List<WordFacetEntity> =
        wordFacetDao?.getFacetsForWord(wordId).orEmpty()

    suspend fun upsertFacets(facets: List<WordFacetEntity>) {
        if (facets.isEmpty()) return
        wordFacetDao?.upsertAll(facets)
    }

    suspend fun restoreFacets(
        previousFacets: List<WordFacetEntity>,
        insertedFacetKeys: Set<Pair<Long, String>>
    ) {
        val dao = wordFacetDao ?: return
        val previousKeys = previousFacets.map { it.wordId to it.facetKey }.toSet()
        for ((wordId, facetKey) in insertedFacetKeys) {
            if ((wordId to facetKey) !in previousKeys) {
                dao.deleteByKey(wordId = wordId, facetKey = facetKey)
            }
        }
        if (previousFacets.isNotEmpty()) {
            dao.upsertAll(previousFacets)
        }
    }

    /**
     * One-time safe non-destructive startup backfill: credits passed/failed facets from
     * historical `review_logs` ONLY when `word_facets` is completely empty.
     */
    suspend fun backfillFacetsFromLogsIfEmpty(): Int {
        val facetDao = wordFacetDao ?: return 0
        val logDao = reviewLogDao ?: return 0
        if (facetDao.countFacets() > 0) return 0
        val allLogs = logDao.observeAllLogs().firstOrNull().orEmpty()
        if (allLogs.isEmpty()) return 0
        val allWords = wordDao.getAllWordsOnce()
        val backfilled = MasteryEvaluator.buildHistoricalBackfillFacets(
            words = allWords,
            logs = allLogs
        )
        if (backfilled.isNotEmpty()) {
            facetDao.upsertAll(backfilled)
        }
        return backfilled.size
    }

    suspend fun recordReview(
        progress: SrsProgressEntity,
        rating: ReviewRating,
        now: Long = System.currentTimeMillis(),
        desiredRetention: Double = SrsScheduler.DEFAULT_DESIRED_RETENTION,
        alignRememberedToDayCohort: Boolean = false,
        quietHoursEnabled: Boolean = false,
        quietHoursEndHour: Int = SrsScheduler.DEFAULT_COHORT_HOUR,
        quietHoursEndMinute: Int = SrsScheduler.DEFAULT_COHORT_MINUTE,
        timeZone: TimeZone = TimeZone.getDefault(),
        exerciseType: String = ExerciseTypeKey.FLASHCARD
    ): SrsProgressEntity {
        return recordReviewWithLog(
            progress = progress,
            rating = rating,
            now = now,
            desiredRetention = desiredRetention,
            alignRememberedToDayCohort = alignRememberedToDayCohort,
            quietHoursEnabled = quietHoursEnabled,
            quietHoursEndHour = quietHoursEndHour,
            quietHoursEndMinute = quietHoursEndMinute,
            timeZone = timeZone,
            exerciseType = exerciseType
        ).updatedProgress
    }

    /**
     * Applies FSRS-6 scheduling to [progress], persists the updated `srs_progress` row, and logs a
     * corresponding [ReviewLogEntity] entry returning its inserted `reviewLogId` for Atomic Undo.
     */
    suspend fun recordReviewWithLog(
        progress: SrsProgressEntity,
        rating: ReviewRating,
        now: Long = System.currentTimeMillis(),
        desiredRetention: Double = SrsScheduler.DEFAULT_DESIRED_RETENTION,
        alignRememberedToDayCohort: Boolean = false,
        quietHoursEnabled: Boolean = false,
        quietHoursEndHour: Int = SrsScheduler.DEFAULT_COHORT_HOUR,
        quietHoursEndMinute: Int = SrsScheduler.DEFAULT_COHORT_MINUTE,
        timeZone: TimeZone = TimeZone.getDefault(),
        exerciseType: String = ExerciseTypeKey.FLASHCARD
    ): RecordedReviewResult {
        val previousState = SrsScheduler.effectiveStateOf(progress)
        val elapsedDays = if (progress.lastReviewedAt != null) {
            ((now - progress.lastReviewedAt).coerceAtLeast(0L)).toDouble() /
                SrsScheduler.ONE_DAY_MS.toDouble()
        } else {
            0.0
        }

        val scheduled = SrsScheduler.schedule(
            progress = progress,
            rating = rating,
            now = now,
            desiredRetention = desiredRetention
        )
        val updated = if (
            alignRememberedToDayCohort &&
            scheduled.fsrsState == FsrsState.REVIEW &&
            scheduled.intervalDays >= 1
        ) {
            val alignedNextReviewAt = SrsScheduler.alignRememberedCohortTimestamp(
                nowMillis = now,
                intervalDays = scheduled.intervalDays,
                quietHoursEnabled = quietHoursEnabled,
                quietHoursEndHour = quietHoursEndHour,
                quietHoursEndMinute = quietHoursEndMinute,
                timeZone = timeZone
            )
            scheduled.copy(nextReviewAt = alignedNextReviewAt)
        } else {
            scheduled
        }

        val scheduledDays = if (updated.intervalDays > 0) {
            updated.intervalDays.toDouble()
        } else {
            ((updated.nextReviewAt - now).coerceAtLeast(0L)).toDouble() /
                SrsScheduler.ONE_DAY_MS.toDouble()
        }

        wordDao.updateSrsProgress(updated)
        val insertedLogId = reviewLogDao?.insert(
            ReviewLogEntity(
                wordId = progress.wordId,
                reviewedAt = now,
                rating = rating.grade,
                previousState = previousState,
                newState = updated.fsrsState,
                elapsedDays = elapsedDays,
                scheduledDays = scheduledDays,
                stabilityAfter = updated.fsrsStability,
                difficultyAfter = updated.fsrsDifficulty,
                exerciseType = exerciseType
            )
        )
        onReviewCompleted?.invoke()
        onWordsChanged?.invoke()
        return RecordedReviewResult(
            updatedProgress = updated,
            reviewLogId = insertedLogId
        )
    }

    /**
     * Aligns `nextReviewAt` for all specified [wordIds] that remain in `LEARNING` or `RELEARNING`
     * to a single unified Rescue Batch timestamp (e.g. `sessionEndMillis + 15 minutes`), then
     * notifies observers once.
     */
    suspend fun alignRescueBatch(
        wordIds: Set<Long>,
        targetNextReviewAt: Long
    ): Int {
        if (wordIds.isEmpty()) return 0
        var updatedCount = 0
        for (wordId in wordIds) {
            val current = wordDao.getSrsProgress(wordId) ?: continue
            if (DailyReviewQueueSelector.isRescueWord(current) &&
                current.nextReviewAt != targetNextReviewAt
            ) {
                wordDao.updateSrsProgress(current.copy(nextReviewAt = targetNextReviewAt))
                updatedCount++
            }
        }
        if (updatedCount > 0) {
            onWordsChanged?.invoke()
        }
        return updatedCount
    }

    suspend fun deleteReviewLog(logId: Long) {
        reviewLogDao?.deleteById(logId)
    }

    suspend fun restoreSrsProgress(
        progress: SrsProgressEntity,
        reviewLogIdToDelete: Long? = null
    ) {
        wordDao.updateSrsProgress(progress)
        if (reviewLogIdToDelete != null) {
            reviewLogDao?.deleteById(reviewLogIdToDelete)
        }
        onWordsChanged?.invoke()
    }

    fun hasAiApiKey(): Boolean = aiDictionaryService.hasApiKey()

    fun getLatestAiRateLimitStatus() = aiDictionaryService.getLatestRateLimitStatus()

    fun clearAiRateLimitStatus() = aiDictionaryService.clearRateLimitStatus()

    suspend fun testAiConnection(
        apiKeyOverride: String? = null,
        baseUrlOverride: String? = null,
        modelIdOverride: String? = null
    ): Result<String> = aiDictionaryService.testConnection(
        apiKeyOverride = apiKeyOverride,
        baseUrlOverride = baseUrlOverride,
        modelIdOverride = modelIdOverride
    )

    suspend fun askAiAboutWord(
        word: String,
        contextMeaning: String,
        question: String
    ): Result<String> {
        return aiDictionaryService.askAiAboutWord(
            word = word,
            contextMeaning = contextMeaning,
            question = question
        )
    }

    private fun GeminiFlashcardResponse.toWordEntity(
        createdAt: Long,
        existingId: Long = 0L,
        preserveItalianWord: String? = null,
        fallbackArticle: String? = null,
        sanitizedRelatedWords: List<RelatedWordSuggestion> = emptyList()
    ): WordEntity {
        val normalizedSenses = senses.mapNotNull { sense ->
            val cleanMeaning = sense.meaningVi.trim()
            if (cleanMeaning.isEmpty()) return@mapNotNull null
            sense.copy(
                partOfSpeech = sense.partOfSpeech.trim().lowercase().ifEmpty { partOfSpeech.trim().lowercase() },
                englishMeaning = sense.englishMeaning.trim(),
                meaningVi = cleanMeaning,
                falseFriendNote = sense.falseFriendNote.trim(),
                usageContext = sense.usageContext.trim(),
                collocations = sense.collocations.map { it.trim() }.filter { it.isNotEmpty() },
                synonyms = sense.synonyms.map { it.trim() }.filter { it.isNotEmpty() },
                exampleIt = sense.exampleIt.trim(),
                exampleVi = sense.exampleVi.trim()
            )
        }
        val bilingualExamples = if (examples.isNotEmpty()) {
            examples.map { example ->
                BilingualExample(
                    italian = example.it.trim(),
                    vietnamese = example.vi.trim()
                )
            }
        } else {
            normalizedSenses.take(2).mapNotNull { sense ->
                if (sense.exampleIt.isNotBlank()) {
                    BilingualExample(
                        italian = sense.exampleIt,
                        vietnamese = sense.exampleVi
                    )
                } else {
                    null
                }
            }
        }
        val candidateRawWord = preserveItalianWord?.trim()?.takeIf { it.isNotEmpty() }
            ?: italianWord.trim()
        val (cleanArticle, cleanItalianWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = candidateRawWord,
            rawArticle = article?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackArticle
        )
        val finalItalianWord = cleanItalianWord.ifEmpty { candidateRawWord }
        val normalizedLemma = lemma?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals(finalItalianWord, ignoreCase = true)
        }
        val sanitizedPrepositionGuide = sanitizePrepositionGuide(prepositionGuide)
        val sanitizedGenderForms = sanitizeGenderForms(genderForms)
        return WordEntity(
            id = existingId,
            italianWord = finalItalianWord,
            article = cleanArticle,
            partOfSpeech = partOfSpeech.trim().lowercase(),
            cefrLevel = cefrLevel.trim().uppercase().ifEmpty { "B1" },
            meaningVi = meaningVi.trim(),
            englishMeaning = englishMeaning.trim(),
            nuanceNote = nuanceNote.trim(),
            examplesJson = json.encodeToString(bilingualExamples),
            lemma = normalizedLemma,
            sensesJson = json.encodeToString(normalizedSenses),
            relatedWordsJson = json.encodeToString(sanitizedRelatedWords),
            prepositionGuideJson = sanitizedPrepositionGuide?.let { json.encodeToString(it) }.orEmpty(),
            genderFormsJson = sanitizedGenderForms?.let { json.encodeToString(it) }.orEmpty(),
            enrichmentVersion = WordEntity.CURRENT_ENRICHMENT_VERSION,
            createdAt = createdAt
        )
    }

    private fun GeminiFlashcardResponse.toVerbConjugationEntityOrNull(): VerbConjugationEntity? {
        val conj = conjugation ?: return null
        val isOrHasVerb = partOfSpeech.trim().equals("verbo", ignoreCase = true) ||
            senses.any { it.partOfSpeech.trim().equals("verbo", ignoreCase = true) } ||
            !lemma.isNullOrBlank()
        if (!isOrHasVerb) return null

        return VerbConjugationEntity(
            wordId = 0L,
            verbGroup = conj.verbGroup.trim(),
            auxiliaryVerb = conj.auxiliaryVerb.trim(),
            pastParticiple = conj.pastParticiple.trim(),
            isIrregular = conj.isIrregular,
            tensesJson = json.encodeToString(conj.tenses)
        )
    }

    companion object {
        /**
         * Normalizes an Italian word or phrase for duplicate detection by lowercasing,
         * collapsing whitespace, and stripping leading Italian articles (`il `, `lo `, `la `,
         * `l'`, `i `, `gli `, `le `, `un `, `una `, `un'`).
         */
        fun normalizeItalianWordKey(rawWord: String): String =
            ItalianWordFormatter.normalizeComparisonKey(rawWord)

        /**
         * Cleans, deduplicates, filters out self-references, and orders `lemma` first.
         */
        internal fun sanitizeRelatedWords(
            rawRelated: List<RelatedWordSuggestion>,
            sourceWord: String,
            explicitLemma: String?
        ): List<RelatedWordSuggestion> {
            val sourceKey = normalizeItalianWordKey(sourceWord)
            val seenKeys = mutableSetOf<String>()
            val cleaned = mutableListOf<RelatedWordSuggestion>()

            for (item in rawRelated) {
                val wordTrimmed = item.word.trim()
                val key = normalizeItalianWordKey(wordTrimmed)
                if (key.isEmpty() || key == sourceKey || !seenKeys.add(key)) {
                    continue
                }
                val normalizedRelation = item.relationType.trim().lowercase(Locale.ROOT).let { rel ->
                    if (rel in VALID_RELATION_TYPES) rel else "family"
                }
                val formattedWord = ItalianWordFormatter.formatWithArticle(null, wordTrimmed)
                cleaned += item.copy(
                    word = formattedWord.ifEmpty { wordTrimmed },
                    partOfSpeech = item.partOfSpeech.trim().lowercase(Locale.ROOT).ifEmpty { "sostantivo" },
                    relationType = normalizedRelation,
                    shortMeaningVi = item.shortMeaningVi.trim()
                )
            }

            // If AI returned a distinct `lemma` field but forgot to include it in related_words, inject it first
            val lemmaTrimmed = explicitLemma?.trim().orEmpty()
            val lemmaKey = normalizeItalianWordKey(lemmaTrimmed)
            if (lemmaKey.isNotEmpty() && lemmaKey != sourceKey && seenKeys.add(lemmaKey)) {
                cleaned.add(
                    0,
                    RelatedWordSuggestion(
                        word = lemmaTrimmed,
                        partOfSpeech = "verbo",
                        relationType = "lemma",
                        shortMeaningVi = "Từ gốc của $sourceWord"
                    )
                )
            }

            // Always put "lemma" items first while preserving relative order of others
            return cleaned.sortedBy { if (it.relationType == "lemma") 0 else 1 }
        }

        internal fun sanitizePrepositionGuide(raw: PrepositionGuide?): PrepositionGuide? {
            if (raw == null) return null
            val cleanedUsages = raw.usages.mapNotNull { usage ->
                val prep = usage.preposition.trim()
                val meaning = usage.meaningVi.trim()
                if (prep.isEmpty() || meaning.isEmpty()) return@mapNotNull null
                usage.copy(
                    preposition = prep,
                    pattern = usage.pattern.trim().ifEmpty { prep },
                    meaningVi = meaning,
                    whenToUse = usage.whenToUse.trim(),
                    exampleIt = usage.exampleIt.trim(),
                    exampleVi = usage.exampleVi.trim()
                )
            }
            if (cleanedUsages.isEmpty()) return null
            return PrepositionGuide(
                contrastTip = raw.contrastTip.trim(),
                usages = cleanedUsages
            )
        }

        internal fun sanitizeGenderForms(raw: GenderForms?): GenderForms? {
            if (raw == null) return null
            val mascSg = raw.masculineSingular.trim()
            val femSg = raw.feminineSingular.trim()
            if (mascSg.isEmpty() || femSg.isEmpty()) return null
            return GenderForms(
                masculineSingular = ItalianWordFormatter.formatWithArticle(null, mascSg),
                feminineSingular = ItalianWordFormatter.formatWithArticle(null, femSg),
                masculinePlural = raw.masculinePlural.trim().let {
                    if (it.isEmpty()) "" else ItalianWordFormatter.formatWithArticle(null, it)
                },
                femininePlural = raw.femininePlural.trim().let {
                    if (it.isEmpty()) "" else ItalianWordFormatter.formatWithArticle(null, it)
                },
                note = raw.note.trim()
            )
        }

        private val VALID_RELATION_TYPES = setOf("lemma", "family", "synonym", "antonym", "phrase")
    }
}
