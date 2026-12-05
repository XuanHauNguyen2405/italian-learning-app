package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GeminiTensesDto
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.WordSense

private val enrichmentJson = AiDictionaryService.defaultJson()

/**
 * Safely counts the parsed dictionary senses stored in [WordEntity.sensesJson].
 */
fun WordEntity.senseCount(): Int {
    val trimmed = sensesJson.trim()
    if (trimmed.isEmpty() || trimmed == "[]") return 0
    return runCatching {
        enrichmentJson.decodeFromString<List<WordSense>>(trimmed).size
    }.getOrDefault(0)
}

/**
 * Returns `true` when this word has been enriched to at least
 * [WordEntity.CURRENT_ENRICHMENT_VERSION] and contains at least one parsed sense.
 */
fun WordEntity.isFullyEnriched(): Boolean =
    enrichmentVersion >= WordEntity.CURRENT_ENRICHMENT_VERSION && senseCount() > 0

/**
 * Returns `true` when this word has a non-empty preposition contrast guide.
 */
fun WordEntity.hasPrepositionGuide(): Boolean {
    val trimmed = prepositionGuideJson.trim()
    if (trimmed.isEmpty()) return false
    return runCatching {
        enrichmentJson.decodeFromString<PrepositionGuide>(trimmed).usages.isNotEmpty()
    }.getOrDefault(false)
}

/**
 * Resolves the verb title to display at the top of the Conjugation sheet:
 * uses [WordEntity.lemma] if non-blank and distinct (e.g. `frequentata` -> `frequentare`,
 * `vado` -> `andare`), otherwise falls back to [WordEntity.italianWord].
 */
fun WordEntity.conjugationVerbTitle(): String =
    lemma?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals(italianWord.trim(), ignoreCase = true) }
        ?: italianWord.trim()

/**
 * Counts parsed tenses available in [VerbConjugationEntity.tensesJson] (8 when complete, 0 if invalid).
 */
fun VerbConjugationEntity.availableTenseCount(): Int {
    val trimmed = tensesJson.trim()
    if (trimmed.isEmpty() || trimmed == "{}") return 0
    val parsed = runCatching {
        enrichmentJson.decodeFromString<GeminiTensesDto>(trimmed)
    }.getOrNull() ?: return 0
    val allTenses = listOf(
        parsed.presente,
        parsed.passatoProssimo,
        parsed.imperfetto,
        parsed.futuroSemplice,
        parsed.futuroAnteriore,
        parsed.condizionalePresente,
        parsed.congiuntivoPresente,
        parsed.congiuntivoImperfetto
    )
    return allTenses.count { tense ->
        tense.io.isNotBlank() || tense.tu.isNotBlank() || tense.luiLei.isNotBlank()
    }
}

/**
 * Returns `true` when [WordWithDetails] contains non-empty parsed conjugation data.
 */
fun WordWithDetails.hasConjugation(): Boolean =
    (verbConjugation?.availableTenseCount() ?: 0) > 0

/**
 * Returns `true` when this word should display conjugation access in the Notebook
 * (either it already has conjugation data OR its primary part of speech is `verbo`).
 */
fun WordWithDetails.isEligibleForConjugation(): Boolean =
    hasConjugation() || word.partOfSpeech.equals("verbo", ignoreCase = true)
