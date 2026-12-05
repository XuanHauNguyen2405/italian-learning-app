package com.example.italianlearningapp.data.repository

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordDao
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiRateLimitStatus
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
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
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger

class RelatedWordsLogicTest {

    @Test
    fun `normalizeItalianWordKey strips leading Italian articles and normalizes case`() {
        assertEquals("frequenza", WordRepository.normalizeItalianWordKey("la frequenza"))
        assertEquals("frequenza", WordRepository.normalizeItalianWordKey("La Frequenza"))
        assertEquals("frequenza", WordRepository.normalizeItalianWordKey("frequenza"))
        assertEquals("acqua", WordRepository.normalizeItalianWordKey("l'acqua"))
        assertEquals("acqua", WordRepository.normalizeItalianWordKey("L’acqua"))
        assertEquals("libro", WordRepository.normalizeItalianWordKey("il libro"))
        assertEquals("studente", WordRepository.normalizeItalianWordKey("lo studente"))
        assertEquals("amici", WordRepository.normalizeItalianWordKey("gli amici"))
        assertEquals("ragazzi", WordRepository.normalizeItalianWordKey("i ragazzi"))
        assertEquals("abitudini", WordRepository.normalizeItalianWordKey("le abitudini"))
        assertEquals("corso", WordRepository.normalizeItalianWordKey("un corso"))
        assertEquals("piazza", WordRepository.normalizeItalianWordKey("una piazza"))
        assertEquals("amica", WordRepository.normalizeItalianWordKey("un'amica"))
        // Should NOT strip letters from words that do not have a leading article
        assertEquals("italia", WordRepository.normalizeItalianWordKey("Italia"))
        assertEquals("in bocca al lupo", WordRepository.normalizeItalianWordKey("in bocca al lupo"))
    }

    @Test
    fun `sanitizeRelatedWords removes self-references, deduplicates by article-normalized key, and puts lemma first`() {
        val raw = listOf(
            RelatedWordSuggestion("frequentata", "aggettivo", "family", "bản thân từ gốc"),
            RelatedWordSuggestion("la frequenza", "sostantivo", "family", "tần suất, sự thường xuyên"),
            RelatedWordSuggestion("frequenza", "sostantivo", "family", "trùng lặp không mạo từ"),
            RelatedWordSuggestion("frequentare", "verbo", "lemma", "lui tới, theo học"),
            RelatedWordSuggestion("affollato", "aggettivo", "synonym", "đông đúc")
        )

        val result = WordRepository.sanitizeRelatedWords(
            rawRelated = raw,
            sourceWord = "frequentata",
            explicitLemma = "frequentare"
        )

        assertEquals(3, result.size)
        // Lemma must always be first
        assertEquals("frequentare", result[0].word)
        assertEquals("lemma", result[0].relationType)
        // Article-normalized duplicate "frequenza" removed, keeping first ("la frequenza")
        assertEquals("la frequenza", result[1].word)
        assertEquals("affollato", result[2].word)
        // Self-reference excluded
        assertFalse(result.any { it.word.equals("frequentata", ignoreCase = true) })
    }

    @Test
    fun `sanitizeRelatedWords injects explicit lemma when omitted from related_words`() {
        val raw = listOf(
            RelatedWordSuggestion("la frequenza", "sostantivo", "family", "tần suất")
        )

        val result = WordRepository.sanitizeRelatedWords(
            rawRelated = raw,
            sourceWord = "frequentata",
            explicitLemma = "frequentare"
        )

        assertEquals(2, result.size)
        assertEquals("frequentare", result[0].word)
        assertEquals("lemma", result[0].relationType)
        assertEquals("la frequenza", result[1].word)
    }

    @Test
    fun `parseFlashcardJson parses related_words array cleanly`() {
        val service = AiDictionaryService(apiKey = "")
        val raw = """
            {
              "italian_word": "frequentata",
              "article": null,
              "part_of_speech": "aggettivo",
              "cefr_level": "B1",
              "lemma": "frequentare",
              "meaning_vi": "đông đúc, nhiều người lui tới",
              "nuance_note": "Phân từ quá khứ giống cái của frequentare.",
              "senses": [],
              "related_words": [
                {
                  "word": "frequentare",
                  "part_of_speech": "verbo",
                  "relation_type": "lemma",
                  "short_meaning_vi": "lui tới, theo học"
                },
                {
                  "word": "la frequenza",
                  "part_of_speech": "sostantivo",
                  "relation_type": "family",
                  "short_meaning_vi": "tần suất, sự đều đặn"
                },
                {
                  "word": "frequente",
                  "part_of_speech": "aggettivo",
                  "relation_type": "family",
                  "short_meaning_vi": "thường xuyên"
                }
              ],
              "examples": [],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals(3, parsed.relatedWords.size)
        assertEquals("frequentare", parsed.relatedWords[0].word)
        assertEquals("lemma", parsed.relatedWords[0].relationType)
        assertEquals("la frequenza", parsed.relatedWords[1].word)
        assertTrue(parsed.relatedWords[1].shortMeaningVi.contains("tần suất"))
    }

    @Test
    fun `computeCooldownSeconds pauses queue only when remaining tokens below 2500`() {
        val now = 1_000_000L

        // Plenty of remaining tokens -> no pause
        assertEquals(
            0,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 3_200, resetAfterSeconds = 20, recordedAtMillis = now),
                nowMillis = now
            )
        )

        // Remaining tokens < 2500 with reset header -> pause for reset - elapsed + 1s buffer
        assertEquals(
            13,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 1_100, resetAfterSeconds = 15, recordedAtMillis = now - 3_000L),
                nowMillis = now
            )
        )

        // Remaining tokens < 2500 without reset header -> default 15s + 1s buffer = 16s
        assertEquals(
            16,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 900, resetAfterSeconds = null, recordedAtMillis = now),
                nowMillis = now
            )
        )

        // Stale rate-limit header (> 60s old) -> no pause
        assertEquals(
            0,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 500, resetAfterSeconds = 20, recordedAtMillis = now - 65_000L),
                nowMillis = now
            )
        )
    }

    @Test
    fun `sanitizeRelatedWords fixes phonologically wrong articles on related nouns`() {
        val raw = listOf(
            RelatedWordSuggestion("il impasto", "sostantivo", "family", "bột nhào"),
            RelatedWordSuggestion("il studente", "sostantivo", "family", "sinh viên")
        )

        val result = WordRepository.sanitizeRelatedWords(
            rawRelated = raw,
            sourceWord = "impastare",
            explicitLemma = null
        )

        assertEquals(2, result.size)
        assertEquals("l'impasto", result[0].word)
        assertEquals("lo studente", result[1].word)
    }

    @Test
    fun `cleanupDuplicateArticles repairs phonologically wrong articles in-place without losing SRS progress`() =
        runTest {
            val srsImpasto = SrsProgressEntity(
                wordId = 1L,
                repetitions = 4,
                easeFactor = 2.6f,
                intervalDays = 14,
                nextReviewAt = 999_999L,
                rememberCount = 5,
                forgetCount = 1
            )
            val srsCibo = SrsProgressEntity(
                wordId = 2L,
                repetitions = 2,
                easeFactor = 2.5f,
                intervalDays = 6,
                nextReviewAt = 888_888L
            )
            val existingWords = listOf(
                WordWithDetails(
                    word = WordEntity(
                        id = 1L,
                        italianWord = "impasto",
                        article = "il",
                        partOfSpeech = "sostantivo",
                        meaningVi = "bột nhào"
                    ),
                    verbConjugation = null,
                    srsProgress = srsImpasto
                ),
                WordWithDetails(
                    word = WordEntity(
                        id = 2L,
                        italianWord = "cibo",
                        article = "il",
                        partOfSpeech = "sostantivo",
                        meaningVi = "đồ ăn"
                    ),
                    verbConjugation = null,
                    srsProgress = srsCibo
                )
            )

            val updatedWords = mutableListOf<WordEntity>()
            var srsTouched = false
            val fakeDao = Proxy.newProxyInstance(
                WordDao::class.java.classLoader,
                arrayOf(WordDao::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "getAllWordsOnce" -> existingWords
                    "updateWord" -> {
                        updatedWords += args[0] as WordEntity
                        Unit
                    }
                    "updateSrsProgress", "insertSrsProgress", "deleteWordById" -> {
                        srsTouched = true
                        Unit
                    }
                    else -> null
                }
            } as WordDao

            val repository = WordRepository(wordDao = fakeDao)
            val fixedCount = repository.cleanupDuplicateArticles()

            assertEquals(1, fixedCount)
            assertEquals(1, updatedWords.size)
            assertEquals(1L, updatedWords[0].id)
            assertEquals("impasto", updatedWords[0].italianWord)
            assertEquals("l'", updatedWords[0].article)
            assertFalse("Cleanup must never modify or delete SRS progress rows", srsTouched)
        }

    @Test
    fun `addWordWithAi blocks normalized duplicate before calling remote AI and preserves SRS progress`() =
        runTest {
            val originalSrs = SrsProgressEntity(
                wordId = 7L,
                repetitions = 5,
                easeFactor = 2.7f,
                intervalDays = 21,
                nextReviewAt = 2_000_000L,
                rememberCount = 6,
                forgetCount = 0
            )
            val existingCasa = WordWithDetails(
                word = WordEntity(
                    id = 7L,
                    italianWord = "casa",
                    article = "la",
                    partOfSpeech = "sostantivo",
                    meaningVi = "ngôi nhà"
                ),
                verbConjugation = null,
                srsProgress = originalSrs
            )

            val httpCallCount = AtomicInteger(0)
            val insertCount = AtomicInteger(0)
            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    httpCallCount.incrementAndGet()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val fakeDao = Proxy.newProxyInstance(
                WordDao::class.java.classLoader,
                arrayOf(WordDao::class.java)
            ) { _, method, _ ->
                when (method.name) {
                    "getAllWordsOnce" -> listOf(existingCasa)
                    "insertWord", "insertWordWithDetails", "updateSrsProgress" -> {
                        insertCount.incrementAndGet()
                        99L
                    }
                    else -> null
                }
            } as WordDao

            val repository = WordRepository(
                wordDao = fakeDao,
                aiDictionaryService = AiDictionaryService(
                    apiKeyProvider = { "gsk_test_key_123" },
                    client = mockClient
                )
            )

            // Quick-add input with article + extra whitespace/casing must match existing "casa"
            val result = repository.addWordWithAi(
                inputWord = "  La   Casa  ",
                triggerRelatedFlow = true
            )

            assertTrue(result.isSuccess)
            val outcome = result.getOrNull()
            assertTrue("Expected AlreadyExists result", outcome is AddAiWordResult.AlreadyExists)
            assertEquals(7L, (outcome as AddAiWordResult.AlreadyExists).existingWord.word.id)
            assertEquals("Duplicate check must short-circuit BEFORE remote AI call", 0, httpCallCount.get())
            assertEquals("Duplicate must never insert or reset SRS progress", 0, insertCount.get())
        }
}
