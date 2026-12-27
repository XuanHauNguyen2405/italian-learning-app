package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GeminiTensePersonsDto
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.practice.ExerciseEngine
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.StudyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasteryEvaluatorTest {

    private val json = AiDictionaryService.defaultJson()

    private fun buildTenseMap(keys: List<String>): String {
        val sample = GeminiTensePersonsDto(
            io = "parlo",
            tu = "parli",
            luiLei = "parla",
            noi = "parliamo",
            voi = "parlate",
            loro = "parlano"
        )
        return json.encodeToString(keys.associateWith { sample })
    }

    private fun matureVerbWord(): WordWithDetails {
        val word = WordEntity(
            id = 10L,
            italianWord = "parlare",
            partOfSpeech = "verbo",
            meaningVi = "nói chuyện",
            sensesJson = json.encodeToString(
                listOf(
                    WordSense(partOfSpeech = "verbo", meaningVi = "nói chuyện", exampleIt = "Parlo spesso con lui."),
                    WordSense(partOfSpeech = "verbo", meaningVi = "phát biểu", exampleIt = "Parlo alla conferenza."),
                    WordSense(partOfSpeech = "verbo", meaningVi = "bàn về", exampleIt = "Parliamo del progetto."),
                    WordSense(partOfSpeech = "verbo", meaningVi = "nói được ngôn ngữ", exampleIt = "Parla italiano molto bene."),
                    WordSense(partOfSpeech = "verbo", meaningVi = "thổ lộ", exampleIt = "Gli ho parlato del problema.")
                )
            )
        )
        val conjugation = VerbConjugationEntity(
            wordId = 10L,
            verbGroup = "-are",
            auxiliaryVerb = "avere",
            pastParticiple = "parlato",
            isIrregular = false,
            tensesJson = buildTenseMap(
                listOf(
                    "presente",
                    "passato_prossimo",
                    "imperfetto",
                    "futuro_semplice",
                    "condizionale_presente"
                )
            )
        )
        val progress = SrsProgressEntity(
            wordId = 10L,
            repetitions = 7,
            intervalDays = 40,
            nextReviewAt = 1_700_000_000_000L,
            fsrsStability = 40.0,
            fsrsDifficulty = 4.5,
            fsrsState = FsrsState.REVIEW
        )
        return WordWithDetails(word = word, verbConjugation = conjugation, srsProgress = progress)
    }

    @Test
    fun `requiredFacets dynamically caps senses at 4 and core verb tenses at 3`() {
        val item = matureVerbWord()
        val required = MasteryEvaluator.requiredFacets(item.word, item.verbConjugation)

        val senseFacets = required.filter { it.startsWith(MasteryEvaluator.FACET_SENSE_PREFIX) }
        val conjFacets = required.filter { it.startsWith(MasteryEvaluator.FACET_CONJ_PREFIX) }

        assertTrue(MasteryEvaluator.FACET_MEANING in required)
        assertEquals(MasteryEvaluator.MAX_REQUIRED_SENSES, senseFacets.size)
        assertEquals(MasteryEvaluator.MAX_REQUIRED_CONJ_TENSES, conjFacets.size)
        assertEquals(
            listOf("CONJ_presente", "CONJ_passato_prossimo", "CONJ_imperfetto"),
            conjFacets
        )
    }

    @Test
    fun `mature word missing conjugation facet is capped at LEVEL_4 and promotes to LEVEL_5 when completed`() {
        val item = matureVerbWord()
        val required = MasteryEvaluator.requiredFacets(item.word, item.verbConjugation)

        val partialFacets = required
            .filterNot { it == "CONJ_passato_prossimo" }
            .associateWith { key ->
                WordFacetEntity(
                    wordId = item.word.id,
                    facetKey = key,
                    passCount = 1,
                    isMastered = true
                )
            }

        val cappedStatus = MasteryEvaluator.evaluate(item, partialFacets)
        assertTrue(cappedStatus.isMatureSrs)
        assertTrue(cappedStatus.isCappedAtLevel4)
        assertFalse(cappedStatus.isFullyMastered)
        assertEquals(MemoryLevel.LEVEL_4, cappedStatus.effectiveMemoryLevel)
        assertEquals(listOf("CONJ_passato_prossimo"), cappedStatus.missingFacets)

        val completeFacets = partialFacets + (
            "CONJ_passato_prossimo" to WordFacetEntity(
                wordId = item.word.id,
                facetKey = "CONJ_passato_prossimo",
                passCount = 1,
                isMastered = true
            )
            )
        val masteredStatus = MasteryEvaluator.evaluate(item, completeFacets)
        assertFalse(masteredStatus.isCappedAtLevel4)
        assertTrue(masteredStatus.isFullyMastered)
        assertEquals(MemoryLevel.LEVEL_5, masteredStatus.effectiveMemoryLevel)
    }

    @Test
    fun `AGAIN rating re-opens a previously mastered facet`() {
        val existing = mapOf(
            MasteryEvaluator.FACET_MEANING to WordFacetEntity(
                wordId = 10L,
                facetKey = MasteryEvaluator.FACET_MEANING,
                passCount = 2,
                failCount = 0,
                isMastered = true
            )
        )

        val updated = MasteryEvaluator.applyReviewToFacets(
            wordId = 10L,
            existingFacets = existing,
            facetKeys = listOf(MasteryEvaluator.FACET_MEANING),
            rating = ReviewRating.AGAIN,
            nowMillis = 1_700_000_000_000L
        )

        val reopened = updated.single()
        assertFalse(reopened.isMastered)
        assertEquals(1, reopened.failCount)
        assertEquals(2, reopened.passCount)
    }

    @Test
    fun `ExerciseEngine prioritizes unmastered conjugation facet in MIXED mode when meaning is mastered`() {
        val item = matureVerbWord()
        val required = MasteryEvaluator.requiredFacets(item.word, item.verbConjugation)
        val facetStates = required
            .filterNot { it == "CONJ_passato_prossimo" }
            .associateWith { key ->
                WordFacetEntity(
                    wordId = item.word.id,
                    facetKey = key,
                    passCount = 1,
                    isMastered = true
                )
            }

        val exercise = ExerciseEngine.generateExercise(
            target = item,
            mode = StudyMode.MIXED,
            allWords = listOf(item),
            isPracticeOnly = false,
            facetStates = facetStates
        )

        assertTrue(
            "Expected ConjugationTyping targeting unmastered Passato prossimo, got $exercise",
            exercise is StudyExercise.ConjugationTyping && exercise.tenseName == "Passato prossimo"
        )
    }
}
