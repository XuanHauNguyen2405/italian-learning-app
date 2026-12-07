package com.example.italianlearningapp.domain.practice

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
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
        prepositionGuideJson: String = "",
        genderFormsJson: String = "",
        lemma: String? = null,
        verbConjugation: VerbConjugationEntity? = null,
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
            prepositionGuideJson = prepositionGuideJson,
            genderFormsJson = genderFormsJson,
            lemma = lemma
        ),
        verbConjugation = verbConjugation,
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

    private fun sampleAndareConjugation(wordId: Long = 100L) = VerbConjugationEntity(
        wordId = wordId,
        verbGroup = "-are",
        auxiliaryVerb = "essere",
        pastParticiple = "andato",
        isIrregular = true,
        tensesJson = """
            {
              "presente": {"io":"vado","tu":"vai","lui_lei":"va","noi":"andiamo","voi":"andate","loro":"vanno"},
              "passato_prossimo": {"io":"sono andato/a","tu":"sei andato/a","lui_lei":"è andato/a","noi":"siamo andati/e","voi":"siete andati/e","loro":"sono andati/e"},
              "imperfetto": {"io":"andavo","tu":"andavi","lui_lei":"andava","noi":"andavamo","voi":"andavate","loro":"andavano"},
              "futuro_semplice": {"io":"andrò","tu":"andrai","lui_lei":"andrà","noi":"andremo","voi":"andrete","loro":"andranno"},
              "condizionale_presente": {"io":"andrei","tu":"andresti","lui_lei":"andrebbe","noi":"andremmo","voi":"andreste","loro":"andrebbero"}
            }
        """.trimIndent()
    )

    private fun sampleAndarePrepositionGuideJson(): String = """
        {
          "contrast_tip": "Dùng 'a' với thành phố/địa điểm gần, 'in' với quốc gia/vùng, 'da' với người.",
          "usages": [
            {
              "preposition": "a",
              "pattern": "andare a + thành phố",
              "meaning_vi": "đi đến thành phố",
              "when_to_use": "Dùng trước tên thành phố hoặc casa",
              "example_it": "Domani vado a casa a studiare.",
              "example_vi": "Ngày mai tôi về nhà học bài."
            },
            {
              "preposition": "in",
              "pattern": "andare in + quốc gia",
              "meaning_vi": "đi đến quốc gia",
              "when_to_use": "Dùng trước tên quốc gia, vùng miền",
              "example_it": "L'anno prossimo andiamo in Italia con gli amici.",
              "example_vi": "Năm sau chúng tôi đi Ý cùng bạn bè."
            },
            {
              "preposition": "all'",
              "pattern": "andare all' + địa điểm bắt đầu bằng nguyên âm",
              "meaning_vi": "đi ra sân bay",
              "when_to_use": "Giới từ kết hợp a + l'",
              "example_it": "Devo andare all'aeroporto presto.",
              "example_vi": "Tôi phải ra sân bay sớm."
            }
          ]
        }
    """.trimIndent()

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

    // --- ConjugationTyping & Gendered Compound Grading Tests ---

    @Test
    fun `buildConjugationTyping generates deterministic verb drills and favors core tenses for lower levels`() {
        val lowerLevelVerb = wordWithDetails(
            id = 100L,
            italianWord = "andare",
            partOfSpeech = "verbo",
            meaningVi = "đi",
            verbConjugation = sampleAndareConjugation(100L),
            repetitions = 1,
            intervalDays = 1,
            rememberCount = 1
        )

        val lowerTenses = (0..5).mapNotNull { idx ->
            ExerciseEngine.buildConjugationTyping(lowerLevelVerb, sessionIndex = idx)
        }
        assertEquals(6, lowerTenses.size)
        assertTrue(lowerTenses.all { it.infinitive == "andare" })
        assertTrue(lowerTenses.all { it.tenseName in setOf("Presente", "Passato prossimo") })
        assertTrue(lowerTenses.all { it.auxiliaryNote.contains("essere") && it.auxiliaryNote.contains("andato") })
        assertTrue(lowerTenses.all { it.tenseMiniForms.size == 6 })

        // Higher-level verb mixes Imperfetto / Futuro semplice / Condizionale presente as well
        val higherLevelVerb = lowerLevelVerb.copy(
            srsProgress = lowerLevelVerb.srsProgress.copy(
                repetitions = 5,
                intervalDays = 14,
                rememberCount = 5
            )
        )
        val higherTenses = (0..10).mapNotNull { idx ->
            ExerciseEngine.buildConjugationTyping(higherLevelVerb, sessionIndex = idx)?.tenseName
        }.toSet()
        assertTrue(
            "Expected higher-level verb to mix non-core tenses, got $higherTenses",
            higherTenses.any { it in setOf("Imperfetto", "Futuro semplice", "Condizionale presente") }
        )

        // Noun without verb partOfSpeech returns null
        val noun = wordWithDetails(id = 101L, italianWord = "casa", partOfSpeech = "sostantivo")
        assertNull(ExerciseEngine.buildConjugationTyping(noun))
    }

    @Test
    fun `AnswerGrader gradeConjugation accepts gendered compound forms and warns gently on missing accents`() {
        // Slash notation: "sono andato/a"
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("sono andato", "sono andato/a"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("sono andata", "sono andato/a"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("sono andato/a", "sono andato/a"))

        // Parenthetical notation: "sono andato (a)" and plural "ci siamo resi/e"
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("sono andato", "sono andato (a)"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("sono andata", "sono andato (a)"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("ci siamo resi", "ci siamo resi/e"))
        assertEquals(GradeResult.ExactMatch, AnswerGrader.gradeConjugation("ci siamo rese", "ci siamo resi/e"))

        // Forgiving accent warning on missing accent in future / compound tenses
        val futureAccent = AnswerGrader.gradeConjugation("andro", "andrò")
        assertTrue(futureAccent is GradeResult.AccentWarning)
        assertTrue(futureAccent.isPass)
        assertEquals("andrò", (futureAccent as GradeResult.AccentWarning).correctForm)

        val compoundAccent = AnswerGrader.gradeConjugation("e andata", "è andato/a")
        assertTrue(compoundAccent is GradeResult.AccentWarning)
        assertTrue(compoundAccent.isPass)
        assertEquals("è andato/a", (compoundAccent as GradeResult.AccentWarning).correctForm)

        // Wrong auxiliary or verb form fails
        val wrongAux = AnswerGrader.gradeConjugation("ho andato", "sono andato/a")
        assertTrue(wrongAux is GradeResult.Incorrect)
        assertFalse(wrongAux.isPass)
    }

    // --- PrepositionFill Masking & Distractor Tests ---

    @Test
    fun `maskPrepositionInSentence masks simple and articulated prepositions without corrupting unrelated substrings`() {
        // 'a' must NOT corrupt "andare", "casa", or "domani"
        val simpleA = ExerciseEngine.maskPrepositionInSentence(
            sentence = "Domani vado a casa con Marco.",
            declaredPreposition = "a",
            anchorWord = "andare"
        )
        assertNotNull(simpleA)
        assertEquals("Domani vado ______ casa con Marco.", simpleA?.sentenceWithBlank)
        assertEquals("a", simpleA?.expectedPreposition)

        // 'in' must NOT corrupt "inizio" or "vino"
        val simpleIn = ExerciseEngine.maskPrepositionInSentence(
            sentence = "All'inizio bevo vino in Italia.",
            declaredPreposition = "in",
            anchorWord = "vino"
        )
        assertNotNull(simpleIn)
        assertEquals("All'inizio bevo vino ______ Italia.", simpleIn?.sentenceWithBlank)
        assertEquals("in", simpleIn?.expectedPreposition)

        // Elided articulated preposition "all'" masked cleanly without swallowing "aeroporto"
        val elidedAll = ExerciseEngine.maskPrepositionInSentence(
            sentence = "Devo andare all'aeroporto presto.",
            declaredPreposition = "a",
            anchorWord = "andare"
        )
        assertNotNull(elidedAll)
        assertEquals("Devo andare ______ aeroporto presto.", elidedAll?.sentenceWithBlank)
        assertEquals("all'", elidedAll?.expectedPreposition)

        // Articulated preposition "dell'" masked cleanly when guide declares "di"
        val articulatedDell = ExerciseEngine.maskPrepositionInSentence(
            sentence = "Parliamo dell'esame di domani.",
            declaredPreposition = "di",
            anchorWord = "parlare"
        )
        assertNotNull(articulatedDell)
        assertEquals("Parliamo ______ esame di domani.", articulatedDell?.sentenceWithBlank)
        assertEquals("dell'", articulatedDell?.expectedPreposition)
    }

    @Test
    fun `buildPrepositionFill produces 4 unique style-matched distractors and falls back cleanly on unusable guides`() {
        val verbWithPreps = wordWithDetails(
            id = 200L,
            italianWord = "andare",
            partOfSpeech = "verbo",
            meaningVi = "đi",
            prepositionGuideJson = sampleAndarePrepositionGuideJson()
        ).word

        val drills = (0..2).mapNotNull { idx ->
            ExerciseEngine.buildPrepositionFill(
                word = verbWithPreps,
                isTypingInput = false,
                sessionIndex = idx,
                random = Random(idx)
            )
        }
        assertEquals(3, drills.size)

        val elidedDrill = drills.first { it.expectedPreposition == "all'" }
        assertEquals(4, elidedDrill.options.size)
        assertEquals(4, elidedDrill.options.distinct().size)
        assertTrue("all'" in elidedDrill.options)
        // Style match: articulated elided preposition gets articulated elided distractors
        assertTrue(elidedDrill.options.all { it.endsWith("'") })
        assertTrue(elidedDrill.ruleNote.contains("a + l'"))

        val simpleDrill = drills.first { it.expectedPreposition == "a" }
        assertEquals(4, simpleDrill.options.size)
        assertEquals(4, simpleDrill.options.distinct().size)
        assertTrue("a" in simpleDrill.options)
        assertTrue(simpleDrill.options.all { !it.endsWith("'") && it.length <= 3 })

        // Unusable preposition guide (example does not contain declared preposition) -> returns null cleanly
        val unusableGuideWord = wordWithDetails(
            id = 201L,
            italianWord = "parlare",
            partOfSpeech = "verbo",
            meaningVi = "nói",
            prepositionGuideJson = """{"contrast_tip":"","usages":[{"preposition":"su","example_it":"Io parlo italiano.","example_vi":"Tôi nói tiếng Ý."}]}"""
        ).word
        assertNull(ExerciseEngine.buildPrepositionFill(unusableGuideWord))
    }

    @Test
    fun `MIXED and TYPING_ONLY surface grammar drills for eligible cards while falling back safely for plain nouns`() {
        val verbWithGrammar = wordWithDetails(
            id = 300L,
            italianWord = "andare",
            partOfSpeech = "verbo",
            meaningVi = "đi",
            examplesJson = """[{"italian":"Oggi vado al lavoro.","vietnamese":"Hôm nay tôi đi làm."}]""",
            prepositionGuideJson = sampleAndarePrepositionGuideJson(),
            verbConjugation = sampleAndareConjugation(300L),
            repetitions = 3,
            intervalDays = 6,
            rememberCount = 3
        )
        val plainNoun = wordWithDetails(
            id = 301L,
            italianWord = "tavolo",
            article = "il",
            partOfSpeech = "sostantivo",
            meaningVi = "cái bàn",
            examplesJson = """[{"italian":"Il tavolo è grande.","vietnamese":"Cái bàn rất lớn."}]""",
            repetitions = 3,
            intervalDays = 6,
            rememberCount = 3
        )
        val pool = listOf(verbWithGrammar, plainNoun)

        // FLASHCARD_ONLY remains unchanged
        assertEquals(
            StudyExercise.Flashcard,
            ExerciseEngine.generateExercise(verbWithGrammar, pool, StudyMode.FLASHCARD_ONLY, sessionIndex = 0)
        )

        // MIXED surfaces ConjugationTyping and chip-based PrepositionFill across session rotation
        val mixedGenerated = (0..5).map { idx ->
            ExerciseEngine.generateExercise(verbWithGrammar, pool, StudyMode.MIXED, sessionIndex = idx, random = Random(idx))
        }
        assertTrue(mixedGenerated.any { it is StudyExercise.ConjugationTyping })
        assertTrue(mixedGenerated.any { it is StudyExercise.PrepositionFill && !it.isTypingInput })

        // TYPING_ONLY surfaces ConjugationTyping and typing-based PrepositionFill across session rotation
        val typingGenerated = (0..5).map { idx ->
            ExerciseEngine.generateExercise(verbWithGrammar, pool, StudyMode.TYPING_ONLY, sessionIndex = idx, random = Random(idx))
        }
        assertTrue(typingGenerated.any { it is StudyExercise.ConjugationTyping })
        assertTrue(typingGenerated.any { it is StudyExercise.PrepositionFill && it.isTypingInput })

        // Plain noun without conjugation/preposition falls back cleanly to ClozeTyping
        val nounMixed = ExerciseEngine.generateExercise(plainNoun, pool, StudyMode.MIXED, sessionIndex = 1)
        val nounTyping = ExerciseEngine.generateExercise(plainNoun, pool, StudyMode.TYPING_ONLY, sessionIndex = 1)
        assertTrue(nounMixed is StudyExercise.ClozeTyping)
        assertTrue(nounTyping is StudyExercise.ClozeTyping)
    }

    // --- Atomic Sense Prompts (v1.3.5) Tests ---

    private fun samplePolysemousPiano(id: Long = 400L): WordWithDetails = wordWithDetails(
        id = id,
        italianWord = "piano",
        article = "il",
        partOfSpeech = "sostantivo",
        meaningVi = "tầng lầu, kế hoạch, chậm rãi",
        examplesJson = """[{"italian":"Abito al terzo piano.","vietnamese":"Tôi sống ở tầng ba."}]""",
        sensesJson = """
            [
              {
                "part_of_speech": "sostantivo",
                "meaning_vi": "tầng lầu",
                "usage_context": "Kiến trúc",
                "example_it": "Abito al terzo piano.",
                "example_vi": "Tôi sống ở tầng ba."
              },
              {
                "part_of_speech": "sostantivo",
                "meaning_vi": "kế hoạch",
                "usage_context": "Công việc",
                "example_it": "Abbiamo un buon piano per domani.",
                "example_vi": "Chúng tôi có một kế hoạch tốt cho ngày mai."
              },
              {
                "part_of_speech": "avverbio",
                "meaning_vi": "chậm rãi",
                "usage_context": "Cách thức",
                "example_it": "Parla piano per favore.",
                "example_vi": "Làm ơn nói chậm rãi."
              }
            ]
        """.trimIndent(),
        repetitions = 3,
        intervalDays = 6,
        rememberCount = 2
    )

    @Test
    fun `ClozeTyping aligns displayed Vietnamese meaning 1-to-1 with selected sense example across rotating seeds`() {
        val piano = samplePolysemousPiano().word

        val clozePrompts = (0..2).mapNotNull { seed ->
            ExerciseEngine.buildClozeTyping(
                word = piano,
                atomicSensePrompts = true,
                reviewSeed = seed
            )
        }

        assertEquals(3, clozePrompts.size)
        val expectedPairs = mapOf(
            "tầng lầu" to ("Abito al terzo ______." to "Tôi sống ở tầng ba."),
            "kế hoạch" to ("Abbiamo un buon ______ per domani." to "Chúng tôi có một kế hoạch tốt cho ngày mai."),
            "chậm rãi" to ("Parla ______ per favore." to "Làm ơn nói chậm rãi.")
        )

        // Every single prompt must align its targetMeaningVietnamese 1-to-1 with that exact sense's sentence
        val seenMeanings = mutableSetOf<String>()
        clozePrompts.forEach { cloze ->
            val expected = expectedPairs[cloze.targetMeaningVietnamese]
            assertNotNull("Unexpected target meaning: ${cloze.targetMeaningVietnamese}", expected)
            assertEquals(expected!!.first, cloze.sentenceWithBlank)
            assertEquals(expected.second, cloze.sentenceVietnamese)
            assertTrue(cloze.senseSelection?.isAtomicActive == true)
            assertEquals(2, cloze.senseSelection?.otherSenses?.size)
            seenMeanings += cloze.targetMeaningVietnamese
        }
        assertEquals(expectedPairs.keys, seenMeanings)
    }

    @Test
    fun `MultipleChoice excludes distractors overlapping with any primary or secondary sense of target word`() {
        val target = samplePolysemousPiano(id = 400L)
        val conflictingProgetto = wordWithDetails(
            id = 401L,
            italianWord = "progetto",
            article = "il",
            partOfSpeech = "sostantivo",
            meaningVi = "kế hoạch"
        )
        val conflictingLentamente = wordWithDetails(
            id = 402L,
            italianWord = "lentamente",
            article = null,
            partOfSpeech = "avverbio",
            meaningVi = "chậm rãi"
        )
        val safe1 = wordWithDetails(id = 403L, italianWord = "tavolo", article = "il", partOfSpeech = "sostantivo", meaningVi = "cái bàn")
        val safe2 = wordWithDetails(id = 404L, italianWord = "libro", article = "il", partOfSpeech = "sostantivo", meaningVi = "quyển sách")
        val safe3 = wordWithDetails(id = 405L, italianWord = "sedia", article = "la", partOfSpeech = "sostantivo", meaningVi = "cái ghế")

        val pool = listOf(target, conflictingProgetto, conflictingLentamente, safe1, safe2, safe3)

        // Check across all 3 rotating senses
        for (seed in 0..2) {
            val mc = ExerciseEngine.buildMultipleChoice(
                target = target,
                allWords = pool,
                random = Random(seed),
                atomicSensePrompts = true,
                reviewSeed = seed
            )
            assertNotNull(mc)
            assertEquals(4, mc!!.options.size)
            assertTrue(mc.senseSelection?.isAtomicActive == true)
            assertFalse("Distractor 'il progetto' overlaps with secondary sense 'kế hoạch'", "il progetto" in mc.options)
            assertFalse("Distractor 'lentamente' overlaps with secondary sense 'chậm rãi'", "lentamente" in mc.options)
            assertTrue(mc.promptVietnamese in setOf("tầng lầu", "kế hoạch", "chậm rãi"))
        }
    }

    @Test
    fun `single-sense words show no Nghia 1 slash 1 badge and disabling atomicSensePrompts returns full meaning`() {
        val singleSenseWord = wordWithDetails(
            id = 410L,
            italianWord = "mela",
            article = "la",
            partOfSpeech = "sostantivo",
            meaningVi = "quả táo",
            examplesJson = """[{"italian":"Mangio la mela rossa.","vietnamese":"Tôi ăn quả táo đỏ."}]""",
            sensesJson = "[]"
        )

        val singleDirect = ExerciseEngine.buildDirectTyping(
            word = singleSenseWord.word,
            atomicSensePrompts = true,
            reviewSeed = 2
        )
        assertFalse(singleDirect.senseSelection?.isAtomicActive == true)
        assertNull(singleDirect.senseSelection?.buildBadgeLabel())
        assertEquals("quả táo", singleDirect.promptVietnamese)

        // Polysemous word with atomicSensePrompts = false falls back to combined word.meaningVi
        val piano = samplePolysemousPiano(id = 411L)
        val disabledDirect = ExerciseEngine.buildDirectTyping(
            word = piano.word,
            atomicSensePrompts = false,
            reviewSeed = 1
        )
        assertFalse(disabledDirect.senseSelection?.isAtomicActive == true)
        assertNull(disabledDirect.senseSelection?.buildBadgeLabel())
        assertEquals("tầng lầu, kế hoạch, chậm rãi", disabledDirect.promptVietnamese)

        val disabledCloze = ExerciseEngine.buildClozeTyping(
            word = piano.word,
            atomicSensePrompts = false,
            reviewSeed = 1
        )
        assertNotNull(disabledCloze)
        assertFalse(disabledCloze!!.senseSelection?.isAtomicActive == true)
        assertNull(disabledCloze.senseSelection?.buildBadgeLabel())
        assertEquals("tầng lầu, kế hoạch, chậm rãi", disabledCloze.targetMeaningVietnamese)
    }
}
