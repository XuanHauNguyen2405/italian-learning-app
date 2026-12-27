package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.domain.practice.AtomicSenseSelector
import com.example.italianlearningapp.domain.practice.ExerciseEngine
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale

data class MasteryStatus(
    val requiredFacets: List<String>,
    val masteredFacets: List<String>,
    val missingFacets: List<String>,
    val effectiveMemoryLevel: MemoryLevel,
    val isMatureSrs: Boolean,
    val isCappedAtLevel4: Boolean,
    val isFullyMastered: Boolean
) {
    val masteredCount: Int get() = masteredFacets.size
    val requiredCount: Int get() = requiredFacets.size
    val progressLabel: String get() = "$masteredCount/$requiredCount"
}

/**
 * Pure domain evaluator implementing Multi-Faceted Word Mastery ("Nhớ hẳn").
 *
 * A word qualifies for honest Memory Level 5 ("Nhớ hẳn") ONLY when:
 * 1. Its FSRS-6 state is `REVIEW` with `fsrsStability >= 21.0` days, AND
 * 2. Every dynamically required skill facet for that word has `isMastered == true`.
 */
object MasteryEvaluator {

    const val FACET_MEANING = "MEANING"
    const val FACET_ARTICLE_GENDER = "ARTICLE_GENDER"
    const val FACET_CLOZE_CONTEXT = "CLOZE_CONTEXT"
    const val FACET_PREPOSITION = "PREPOSITION"
    const val FACET_SENSE_PREFIX = "SENSE_"
    const val FACET_CONJ_PREFIX = "CONJ_"

    const val MAX_REQUIRED_SENSES = 4
    const val MAX_REQUIRED_CONJ_TENSES = 3
    const val MATURE_STABILITY_DAYS = 21.0

    const val CAPPED_LEVEL_4_LABEL = "Gần thuộc — còn thiếu kỹ năng"

    private val json = AiDictionaryService.defaultJson()
    private val SINGULAR_ARTICLE_SET = setOf("il", "lo", "la", "l'")

    private val CORE_TENSE_PRIORITY: List<Pair<String, String>> = listOf(
        "presente" to "Presente",
        "passato_prossimo" to "Passato prossimo",
        "imperfetto" to "Imperfetto",
        "futuro_semplice" to "Futuro semplice"
    )

    fun senseFacetKey(index: Int): String = "$FACET_SENSE_PREFIX$index"

    fun conjugationFacetKey(tenseName: String): String {
        val normalized = tenseName.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), "_")
        return "$FACET_CONJ_PREFIX$normalized"
    }

    /**
     * Dynamically derives the required mastery facets for [word] and optional [conjugation].
     */
    fun requiredFacets(
        word: WordEntity,
        conjugation: VerbConjugationEntity? = null
    ): List<String> {
        val facets = mutableListOf(FACET_MEANING)

        // Multiple senses (capped at up to 4 most frequent)
        val senses = AtomicSenseSelector.extractSenses(word)
        if (senses.size >= 2) {
            val senseCount = senses.size.coerceAtMost(MAX_REQUIRED_SENSES)
            for (idx in 0 until senseCount) {
                facets += senseFacetKey(idx)
            }
        }

        // Noun definite article / gender reflex
        if (hasNounArticleGenderRequirement(word)) {
            facets += FACET_ARTICLE_GENDER
        }

        // Maskable contextual example sentence for cloze recall
        if (ExerciseEngine.buildClozeTyping(word = word, atomicSensePrompts = false) != null) {
            facets += FACET_CLOZE_CONTEXT
        }

        // Verb conjugations (prioritizing Presente, Passato prossimo, Imperfetto, Futuro semplice; max 3)
        if (conjugation != null && isVerbWord(word)) {
            val coreTenses = availableCoreConjugationTenses(conjugation)
            coreTenses.take(MAX_REQUIRED_CONJ_TENSES).forEach { (_, displayName) ->
                facets += conjugationFacetKey(displayName)
            }
        }

        // Preposition usage drill when extractable from prepositionGuideJson
        if (ExerciseEngine.buildPrepositionFill(word = word, atomicSensePrompts = false) != null) {
            facets += FACET_PREPOSITION
        }

        return facets.distinct()
    }

    /**
     * Evaluates honest mastery status for [item] against its persisted [facetStates].
     */
    fun evaluate(
        item: WordWithDetails,
        facetStates: Map<String, WordFacetEntity>
    ): MasteryStatus {
        val required = requiredFacets(item.word, item.verbConjugation)
        val mastered = required.filter { key -> facetStates[key]?.isMastered == true }
        val missing = required.filter { key -> facetStates[key]?.isMastered != true }
        val progress = item.srsProgress
        val isMatureSrs = SrsScheduler.effectiveStateOf(progress) == FsrsState.REVIEW &&
            progress.fsrsStability >= MATURE_STABILITY_DAYS
        val rawLevel = MemoryLevel.fromProgress(progress)

        val effectiveLevel = when {
            isMatureSrs && missing.isEmpty() -> MemoryLevel.LEVEL_5
            isMatureSrs -> MemoryLevel.LEVEL_4
            rawLevel == MemoryLevel.LEVEL_5 -> MemoryLevel.LEVEL_4
            else -> rawLevel
        }

        val isCappedAtLevel4 = isMatureSrs && missing.isNotEmpty()
        val isFullyMastered = isMatureSrs && missing.isEmpty()

        return MasteryStatus(
            requiredFacets = required,
            masteredFacets = mastered,
            missingFacets = missing,
            effectiveMemoryLevel = effectiveLevel,
            isMatureSrs = isMatureSrs,
            isCappedAtLevel4 = isCappedAtLevel4,
            isFullyMastered = isFullyMastered
        )
    }

    /**
     * Returns the exact facet keys updated when a graded normal SRS review completes for [exercise].
     * Always credits `MEANING` on passive/meaning exercises, and credits targeted skill facets
     * (`CONJ_<tense>`, `SENSE_<idx>` when `< 4`, `ARTICLE_GENDER`, `PREPOSITION`, `CLOZE_CONTEXT`).
     */
    fun mapExerciseToFacetKeys(
        exercise: StudyExercise,
        word: WordEntity,
        conjugation: VerbConjugationEntity? = null
    ): List<String> {
        val requiredSet = requiredFacets(word, conjugation).toSet()
        val keys = linkedSetOf<String>()

        when (exercise) {
            StudyExercise.Flashcard -> {
                keys += FACET_MEANING
            }
            is StudyExercise.MultipleChoice -> {
                keys += FACET_MEANING
                if (!exercise.clozeSentence.isNullOrBlank() && FACET_CLOZE_CONTEXT in requiredSet) {
                    keys += FACET_CLOZE_CONTEXT
                }
            }
            is StudyExercise.ArticleReflex -> {
                keys += FACET_ARTICLE_GENDER
            }
            is StudyExercise.GenderReflex -> {
                if (FACET_ARTICLE_GENDER in requiredSet) {
                    keys += FACET_ARTICLE_GENDER
                } else {
                    keys += FACET_MEANING
                }
            }
            is StudyExercise.ClozeTyping -> {
                keys += FACET_CLOZE_CONTEXT
                keys += FACET_MEANING
            }
            is StudyExercise.DirectTyping -> {
                keys += FACET_MEANING
            }
            is StudyExercise.ConjugationTyping -> {
                keys += conjugationFacetKey(exercise.tenseName)
            }
            is StudyExercise.PrepositionFill -> {
                keys += FACET_PREPOSITION
            }
        }

        val senseSelection = exercise.atomicSenseSelection
        if (senseSelection != null &&
            senseSelection.isAtomicActive &&
            senseSelection.targetIndex in 0 until MAX_REQUIRED_SENSES
        ) {
            val senseKey = senseFacetKey(senseSelection.targetIndex)
            if (senseKey in requiredSet) {
                keys += senseKey
            }
        }

        return keys.toList()
    }

    /**
     * Computes updated [WordFacetEntity] rows for a graded normal SRS review.
     * - Rating `>= GOOD` increments `passCount` and sets `isMastered = true`.
     * - Rating `AGAIN` increments `failCount` and sets `isMastered = false` (re-opening the skill).
     * - Rating `HARD` records `lastTestedAt` without falsely mastering or clearing prior mastery.
     */
    fun applyReviewToFacets(
        wordId: Long,
        facetKeys: List<String>,
        existingFacets: Map<String, WordFacetEntity>,
        rating: ReviewRating,
        nowMillis: Long
    ): List<WordFacetEntity> {
        return facetKeys.distinct().map { key ->
            val current = existingFacets[key] ?: WordFacetEntity(
                wordId = wordId,
                facetKey = key
            )
            when {
                rating == ReviewRating.AGAIN -> current.copy(
                    failCount = current.failCount + 1,
                    isMastered = false,
                    lastTestedAt = nowMillis
                )
                rating.grade >= ReviewRating.GOOD.grade -> current.copy(
                    passCount = current.passCount + 1,
                    isMastered = true,
                    lastTestedAt = nowMillis
                )
                else -> current.copy(
                    lastTestedAt = nowMillis
                )
            }
        }
    }

    /**
     * Formats a concise Vietnamese label for a facet chip in `WordDetailSheet`.
     */
    fun buildFacetLabel(facetKey: String): String = when {
        facetKey == FACET_MEANING -> "Nghĩa"
        facetKey == FACET_ARTICLE_GENDER -> "Mạo từ"
        facetKey == FACET_CLOZE_CONTEXT -> "Câu ví dụ"
        facetKey == FACET_PREPOSITION -> "Giới từ"
        facetKey.startsWith(FACET_SENSE_PREFIX) -> {
            val idx = facetKey.removePrefix(FACET_SENSE_PREFIX).toIntOrNull()
            if (idx != null) "Nghĩa ${idx + 1}" else "Nghĩa phụ"
        }
        facetKey.startsWith(FACET_CONJ_PREFIX) -> {
            val rawTense = facetKey.removePrefix(FACET_CONJ_PREFIX)
            val display = CORE_TENSE_PRIORITY.firstOrNull { it.first == rawTense }?.second
                ?: rawTense.replace('_', ' ').replaceFirstChar { it.uppercase() }
            "Chia động từ: $display"
        }
        else -> facetKey
    }

    /**
     * Extracts the display name of the tense corresponding to a `CONJ_<tense>` facet key.
     */
    fun tenseDisplayNameForFacet(facetKey: String): String? {
        if (!facetKey.startsWith(FACET_CONJ_PREFIX)) return null
        val rawTense = facetKey.removePrefix(FACET_CONJ_PREFIX)
        return CORE_TENSE_PRIORITY.firstOrNull { it.first == rawTense }?.second
            ?: rawTense.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    /**
     * Builds initial historical [WordFacetEntity] rows from passed `review_logs` (`rating >= 3`)
     * for the one-time non-destructive startup backfill when `word_facets` is empty.
     */
    fun buildHistoricalBackfillFacets(
        words: List<WordWithDetails>,
        logs: List<ReviewLogEntity>
    ): List<WordFacetEntity> {
        if (logs.isEmpty()) return emptyList()
        val wordsById = words.associateBy { it.word.id }
        val result = linkedMapOf<Pair<Long, String>, WordFacetEntity>()

        for (log in logs.sortedBy { it.reviewedAt }) {
            val item = wordsById[log.wordId] ?: continue
            val isPass = log.rating >= ReviewRating.GOOD.grade
            val isFail = log.rating == ReviewRating.AGAIN.grade
            if (!isPass && !isFail) continue

            val facetKeys = when (log.exerciseType) {
                ExerciseTypeKey.ARTICLE_REFLEX,
                ExerciseTypeKey.GENDER_REFLEX -> listOf(FACET_ARTICLE_GENDER)
                ExerciseTypeKey.CLOZE_TYPING -> listOf(FACET_CLOZE_CONTEXT, FACET_MEANING)
                ExerciseTypeKey.PREPOSITION_FILL -> listOf(FACET_PREPOSITION)
                ExerciseTypeKey.CONJUGATION_TYPING -> {
                    val firstCoreTense = item.verbConjugation
                        ?.takeIf { isVerbWord(item.word) }
                        ?.let { availableCoreConjugationTenses(it).firstOrNull()?.second }
                    if (firstCoreTense != null) listOf(conjugationFacetKey(firstCoreTense)) else emptyList()
                }
                else -> listOf(FACET_MEANING)
            }

            for (key in facetKeys) {
                val mapKey = log.wordId to key
                val existing = result[mapKey] ?: WordFacetEntity(wordId = log.wordId, facetKey = key)
                result[mapKey] = if (isPass) {
                    existing.copy(
                        passCount = existing.passCount + 1,
                        isMastered = true,
                        lastTestedAt = log.reviewedAt
                    )
                } else {
                    existing.copy(
                        failCount = existing.failCount + 1,
                        isMastered = false,
                        lastTestedAt = log.reviewedAt
                    )
                }
            }
        }
        return result.values.toList()
    }

    private fun isVerbWord(word: WordEntity): Boolean =
        word.partOfSpeech.trim().lowercase(Locale.ROOT).contains("verbo")

    private fun hasNounArticleGenderRequirement(word: WordEntity): Boolean {
        if (!word.partOfSpeech.trim().equals("sostantivo", ignoreCase = true)) return false
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        return cleanWord.isNotBlank() && cleanArticle in SINGULAR_ARTICLE_SET
    }

    private fun availableCoreConjugationTenses(
        conjugation: VerbConjugationEntity
    ): List<Pair<String, String>> {
        val root = runCatching {
            json.parseToJsonElement(conjugation.tensesJson).jsonObject
        }.getOrNull() ?: return emptyList()

        return CORE_TENSE_PRIORITY.filter { (jsonKey, _) ->
            val tenseObj = root[jsonKey] as? JsonObject ?: return@filter false
            tenseObj.values.any { elem ->
                val value = (elem as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                value.isNotEmpty() && value != "-" && value != "—"
            }
        }
    }
}
