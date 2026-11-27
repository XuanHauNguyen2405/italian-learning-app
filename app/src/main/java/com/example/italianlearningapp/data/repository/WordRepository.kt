package com.example.italianlearningapp.data.repository

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.GeminiFlashcardResponse
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

class WordRepository(
    private val wordDao: WordDao,
    private val geminiService: GeminiService = GeminiService(),
    private val json: Json = GeminiService.defaultJson()
) {

    fun getDueWords(now: Long = System.currentTimeMillis()): Flow<List<WordWithDetails>> =
        wordDao.getDueWords(now)

    suspend fun getDueWordsOnce(now: Long = System.currentTimeMillis()): List<WordWithDetails> =
        wordDao.getDueWordsOnce(now)

    fun getDueCount(now: Long = System.currentTimeMillis()): Flow<Int> =
        wordDao.getDueCount(now)

    suspend fun getDueCountOnce(now: Long = System.currentTimeMillis()): Int =
        wordDao.getDueCountOnce(now)

    fun getAllWords(): Flow<List<WordWithDetails>> =
        wordDao.getAllWords()

    fun searchWords(query: String): Flow<List<WordWithDetails>> =
        if (query.isBlank()) wordDao.getAllWords() else wordDao.searchWords(query.trim())

    fun getWordById(wordId: Long): Flow<WordWithDetails?> =
        wordDao.getWordById(wordId)

    suspend fun addWordWithAi(
        inputWord: String,
        now: Long = System.currentTimeMillis()
    ): Result<Long> {
        return geminiService.generateFlashcard(inputWord).mapCatching { generated ->
            val wordEntity = generated.toWordEntity(now)
            val conjugationEntity = generated.toVerbConjugationEntityOrNull()
            wordDao.insertWordWithDetails(
                word = wordEntity,
                verbConjugation = conjugationEntity,
                initialNextReviewAt = now
            )
        }
    }

    suspend fun addManualWord(
        word: WordEntity,
        verbConjugation: VerbConjugationEntity? = null,
        initialNextReviewAt: Long = System.currentTimeMillis()
    ): Long {
        return wordDao.insertWordWithDetails(
            word = word,
            verbConjugation = verbConjugation,
            initialNextReviewAt = initialNextReviewAt
        )
    }

    suspend fun updateWord(
        word: WordEntity,
        verbConjugation: VerbConjugationEntity? = null
    ) {
        wordDao.updateWordWithDetails(word = word, verbConjugation = verbConjugation)
    }

    suspend fun deleteWord(wordId: Long) {
        wordDao.deleteWordById(wordId)
    }

    suspend fun recordReview(
        progress: SrsProgressEntity,
        rating: ReviewRating,
        now: Long = System.currentTimeMillis()
    ): SrsProgressEntity {
        val updated = SrsScheduler.schedule(progress = progress, rating = rating, now = now)
        wordDao.updateSrsProgress(updated)
        return updated
    }

    suspend fun askAiAboutWord(
        word: String,
        contextMeaning: String,
        question: String
    ): Result<String> {
        return geminiService.askAiAboutWord(
            word = word,
            contextMeaning = contextMeaning,
            question = question
        )
    }

    private fun GeminiFlashcardResponse.toWordEntity(createdAt: Long): WordEntity {
        val bilingualExamples = examples.map { example ->
            BilingualExample(
                italian = example.it,
                vietnamese = example.vi
            )
        }
        return WordEntity(
            italianWord = italianWord.trim(),
            article = article?.trim()?.takeIf { it.isNotEmpty() },
            partOfSpeech = partOfSpeech.trim().lowercase(),
            cefrLevel = cefrLevel.trim().uppercase().ifEmpty { "B1" },
            meaningVi = meaningVi.trim(),
            nuanceNote = nuanceNote.trim(),
            examplesJson = json.encodeToString(bilingualExamples),
            createdAt = createdAt
        )
    }

    private fun GeminiFlashcardResponse.toVerbConjugationEntityOrNull(): VerbConjugationEntity? {
        val isVerb = partOfSpeech.trim().equals("verbo", ignoreCase = true)
        val conj = conjugation
        if (!isVerb || conj == null) return null

        return VerbConjugationEntity(
            wordId = 0L,
            verbGroup = conj.verbGroup.trim(),
            auxiliaryVerb = conj.auxiliaryVerb.trim(),
            pastParticiple = conj.pastParticiple.trim(),
            isIrregular = conj.isIrregular,
            tensesJson = json.encodeToString(conj.tenses)
        )
    }
}
