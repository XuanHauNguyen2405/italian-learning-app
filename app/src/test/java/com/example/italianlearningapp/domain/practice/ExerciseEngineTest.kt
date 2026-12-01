package com.example.italianlearningapp.domain.practice

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.ui.study.insertItalianAccentAtCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ExerciseEngineTest {

    private fun wordWithDetails(
        id: Long,
        italianWord: String,
        article: String? = null,
        partOfSpeech: String = "sostantivo",
        meaningVi: String = "nghĩa $id",
        examplesJson: String = "[]",
        sensesJson: String = "[]",
        genderFormsJson: String = "",
        lemma: String? = null,
        repetitions: Int = 0,
        intervalDays: Int = 0,
        rememberCount: Int = 0,
        forgetCount: Int = 0,
        nextReviewAt: Long = 1000L,
        lastReviewedAt: Long? = null
    ) = WordWithDetails(
        word = WordEntity(
            id = id,
            italianWord = italianWord,
            article = article,
            partOfSpeech = partOfSpeech,
            meaningVi = meaningVi,
            examplesJson = examplesJson,
            sensesJson = sensesJson,
            genderFormsJson = genderFormsJson,
            lemma = lemma
        ),
        verbConjugation = null,
        srsProgress = SrsProgressEntity(
            wordId = id,
            repetitions = repetitions,
            intervalDays = intervalDays,
            nextReviewAt = nextReviewAt,
            lastReviewedAt = lastReviewedAt,
            rememberCount = rememberCount,
            forgetCount = forgetCount
        )
    )

    // --- AnswerGrader Tests ---

    @Test
    fun `AnswerGrader handles exact matches with case, spacing, and typographic apostrophes`() {
        assertEquals(GradeResult.ExactMatch, AnswerGrader.grade("l'impasto", "l'impasto"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.grade("  L’IMPASTO  ", "l'impasto"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.grade("l' impasto", "l'impasto"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.grade("lo   studente", "lo studente"))
        assertTrue(AnswerGrader.grade("l'impasto", "l'impasto").isPass)
    }

    @Test
    fun `AnswerGrader returns passing AccentWarning when only Italian accents differ`() {
        val percheResult = AnswerGrader.grade("perche", "perché")
        assertTrue(percheResult is GradeResult.AccentWarning)
        assertTrue(percheResult.isPass)
        assertEquals("perché", (percheResult as GradeResult.AccentWarning).correctForm)

        // Wrong accent direction (grave instead of acute) still warns gently and passes
        val wrongAccentResult = AnswerGrader.grade("perchè", "perché")
        assertTrue(wrongAccentResult is GradeResult.AccentWarning)
        assertEquals("perché", (wrongAccentResult as GradeResult.AccentWarning).correctForm)

        val cittaResult = AnswerGrader.grade("citta", "città")
        assertTrue(cittaResult is GradeResult.AccentWarning)
        assertEquals("città", (cittaResult as GradeResult.AccentWarning).correctForm)

        val uniResult = AnswerGrader.grade("universita", "l'università", allowWithoutArticle = true)
        assertTrue(uniResult is GradeResult.AccentWarning)
        assertEquals("l'università", (uniResult as GradeResult.AccentWarning).correctForm)
    }

    @Test
    fun `AnswerGrader enforces article tolerance flag properly`() {
        // Bare word accepted when expected includes article and allowWithoutArticle = true
        assertEquals(
            GradeResult.ExactMatch,
            AnswerGrader.grade("impasto", "l'impasto", allowWithoutArticle = true)
        )
        // Full valid article + word accepted when expected is bare word
        assertEquals(
            GradeResult.ExactMatch,
            AnswerGrader.grade("l'impasto", "impasto", allowWithoutArticle = true)
        )
        // Strict mode rejects missing article
        val strict = AnswerGrader.grade("impasto", "l'impasto", allowWithoutArticle = false)
        assertTrue(strict is GradeResult.Incorrect)
        assertFalse(strict.isPass)
        assertEquals("l'impasto", (strict as GradeResult.Incorrect).correctForm)
    }

    @Test
    fun `AnswerGrader returns Incorrect for wrong or blank input`() {
        val wrong = AnswerGrader.grade("pasta", "impasto")
        assertTrue(wrong is GradeResult.Incorrect)
        assertFalse(wrong.isPass)
        assertEquals("impasto", (wrong as GradeResult.Incorrect).correctForm)

        val blank = AnswerGrader.grade("   ", "impasto")
        assertTrue(blank is GradeResult.Incorrect)
        assertFalse(blank.isPass)
    }

    // --- Cloze Masking & Fallback Tests ---

    @Test
    fun `buildClozeTyping masks elided apostrophe forms like l'impasto and curly apostrophes`() {
        val impastoWord = wordWithDetails(
            id = 1L,
            italianWord = "impasto",
            article = "il", // intentionally raw wrong article; normalized to l'
            meaningVi = "bột nhào",
            examplesJson = """[{"italian":"Ho preparato l’impasto per la pizza.","vietnamese":"Tôi đã chuẩn bị bột nhào cho pizza."}]"""
        ).word

        val cloze = ExerciseEngine.buildClozeTyping(impastoWord)
        assertNotNull(cloze)
        assertEquals("Ho preparato ______ per la pizza.", cloze?.sentenceWithBlank)
        assertEquals("l'impasto", cloze?.expectedAnswer)
        assertEquals("Tôi đã chuẩn bị bột nhào cho pizza.", cloze?.sentenceVietnamese)
    }

    @Test
    fun `buildClozeTyping masks bare word after articulated preposition without swallowing prefix`() {
        val impastoWord = wordWithDetails(
            id = 2L,
            italianWord = "impasto",
            article = "l'",
            meaningVi = "bột nhào",
            examplesJson = """[{"italian":"Il segreto dell'impasto è la farina.","vietnamese":"Bí quyết của bột nhào là bột mì."}]"""
        ).word

        val cloze = ExerciseEngine.buildClozeTyping(impastoWord)
        assertNotNull(cloze)
        assertEquals("Il segreto dell'______ è la farina.", cloze?.sentenceWithBlank)
        assertEquals("impasto", cloze?.expectedAnswer)
    }

    @Test
    fun `buildClozeTyping masks inflected verb and adjective stems`() {
        val verbWord = wordWithDetails(
            id = 3L,
            italianWord = "frequentare",
            partOfSpeech = "verbo",
            meaningVi = "theo học, lui tới",
            examplesJson = """[{"italian":"Noi frequentiamo un corso di italiano.","vietnamese":"Chúng tôi theo học một khóa tiếng Ý."}]"""
        ).word

        val cloze = ExerciseEngine.buildClozeTyping(verbWord)
        assertNotNull(cloze)
        assertEquals("Noi ______ un corso di italiano.", cloze?.sentenceWithBlank)
        assertEquals("frequentiamo", cloze?.expectedAnswer)
    }

    @Test
    fun `buildClozeOrDirectTyping falls back to DirectTyping when no matching example exists`() {
        val noExampleWord = wordWithDetails(
            id = 4L,
            italianWord = "zaino",
            article = "il", // normalized to lo
            partOfSpeech = "sostantivo",
            meaningVi = "ba lô",
            examplesJson = "[]"
        ).word

        assertNull(ExerciseEngine.buildClozeTyping(noExampleWord))
        val fallback = ExerciseEngine.buildClozeOrDirectTyping(noExampleWord)
        assertTrue(fallback is StudyExercise.DirectTyping)
        val direct = fallback as StudyExercise.DirectTyping
        assertEquals("ba lô", direct.promptVietnamese)
        assertEquals("lo", direct.articleHint)
        assertEquals("lo zaino", direct.expectedAnswer)
    }

    // --- ArticleReflex & GenderReflex Tests ---

    @Test
    fun `buildArticleReflex accepts singular nouns normalized via ItalianWordFormatter and filters others`() {
        // Singular noun with raw "il" + vowel -> corrected to "l'"
        val impasto = wordWithDetails(id = 1L, italianWord = "impasto", article = "il", meaningVi = "bột nhào").word
        val impastoReflex = ExerciseEngine.buildArticleReflex(impasto)
        assertNotNull(impastoReflex)
        assertEquals("impasto", impastoReflex?.cleanWord)
        assertEquals("l'", impastoReflex?.correctArticle)
        assertEquals("l'impasto", impastoReflex?.fullWordAudio)
        assertEquals(listOf("il", "lo", "la", "l'"), impastoReflex?.options)

        // Singular noun with raw "il" + s+consonant -> corrected to "lo"
        val studente = wordWithDetails(id = 2L, italianWord = "studente", article = "il", meaningVi = "sinh viên").word
        val studenteReflex = ExerciseEngine.buildArticleReflex(studente)
        assertEquals("lo", studenteReflex?.correctArticle)

        // Plural noun -> excluded
        val impasti = wordWithDetails(id = 3L, italianWord = "impasti", article = "gli").word
        assertNull(ExerciseEngine.buildArticleReflex(impasti))

        // Indefinite article -> excluded
        val unAmico = wordWithDetails(id = 4L, italianWord = "amico", article = "un").word
        assertNull(ExerciseEngine.buildArticleReflex(unAmico))

        // Non-noun -> excluded
        val verb = wordWithDetails(id = 5L, italianWord = "andare", article = null, partOfSpeech = "verbo").word
        assertNull(ExerciseEngine.buildArticleReflex(verb))
    }

    @Test
    fun `buildGenderReflex generates distinct target gender or plural form`() {
        val adj = wordWithDetails(
            id = 10L,
            italianWord = "pronto",
            partOfSpeech = "aggettivo",
            meaningVi = "sẵn sàng",
            genderFormsJson = """{"masculine_singular":"pronto","feminine_singular":"pronta","masculine_plural":"pronti","feminine_plural":"pronte","note":"Tính từ 4 dạng"}"""
        ).word

        val reflex = ExerciseEngine.buildGenderReflex(adj, random = Random(0))
        assertNotNull(reflex)
        assertEquals("pronto", reflex?.baseWord)
        assertTrue(reflex?.expectedAnswer in setOf("pronta", "pronti", "pronte"))
        assertEquals("Tính từ 4 dạng", reflex?.hint)
    }

    // --- MultipleChoice, Mode Switching & Quick Practice Selection Tests ---

    @Test
    fun `buildMultipleChoice prefers same partOfSpeech distractors and returns 4 unique options`() {
        val target = wordWithDetails(id = 1L, italianWord = "impasto", article = "l'", partOfSpeech = "sostantivo", meaningVi = "bột nhào")
        val allWords = listOf(
            target,
            wordWithDetails(id = 2L, italianWord = "cibo", article = "il", partOfSpeech = "sostantivo"),
            wordWithDetails(id = 3L, italianWord = "studente", article = "lo", partOfSpeech = "sostantivo"),
            wordWithDetails(id = 4L, italianWord = "casa", article = "la", partOfSpeech = "sostantivo"),
            wordWithDetails(id = 5L, italianWord = "andare", article = null, partOfSpeech = "verbo")
        )

        val mc = ExerciseEngine.buildMultipleChoice(target, allWords, random = Random(42))
        assertNotNull(mc)
        assertEquals(4, mc?.options?.size)
        assertEquals("l'impasto", mc?.options?.get(mc.correctIndex))
        // Should pick the 3 other nouns instead of the verb "andare"
        assertFalse(mc?.options?.contains("andare") == true)
    }

    @Test
    fun `generateExercise respects FLASHCARD_ONLY, TYPING_ONLY, and MIXED levels`() {
        val lvl3Word = wordWithDetails(
            id = 1L,
            italianWord = "impasto",
            article = "l'",
            partOfSpeech = "sostantivo",
            meaningVi = "bột nhào",
            examplesJson = """[{"italian":"L'impasto è pronto.","vietnamese":"Bột nhào đã sẵn sàng."}]""",
            repetitions = 3,
            intervalDays = 5
        )
        val pool = listOf(lvl3Word)

        assertEquals(
            StudyExercise.Flashcard,
            ExerciseEngine.generateExercise(lvl3Word, pool, StudyMode.FLASHCARD_ONLY)
        )
        assertTrue(
            ExerciseEngine.generateExercise(lvl3Word, pool, StudyMode.TYPING_ONLY) is StudyExercise.ClozeTyping
        )
        assertTrue(
            ExerciseEngine.generateExercise(lvl3Word, pool, StudyMode.MIXED) is StudyExercise.ClozeTyping
        )
    }

    @Test
    fun `selectQuickPracticeWords prioritizes lowest SRS levels and most missed words up to 5`() {
        val words = listOf(
            wordWithDetails(id = 1L, italianWord = "uno", repetitions = 5, intervalDays = 30, rememberCount = 10, forgetCount = 0),
            wordWithDetails(id = 2L, italianWord = "due", repetitions = 0, intervalDays = 0, rememberCount = 0, forgetCount = 4),
            wordWithDetails(id = 3L, italianWord = "tre", repetitions = 1, intervalDays = 1, rememberCount = 1, forgetCount = 2),
            wordWithDetails(id = 4L, italianWord = "quattro", repetitions = 0, intervalDays = 0, rememberCount = 1, forgetCount = 1),
            wordWithDetails(id = 5L, italianWord = "cinque", repetitions = 2, intervalDays = 4, rememberCount = 2, forgetCount = 0),
            wordWithDetails(id = 6L, italianWord = "sei", repetitions = 3, intervalDays = 10, rememberCount = 4, forgetCount = 0)
        )

        val picked = ExerciseEngine.selectQuickPracticeWords(words, limit = 5)
        assertEquals(5, picked.size)
        // Level 1 most-missed word (id = 2) must come first, Level 5 mastered (id = 1) excluded
        assertEquals(2L, picked[0].word.id)
        assertEquals(4L, picked[1].word.id)
        assertFalse(picked.any { it.word.id == 1L })
    }

    @Test
    fun `buildProgressiveHint reveals one additional letter per tap and StudyMode parses keys`() {
        assertEquals("i _ _ _ _ _ _", ExerciseEngine.buildProgressiveHint("impasto", 1))
        assertEquals("i m _ _ _ _ _", ExerciseEngine.buildProgressiveHint("impasto", 2))
        assertEquals("i m p _ _ _ _", ExerciseEngine.buildProgressiveHint("impasto", 3))

        assertEquals(StudyMode.MIXED, StudyMode.fromKey("mixed"))
        assertEquals(StudyMode.FLASHCARD_ONLY, StudyMode.fromKey("flashcard_only"))
        assertEquals(StudyMode.TYPING_ONLY, StudyMode.fromKey("typing_only"))
        assertEquals(StudyMode.MIXED, StudyMode.fromKey("unknown"))
    }

    @Test
    fun `insertItalianAccentAtCursor inserts at cursor and replaces selection accurately`() {
        val endInsert = insertItalianAccentAtCursor(
            TextFieldValue(text = "perch", selection = TextRange(5)),
            "é"
        )
        assertEquals("perché", endInsert.text)
        assertEquals(TextRange(6), endInsert.selection)

        val midInsert = insertItalianAccentAtCursor(
            TextFieldValue(text = "limpasto", selection = TextRange(1)),
            "'"
        )
        assertEquals("l'impasto", midInsert.text)
        assertEquals(TextRange(2), midInsert.selection)

        val replaceSel = insertItalianAccentAtCursor(
            TextFieldValue(text = "citta", selection = TextRange(4, 5)),
            "à"
        )
        assertEquals("città", replaceSel.text)
        assertEquals(TextRange(5), replaceSel.selection)
    }
}
