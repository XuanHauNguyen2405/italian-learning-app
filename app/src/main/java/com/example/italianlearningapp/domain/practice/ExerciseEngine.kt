package com.example.italianlearningapp.domain.practice

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.GrammaticalGender
import com.example.italianlearningapp.domain.MemoryLevel
import com.example.italianlearningapp.domain.defaultSelectedGender
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.domain.toMemoryLevel
import com.example.italianlearningapp.util.ItalianWordFormatter
import java.text.Normalizer
import java.util.Locale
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
        description = "Tự động chọn thẻ nhớ, trắc nghiệm, mạo từ, biến đổi giống/số và gõ điền khuyết theo cấp độ SRS."
    ),
    FLASHCARD_ONLY(
        key = "flashcard_only",
        label = "Chỉ lật thẻ",
        description = "Giữ nguyên trải nghiệm lật thẻ 3D và vuốt trái/phải truyền thống."
    ),
    TYPING_ONLY(
        key = "typing_only",
        label = "Chỉ gõ từ",
        description = "Luôn luyện gõ điền khuyết theo câu ví dụ hoặc gõ trực tiếp từ tiếng Ý."
    );

    companion object {
        fun fromKey(raw: String?): StudyMode =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: MIXED
    }
}

sealed interface StudyExercise {
    data object Flashcard : StudyExercise

    data class MultipleChoice(
        val promptVietnamese: String,
        val audioText: String,
        val options: List<String>,
        val correctIndex: Int,
        val clozeSentence: String? = null
    ) : StudyExercise

    data class ArticleReflex(
        val cleanWord: String,
        val meaningVietnamese: String,
        val options: List<String> = SINGULAR_DEFINITE_ARTICLES,
        val correctArticle: String,
        val fullWordAudio: String = ItalianWordFormatter.formatWithArticle(correctArticle, cleanWord)
    ) : StudyExercise

    data class GenderReflex(
        val baseWord: String,
        val targetLabel: String,
        val expectedAnswer: String,
        val hint: String,
        val meaningVietnamese: String = ""
    ) : StudyExercise

    data class ClozeTyping(
        val sentenceWithBlank: String,
        val sentenceVietnamese: String,
        val fullSentenceAudio: String,
        val expectedAnswer: String,
        val hintLetters: String
    ) : StudyExercise

    data class DirectTyping(
        val promptVietnamese: String,
        val partOfSpeech: String,
        val articleHint: String?,
        val audioText: String,
        val expectedAnswer: String,
        val hintLetters: String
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

    fun grade(
        userInput: String,
        expected: String,
        allowWithoutArticle: Boolean = true
    ): GradeResult {
        val normalizedInput = normalizeForGrading(userInput)
        val displayExpected = expected
            .replace('’', '\'')
            .trim()
            .replace(WHITESPACE_REGEX, " ")
            .replace(SPACE_AFTER_APOSTROPHE_REGEX, "'")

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
     * Generates an active-recall exercise for [target] according to [mode], SRS level,
     * and available offline data in [allWords].
     */
    fun generateExercise(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        mode: StudyMode,
        isPracticeOnly: Boolean = false,
        random: Random = Random.Default
    ): StudyExercise {
        return when (mode) {
            StudyMode.FLASHCARD_ONLY -> StudyExercise.Flashcard

            StudyMode.TYPING_ONLY -> buildClozeOrDirectTyping(target.word)

            StudyMode.MIXED -> generateMixedExercise(
                target = target,
                allWords = allWords,
                isPracticeOnly = isPracticeOnly,
                random = random
            )
        }
    }

    private fun generateMixedExercise(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        isPracticeOnly: Boolean,
        random: Random
    ): StudyExercise {
        val level = target.srsProgress.toMemoryLevel()

        if (isPracticeOnly) {
            val interactiveCandidates = buildList<StudyExercise> {
                buildArticleReflex(target.word)?.let { add(it) }
                buildGenderReflex(target.word, random)?.let { add(it) }
                buildClozeTyping(target.word)?.let { add(it) }
                buildMultipleChoice(target, allWords, random)?.let { add(it) }
            }
            if (interactiveCandidates.isNotEmpty()) {
                return interactiveCandidates[random.nextInt(interactiveCandidates.size)]
            }
            return buildDirectTyping(target.word)
        }

        return when (level) {
            MemoryLevel.LEVEL_1 -> {
                val multipleChoice = buildMultipleChoice(target, allWords, random)
                if (multipleChoice != null &&
                    (target.srsProgress.rememberCount + target.srsProgress.forgetCount > 0 || random.nextBoolean())
                ) {
                    multipleChoice
                } else {
                    StudyExercise.Flashcard
                }
            }

            MemoryLevel.LEVEL_2 -> {
                val level2Candidates = buildList<StudyExercise> {
                    buildArticleReflex(target.word)?.let { add(it) }
                    buildGenderReflex(target.word, random)?.let { add(it) }
                    buildClozeMultipleChoice(target, allWords, random)?.let { add(it) }
                }
                if (level2Candidates.isNotEmpty()) {
                    level2Candidates[random.nextInt(level2Candidates.size)]
                } else {
                    buildMultipleChoice(target, allWords, random)
                        ?: buildClozeOrDirectTyping(target.word)
                }
            }

            MemoryLevel.LEVEL_3,
            MemoryLevel.LEVEL_4,
            MemoryLevel.LEVEL_5 -> buildClozeOrDirectTyping(target.word)
        }
    }

    fun buildMultipleChoice(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        random: Random = Random.Default
    ): StudyExercise.MultipleChoice? {
        val targetDisplay = formatWord(target.word)
        val targetKey = ItalianWordFormatter.normalizeComparisonKey(target.word.italianWord)
        if (targetDisplay.isBlank() || targetKey.isEmpty()) return null

        val distractors = pickDistractors(
            target = target.word,
            allWords = allWords,
            count = 3,
            random = random
        )
        if (distractors.size < 3) return null

        val options = (listOf(targetDisplay) + distractors).shuffled(random)
        val correctIndex = options.indexOf(targetDisplay)
        if (correctIndex < 0) return null

        return StudyExercise.MultipleChoice(
            promptVietnamese = target.word.meaningVi.trim(),
            audioText = targetDisplay,
            options = options,
            correctIndex = correctIndex
        )
    }

    fun buildClozeMultipleChoice(
        target: WordWithDetails,
        allWords: List<WordWithDetails>,
        random: Random = Random.Default
    ): StudyExercise.MultipleChoice? {
        val cloze = buildClozeTyping(target.word) ?: return null
        val distractors = pickDistractors(
            target = target.word,
            allWords = allWords,
            count = 3,
            random = random,
            excludeAnswer = cloze.expectedAnswer
        )
        if (distractors.size < 3) return null

        val options = (listOf(cloze.expectedAnswer) + distractors).shuffled(random)
        val correctIndex = options.indexOf(cloze.expectedAnswer)
        if (correctIndex < 0) return null

        return StudyExercise.MultipleChoice(
            promptVietnamese = cloze.sentenceVietnamese.ifBlank { target.word.meaningVi.trim() },
            audioText = cloze.fullSentenceAudio,
            options = options,
            correctIndex = correctIndex,
            clozeSentence = cloze.sentenceWithBlank
        )
    }

    fun buildArticleReflex(word: WordEntity): StudyExercise.ArticleReflex? {
        if (!word.partOfSpeech.trim().equals("sostantivo", ignoreCase = true)) return null
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        if (cleanWord.isBlank() || cleanArticle !in SINGULAR_ARTICLE_SET) return null

        return StudyExercise.ArticleReflex(
            cleanWord = cleanWord,
            meaningVietnamese = word.meaningVi.trim(),
            options = StudyExercise.SINGULAR_DEFINITE_ARTICLES,
            correctArticle = cleanArticle!!,
            fullWordAudio = ItalianWordFormatter.formatWithArticle(cleanArticle, cleanWord)
        )
    }

    fun buildGenderReflex(
        word: WordEntity,
        random: Random = Random.Default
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
        val hintText = forms.note.trim().ifBlank {
            "Từ loại: ${word.partOfSpeech} • ${word.meaningVi.trim()}"
        }

        return StudyExercise.GenderReflex(
            baseWord = baseDisplay,
            targetLabel = targetLabel,
            expectedAnswer = expectedAnswer,
            hint = hintText,
            meaningVietnamese = word.meaningVi.trim()
        )
    }

    fun buildClozeOrDirectTyping(word: WordEntity): StudyExercise =
        buildClozeTyping(word) ?: buildDirectTyping(word)

    fun buildClozeTyping(word: WordEntity): StudyExercise.ClozeTyping? {
        val examples = extractAllExamples(word)
        if (examples.isEmpty()) return null

        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        if (cleanWord.isBlank()) return null

        for (example in examples) {
            val rawSentence = example.italian.trim()
            if (rawSentence.isBlank()) continue
            val masked = maskTargetInSentence(
                sentence = rawSentence,
                cleanWord = cleanWord,
                cleanArticle = cleanArticle,
                lemma = word.lemma
            ) ?: continue

            return StudyExercise.ClozeTyping(
                sentenceWithBlank = masked.sentenceWithBlank,
                sentenceVietnamese = example.vietnamese.trim().ifBlank { word.meaningVi.trim() },
                fullSentenceAudio = rawSentence,
                expectedAnswer = masked.expectedAnswer,
                hintLetters = buildProgressiveHint(masked.expectedAnswer, revealedCount = 1)
            )
        }
        return null
    }

    fun buildDirectTyping(word: WordEntity): StudyExercise.DirectTyping {
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = word.italianWord,
            rawArticle = word.article
        )
        val bareOrRaw = cleanWord.ifBlank { word.italianWord.trim() }
        val fullWord = ItalianWordFormatter.formatWithArticle(cleanArticle, bareOrRaw)
        return StudyExercise.DirectTyping(
            promptVietnamese = word.meaningVi.trim(),
            partOfSpeech = word.partOfSpeech.trim(),
            articleHint = cleanArticle,
            audioText = fullWord,
            expectedAnswer = fullWord,
            hintLetters = buildProgressiveHint(bareOrRaw, revealedCount = 1)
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
        excludeAnswer: String? = null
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
