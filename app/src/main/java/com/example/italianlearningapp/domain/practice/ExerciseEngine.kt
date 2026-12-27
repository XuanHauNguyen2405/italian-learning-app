package com.example.italianlearningapp.domain.practice

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.PrepositionUsage
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.GrammaticalGender
import com.example.italianlearningapp.domain.MemoryLevel
import com.example.italianlearningapp.domain.defaultSelectedGender
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.domain.toMemoryLevel
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

/**
 * Persisted study mode determining which exercise formats are presented in `StudyScreen`.
 */
enum class StudyMode(
    val key: String,
    val label: String,
    val description: String
) {
    MIXED(
        key = "mixed",
        label = "Hỗn hợp",
        description = "Tự động chọn thẻ nhớ, trắc nghiệm, mạo từ, biến đổi giống/số, chia động từ, giới từ và gõ điền khuyết theo cấp độ SRS."
    ),
    FLASHCARD_ONLY(
        key = "flashcard_only",
        label = "Chỉ lật thẻ",
        description = "Giữ nguyên trải nghiệm lật thẻ 3D và vuốt trái/phải truyền thống."
    ),
    TYPING_ONLY(
        key = "typing_only",
        label = "Chỉ gõ từ",
        description = "Luyện gõ điền khuyết, chia động từ, điền giới từ và gõ trực tiếp từ tiếng Ý."
    );

    companion object {
        fun fromKey(raw: String?): StudyMode =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: MIXED
    }
}

sealed interface StudyExercise {
    val atomicSenseSelection: AtomicSenseSelection?
        get() = when (this) {
            is MultipleChoice -> senseSelection
            is ArticleReflex -> senseSelection
            is GenderReflex -> senseSelection
            is ClozeTyping -> senseSelection
            is DirectTyping -> senseSelection
            is ConjugationTyping -> senseSelection
            is PrepositionFill -> senseSelection
            Flashcard -> null
        }

    data object Flashcard : StudyExercise

    data class MultipleChoice(
        val promptVietnamese: String,
        val audioText: String,
        val options: List<String>,
        val correctIndex: Int,
        val clozeSentence: String? = null,
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    data class ArticleReflex(
        val cleanWord: String,
        val meaningVietnamese: String,
        val options: List<String> = SINGULAR_DEFINITE_ARTICLES,
        val correctArticle: String,
        val fullWordAudio: String = ItalianWordFormatter.formatWithArticle(correctArticle, cleanWord),
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    data class GenderReflex(
        val baseWord: String,
        val targetLabel: String,
        val expectedAnswer: String,
        val hint: String,
        val meaningVietnamese: String = "",
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    data class ClozeTyping(
        val sentenceWithBlank: String,
        val sentenceVietnamese: String,
        val fullSentenceAudio: String,
        val expectedAnswer: String,
        val hintLetters: String,
        val targetMeaningVietnamese: String = "",
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    data class DirectTyping(
        val promptVietnamese: String,
        val partOfSpeech: String,
        val articleHint: String?,
        val audioText: String,
        val expectedAnswer: String,
        val hintLetters: String,
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    data class ConjugationTyping(
        val infinitive: String,
        val meaningVietnamese: String,
        val tenseName: String,
        val subjectPronoun: String,
        val expectedAnswer: String,
        val spokenAnswer: String,
        val auxiliaryNote: String,
        val verbGroup: String,
        val isIrregular: Boolean,
        val hintLetters: String,
        val tenseMiniForms: List<Pair<String, String>> = emptyList(),
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    data class PrepositionFill(
        val sentenceWithBlank: String,
        val sentenceVietnamese: String,
        val fullSentenceAudio: String,
        val targetWordDisplay: String,
        val expectedPreposition: String,
        val options: List<String>,
        val isTypingInput: Boolean = false,
        val ruleNote: String = "",
        val patternHint: String = "",
        val hintLetters: String = "",
        val senseSelection: AtomicSenseSelection? = null
    ) : StudyExercise

    companion object {
        val SINGULAR_DEFINITE_ARTICLES = listOf("il", "lo", "la", "l'")
    }
}

sealed interface GradeResult {
    val isPass: Boolean

    data object ExactMatch : GradeResult {
        override val isPass: Boolean = true
    }

    data class AccentWarning(val correctForm: String) : GradeResult {
        override val isPass: Boolean = true
    }

    data class Incorrect(val correctForm: String) : GradeResult {
        override val isPass: Boolean = false
    }
}

/**
 * Forgiving offline grader for Italian active-recall typing exercises.
 */
object AnswerGrader {
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val SPACE_AFTER_APOSTROPHE_REGEX = Regex("'\\s+")
    private val COMBINING_DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val GENDER_SLASH_ENDING_REGEX = Regex("(\\p{L}{2,})([aeio])/([aeio])(?!\\p{L})")
    private val GENDER_PAREN_ENDING_REGEX = Regex("(\\p{L}{2,})([aeio])\\s*\\(([aeio])\\)(?!\\p{L})")
    private val WORD_SLASH_ALT_REGEX = Regex("(\\p{L}+)\\s*/\\s*(\\p{L}+)")

    fun grade(
        userInput: String,
        expected: String,
        allowWithoutArticle: Boolean = true
    ): GradeResult {
        val normalizedInput = normalizeForGrading(userInput)
        val displayExpected = cleanDisplayExpected(expected)

        if (normalizedInput.isEmpty() || displayExpected.isEmpty()) {
            return GradeResult.Incorrect(displayExpected)
        }

        val acceptedForms = buildAcceptedForms(
            expected = displayExpected,
            allowWithoutArticle = allowWithoutArticle
        )

        // 1. Exact match against expected (or bare word if article tolerance enabled)
        if (normalizedInput in acceptedForms) {
            return GradeResult.ExactMatch
        }

        // Also allow user to include a phonologically valid article when expected is bare word
        val strippedInputCandidate = extractArticleTolerantInput(
            normalizedInput = normalizedInput,
            allowWithoutArticle = allowWithoutArticle
        )
        if (strippedInputCandidate != null && strippedInputCandidate in acceptedForms) {
            return GradeResult.ExactMatch
        }

        // 2. Diacritic-insensitive match -> PASS with warm AccentWarning
        val accentlessAccepted = acceptedForms.map { stripItalianAccents(it) }.toSet()
        val accentlessInput = stripItalianAccents(normalizedInput)
        if (accentlessInput in accentlessAccepted) {
            return GradeResult.AccentWarning(displayExpected)
        }
        if (strippedInputCandidate != null &&
            stripItalianAccents(strippedInputCandidate) in accentlessAccepted
        ) {
            return GradeResult.AccentWarning(displayExpected)
        }

        return GradeResult.Incorrect(displayExpected)
    }

    /**
     * Grades an Italian verb conjugation response, gracefully accepting gendered compound
     * participles such as `"sono andato/a"` or `"sono andato (a)"` when the learner types
     * `"sono andato"`, `"sono andata"`, or the full normalized form, while preserving forgiving
     * accent warnings (e.g. `"rendero"` -> [GradeResult.AccentWarning]).
     */
    fun gradeConjugation(
        userInput: String,
        expected: String
    ): GradeResult {
        val normalizedInput = normalizeForGrading(userInput)
        val displayExpected = cleanDisplayExpected(expected)

        if (normalizedInput.isEmpty() || displayExpected.isEmpty()) {
            return GradeResult.Incorrect(displayExpected)
        }

        val acceptedForms = expandConjugationAcceptedForms(displayExpected)
        if (normalizedInput in acceptedForms) {
            return GradeResult.ExactMatch
        }

        val accentlessAccepted = acceptedForms.map { stripItalianAccents(it) }.toSet()
        if (stripItalianAccents(normalizedInput) in accentlessAccepted) {
            return GradeResult.AccentWarning(displayExpected)
        }

        return GradeResult.Incorrect(displayExpected)
    }

    /**
     * Returns the primary natural spoken form of a stored conjugation (e.g. `"sono andato/a"` ->
     * `"sono andato"`, `"sono andato (a)"` -> `"sono andato"`) so TTS never reads punctuation aloud.
     */
    internal fun primaryConjugationSpokenForm(raw: String): String {
        val cleaned = cleanDisplayExpected(raw)
        val afterSlash = GENDER_SLASH_ENDING_REGEX.replace(cleaned) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        }
        val afterParen = GENDER_PAREN_ENDING_REGEX.replace(afterSlash) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}"
        }
        return afterParen.substringBefore("/").trim().ifEmpty { cleaned }
    }

    internal fun expandConjugationAcceptedForms(expected: String): Set<String> {
        val forms = LinkedHashSet<String>()
        val normalizedBase = normalizeForGrading(expected)
        if (normalizedBase.isEmpty()) return forms
        forms += normalizedBase

        // Queue-based expansion handles compound forms with slashes/parentheses cleanly
        val queue = ArrayDeque<String>()
        queue.add(normalizedBase)

        while (queue.isNotEmpty() && forms.size < 16) {
            val current = queue.removeFirst()

            // 1. Gendered slash suffix: e.g. "sono andato/a" -> "sono andato", "sono andata"
            val slashGenderMatch = GENDER_SLASH_ENDING_REGEX.find(current)
            if (slashGenderMatch != null) {
                val stem = slashGenderMatch.groupValues[1]
                val firstEnding = slashGenderMatch.groupValues[2]
                val secondEnding = slashGenderMatch.groupValues[3]
                val firstVariant = current.replaceRange(slashGenderMatch.range, "$stem$firstEnding")
                val secondVariant = current.replaceRange(slashGenderMatch.range, "$stem$secondEnding")
                if (forms.add(firstVariant)) queue.add(firstVariant)
                if (forms.add(secondVariant)) queue.add(secondVariant)
                continue
            }

            // 2. Gendered parenthetical suffix: e.g. "sono andato (a)" / "sono andato(a)"
            val parenGenderMatch = GENDER_PAREN_ENDING_REGEX.find(current)
            if (parenGenderMatch != null) {
                val stem = parenGenderMatch.groupValues[1]
                val firstEnding = parenGenderMatch.groupValues[2]
                val secondEnding = parenGenderMatch.groupValues[3]
                val firstVariant = normalizeForGrading(
                    current.replaceRange(parenGenderMatch.range, "$stem$firstEnding")
                )
                val secondVariant = normalizeForGrading(
                    current.replaceRange(parenGenderMatch.range, "$stem$secondEnding")
                )
                if (forms.add(firstVariant)) queue.add(firstVariant)
                if (forms.add(secondVariant)) queue.add(secondVariant)
                continue
            }

            // 3. Word-level slash alternatives: e.g. "devo / debbo" or "sono andato/andata"
            val wordSlashMatch = WORD_SLASH_ALT_REGEX.find(current)
            if (wordSlashMatch != null) {
                val firstWord = wordSlashMatch.groupValues[1]
                val secondWord = wordSlashMatch.groupValues[2]
                val firstVariant = normalizeForGrading(
                    current.replaceRange(wordSlashMatch.range, firstWord)
                )
                val secondVariant = normalizeForGrading(
                    current.replaceRange(wordSlashMatch.range, secondWord)
                )
                if (forms.add(firstVariant)) queue.add(firstVariant)
                if (forms.add(secondVariant)) queue.add(secondVariant)
            }
        }

        return forms
    }

    private fun cleanDisplayExpected(expected: String): String = expected
        .replace('’', '\'')
        .replace('‘', '\'')
        .trim()
        .replace(WHITESPACE_REGEX, " ")
        .replace(SPACE_AFTER_APOSTROPHE_REGEX, "'")

    private fun buildAcceptedForms(
        expected: String,
        allowWithoutArticle: Boolean
    ): Set<String> {
        val forms = LinkedHashSet<String>()
        val normalizedExpected = normalizeForGrading(expected)
        if (normalizedExpected.isNotEmpty()) {
            forms += normalizedExpected
        }
        if (allowWithoutArticle) {
            val bareExpected = normalizeForGrading(ItalianWordFormatter.stripLeadingArticles(expected))
            if (bareExpected.isNotEmpty()) {
                forms += bareExpected
            }
        }
        return forms
    }

    /**
     * When [allowWithoutArticle] is true and the user typed a phonologically valid article + bare word
     * (e.g., `"l'impasto"` for expected `"impasto"`), returns the bare word for comparison.
     */
    private fun extractArticleTolerantInput(
        normalizedInput: String,
        allowWithoutArticle: Boolean
    ): String? {
        if (!allowWithoutArticle) return null
        val (article, bareWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = normalizedInput,
            rawArticle = null
        )
        if (article.isNullOrBlank() || bareWord.isEmpty()) return null
        // Confirm the user actually wrote a valid leading article rather than random words
        val reconstructed = normalizeForGrading(ItalianWordFormatter.formatWithArticle(article, bareWord))
        return if (reconstructed == normalizedInput) {
            normalizeForGrading(bareWord)
        } else {
            null
        }
    }

    internal fun normalizeForGrading(raw: String): String = raw
        .replace('’', '\'')
        .replace('‘', '\'')
        .replace('`', '\'')
        .trim()
        .replace(WHITESPACE_REGEX, " ")
        .replace(SPACE_AFTER_APOSTROPHE_REGEX, "'")
        .lowercase(Locale.ITALIAN)

    internal fun stripItalianAccents(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_DIACRITICS_REGEX, "")
}

/**
 * Pure, 100% offline active-recall exercise generator driven solely by Room word data.
 */
object ExerciseEngine {

    private val json = AiDictionaryService.defaultJson()
    private val SINGULAR_ARTICLE_SET = setOf("il", "lo", "la", "l'")

    private val SIMPLE_PREPOSITIONS = listOf("a", "di", "da", "in", "con", "su", "per", "tra", "fra")
    private val SIMPLE_PREPOSITION_SET = SIMPLE_PREPOSITIONS.toSet()

    private val ARTICULATED_BY_BASE: Map<String, List<String>> = mapOf(
        "a" to listOf("al", "allo", "alla", "all'", "ai", "agli", "alle"),
        "di" to listOf("del", "dello", "della", "dell'", "dei", "degli", "delle"),
        "da" to listOf("dal", "dallo", "dalla", "dall'", "dai", "dagli", "dalle"),
        "in" to listOf("nel", "nello", "nella", "nell'", "nei", "negli", "nelle"),
        "su" to listOf("sul", "sullo", "sulla", "sull'", "sui", "sugli", "sulle"),
        "con" to listOf("col", "coi")
    )

    // Groups articulated prepositions by article agreement slot so distractors stay grammatically coherent
    private val ARTICULATED_SLOT_GROUPS: List<List<String>> = listOf(
        listOf("al", "del", "dal", "nel", "sul", "col"),
        listOf("allo", "dello", "dallo", "nello", "sullo"),
        listOf("alla", "della", "dalla", "nella", "sulla"),
        listOf("all'", "dell'", "dall'", "nell'", "sull'"),
        listOf("ai", "dei", "dai", "nei", "sui", "coi"),
        listOf("agli", "degli", "dagli", "negli", "sugli"),
        listOf("alle", "delle", "dalle", "nelle", "sulle")
    )

    private val ARTICULATED_TO_BASE: Map<String, String> = buildMap {
        ARTICULATED_BY_BASE.forEach { (base, forms) ->
            forms.forEach { put(it, base) }
        }
    }

    private val ALL_RECOGNIZED_PREPOSITIONS: Set<String> =
        SIMPLE_PREPOSITION_SET + ARTICULATED_TO_BASE.keys + setOf("ad", "d'")

    private data class TenseSpec(
        val jsonKey: String,
        val displayName: String,
        val tier: Int // 1 = core (Presente/Passato prossimo), 2 = intermediate, 3 = advanced
    )

    private val TENSE_SPECS = listOf(
        TenseSpec("presente", "Presente", tier = 1),
        TenseSpec("passato_prossimo", "Passato prossimo", tier = 1),
        TenseSpec("imperfetto", "Imperfetto", tier = 2),
        TenseSpec("futuro_semplice", "Futuro semplice", tier = 2),
        TenseSpec("condizionale_presente", "Condizionale presente", tier = 2),
        TenseSpec("congiuntivo_presente", "Congiuntivo presente", tier = 3),
        TenseSpec("futuro_anteriore", "Futuro anteriore", tier = 3),
        TenseSpec("congiuntivo_imperfetto", "Congiuntivo imperfetto", tier = 3)
    )

    private val PERSON_SPECS: List<Pair<String, String>> = listOf(
        "io" to "io",
        "tu" to "tu",
        "lui_lei" to "lui/lei",
        "noi" to "noi",
        "voi" to "voi",
        "loro" to "loro"
    )

    /**
     * Picks up to [limit] words for Quick Practice, prioritizing lowest SRS memory levels
     * and most frequently / recently missed words.
     */
    fun selectQuickPracticeWords(
        allWords: List<WordWithDetails>,
        limit: Int = 5
    ): List<WordWithDetails> {
        if (allWords.isEmpty() || limit <= 0) return emptyList()
        return allWords
            .sortedWith(
                compareBy<WordWithDetails> { it.srsProgress.toMemoryLevel().levelNumber }
                    .thenByDescending { it.srsProgress.forgetCount - it.srsProgress.rememberCount }
                    .thenByDescending { it.srsProgress.forgetCount }
                    .thenByDescending { it.srsProgress.lastReviewedAt ?: 0L }
                    .thenBy { it.srsProgress.nextReviewAt }
            )
            .take(limit)
    }

    /**
     * Generates a lightweight, approachable early-retrieval primer exercise for brand-new words
     * just added by the learner. Alternates quick Multiple Choice (when enough distractors exist)
     * and hinted Direct Typing so freshly added words are reinforced immediately without heavy
     * multi-tense drills.
     */
    fun generatePrimerExercise(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        sessionIndex: Int = 0,
        random: Random = Random.Default,
        atomicSensePrompts: Boolean = true
    ): StudyExercise {
        val reviewSeed = AtomicSenseSelector.computeReviewSeed(target, cardIndex = sessionIndex)
        val multipleChoice = buildMultipleChoice(
            target = target,
            allWords = allWords,
            random = random,
            reviewSeed = reviewSeed,
            atomicSensePrompts = atomicSensePrompts
        )
        val preferMultipleChoice = sessionIndex % 2 == 0
        return if (preferMultipleChoice && multipleChoice != null) {
            multipleChoice
        } else {
            buildDirectTyping(
                word = target.word,
                reviewSeed = reviewSeed,
                atomicSensePrompts = atomicSensePrompts
            )
        }
    }

    /**
     * Generates an active-recall exercise for [target] according to [mode], SRS level,
     * [sessionIndex], and available offline data in [allWords].
     */
    fun generateExercise(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        mode: StudyMode,
        isPracticeOnly: Boolean = false,
        sessionIndex: Int = 0,
        random: Random = Random.Default,
        atomicSensePrompts: Boolean = true,
        facetStates: Map<String, com.example.italianlearningapp.data.local.WordFacetEntity> = emptyMap()
    ): StudyExercise {
        return when (mode) {
            StudyMode.FLASHCARD_ONLY -> StudyExercise.Flashcard

            StudyMode.TYPING_ONLY -> generateTypingOnlyExercise(
                target = target,
                sessionIndex = sessionIndex,
                random = random,
                atomicSensePrompts = atomicSensePrompts
            )

            StudyMode.MIXED -> generateMixedExercise(
                target = target,
                allWords = allWords,
                isPracticeOnly = isPracticeOnly,
                sessionIndex = sessionIndex,
                random = random,
                atomicSensePrompts = atomicSensePrompts,
                facetStates = facetStates
            )
        }
    }

    private fun generateTypingOnlyExercise(
        target: WordWithDetails,
        sessionIndex: Int,
        random: Random,
        atomicSensePrompts: Boolean
    ): StudyExercise {
        val reviewSeed = AtomicSenseSelector.computeReviewSeed(target, cardIndex = sessionIndex)
        val candidates = buildList<StudyExercise> {
            add(
                buildClozeOrDirectTyping(
                    word = target.word,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )
            )
            buildConjugationTyping(
                target = target,
                sessionIndex = sessionIndex,
                atomicSensePrompts = atomicSensePrompts
            )?.let { add(it) }
            buildPrepositionFill(
                word = target.word,
                isTypingInput = true,
                sessionIndex = sessionIndex,
                random = random,
                reviewSeed = reviewSeed,
                atomicSensePrompts = atomicSensePrompts
            )?.let { add(it) }
        }
        if (candidates.size == 1) return candidates.first()
        val pickIndex = rotationIndex(target, sessionIndex) % candidates.size
        return candidates[pickIndex]
    }

    private fun generateMixedExercise(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        isPracticeOnly: Boolean,
        sessionIndex: Int,
        random: Random,
        atomicSensePrompts: Boolean,
        facetStates: Map<String, com.example.italianlearningapp.data.local.WordFacetEntity> = emptyMap()
    ): StudyExercise {
        val level = target.srsProgress.toMemoryLevel()
        val hasBeenSeen = hasCardBeenSeen(target)
        val reviewSeed = AtomicSenseSelector.computeReviewSeed(target, cardIndex = sessionIndex)

        // Facet-driven prioritization for non-practice MIXED reviews of words seen at least once:
        // prefer unmastered skill facets (conjugation, preposition, article/gender, cloze sense)
        // over repeating passive Flashcard/MultipleChoice when MEANING is already mastered.
        if (!isPracticeOnly && hasBeenSeen && facetStates.isNotEmpty()) {
            val mastery = com.example.italianlearningapp.domain.MasteryEvaluator.evaluate(
                item = target,
                facetStates = facetStates
            )
            val meaningMastered = facetStates[com.example.italianlearningapp.domain.MasteryEvaluator.FACET_MEANING]?.isMastered == true
            val missingNonMeaning = mastery.missingFacets.filter {
                it != com.example.italianlearningapp.domain.MasteryEvaluator.FACET_MEANING
            }
            if (meaningMastered && missingNonMeaning.isNotEmpty()) {
                val chosenFacet = missingNonMeaning[rotationIndex(target, sessionIndex) % missingNonMeaning.size]
                val targetedExercise = buildExerciseForFacet(
                    facetKey = chosenFacet,
                    target = target,
                    sessionIndex = sessionIndex,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )
                if (targetedExercise != null) {
                    return targetedExercise
                }
            }
        }

        if (isPracticeOnly) {
            val interactiveCandidates = buildList<StudyExercise> {
                buildConjugationTyping(
                    target = target,
                    sessionIndex = sessionIndex,
                    atomicSensePrompts = atomicSensePrompts
                )?.let { add(it) }
                buildPrepositionFill(
                    word = target.word,
                    isTypingInput = false,
                    sessionIndex = sessionIndex,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )?.let { add(it) }
                buildArticleReflex(
                    word = target.word,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )?.let { add(it) }
                buildGenderReflex(
                    word = target.word,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )?.let { add(it) }
                buildClozeTyping(
                    word = target.word,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )?.let { add(it) }
                buildMultipleChoice(
                    target = target,
                    allWords = allWords,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )?.let { add(it) }
            }
            if (interactiveCandidates.isNotEmpty()) {
                val pickIndex = rotationIndex(target, sessionIndex) % interactiveCandidates.size
                return interactiveCandidates[pickIndex]
            }
            return buildDirectTyping(
                word = target.word,
                reviewSeed = reviewSeed,
                atomicSensePrompts = atomicSensePrompts
            )
        }

        return when (level) {
            MemoryLevel.LEVEL_1 -> {
                val multipleChoice = buildMultipleChoice(
                    target = target,
                    allWords = allWords,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )
                if (hasBeenSeen) {
                    val level1SeenCandidates = buildList<StudyExercise> {
                        multipleChoice?.let { add(it) }
                        buildPrepositionFill(
                            word = target.word,
                            isTypingInput = false,
                            sessionIndex = sessionIndex,
                            random = random,
                            reviewSeed = reviewSeed,
                            atomicSensePrompts = atomicSensePrompts
                        )?.let { add(it) }
                        buildConjugationTyping(
                            target = target,
                            sessionIndex = sessionIndex,
                            atomicSensePrompts = atomicSensePrompts
                        )?.let { add(it) }
                    }
                    if (level1SeenCandidates.isNotEmpty()) {
                        level1SeenCandidates[rotationIndex(target, sessionIndex) % level1SeenCandidates.size]
                    } else {
                        StudyExercise.Flashcard
                    }
                } else if (multipleChoice != null && random.nextBoolean()) {
                    multipleChoice
                } else {
                    StudyExercise.Flashcard
                }
            }

            MemoryLevel.LEVEL_2 -> {
                val level2Candidates = buildList<StudyExercise> {
                    buildArticleReflex(
                        word = target.word,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    )?.let { add(it) }
                    buildGenderReflex(
                        word = target.word,
                        random = random,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    )?.let { add(it) }
                    if (hasBeenSeen) {
                        buildConjugationTyping(
                            target = target,
                            sessionIndex = sessionIndex,
                            atomicSensePrompts = atomicSensePrompts
                        )?.let { add(it) }
                        buildPrepositionFill(
                            word = target.word,
                            isTypingInput = false,
                            sessionIndex = sessionIndex,
                            random = random,
                            reviewSeed = reviewSeed,
                            atomicSensePrompts = atomicSensePrompts
                        )?.let { add(it) }
                    }
                    buildClozeMultipleChoice(
                        target = target,
                        allWords = allWords,
                        random = random,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    )?.let { add(it) }
                }
                if (level2Candidates.isNotEmpty()) {
                    level2Candidates[rotationIndex(target, sessionIndex) % level2Candidates.size]
                } else {
                    buildMultipleChoice(
                        target = target,
                        allWords = allWords,
                        random = random,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    ) ?: buildClozeOrDirectTyping(
                        word = target.word,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    )
                }
            }

            MemoryLevel.LEVEL_3,
            MemoryLevel.LEVEL_4,
            MemoryLevel.LEVEL_5 -> {
                val advancedCandidates = buildList<StudyExercise> {
                    add(
                        buildClozeOrDirectTyping(
                            word = target.word,
                            reviewSeed = reviewSeed,
                            atomicSensePrompts = atomicSensePrompts
                        )
                    )
                    buildConjugationTyping(
                        target = target,
                        sessionIndex = sessionIndex,
                        atomicSensePrompts = atomicSensePrompts
                    )?.let { add(it) }
                    buildPrepositionFill(
                        word = target.word,
                        isTypingInput = false,
                        sessionIndex = sessionIndex,
                        random = random,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    )?.let { add(it) }
                }
                if (advancedCandidates.size == 1) {
                    advancedCandidates.first()
                } else {
                    advancedCandidates[rotationIndex(target, sessionIndex) % advancedCandidates.size]
                }
            }
        }
    }

    private fun buildExerciseForFacet(
        facetKey: String,
        target: WordWithDetails,
        sessionIndex: Int,
        random: Random,
        reviewSeed: Int,
        atomicSensePrompts: Boolean
    ): StudyExercise? {
        return when {
            facetKey.startsWith(com.example.italianlearningapp.domain.MasteryEvaluator.FACET_CONJ_PREFIX) -> {
                val tenseDisplay = com.example.italianlearningapp.domain.MasteryEvaluator.tenseDisplayNameForFacet(facetKey)
                buildConjugationTyping(
                    target = target,
                    sessionIndex = sessionIndex,
                    atomicSensePrompts = atomicSensePrompts,
                    preferredTenseName = tenseDisplay
                )
            }
            facetKey == com.example.italianlearningapp.domain.MasteryEvaluator.FACET_PREPOSITION -> {
                buildPrepositionFill(
                    word = target.word,
                    isTypingInput = false,
                    sessionIndex = sessionIndex,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )
            }
            facetKey == com.example.italianlearningapp.domain.MasteryEvaluator.FACET_ARTICLE_GENDER -> {
                buildArticleReflex(
                    word = target.word,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                ) ?: buildGenderReflex(
                    word = target.word,
                    random = random,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )
            }
            facetKey.startsWith(com.example.italianlearningapp.domain.MasteryEvaluator.FACET_SENSE_PREFIX) -> {
                val senseIdx = facetKey
                    .removePrefix(com.example.italianlearningapp.domain.MasteryEvaluator.FACET_SENSE_PREFIX)
                    .toIntOrNull()
                if (senseIdx != null) {
                    buildClozeTyping(
                        word = target.word,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = true,
                        preferredSenseIndex = senseIdx
                    ) ?: buildDirectTyping(
                        word = target.word,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = true
                    )
                } else {
                    buildClozeTyping(
                        word = target.word,
                        reviewSeed = reviewSeed,
                        atomicSensePrompts = atomicSensePrompts
                    )
                }
            }
            facetKey == com.example.italianlearningapp.domain.MasteryEvaluator.FACET_CLOZE_CONTEXT -> {
                buildClozeTyping(
                    word = target.word,
                    reviewSeed = reviewSeed,
                    atomicSensePrompts = atomicSensePrompts
                )
            }
            else -> null
        }
    }

    /**
     * Builds an offline Italian verb conjugation typing drill from [VerbConjugationEntity] data.
     * Deterministically chooses tense and pronoun based on card history, SRS level, and [sessionIndex].
     * When [preferredTenseName] matches an available tense, targets that exact tense (used for facet mastery).
     */
    fun buildConjugationTyping(
        target: WordWithDetails,
        sessionIndex: Int = 0,
        atomicSensePrompts: Boolean = true,
        preferredTenseName: String? = null
    ): StudyExercise.ConjugationTyping? {
        val word = target.word
        val isVerb = word.partOfSpeech.trim().lowercase(Locale.ROOT).contains("verbo")
        val conjugation = target.verbConjugation ?: return null
        if (!isVerb || conjugation.tensesJson.isBlank()) return null

        val parsedTenses = parseConjugationTenses(conjugation.tensesJson)
        if (parsedTenses.isEmpty()) return null

        val level = target.srsProgress.toMemoryLevel()
        val reviewCount = target.srsProgress.rememberCount +
            target.srsProgress.forgetCount +
            target.srsProgress.repetitions

        // Favor Presente / Passato prossimo for lower levels; mix Imperfetto / Futuro / Condizionale at higher levels
        val preferredTenses = when {
            !preferredTenseName.isNullOrBlank() -> {
                parsedTenses.filter {
                    it.spec.displayName.equals(preferredTenseName.trim(), ignoreCase = true)
                }.ifEmpty { parsedTenses }
            }
            level.levelNumber <= 2 && reviewCount < 3 -> {
                parsedTenses.filter { it.spec.tier == 1 }.ifEmpty { parsedTenses }
            }
            level.levelNumber <= 3 -> {
                parsedTenses.filter { it.spec.tier <= 2 }.ifEmpty { parsedTenses }
            }
            else -> {
                parsedTenses.filter { it.spec.tier <= 3 }.ifEmpty { parsedTenses }
            }
        }

        val seed = rotationIndex(target, sessionIndex)
        val chosenTense = preferredTenses[seed % preferredTenses.size]
        val validPersons = chosenTense.personForms.filter { (_, form) -> form.isNotBlank() }
        if (validPersons.isEmpty()) return null

        val personIndex = abs(seed / preferredTenses.size + sessionIndex) % validPersons.size
        val (pronounLabel, rawExpectedForm) = validPersons[personIndex]
        val expectedForm = rawExpectedForm.trim()
        val spokenForm = AnswerGrader.primaryConjugationSpokenForm(expectedForm)

        val infinitive = word.lemma?.trim()?.takeIf { it.isNotEmpty() }
            ?: ItalianWordFormatter.stripLeadingArticles(word.italianWord).trim()
                .ifEmpty { word.italianWord.trim() }

        val auxParts = buildList {
            val aux = conjugation.auxiliaryVerb.trim()
            if (aux.isNotEmpty()) add("Trợ động từ: $aux")
            val pp = conjugation.pastParticiple.trim()
            if (pp.isNotEmpty()) add("Phân từ: $pp")
            val group = conjugation.verbGroup.trim()
            if (group.isNotEmpty()) {
                val irregularTag = if (conjugation.isIrregular) " (bất quy tắc)" else ""
                add("Nhóm $group$irregularTag")
            } else if (conjugation.isIrregular) {
                add("Động từ bất quy tắc")
            }
        }

        val reviewSeed = AtomicSenseSelector.computeReviewSeed(target, cardIndex = sessionIndex)
        val senseSelection = AtomicSenseSelector.selectSense(
            word = word,
            reviewSeed = reviewSeed,
            preferWithExample = false,
            atomicEnabled = atomicSensePrompts
        )

        return StudyExercise.ConjugationTyping(
            infinitive = infinitive,
            meaningVietnamese = senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() },
            tenseName = chosenTense.spec.displayName,
            subjectPronoun = pronounLabel,
            expectedAnswer = expectedForm,
            spokenAnswer = spokenForm,
            auxiliaryNote = auxParts.joinToString(" • "),
            verbGroup = conjugation.verbGroup.trim(),
            isIrregular = conjugation.isIrregular,
            hintLetters = buildProgressiveHint(spokenForm, revealedCount = 1),
            tenseMiniForms = validPersons,
            senseSelection = senseSelection
        )
    }

    /**
     * Builds an offline Italian preposition reflex/typing exercise from [WordEntity.prepositionGuideJson].
     * Returns `null` if no usage produces an unambiguous preposition blank so callers can fall back safely.
     */
    fun buildPrepositionFill(
        word: WordEntity,
        isTypingInput: Boolean = false,
        sessionIndex: Int = 0,
        random: Random = Random.Default,
        reviewSeed: Int = sessionIndex,
        atomicSensePrompts: Boolean = true
    ): StudyExercise.PrepositionFill? {
        val guide = decodePrepositionGuide(word.prepositionGuideJson) ?: return null
        val (_, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        val anchorToken = word.lemma?.trim()?.takeIf { it.isNotEmpty() } ?: cleanWord

        val validMatches = guide.usages.mapNotNull { usage ->
            buildPrepositionCandidateForUsage(
                usage = usage,
                guide = guide,
                anchorWord = anchorToken
            )
        }
        if (validMatches.isEmpty()) return null

        val seed = abs(word.id.toInt() * 17 + sessionIndex)
        val chosen = validMatches[seed % validMatches.size]
        val options = buildPrepositionOptions(
            expectedPreposition = chosen.expectedPreposition,
            guide = guide,
            random = random
        )
        if (options.size < 4) return null

        val ruleParts = buildList {
            if (chosen.usage.pattern.isNotBlank()) add(chosen.usage.pattern.trim())
            val detail = chosen.usage.whenToUse.trim().ifBlank { chosen.usage.meaningVi.trim() }
            if (detail.isNotBlank()) add(detail)
        }
        val contrastTip = guide.contrastTip.trim()
        val combinedRuleNote = buildString {
            if (ruleParts.isNotEmpty()) append(ruleParts.joinToString(" — "))
            if (contrastTip.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("💡 $contrastTip")
            }
        }

        val senseSelection = AtomicSenseSelector.selectSense(
            word = word,
            reviewSeed = reviewSeed,
            preferWithExample = false,
            atomicEnabled = atomicSensePrompts
        )

        return StudyExercise.PrepositionFill(
            sentenceWithBlank = chosen.sentenceWithBlank,
            sentenceVietnamese = chosen.usage.exampleVi.trim()
                .ifBlank { chosen.usage.meaningVi.trim() }
                .ifBlank { senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() } },
            fullSentenceAudio = chosen.fullSentence,
            targetWordDisplay = formatWord(word),
            expectedPreposition = chosen.expectedPreposition,
            options = options,
            isTypingInput = isTypingInput,
            ruleNote = combinedRuleNote,
            patternHint = chosen.usage.pattern.trim(),
            hintLetters = buildProgressiveHint(chosen.expectedPreposition, revealedCount = 1),
            senseSelection = senseSelection
        )
    }

    internal data class PrepositionMaskMatch(
        val sentenceWithBlank: String,
        val expectedPreposition: String,
        val fullSentence: String
    )

    internal fun maskPrepositionInSentence(
        sentence: String,
        declaredPreposition: String,
        anchorWord: String? = null
    ): PrepositionMaskMatch? {
        val normalizedSentence = sentence
            .replace('’', '\'')
            .replace('‘', '\'')
            .trim()
        if (normalizedSentence.isEmpty()) return null

        val primaryToken = extractPrimaryPrepositionToken(declaredPreposition) ?: return null
        val candidateTokens = buildTargetPrepositionCandidates(primaryToken)
        if (candidateTokens.isEmpty()) return null

        val anchorIndex = findAnchorPosition(normalizedSentence, anchorWord)
        val allMatches = mutableListOf<MatchResult>()

        for (token in candidateTokens) {
            val regex = buildPrepositionBoundaryRegex(token)
            regex.findAll(normalizedSentence).forEach { match ->
                allMatches += match
            }
        }
        if (allMatches.isEmpty()) return null

        // Pick the match closest after the target word/verb if anchor is found; otherwise earliest match
        val bestMatch = if (anchorIndex >= 0) {
            allMatches
                .filter { it.range.first > anchorIndex }
                .minByOrNull { it.range.first - anchorIndex }
                ?: allMatches.minByOrNull { it.range.first }
        } else {
            allMatches.minByOrNull { it.range.first }
        } ?: return null

        val matchedPrep = bestMatch.value.lowercase(Locale.ITALIAN)
        val replacement = if (matchedPrep.endsWith("'")) "______ " else "______"
        val masked = normalizedSentence.replaceRange(bestMatch.range, replacement)
            .replace(Regex("\\s{2,}"), " ")
            .trim()

        return PrepositionMaskMatch(
            sentenceWithBlank = masked,
            expectedPreposition = matchedPrep,
            fullSentence = normalizedSentence
        )
    }

    internal fun buildPrepositionOptions(
        expectedPreposition: String,
        guide: PrepositionGuide? = null,
        random: Random = Random.Default
    ): List<String> {
        val normalizedExpected = expectedPreposition
            .replace('’', '\'')
            .trim()
            .lowercase(Locale.ITALIAN)
        if (normalizedExpected.isEmpty()) return emptyList()

        val articulatedGroup = ARTICULATED_SLOT_GROUPS.firstOrNull { normalizedExpected in it }
        val guideBaseTokens = guide?.usages
            ?.mapNotNull { extractPrimaryPrepositionToken(it.preposition) }
            ?.map { ARTICULATED_TO_BASE[it] ?: it }
            ?.distinct()
            .orEmpty()

        val distractorPool = if (articulatedGroup != null) {
            // Prioritize articulated forms corresponding to contrasting prepositions in this word's guide
            val preferredFromGuide = guideBaseTokens.mapNotNull { base ->
                articulatedGroup.firstOrNull { candidate ->
                    candidate != normalizedExpected && ARTICULATED_TO_BASE[candidate] == base
                }
            }
            val remainingInGroup = articulatedGroup.filter { candidate ->
                candidate != normalizedExpected && candidate !in preferredFromGuide
            }.shuffled(random)
            preferredFromGuide + remainingInGroup
        } else {
            val excludedSynonyms = when (normalizedExpected) {
                "tra" -> setOf("tra", "fra")
                "fra" -> setOf("tra", "fra")
                "ad" -> setOf("ad", "a")
                "d'" -> setOf("d'", "di")
                else -> setOf(normalizedExpected)
            }
            val preferredFromGuide = guideBaseTokens.filter { base ->
                base in SIMPLE_PREPOSITION_SET && base !in excludedSynonyms
            }
            val remainingSimple = SIMPLE_PREPOSITIONS.filter { candidate ->
                candidate !in excludedSynonyms && candidate !in preferredFromGuide
            }.shuffled(random)
            preferredFromGuide + remainingSimple
        }

        val distinctDistractors = distractorPool
            .distinct()
            .filter { it != normalizedExpected }
            .take(3)
        if (distinctDistractors.size < 3) return emptyList()

        return (listOf(normalizedExpected) + distinctDistractors).shuffled(random)
    }

    fun buildMultipleChoice(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        random: Random = Random.Default,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true
    ): StudyExercise.MultipleChoice? {
        val targetDisplay = formatWord(target.word)
        val targetKey = ItalianWordFormatter.normalizeComparisonKey(target.word.italianWord)
        if (targetDisplay.isBlank() || targetKey.isEmpty()) return null

        val senseSelection = AtomicSenseSelector.selectSense(
            word = target.word,
            reviewSeed = reviewSeed,
            preferWithExample = false,
            atomicEnabled = atomicSensePrompts
        )
        val protectedSenses = if (atomicSensePrompts) {
            listOf(senseSelection.targetSense) + senseSelection.otherSenses
        } else {
            emptyList()
        }

        val distractors = pickDistractors(
            target = target.word,
            allWords = allWords,
            count = 3,
            random = random,
            protectedSenses = protectedSenses
        )
        if (distractors.size < 3) return null

        val options = (listOf(targetDisplay) + distractors).shuffled(random)
        val correctIndex = options.indexOf(targetDisplay)
        if (correctIndex < 0) return null

        return StudyExercise.MultipleChoice(
            promptVietnamese = senseSelection.targetSense.meaningVi.ifBlank { target.word.meaningVi.trim() },
            audioText = targetDisplay,
            options = options,
            correctIndex = correctIndex,
            senseSelection = senseSelection
        )
    }

    fun buildClozeMultipleChoice(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        random: Random = Random.Default,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true
    ): StudyExercise.MultipleChoice? {
        val cloze = buildClozeTyping(
            word = target.word,
            reviewSeed = reviewSeed,
            atomicSensePrompts = atomicSensePrompts
        ) ?: return null
        val protectedSenses = if (atomicSensePrompts) {
            cloze.senseSelection?.let { listOf(it.targetSense) + it.otherSenses }.orEmpty()
        } else {
            emptyList()
        }
        val distractors = pickDistractors(
            target = target.word,
            allWords = allWords,
            count = 3,
            random = random,
            excludeAnswer = cloze.expectedAnswer,
            protectedSenses = protectedSenses
        )
        if (distractors.size < 3) return null

        val options = (listOf(cloze.expectedAnswer) + distractors).shuffled(random)
        val correctIndex = options.indexOf(cloze.expectedAnswer)
        if (correctIndex < 0) return null

        return StudyExercise.MultipleChoice(
            promptVietnamese = cloze.targetMeaningVietnamese
                .ifBlank { cloze.sentenceVietnamese }
                .ifBlank { target.word.meaningVi.trim() },
            audioText = cloze.fullSentenceAudio,
            options = options,
            correctIndex = correctIndex,
            clozeSentence = cloze.sentenceWithBlank,
            senseSelection = cloze.senseSelection
        )
    }

    fun buildArticleReflex(
        word: WordEntity,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true
    ): StudyExercise.ArticleReflex? {
        if (!word.partOfSpeech.trim().equals("sostantivo", ignoreCase = true)) return null
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        if (cleanWord.isBlank() || cleanArticle !in SINGULAR_ARTICLE_SET) return null

        val senseSelection = AtomicSenseSelector.selectSense(
            word = word,
            reviewSeed = reviewSeed,
            preferWithExample = false,
            atomicEnabled = atomicSensePrompts
        )

        return StudyExercise.ArticleReflex(
            cleanWord = cleanWord,
            meaningVietnamese = senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() },
            options = StudyExercise.SINGULAR_DEFINITE_ARTICLES,
            correctArticle = cleanArticle!!,
            fullWordAudio = ItalianWordFormatter.formatWithArticle(cleanArticle, cleanWord),
            senseSelection = senseSelection
        )
    }

    fun buildGenderReflex(
        word: WordEntity,
        random: Random = Random.Default,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true
    ): StudyExercise.GenderReflex? {
        val forms = resolveGenderForms(word) ?: return null
        val savedGender = defaultSelectedGender(word, forms)
        val baseFormRaw = when (savedGender) {
            GrammaticalGender.MASCULINE -> forms.masculineSingular
            GrammaticalGender.FEMININE -> forms.feminineSingular
        }
        val baseDisplay = ItalianWordFormatter.formatWithArticle(null, baseFormRaw)
            .ifBlank { formatWord(word) }
        val baseNorm = AnswerGrader.normalizeForGrading(baseDisplay)

        val rawCandidates = when (savedGender) {
            GrammaticalGender.MASCULINE -> listOf(
                "Giống cái số ít" to forms.feminineSingular,
                "Giống đực số nhiều" to forms.masculinePlural,
                "Giống cái số nhiều" to forms.femininePlural
            )

            GrammaticalGender.FEMININE -> listOf(
                "Giống đực số ít" to forms.masculineSingular,
                "Giống cái số nhiều" to forms.femininePlural,
                "Giống đực số nhiều" to forms.masculinePlural
            )
        }

        val validCandidates = rawCandidates.mapNotNull { (label, rawForm) ->
            val formatted = ItalianWordFormatter.formatWithArticle(null, rawForm).trim()
            if (formatted.isEmpty()) return@mapNotNull null
            if (AnswerGrader.normalizeForGrading(formatted) == baseNorm) return@mapNotNull null
            label to formatted
        }
        if (validCandidates.isEmpty()) return null

        val (targetLabel, expectedAnswer) = validCandidates[random.nextInt(validCandidates.size)]
        val senseSelection = AtomicSenseSelector.selectSense(
            word = word,
            reviewSeed = reviewSeed,
            preferWithExample = false,
            atomicEnabled = atomicSensePrompts
        )
        val focusedMeaning = senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() }
        val hintText = forms.note.trim().ifBlank {
            "Từ loại: ${word.partOfSpeech} • $focusedMeaning"
        }

        return StudyExercise.GenderReflex(
            baseWord = baseDisplay,
            targetLabel = targetLabel,
            expectedAnswer = expectedAnswer,
            hint = hintText,
            meaningVietnamese = focusedMeaning,
            senseSelection = senseSelection
        )
    }

    fun buildClozeOrDirectTyping(
        word: WordEntity,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true
    ): StudyExercise =
        buildClozeTyping(
            word = word,
            reviewSeed = reviewSeed,
            atomicSensePrompts = atomicSensePrompts
        ) ?: buildDirectTyping(
            word = word,
            reviewSeed = reviewSeed,
            atomicSensePrompts = atomicSensePrompts
        )

    fun buildClozeTyping(
        word: WordEntity,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true,
        preferredSenseIndex: Int? = null
    ): StudyExercise.ClozeTyping? {
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        if (cleanWord.isBlank()) return null

        val senseSelection = if (preferredSenseIndex != null && atomicSensePrompts) {
            val allSenses = AtomicSenseSelector.extractSenses(word)
            val safeIdx = preferredSenseIndex.coerceIn(0, (allSenses.size - 1).coerceAtLeast(0))
            if (allSenses.size >= 2) {
                AtomicSenseSelection(
                    targetSense = allSenses[safeIdx],
                    targetIndex = safeIdx,
                    totalSenses = allSenses.size,
                    otherSenses = allSenses.filterIndexed { i, _ -> i != safeIdx },
                    isAtomicActive = true
                )
            } else {
                AtomicSenseSelector.selectSense(
                    word = word,
                    reviewSeed = reviewSeed,
                    preferWithExample = true,
                    atomicEnabled = atomicSensePrompts,
                    exampleMatcher = { candidateSentence ->
                        maskTargetInSentence(
                            sentence = candidateSentence,
                            cleanWord = cleanWord,
                            cleanArticle = cleanArticle,
                            lemma = word.lemma
                        ) != null
                    }
                )
            }
        } else {
            AtomicSenseSelector.selectSense(
                word = word,
                reviewSeed = reviewSeed,
                preferWithExample = true,
                atomicEnabled = atomicSensePrompts,
                exampleMatcher = { candidateSentence ->
                    maskTargetInSentence(
                        sentence = candidateSentence,
                        cleanWord = cleanWord,
                        cleanArticle = cleanArticle,
                        lemma = word.lemma
                    ) != null
                }
            )
        }

        // When atomic mode is active on a polysemous word, strictly align 1-to-1 with the chosen
        // target sense's own example sentence so Sense A's meaning never pairs with Sense B's sentence.
        if (senseSelection.isAtomicActive) {
            val rawSentence = senseSelection.targetSense.exampleIt.trim()
            if (rawSentence.isBlank()) return null
            val masked = maskTargetInSentence(
                sentence = rawSentence,
                cleanWord = cleanWord,
                cleanArticle = cleanArticle,
                lemma = word.lemma
            ) ?: return null

            val focusedMeaning = senseSelection.targetSense.meaningVi.trim()
            return StudyExercise.ClozeTyping(
                sentenceWithBlank = masked.sentenceWithBlank,
                sentenceVietnamese = senseSelection.targetSense.exampleVi.trim()
                    .ifBlank { focusedMeaning },
                fullSentenceAudio = rawSentence,
                expectedAnswer = masked.expectedAnswer,
                hintLetters = buildProgressiveHint(masked.expectedAnswer, revealedCount = 1),
                targetMeaningVietnamese = focusedMeaning,
                senseSelection = senseSelection
            )
        }

        // Single-sense word or atomic mode disabled: scan all stored examples cleanly.
        val examples = extractAllExamples(word)
        if (examples.isEmpty()) return null

        for (example in examples) {
            val rawSentence = example.italian.trim()
            if (rawSentence.isBlank()) continue
            val masked = maskTargetInSentence(
                sentence = rawSentence,
                cleanWord = cleanWord,
                cleanArticle = cleanArticle,
                lemma = word.lemma
            ) ?: continue

            val fallbackMeaning = senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() }
            return StudyExercise.ClozeTyping(
                sentenceWithBlank = masked.sentenceWithBlank,
                sentenceVietnamese = example.vietnamese.trim().ifBlank { fallbackMeaning },
                fullSentenceAudio = rawSentence,
                expectedAnswer = masked.expectedAnswer,
                hintLetters = buildProgressiveHint(masked.expectedAnswer, revealedCount = 1),
                targetMeaningVietnamese = fallbackMeaning,
                senseSelection = senseSelection
            )
        }
        return null
    }

    fun buildDirectTyping(
        word: WordEntity,
        reviewSeed: Int = 0,
        atomicSensePrompts: Boolean = true
    ): StudyExercise.DirectTyping {
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        val bareOrRaw = cleanWord.ifBlank { word.italianWord.trim() }
        val fullWord = ItalianWordFormatter.formatWithArticle(cleanArticle, bareOrRaw)
        val senseSelection = AtomicSenseSelector.selectSense(
            word = word,
            reviewSeed = reviewSeed,
            preferWithExample = false,
            atomicEnabled = atomicSensePrompts
        )
        return StudyExercise.DirectTyping(
            promptVietnamese = senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi.trim() },
            partOfSpeech = senseSelection.targetSense.partOfSpeech.ifBlank { word.partOfSpeech.trim() },
            articleHint = cleanArticle,
            audioText = fullWord,
            expectedAnswer = fullWord,
            hintLetters = buildProgressiveHint(bareOrRaw, revealedCount = 1),
            senseSelection = senseSelection
        )
    }

    /**
     * Reveals [revealedCount] alphabetic characters of [expectedAnswer] while masking remaining
     * letters as `_` and preserving spaces/apostrophes cleanly.
     */
    fun buildProgressiveHint(expectedAnswer: String, revealedCount: Int): String {
        val normalized = expectedAnswer.replace('’', '\'').trim()
        if (normalized.isEmpty()) return ""
        val targetReveals = revealedCount.coerceAtLeast(1)
        var revealedLetters = 0

        return buildString {
            normalized.forEachIndexed { idx, ch ->
                when {
                    ch.isLetter() -> {
                        if (revealedLetters < targetReveals) {
                            append(ch)
                            revealedLetters++
                        } else {
                            append('_')
                        }
                        if (idx < normalized.lastIndex && normalized[idx + 1].isLetter()) {
                            append(' ')
                        }
                    }

                    ch == '\'' -> append('\'')
                    ch.isWhitespace() -> append("   ")
                    else -> append(ch)
                }
            }
        }.trim()
    }

    internal data class ClozeMaskMatch(
        val sentenceWithBlank: String,
        val expectedAnswer: String
    )

    internal fun maskTargetInSentence(
        sentence: String,
        cleanWord: String,
        cleanArticle: String?,
        lemma: String? = null
    ): ClozeMaskMatch? {
        val normalizedSentence = sentence.replace('’', '\'')
        val trimmedWord = cleanWord.replace('’', '\'').trim()
        if (normalizedSentence.isBlank() || trimmedWord.isBlank()) return null

        // 1. Try exact article + word (handles "l'impasto", "lo studente", "il cibo", "la casa")
        if (!cleanArticle.isNullOrBlank()) {
            val formattedWithArticle = ItalianWordFormatter.formatWithArticle(cleanArticle, trimmedWord)
            val patternText = if (cleanArticle.endsWith("'")) {
                "(?iu)(?<!\\p{L})${Regex.escape(cleanArticle)}\\s*${Regex.escape(trimmedWord)}(?!\\p{L})"
            } else {
                "(?iu)(?<!\\p{L})${Regex.escape(cleanArticle)}\\s+${Regex.escape(trimmedWord)}(?!\\p{L})"
            }
            Regex(patternText).find(normalizedSentence)?.let { match ->
                val masked = normalizedSentence.replaceRange(match.range, "______")
                return ClozeMaskMatch(
                    sentenceWithBlank = masked,
                    expectedAnswer = formattedWithArticle
                )
            }
        }

        // 2. Try exact bare word (matches even after preposizione articolata like "dell'impasto")
        val exactWordRegex = Regex("(?iu)(?<!\\p{L})${Regex.escape(trimmedWord)}(?!\\p{L})")
        exactWordRegex.find(normalizedSentence)?.let { match ->
            val masked = normalizedSentence.replaceRange(match.range, "______")
            return ClozeMaskMatch(
                sentenceWithBlank = masked,
                expectedAnswer = trimmedWord
            )
        }

        // 3. Try lemma exact match if distinct
        val trimmedLemma = lemma?.replace('’', '\'')?.trim().orEmpty()
        if (trimmedLemma.isNotEmpty() && !trimmedLemma.equals(trimmedWord, ignoreCase = true)) {
            Regex("(?iu)(?<!\\p{L})${Regex.escape(trimmedLemma)}(?!\\p{L})")
                .find(normalizedSentence)
                ?.let { match ->
                    val masked = normalizedSentence.replaceRange(match.range, "______")
                    return ClozeMaskMatch(
                        sentenceWithBlank = masked,
                        expectedAnswer = match.value.lowercase(Locale.ITALIAN)
                    )
                }
        }

        // 4. Try basic inflected prefix stem for single words (verbs, plural nouns, adjective inflections)
        val stemCandidates = buildList {
            computeInflectionStem(trimmedWord)?.let { add(it) }
            if (trimmedLemma.isNotEmpty()) {
                computeInflectionStem(trimmedLemma)?.let { add(it) }
            }
        }.distinct()

        for (stem in stemCandidates) {
            val stemRegex = Regex("(?iu)(?<!\\p{L})${Regex.escape(stem)}\\p{L}{1,6}(?!\\p{L})")
            stemRegex.find(normalizedSentence)?.let { match ->
                val masked = normalizedSentence.replaceRange(match.range, "______")
                return ClozeMaskMatch(
                    sentenceWithBlank = masked,
                    expectedAnswer = match.value.lowercase(Locale.ITALIAN)
                )
            }
        }

        return null
    }

    private data class ParsedTenseEntry(
        val spec: TenseSpec,
        val personForms: List<Pair<String, String>>
    )

    private fun parseConjugationTenses(tensesJson: String): List<ParsedTenseEntry> {
        val root = runCatching {
            json.parseToJsonElement(tensesJson).jsonObject
        }.getOrNull() ?: return emptyList()

        return TENSE_SPECS.mapNotNull { spec ->
            val tenseObj = root[spec.jsonKey] as? JsonObject ?: return@mapNotNull null
            val personForms = PERSON_SPECS.mapNotNull { (personKey, pronounLabel) ->
                val rawValue = (tenseObj[personKey] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (rawValue.isEmpty() || rawValue == "-" || rawValue == "—") {
                    null
                } else {
                    pronounLabel to rawValue
                }
            }
            if (personForms.isEmpty()) null else ParsedTenseEntry(spec, personForms)
        }
    }

    private data class PrepositionUsageCandidate(
        val usage: PrepositionUsage,
        val sentenceWithBlank: String,
        val expectedPreposition: String,
        val fullSentence: String
    )

    private fun buildPrepositionCandidateForUsage(
        usage: PrepositionUsage,
        guide: PrepositionGuide,
        anchorWord: String
    ): PrepositionUsageCandidate? {
        if (guide.usages.isEmpty()) return null
        val declaredPrep = usage.preposition.trim()
        if (declaredPrep.isEmpty()) return null

        val sourceSentence = usage.exampleIt.trim().ifEmpty {
            val pattern = usage.pattern.trim()
            val hasPlaceholderChars = pattern.contains('+') ||
                pattern.contains('/') ||
                pattern.contains('(') ||
                pattern.contains("...")
            val wordCount = pattern.split(Regex("\\s+")).count { it.isNotBlank() }
            if (!hasPlaceholderChars && wordCount >= 3) pattern else ""
        }
        if (sourceSentence.isEmpty()) return null

        val masked = maskPrepositionInSentence(
            sentence = sourceSentence,
            declaredPreposition = declaredPrep,
            anchorWord = anchorWord
        ) ?: return null

        return PrepositionUsageCandidate(
            usage = usage,
            sentenceWithBlank = masked.sentenceWithBlank,
            expectedPreposition = masked.expectedPreposition,
            fullSentence = masked.fullSentence
        )
    }

    private fun decodePrepositionGuide(rawJson: String): PrepositionGuide? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching {
            json.decodeFromString<PrepositionGuide>(trimmed)
        }.getOrNull() ?: return null
        return parsed.takeIf { it.usages.isNotEmpty() }
    }

    private fun extractPrimaryPrepositionToken(rawPreposition: String): String? {
        val cleaned = rawPreposition
            .replace('’', '\'')
            .replace('‘', '\'')
            .trim()
            .lowercase(Locale.ITALIAN)
        if (cleaned.isEmpty()) return null

        val rawHead = cleaned
            .substringBefore("+")
            .substringBefore("/")
            .substringBefore("(")
            .substringBefore(",")
            .trim()
        if (rawHead in ALL_RECOGNIZED_PREPOSITIONS) return rawHead

        val firstWord = rawHead.split(Regex("\\s+")).firstOrNull().orEmpty()
        return firstWord.takeIf { it in ALL_RECOGNIZED_PREPOSITIONS }
    }

    private fun buildTargetPrepositionCandidates(primaryToken: String): List<String> {
        if (primaryToken in ARTICULATED_TO_BASE) {
            return listOf(primaryToken)
        }
        return buildList {
            // Check longer articulated forms first, then simple form
            ARTICULATED_BY_BASE[primaryToken]?.let { addAll(it) }
            if (primaryToken == "a") add("ad")
            if (primaryToken == "di") add("d'")
            add(primaryToken)
        }.distinct().sortedByDescending { it.length }
    }

    private fun buildPrepositionBoundaryRegex(token: String): Regex {
        val escaped = Regex.escape(token)
        return if (token.endsWith("'")) {
            Regex("(?iu)(?<!\\p{L})$escaped(?=\\p{L})")
        } else {
            Regex("(?iu)(?<!\\p{L})$escaped(?!\\p{L}|')")
        }
    }

    private fun findAnchorPosition(sentence: String, anchorWord: String?): Int {
        val trimmed = anchorWord?.replace('’', '\'')?.trim().orEmpty()
        if (trimmed.isEmpty()) return -1
        Regex("(?iu)(?<!\\p{L})${Regex.escape(trimmed)}(?!\\p{L})")
            .find(sentence)
            ?.let { return it.range.first }

        val stem = computeInflectionStem(trimmed) ?: return -1
        return Regex("(?iu)(?<!\\p{L})${Regex.escape(stem)}\\p{L}{1,6}(?!\\p{L})")
            .find(sentence)
            ?.range
            ?.first ?: -1
    }

    private fun hasCardBeenSeen(target: WordWithDetails): Boolean =
        target.srsProgress.rememberCount +
            target.srsProgress.forgetCount +
            target.srsProgress.repetitions > 0 ||
            target.srsProgress.lastReviewedAt != null

    private fun rotationIndex(target: WordWithDetails, sessionIndex: Int): Int {
        val progress = target.srsProgress
        val reviewWeight = progress.rememberCount + progress.forgetCount + progress.repetitions
        return abs((target.word.id * 31L + reviewWeight * 7L + sessionIndex * 13L).toInt())
    }

    private fun computeInflectionStem(word: String): String? {
        if (word.any { it.isWhitespace() } || word.length < 4) return null
        val lower = word.lowercase(Locale.ITALIAN)
        val stem = when {
            (lower.endsWith("arsi") || lower.endsWith("ersi") || lower.endsWith("irsi")) &&
                word.length >= 6 -> word.dropLast(4)

            (lower.endsWith("are") || lower.endsWith("ere") || lower.endsWith("ire")) &&
                word.length >= 5 -> word.dropLast(3)

            lower.last() in setOf('a', 'e', 'i', 'o') -> word.dropLast(1)
            else -> return null
        }
        return stem.takeIf { it.length >= 3 }
    }

    private fun pickDistractors(
        target: WordEntity,
        allWords: List<WordWithDetails>,
        count: Int,
        random: Random,
        excludeAnswer: String? = null,
        protectedSenses: List<AtomicSense> = emptyList()
    ): List<String> {
        val targetKey = ItalianWordFormatter.normalizeComparisonKey(target.italianWord)
        val targetPos = target.partOfSpeech.trim().lowercase(Locale.ROOT)
        val excludedNorm = excludeAnswer?.let { AnswerGrader.normalizeForGrading(it) }
        val seenKeys = mutableSetOf(targetKey)
        val seenDisplayNorms = mutableSetOf(AnswerGrader.normalizeForGrading(formatWord(target)))
        if (excludedNorm != null) seenDisplayNorms += excludedNorm

        val samePosPool = mutableListOf<WordEntity>()
        val otherPosPool = mutableListOf<WordEntity>()

        for (item in allWords) {
            val candidate = item.word
            if (candidate.id != 0L && candidate.id == target.id) continue
            val key = ItalianWordFormatter.normalizeComparisonKey(candidate.italianWord)
            if (key.isEmpty() || key == targetKey) continue
            if (protectedSenses.isNotEmpty() &&
                AtomicSenseSelector.hasMeaningOverlap(protectedSenses, candidate)
            ) {
                continue
            }
            if (candidate.partOfSpeech.trim().lowercase(Locale.ROOT) == targetPos) {
                samePosPool += candidate
            } else {
                otherPosPool += candidate
            }
        }

        val orderedPool = samePosPool.shuffled(random) + otherPosPool.shuffled(random)
        val selected = mutableListOf<String>()
        for (candidate in orderedPool) {
            if (selected.size >= count) break
            val key = ItalianWordFormatter.normalizeComparisonKey(candidate.italianWord)
            val display = formatWord(candidate)
            val displayNorm = AnswerGrader.normalizeForGrading(display)
            if (display.isBlank() || !seenKeys.add(key) || !seenDisplayNorms.add(displayNorm)) {
                continue
            }
            selected += display
        }
        return selected
    }

    private fun extractAllExamples(word: WordEntity): List<BilingualExample> {
        val primary = runCatching {
            json.decodeFromString<List<BilingualExample>>(word.examplesJson)
        }.getOrDefault(emptyList())

        val fromSenses = runCatching {
            json.decodeFromString<List<WordSense>>(word.sensesJson)
                .mapNotNull { sense ->
                    if (sense.exampleIt.isBlank()) null
                    else BilingualExample(italian = sense.exampleIt, vietnamese = sense.exampleVi)
                }
        }.getOrDefault(emptyList())

        return primary + fromSenses
    }

    private fun formatWord(word: WordEntity): String =
        ItalianWordFormatter.formatWithArticle(word.article, word.italianWord)
}
