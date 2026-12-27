package com.example.italianlearningapp.domain.practice

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.WordSense
import java.util.Locale
import kotlin.math.abs

/**
 * Single normalized semantic sense of an Italian vocabulary entry, pairing one Vietnamese meaning
 * with its optional POS/context tag and matched bilingual example.
 */
data class AtomicSense(
    val meaningVi: String,
    val englishMeaning: String = "",
    val falseFriendNote: String = "",
    val partOfSpeech: String = "",
    val usageContext: String = "",
    val exampleIt: String = "",
    val exampleVi: String = "",
    val isSynthetic: Boolean = false
) {
    /** Concise non-spoiling context tag (e.g., `"Danh từ"`, `"Trang trọng"`). */
    val contextTag: String
        get() = usageContext.trim().ifBlank { AtomicSenseSelector.formatVietnamesePos(partOfSpeech) }
}

/**
 * Result of selecting a single focused sense for an active review or flashcard turn.
 */
data class AtomicSenseSelection(
    val targetSense: AtomicSense,
    val targetIndex: Int,
    val totalSenses: Int,
    val otherSenses: List<AtomicSense>,
    val isAtomicActive: Boolean = totalSenses > 1
) {
    /**
     * Returns a compact, non-spoiling prompt badge (e.g. `"Nghĩa 2/3 • Danh từ"`) strictly when
     * atomic mode is active on a polysemous word (`totalSenses > 1`); returns `null` for
     * single-sense words or when atomic prompts are disabled so the UI stays clutter-free.
     */
    fun buildBadgeLabel(includeContext: Boolean = true): String? {
        if (!isAtomicActive || totalSenses <= 1) return null
        val indexLabel = "Nghĩa ${targetIndex + 1}/$totalSenses"
        val context = if (includeContext) targetSense.contextTag else ""
        return if (context.isNotBlank()) "$indexLabel • $context" else indexLabel
    }
}

/**
 * Pure, deterministic offline sense selector and ambiguity guard for polysemous Italian words.
 */
object AtomicSenseSelector {

    private val json = AiDictionaryService.defaultJson()
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val MEANING_SPLIT_REGEX = Regex("[,;/•|()]+")

    /**
     * Extracts normalized distinct senses from [WordEntity.sensesJson], falling back gracefully
     * to a single synthetic sense built from [WordEntity.meaningVi] + [WordEntity.examplesJson]
     * when `sensesJson` is empty or contains no usable meanings.
     */
    fun extractSenses(word: WordEntity): List<AtomicSense> {
        val rawSenses = runCatching {
            json.decodeFromString<List<WordSense>>(word.sensesJson)
        }.getOrDefault(emptyList())

        val fallbackExamples = decodeExamples(word.examplesJson)
        val firstFallbackExample = fallbackExamples.firstOrNull { it.italian.isNotBlank() }

        val seenMeaningKeys = LinkedHashSet<String>()
        val normalized = mutableListOf<AtomicSense>()

        for (raw in rawSenses) {
            val meaning = raw.meaningVi.trim()
            if (meaning.isEmpty()) continue
            val key = normalizeMeaningPhrase(meaning)
            if (key.isEmpty() || !seenMeaningKeys.add(key)) continue

            normalized += AtomicSense(
                meaningVi = meaning,
                englishMeaning = raw.englishMeaning.trim(),
                falseFriendNote = raw.falseFriendNote.trim(),
                partOfSpeech = raw.partOfSpeech.trim().ifBlank { word.partOfSpeech.trim() },
                usageContext = raw.usageContext.trim(),
                exampleIt = raw.exampleIt.trim(),
                exampleVi = raw.exampleVi.trim(),
                isSynthetic = false
            )
        }

        if (normalized.isEmpty()) {
            val fallbackMeaning = word.meaningVi.trim()
            return listOf(
                AtomicSense(
                    meaningVi = fallbackMeaning,
                    englishMeaning = word.englishMeaning.trim(),
                    partOfSpeech = word.partOfSpeech.trim(),
                    usageContext = "",
                    exampleIt = firstFallbackExample?.italian?.trim().orEmpty(),
                    exampleVi = firstFallbackExample?.vietnamese?.trim().orEmpty(),
                    isSynthetic = true
                )
            )
        }

        // If a single-sense word lacks an inline example inside sensesJson, borrow the word's primary example
        if (normalized.size == 1 && normalized[0].exampleIt.isBlank() && firstFallbackExample != null) {
            return listOf(
                normalized[0].copy(
                    exampleIt = firstFallbackExample.italian.trim(),
                    exampleVi = normalized[0].exampleVi.ifBlank { firstFallbackExample.vietnamese.trim() }
                )
            )
        }

        return normalized
    }

    /**
     * Computes a deterministic review seed combining prior review history and active card index
     * so repeated reviews cycle steadily through every distinct sense of a polysemous word.
     */
    fun computeReviewSeed(
        target: WordWithDetails,
        cardIndex: Int = 0
    ): Int {
        val progress = target.srsProgress
        val totalReviews = progress.rememberCount + progress.forgetCount + progress.repetitions
        return totalReviews + cardIndex
    }

    /**
     * Deterministically selects one focused sense for [word] given [reviewSeed].
     *
     * - When [atomicEnabled] is `false`, returns the combined [WordEntity.meaningVi] with
     *   `isAtomicActive = false` and no secondary sense list.
     * - When `senses.size <= 1`, returns that single sense with `isAtomicActive = false` so
     *   single-sense words never display `"Nghĩa 1/1"` clutter.
     * - When [preferWithExample] is `true`, prefers senses whose `exampleIt` is non-blank (and
     *   satisfies [exampleMatcher] when provided) so Cloze prompts always align 1-to-1 with the
     *   selected sense's meaning and example sentence.
     */
    fun selectSense(
        word: WordEntity,
        reviewSeed: Int = 0,
        preferWithExample: Boolean = false,
        atomicEnabled: Boolean = true,
        exampleMatcher: ((String) -> Boolean)? = null
    ): AtomicSenseSelection {
        if (!atomicEnabled) {
            val fallbackExamples = decodeExamples(word.examplesJson)
            val matchedExample = if (exampleMatcher != null) {
                fallbackExamples.firstOrNull { ex ->
                    ex.italian.isNotBlank() && exampleMatcher(ex.italian)
                }
            } else {
                null
            } ?: fallbackExamples.firstOrNull { it.italian.isNotBlank() }

            return AtomicSenseSelection(
                targetSense = AtomicSense(
                    meaningVi = word.meaningVi.trim(),
                    englishMeaning = word.englishMeaning.trim(),
                    partOfSpeech = word.partOfSpeech.trim(),
                    usageContext = "",
                    exampleIt = matchedExample?.italian?.trim().orEmpty(),
                    exampleVi = matchedExample?.vietnamese?.trim().orEmpty(),
                    isSynthetic = true
                ),
                targetIndex = 0,
                totalSenses = 1,
                otherSenses = emptyList(),
                isAtomicActive = false
            )
        }

        val allSenses = extractSenses(word)
        if (allSenses.size <= 1) {
            val onlySense = allSenses.first()
            return AtomicSenseSelection(
                targetSense = onlySense,
                targetIndex = 0,
                totalSenses = 1,
                otherSenses = emptyList(),
                isAtomicActive = false
            )
        }

        val baseOffset = abs(word.id.toInt() * 31 + reviewSeed)
        val chosenIndex = if (preferWithExample) {
            val eligibleIndices = allSenses.indices.filter { idx ->
                val ex = allSenses[idx].exampleIt
                ex.isNotBlank() && (exampleMatcher?.invoke(ex) ?: true)
            }
            if (eligibleIndices.isNotEmpty()) {
                eligibleIndices[baseOffset % eligibleIndices.size]
            } else {
                baseOffset % allSenses.size
            }
        } else {
            baseOffset % allSenses.size
        }

        val targetSense = allSenses[chosenIndex]
        val otherSenses = allSenses.filterIndexed { idx, _ -> idx != chosenIndex }
        return AtomicSenseSelection(
            targetSense = targetSense,
            targetIndex = chosenIndex,
            totalSenses = allSenses.size,
            otherSenses = otherSenses,
            isAtomicActive = true
        )
    }

    /**
     * Ambiguity guard for Multiple Choice: returns `true` if [candidateWord]'s normalized
     * Vietnamese meaning (either primary [WordEntity.meaningVi] or any of its structured senses)
     * overlaps with any meaning phrase in [protectedSenses].
     */
    fun hasMeaningOverlap(
        protectedSenses: List<AtomicSense>,
        candidateWord: WordEntity
    ): Boolean {
        if (protectedSenses.isEmpty()) return false
        val protectedPhrases = buildSet {
            protectedSenses.forEach { sense ->
                addAll(extractMeaningPhrases(sense.meaningVi))
            }
        }
        if (protectedPhrases.isEmpty()) return false

        val candidatePhrases = collectAllWordMeaningPhrases(candidateWord)
        return candidatePhrases.any { it in protectedPhrases }
    }

    internal fun collectAllWordMeaningPhrases(word: WordEntity): Set<String> = buildSet {
        addAll(extractMeaningPhrases(word.meaningVi))
        extractSenses(word).forEach { sense ->
            addAll(extractMeaningPhrases(sense.meaningVi))
        }
    }

    internal fun extractMeaningPhrases(rawMeaning: String): Set<String> {
        val full = normalizeMeaningPhrase(rawMeaning)
        if (full.isEmpty()) return emptySet()
        val phrases = LinkedHashSet<String>()
        phrases += full
        rawMeaning.split(MEANING_SPLIT_REGEX).forEach { part ->
            val clean = normalizeMeaningPhrase(part)
            if (clean.length >= 2) {
                phrases += clean
            }
        }
        return phrases
    }

    internal fun normalizeMeaningPhrase(raw: String): String = raw
        .trim()
        .replace(WHITESPACE_REGEX, " ")
        .lowercase(Locale.ROOT)

    fun formatVietnamesePos(rawPos: String): String {
        val cleaned = rawPos.trim().lowercase(Locale.ROOT)
        return when {
            cleaned.contains("sostantivo") || cleaned == "noun" || cleaned == "danh từ" -> "Danh từ"
            cleaned.contains("verbo") || cleaned == "verb" || cleaned == "động từ" -> "Động từ"
            cleaned.contains("aggettivo") || cleaned == "adjective" || cleaned == "tính từ" -> "Tính từ"
            cleaned.contains("avverbio") || cleaned == "adverb" || cleaned == "trạng từ" -> "Trạng từ"
            cleaned.contains("espressione") || cleaned.contains("locuzione") || cleaned == "thành ngữ" -> "Thành ngữ"
            cleaned.contains("preposizione") -> "Giới từ"
            cleaned.contains("congiunzione") -> "Liên từ"
            cleaned.contains("pronome") -> "Đại từ"
            else -> rawPos.trim()
        }
    }

    private fun decodeExamples(examplesJson: String): List<BilingualExample> = runCatching {
        json.decodeFromString<List<BilingualExample>>(examplesJson)
    }.getOrDefault(emptyList())
}
