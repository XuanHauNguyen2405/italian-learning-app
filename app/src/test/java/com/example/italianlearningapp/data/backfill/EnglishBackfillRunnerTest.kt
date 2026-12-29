package com.example.italianlearningapp.data.backfill

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiBatchError
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.EnglishGlossBatchResult
import com.example.italianlearningapp.data.repository.AddAiWordResult
import com.example.italianlearningapp.data.repository.WordRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EnglishBackfillRunnerTest {

    private fun sampleWord(
        id: Long,
        italianWord: String = "parola_$id",
        meaningVi: String = "nghĩa $id",
        englishMeaning: String = ""
    ): WordWithDetails {
        val word = WordEntity(
            id = id,
            italianWord = italianWord,
            meaningVi = meaningVi,
            englishMeaning = englishMeaning,
            partOfSpeech = "sostantivo",
            cefrLevel = "B1",
            article = "la",
            examplesJson = """[{"italian":"Esempio con $italianWord.","vietnamese":"Ví dụ với $italianWord."}]""",
            sensesJson = "[]"
        )
        val progress = SrsProgressEntity(
            wordId = id,
            nextReviewAt = 1_000_000L + id,
            intervalDays = 5,
            repetitions = 3,
            easeFactor = 2.5f
        )
        return WordWithDetails(
            word = word,
            srsProgress = progress,
            verbConjugation = null
        )
    }

    @Test
    fun `processes 25 missing words automatically across 3 chunks in one run`() = runTest {
        val store = (1L..25L).map { sampleWord(it) }.toMutableList()
        val chunkSizes = mutableListOf<Int>()
        val persistedBatches = mutableListOf<Int>()

        val runner = EnglishBackfillRunner(
            loadMissingWords = { store.toList() },
            fetchBatch = { inputs ->
                chunkSizes += inputs.size
                Result.success(
                    inputs.map { input ->
                        EnglishGlossBatchResult(
                            id = input.id,
                            englishMeaning = "gloss_${input.id}"
                        )
                    }
                )
            },
            persistBatch = { updates ->
                persistedBatches += updates.size
                var count = 0
                for (idx in store.indices) {
                    val gloss = updates[store[idx].word.id] ?: continue
                    store[idx] = store[idx].copy(
                        word = store[idx].word.copy(englishMeaning = gloss)
                    )
                    count++
                }
                count
            },
            delayFn = {},
            batchSize = 10,
            interChunkDelayMs = 0L
        )

        val finalState = runner.run()

        assertEquals(listOf(10, 10, 5), chunkSizes)
        assertEquals(listOf(10, 10, 5), persistedBatches)
        assertFalse(finalState.isRunning)
        assertTrue(finalState.isCompleted)
        assertFalse(finalState.isAuthError)
        assertEquals(25, finalState.totalRemainingAtStart)
        assertEquals(25, finalState.processedCount)
        assertEquals(25, finalState.updatedCount)
        assertEquals(0, finalState.failedCount)
        assertTrue(store.all { it.word.englishMeaning == "gloss_${it.word.id}" })
        assertTrue(store.all { it.word.meaningVi == "nghĩa ${it.word.id}" })
        assertTrue(store.all { it.srsProgress.intervalDays == 5 && it.srsProgress.repetitions == 3 })
    }

    @Test
    fun `attemptedIds guard prevents infinite loop on stubbornly failing word`() = runTest {
        val store = (1L..4L).map { sampleWord(it) }.toMutableList()
        var fetchCalls = 0

        val runner = EnglishBackfillRunner(
            loadMissingWords = { store.toList() },
            fetchBatch = { inputs ->
                fetchCalls++
                if (inputs.any { it.id == 2L }) {
                    Result.failure(AiBatchError.Transient("Bad JSON for word 2", isParseError = true))
                } else {
                    Result.success(
                        inputs.map {
                            EnglishGlossBatchResult(id = it.id, englishMeaning = "en_${it.id}")
                        }
                    )
                }
            },
            persistBatch = { updates ->
                var count = 0
                for (idx in store.indices) {
                    val gloss = updates[store[idx].word.id] ?: continue
                    store[idx] = store[idx].copy(word = store[idx].word.copy(englishMeaning = gloss))
                    count++
                }
                count
            },
            delayFn = {},
            batchSize = 4,
            interChunkDelayMs = 0L
        )

        val finalState = runner.run()

        assertTrue(finalState.isCompleted)
        assertFalse(finalState.isRunning)
        // Single-level split of [1,2,3,4] -> [1,2] (fails due to word 2) and [3,4] (succeeds).
        assertEquals(2, finalState.updatedCount)
        assertEquals(2, finalState.failedCount)
        assertEquals(setOf(1L, 2L), finalState.failedWordIds)
        assertEquals("", store.first { it.word.id == 2L }.word.englishMeaning)
        assertTrue(store.first { it.word.id == 3L }.word.englishMeaning == "en_3")
        assertTrue(store.first { it.word.id == 4L }.word.englishMeaning == "en_4")
        assertTrue("Expected bounded retries + single split, got $fetchCalls calls", fetchCalls <= 12)
    }

    @Test
    fun `HTTP 429 triggers Retry-After countdown wait and recovers without losing prior chunks`() = runTest {
        val store = (1L..15L).map { sampleWord(it) }.toMutableList()
        val waitedMessages = mutableListOf<String>()
        var secondChunkAttempts = 0

        lateinit var runner: EnglishBackfillRunner
        runner = EnglishBackfillRunner(
            loadMissingWords = { store.toList() },
            fetchBatch = { inputs ->
                if (inputs.first().id == 11L && secondChunkAttempts == 0) {
                    secondChunkAttempts++
                    Result.failure(
                        AiBatchError.RateLimit(
                            retryAfterSeconds = 3,
                            message = "Rate limit exceeded"
                        )
                    )
                } else {
                    Result.success(
                        inputs.map {
                            EnglishGlossBatchResult(id = it.id, englishMeaning = "ok_${it.id}")
                        }
                    )
                }
            },
            persistBatch = { updates ->
                var count = 0
                for (idx in store.indices) {
                    val gloss = updates[store[idx].word.id] ?: continue
                    store[idx] = store[idx].copy(word = store[idx].word.copy(englishMeaning = gloss))
                    count++
                }
                count
            },
            delayFn = {
                runner.state.value.statusMessage?.let { msg ->
                    if (msg.contains("Tạm chờ")) waitedMessages += msg
                }
            },
            batchSize = 10,
            interChunkDelayMs = 0L
        )

        val finalState = runner.run()

        assertTrue(finalState.isCompleted)
        assertEquals(15, finalState.updatedCount)
        assertEquals(0, finalState.failedCount)
        assertTrue(waitedMessages.any { it.contains("3s") })
        assertTrue(waitedMessages.any { it.contains("1s") })
    }

    @Test
    fun `fatal 401 auth error halts immediately while preserving earlier saved chunks`() = runTest {
        val store = (1L..20L).map { sampleWord(it) }.toMutableList()
        var chunkCalls = 0

        val runner = EnglishBackfillRunner(
            loadMissingWords = { store.toList() },
            fetchBatch = { inputs ->
                chunkCalls++
                if (chunkCalls == 2) {
                    Result.failure(
                        AiBatchError.FatalAuthOrConfig(
                            message = "API Key không hợp lệ (HTTP 401).",
                            httpCode = 401
                        )
                    )
                } else {
                    Result.success(
                        inputs.map {
                            EnglishGlossBatchResult(id = it.id, englishMeaning = "saved_${it.id}")
                        }
                    )
                }
            },
            persistBatch = { updates ->
                var count = 0
                for (idx in store.indices) {
                    val gloss = updates[store[idx].word.id] ?: continue
                    store[idx] = store[idx].copy(word = store[idx].word.copy(englishMeaning = gloss))
                    count++
                }
                count
            },
            delayFn = {},
            batchSize = 10,
            interChunkDelayMs = 0L
        )

        val finalState = runner.run()

        assertFalse(finalState.isRunning)
        assertFalse(finalState.isCompleted)
        assertTrue(finalState.isAuthError)
        assertEquals(2, chunkCalls)
        assertEquals(10, finalState.updatedCount)
        assertTrue(store.take(10).all { it.word.englishMeaning.startsWith("saved_") })
        assertTrue(store.drop(10).all { it.word.englishMeaning.isBlank() })
    }

    @Test
    fun `cancel midway saves completed batches cleanly and leaves untouched words blank without marking failed`() = runTest {
        val store = (1L..20L).map { sampleWord(it) }.toMutableList()
        lateinit var runner: EnglishBackfillRunner

        runner = EnglishBackfillRunner(
            loadMissingWords = { store.toList() },
            fetchBatch = { inputs ->
                val results = inputs.map {
                    EnglishGlossBatchResult(id = it.id, englishMeaning = "en_${it.id}")
                }
                if (inputs.first().id == 1L) {
                    runner.cancel()
                }
                Result.success(results)
            },
            persistBatch = { updates ->
                var count = 0
                for (idx in store.indices) {
                    val gloss = updates[store[idx].word.id] ?: continue
                    store[idx] = store[idx].copy(word = store[idx].word.copy(englishMeaning = gloss))
                    count++
                }
                count
            },
            delayFn = {},
            batchSize = 10,
            interChunkDelayMs = 0L
        )

        val finalState = async { runner.run() }.await()

        assertFalse(finalState.isRunning)
        assertFalse(finalState.isCompleted)
        assertFalse(finalState.isAuthError)
        assertEquals(10, finalState.updatedCount)
        assertEquals(0, finalState.failedCount)
        assertTrue(finalState.failedWordIds.isEmpty())
        assertTrue(store.take(10).all { it.word.englishMeaning.startsWith("en_") })
        assertTrue(store.drop(10).all { it.word.englishMeaning.isBlank() })
    }

    @Test
    fun `addWordWithAi persists englishMeaning and per-sense falseFriendNote`() = runTest {
        val dao = InMemoryWordDao()
        val mockAiPayload = """
            {
              "choices": [
                {
                  "message": {
                    "content": "{\"italian_word\":\"attuale\",\"part_of_speech\":\"aggettivo\",\"cefr_level\":\"B1\",\"english_meaning\":\"current; present-day\",\"meaning_vi\":\"hiện tại\",\"example_it\":\"La situazione attuale è complessa.\",\"example_vi\":\"Tình hình hiện tại rất phức tạp.\",\"senses\":[{\"part_of_speech\":\"aggettivo\",\"english_meaning\":\"current, present\",\"false_friend_note\":\"attuale ≠ actual\",\"meaning_vi\":\"hiện tại\",\"example_it\":\"La situazione attuale è complessa.\",\"example_vi\":\"Tình hình hiện tại rất phức tạp.\"}]}"
                  }
                }
              ]
            }
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val body = if (url.contains("wiktionary")) {
                    "{}"
                } else {
                    mockAiPayload
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val aiService = AiDictionaryService(
            apiKeyProvider = { "gsk_test_key" },
            baseUrlProvider = { "https://api.groq.com/openai/v1/" },
            client = client
        )
        val repository = WordRepository(
            wordDao = dao,
            aiDictionaryService = aiService
        )

        val result = repository.addWordWithAi("attuale").getOrThrow()
        assertTrue(result is AddAiWordResult.Created)
        val saved = (result as AddAiWordResult.Created).savedWord
        assertEquals("current; present-day", saved.englishMeaning)
        assertTrue(saved.sensesJson.contains("current, present"))
        assertTrue(saved.sensesJson.contains("attuale ≠ actual"))
    }

    private class InMemoryWordDao : WordDao {
        private val words = MutableStateFlow<List<WordWithDetails>>(emptyList())
        private var nextId = 1L

        override fun getAllWords(): Flow<List<WordWithDetails>> = words
        override suspend fun getAllWordsOnce(): List<WordWithDetails> = words.value
        override fun getDueWords(now: Long): Flow<List<WordWithDetails>> =
            words.map { list -> list.filter { it.srsProgress.nextReviewAt <= now } }
        override suspend fun getDueWordsOnce(now: Long): List<WordWithDetails> =
            words.value.filter { it.srsProgress.nextReviewAt <= now }
        override fun observeDueCount(now: Long): Flow<Int> = getDueWords(now).map { it.size }
        override suspend fun getDueCount(now: Long): Int = getDueWordsOnce(now).size
        override suspend fun getTotalWordCount(): Int = words.value.size
        override suspend fun getEarliestUpcomingReviewAt(now: Long): Long? = null
        override suspend fun getUpcomingBatchCount(targetTime: Long, windowMillis: Long): Int = 0
        override suspend fun getUpcomingBatchWordsOnce(targetTime: Long, windowMillis: Long): List<WordWithDetails> = emptyList()
        override fun searchWords(query: String): Flow<List<WordWithDetails>> = words
        override fun getWordById(wordId: Long): Flow<WordWithDetails?> =
            words.map { list -> list.firstOrNull { it.word.id == wordId } }

        override suspend fun insertWord(word: WordEntity): Long {
            val id = if (word.id > 0L) word.id else nextId++
            val entity = word.copy(id = id)
            val existing = words.value.filterNot { it.word.id == id }
            words.value = existing + WordWithDetails(
                word = entity,
                srsProgress = SrsProgressEntity(wordId = id, nextReviewAt = 0L),
                verbConjugation = null
            )
            return id
        }

        override suspend fun updateWord(word: WordEntity) {
            words.value = words.value.map {
                if (it.word.id == word.id) it.copy(word = word) else it
            }
        }

        override suspend fun updateEnglishMeaning(wordId: Long, englishMeaning: String): Int {
            var count = 0
            words.value = words.value.map {
                if (it.word.id == wordId) {
                    count++
                    it.copy(word = it.word.copy(englishMeaning = englishMeaning))
                } else {
                    it
                }
            }
            return count
        }

        override suspend fun deleteWordById(wordId: Long) {
            words.value = words.value.filterNot { it.word.id == wordId }
        }

        override suspend fun insertVerbConjugation(conjugation: VerbConjugationEntity) = Unit
        override suspend fun deleteVerbConjugationByWordId(wordId: Long) = Unit
        override suspend fun insertSrsProgress(progress: SrsProgressEntity) {
            words.value = words.value.map {
                if (it.word.id == progress.wordId) it.copy(srsProgress = progress) else it
            }
        }

        override suspend fun updateSrsProgress(progress: SrsProgressEntity) = insertSrsProgress(progress)
        override suspend fun getSrsProgress(wordId: Long): SrsProgressEntity? =
            words.value.firstOrNull { it.word.id == wordId }?.srsProgress

        override suspend fun getAllWordEntitiesOnce(): List<WordEntity> = words.value.map { it.word }
        override suspend fun getAllSrsProgressOnce(): List<SrsProgressEntity> = words.value.map { it.srsProgress }
        override suspend fun getAllVerbConjugationsOnce(): List<VerbConjugationEntity> = emptyList()
        override suspend fun deleteAllWords() { words.value = emptyList() }
        override suspend fun deleteAllSrsProgress() = Unit
        override suspend fun deleteAllVerbConjugations() = Unit
    }
}
