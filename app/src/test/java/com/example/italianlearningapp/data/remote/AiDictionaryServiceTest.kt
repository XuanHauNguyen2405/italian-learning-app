package com.example.italianlearningapp.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiDictionaryServiceTest {

    private val service = AiDictionaryService(apiKey = "")

    @Test
    fun `parseFlashcardJson parses verb with full 8 tenses`() {
        val raw = """
            {
              "italian_word": "rendersi conto",
              "article": null,
              "part_of_speech": "verbo",
              "cefr_level": "B2",
              "meaning_vi": "nhận ra, ý thức được",
              "nuance_note": "Thường đi với giới từ 'di' (rendersi conto di qualcosa).",
              "examples": [
                {
                  "it": "Mi sono reso conto dell'errore troppo tardi.",
                  "vi": "Tôi nhận ra lỗi sai quá muộn."
                },
                {
                  "it": "Ti rendi conto di quello che hai fatto?",
                  "vi": "Bạn có nhận ra những gì mình đã làm không?"
                }
              ],
              "conjugation": {
                "verb_group": "-ere (riflessivo)",
                "auxiliary_verb": "essere",
                "past_participle": "reso",
                "is_irregular": true,
                "tenses": {
                  "presente": {
                    "io": "mi rendo",
                    "tu": "ti rendi",
                    "lui_lei": "si rende",
                    "noi": "ci rendiamo",
                    "voi": "vi rendete",
                    "loro": "si rendono"
                  },
                  "passato_prossimo": {
                    "io": "mi sono reso/a",
                    "tu": "ti sei reso/a",
                    "lui_lei": "si è reso/a",
                    "noi": "ci siamo resi/e",
                    "voi": "vi siete resi/e",
                    "loro": "si sono resi/e"
                  },
                  "imperfetto": {
                    "io": "mi rendevo",
                    "tu": "ti rendevi",
                    "lui_lei": "si rendeva",
                    "noi": "ci rendevamo",
                    "voi": "vi rendevate",
                    "loro": "si rendevano"
                  },
                  "futuro_semplice": {
                    "io": "mi renderò",
                    "tu": "ti renderai",
                    "lui_lei": "si renderà",
                    "noi": "ci renderemo",
                    "voi": "vi renderete",
                    "loro": "si renderanno"
                  },
                  "futuro_anteriore": {
                    "io": "mi sarò reso/a",
                    "tu": "ti sarai reso/a",
                    "lui_lei": "si sarà reso/a",
                    "noi": "ci saremo resi/e",
                    "voi": "vi sarete resi/e",
                    "loro": "si saranno resi/e"
                  },
                  "condizionale_presente": {
                    "io": "mi renderei",
                    "tu": "ti renderesti",
                    "lui_lei": "si renderebbe",
                    "noi": "ci renderemmo",
                    "voi": "vi rendereste",
                    "loro": "si renderebbero"
                  },
                  "congiuntivo_presente": {
                    "io": "mi renda",
                    "tu": "ti renda",
                    "lui_lei": "si renda",
                    "noi": "ci rendiamo",
                    "voi": "vi rendiate",
                    "loro": "si rendano"
                  },
                  "congiuntivo_imperfetto": {
                    "io": "mi rendessi",
                    "tu": "ti rendessi",
                    "lui_lei": "si rendesse",
                    "noi": "ci rendessimo",
                    "voi": "vi rendeste",
                    "loro": "si rendessero"
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("rendersi conto", parsed.italianWord)
        assertNull(parsed.article)
        assertEquals("verbo", parsed.partOfSpeech)
        assertEquals("B2", parsed.cefrLevel)
        assertEquals(2, parsed.examples.size)
        assertNotNull(parsed.conjugation)
        assertEquals("essere", parsed.conjugation?.auxiliaryVerb)
        assertEquals("si rendono", parsed.conjugation?.tenses?.presente?.loro)
        assertEquals("ci rendessimo", parsed.conjugation?.tenses?.congiuntivoImperfetto?.noi)
    }

    @Test
    fun `parseFlashcardJson parses noun with null conjugation`() {
        val raw = """
            {
              "italian_word": "abitudine",
              "article": "l'",
              "part_of_speech": "sostantivo",
              "cefr_level": "B1",
              "meaning_vi": "thói quen",
              "nuance_note": "Danh từ giống cái (la/l'abitudine, số nhiều: le abitudini).",
              "examples": [
                {
                  "it": "Ho l'abitudine di bere un caffè la mattina.",
                  "vi": "Tôi có thói quen uống cà phê vào buổi sáng."
                },
                {
                  "it": "È difficile cambiare vecchie abitudini.",
                  "vi": "Thật khó để thay đổi những thói quen cũ."
                }
              ],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("abitudine", parsed.italianWord)
        assertEquals("l'", parsed.article)
        assertEquals("sostantivo", parsed.partOfSpeech)
        assertNull(parsed.conjugation)
        assertEquals(2, parsed.examples.size)
    }

    @Test
    fun `parseFlashcardJson strips think tags and markdown fences`() {
        val raw = """
            <think>
            Analyzing the noun "abitudine" in Italian...
            Checking gender and examples.
            </think>
            ```json
            {
              "italian_word": "abitudine",
              "article": "l'",
              "part_of_speech": "sostantivo",
              "cefr_level": "B1",
              "meaning_vi": "thói quen",
              "nuance_note": "Danh từ giống cái.",
              "examples": [
                {
                  "it": "Ho l'abitudine di leggere.",
                  "vi": "Tôi có thói quen đọc sách."
                }
              ],
              "conjugation": null
            }
            ```
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("abitudine", parsed.italianWord)
        assertEquals("l'", parsed.article)
        assertEquals("sostantivo", parsed.partOfSpeech)
        assertNull(parsed.conjugation)
        assertEquals(1, parsed.examples.size)
    }

    @Test
    fun `parseFlashcardJson parses multi-sense entry with lemma and verb conjugation`() {
        val raw = """
            {
              "italian_word": "frequentata",
              "article": null,
              "part_of_speech": "aggettivo",
              "cefr_level": "B1",
              "lemma": "frequentare",
              "meaning_vi": "đông đúc, nhiều người lui tới; theo học; qua lại, hẹn hò (từ gốc frequentare)",
              "nuance_note": "Dạng giống cái số ít của phân từ quá khứ frequentato (từ động từ frequentare).",
              "senses": [
                {
                  "part_of_speech": "aggettivo",
                  "meaning_vi": "đông đúc, nhộn nhịp, được nhiều người lui tới",
                  "usage_context": "Địa điểm đông người",
                  "collocations": ["una piazza molto frequentata", "una spiaggia frequentata"],
                  "synonyms": ["affollata", "popolare"],
                  "example_it": "Questa piazza è molto frequentata dai turisti.",
                  "example_vi": "Quảng trường này rất đông khách du lịch lui tới."
                },
                {
                  "part_of_speech": "verbo",
                  "meaning_vi": "theo học (trường, khóa học)",
                  "usage_context": "Học tập / Khóa học",
                  "collocations": ["frequentare l'università", "frequentare un corso"],
                  "synonyms": ["seguire"],
                  "example_it": "Frequento un corso di italiano a Milano.",
                  "example_vi": "Tôi đang theo học một khóa tiếng Ý ở Milan."
                }
              ],
              "examples": [
                {
                  "it": "Questa piazza è molto frequentata la sera.",
                  "vi": "Quảng trường này rất đông người vào buổi tối."
                }
              ],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("frequentata", parsed.italianWord)
        assertEquals("frequentare", parsed.lemma)
        assertEquals(2, parsed.senses.size)
        assertEquals("aggettivo", parsed.senses[0].partOfSpeech)
        assertEquals("Địa điểm đông người", parsed.senses[0].usageContext)
        assertEquals(listOf("una piazza molto frequentata", "una spiaggia frequentata"), parsed.senses[0].collocations)
        assertEquals("verbo", parsed.senses[1].partOfSpeech)
        assertEquals(listOf("seguire"), parsed.senses[1].synonyms)
    }

    @Test
    fun `buildFlashcardUserPrompt embeds Wiktionary reference when available`() {
        val ref = "=== Wiktionary (it): frequentare ===\n[Verb]\n1. to attend"
        val promptWithRef = service.buildFlashcardUserPrompt("frequentata", ref)
        val promptWithoutRef = service.buildFlashcardUserPrompt("in bocca al lupo", null)

        assertTrue(promptWithRef.contains("Wiktionary Italian dictionary reference"))
        assertTrue(promptWithRef.contains("frequentare"))
        assertTrue(promptWithRef.contains("natural Vietnamese"))
        assertTrue(promptWithoutRef.contains("in bocca al lupo"))
    }

    @Test
    fun `generateFlashcard fails gracefully when API key is missing`() = runTest {
        val result = service.generateFlashcard("andare")
        assertTrue(result.isFailure)
    }

    @Test
    fun `askAiAboutWord fails gracefully when API key is missing`() = runTest {
        val result = service.askAiAboutWord(
            word = "andare",
            contextMeaning = "đi",
            question = "Khi nào dùng essere?"
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseRetryAfterSeconds handles header, regex body, buffer, and 2s-30s clamping`() {
        // Retry-After header takes precedence
        assertEquals(8, AiDictionaryService.parseRetryAfterSeconds("7", "Please try again in 20s"))

        // Groq body format: "Please try again in 14.23s." -> ceil(14.23) + 1 = 16
        assertEquals(
            16,
            AiDictionaryService.parseRetryAfterSeconds(
                retryAfterHeader = null,
                errorBody = "Rate limit reached for model openai/gpt-oss-120b: Limit 8000, Used 6904, Requested 3366. Please try again in 14.23s."
            )
        )

        // Sub-second clamped to minimum 2s
        assertEquals(2, AiDictionaryService.parseRetryAfterSeconds("0.2", null))
        assertEquals(2, AiDictionaryService.parseRetryAfterSeconds(null, "Please try again in 400ms."))

        // Excessive wait clamped to maximum 30s
        assertEquals(30, AiDictionaryService.parseRetryAfterSeconds("65", null))
        assertEquals(30, AiDictionaryService.parseRetryAfterSeconds(null, "Please try again in 45.8s."))
    }

    @Test
    fun `parseResetDurationSeconds parses Groq duration formats`() {
        assertEquals(13, AiDictionaryService.parseResetDurationSeconds("12.4s"))
        assertEquals(66, AiDictionaryService.parseResetDurationSeconds("1m5.2s"))
        assertEquals(1, AiDictionaryService.parseResetDurationSeconds("500ms"))
        assertEquals(18, AiDictionaryService.parseResetDurationSeconds("18"))
        assertNull(AiDictionaryService.parseResetDurationSeconds(null))
        assertNull(AiDictionaryService.parseResetDurationSeconds(""))
    }

    @Test
    fun `shouldFallbackToFastModel only triggers for default 120b model when wait exceeds 10s`() {
        assertTrue(AiDictionaryService.shouldFallbackToFastModel("openai/gpt-oss-120b", 11))
        assertTrue(AiDictionaryService.shouldFallbackToFastModel("openai/gpt-oss-120b", 25))
        assertEquals(false, AiDictionaryService.shouldFallbackToFastModel("openai/gpt-oss-120b", 10))
        assertEquals(false, AiDictionaryService.shouldFallbackToFastModel("openai/gpt-oss-120b", 4))
        assertEquals(false, AiDictionaryService.shouldFallbackToFastModel("openai/gpt-oss-20b", 25))
        assertEquals(false, AiDictionaryService.shouldFallbackToFastModel("qwen/qwen3.8-27b", 25))
    }

    @Test
    fun `HTTP 429 with short wait delays and retries once with same model and records headers`() = runTest {
        val capturedModels = mutableListOf<String>()
        val recordedDelays = mutableListOf<Long>()
        var attempt = 0

        val mockClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = okio.Buffer()
                req.body?.writeTo(buffer)
                val bodyText = buffer.readUtf8()
                val modelMatch = Regex("\"model\"\\s*:\\s*\"([^\"]+)\"").find(bodyText)
                capturedModels += modelMatch?.groupValues?.get(1).orEmpty()
                attempt++

                if (attempt == 1) {
                    okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .header("x-ratelimit-remaining-tokens", "950")
                        .header("x-ratelimit-reset-tokens", "4.2s")
                        .body(
                            """{"error":{"message":"Rate limit reached. Please try again in 4.2s."}}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else {
                    okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("x-ratelimit-remaining-tokens", "5400")
                        .header("x-ratelimit-reset-tokens", "12s")
                        .body(
                            """{"choices":[{"message":{"content":"Dùng essere cho động từ chuyển động."}}]}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                }
            }
            .build()

        val testService = AiDictionaryService(
            apiKeyProvider = { "gsk_test_key" },
            modelIdProvider = { AiDictionaryService.MODEL_ID },
            client = mockClient,
            delayFn = { ms -> recordedDelays += ms }
        )

        val result = testService.askAiAboutWord("andare", "đi", "Dùng essere hay avere?")

        assertTrue(result.isSuccess)
        assertEquals("Dùng essere cho động từ chuyển động.", result.getOrNull())
        assertEquals(listOf("openai/gpt-oss-120b", "openai/gpt-oss-120b"), capturedModels)
        assertEquals(listOf(6_000L), recordedDelays)
        assertEquals(5400, testService.getLatestRateLimitStatus().remainingTokens)
        assertEquals(12, testService.getLatestRateLimitStatus().resetAfterSeconds)
    }

    @Test
    fun `HTTP 429 on 120b with long wait falls back immediately to gpt-oss-20b`() = runTest {
        val capturedModels = mutableListOf<String>()
        val recordedDelays = mutableListOf<Long>()
        var attempt = 0

        val mockClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = okio.Buffer()
                req.body?.writeTo(buffer)
                val bodyText = buffer.readUtf8()
                val modelMatch = Regex("\"model\"\\s*:\\s*\"([^\"]+)\"").find(bodyText)
                capturedModels += modelMatch?.groupValues?.get(1).orEmpty()
                attempt++

                if (attempt == 1) {
                    okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .body(
                            """{"error":{"message":"Limit 8000, Used 6904, Requested 3366. Please try again in 14.23s."}}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else {
                    okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            """{"choices":[{"message":{"content":"OK fallback"}}]}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                }
            }
            .build()

        val testService = AiDictionaryService(
            apiKeyProvider = { "gsk_test_key" },
            modelIdProvider = { AiDictionaryService.MODEL_ID },
            client = mockClient,
            delayFn = { ms -> recordedDelays += ms }
        )

        val result = testService.askAiAboutWord("frequentare", "theo học", "Giải thích?")

        assertTrue(result.isSuccess)
        assertEquals("OK fallback", result.getOrNull())
        assertEquals(listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b"), capturedModels)
        assertTrue(recordedDelays.isEmpty())
    }

    @Test
    fun `HTTP 429 failing after retry returns friendly Vietnamese rate-limit message`() = runTest {
        val mockClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .header("Retry-After", "9")
                    .body(
                        """{"error":{"message":"Rate limit reached for org_xyz. Please try again in 9s."}}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()

        val testService = AiDictionaryService(
            apiKeyProvider = { "gsk_test_key" },
            modelIdProvider = { "openai/gpt-oss-20b" },
            client = mockClient,
            delayFn = { _ -> }
        )

        val result = testService.askAiAboutWord("frequentare", "theo học", "Giải thích?")

        assertTrue(result.isFailure)
        val errorMsg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(errorMsg.contains("Groq đang bận giới hạn tốc độ"))
        assertTrue(errorMsg.contains("10 giây"))
        assertTrue(errorMsg.contains("gpt-oss-20b"))
    }

    @Test
    fun `parseFlashcardJson parses preposition_guide with multiple preposition contrasts`() {
        val raw = """
            {
              "italian_word": "andare",
              "article": null,
              "part_of_speech": "verbo",
              "cefr_level": "A1",
              "lemma": null,
              "meaning_vi": "đi, di chuyển đến nơi nào đó",
              "nuance_note": "Động từ bất quy tắc, luôn chia với essere.",
              "senses": [],
              "related_words": [],
              "preposition_guide": {
                "contrast_tip": "Dùng 'a' trước thành phố và động từ nguyên mẫu, 'in' trước quốc gia/vùng/phương tiện và địa điểm đuôi -ia, còn 'da' trước người hoặc nghề nghiệp.",
                "usages": [
                  {
                    "preposition": "a",
                    "pattern": "andare a + thành phố / infinito",
                    "meaning_vi": "đi đến (thành phố) / đi để làm gì",
                    "when_to_use": "Thành phố, đảo nhỏ, hoặc trước động từ nguyên mẫu",
                    "example_it": "Vado a Roma a trovare un amico.",
                    "example_vi": "Tôi đi Rome để thăm một người bạn."
                  },
                  {
                    "preposition": "in",
                    "pattern": "andare in + quốc gia / phương tiện / -ia",
                    "meaning_vi": "đi đến (quốc gia/vùng) / đi bằng (phương tiện)",
                    "when_to_use": "Quốc gia, khu vực, phương tiện giao thông, địa điểm kết thúc bằng -ia",
                    "example_it": "Andiamo in Italia in treno.",
                    "example_vi": "Chúng tôi đi Ý bằng tàu hỏa."
                  },
                  {
                    "preposition": "da",
                    "pattern": "andare da + người / nghề nghiệp",
                    "meaning_vi": "đến nhà ai / đến chỗ bác sĩ, thợ...",
                    "when_to_use": "Khi đích đến là một người cụ thể hoặc chuyên gia/cửa tiệm theo nghề",
                    "example_it": "Domani vado dal dentista.",
                    "example_vi": "Ngày mai tôi đi khám nha sĩ."
                  }
                ]
              },
              "examples": [],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertNotNull(parsed.prepositionGuide)
        val guide = parsed.prepositionGuide!!
        assertEquals(3, guide.usages.size)
        assertTrue(guide.contrastTip.contains("thành phố"))
        assertEquals("a", guide.usages[0].preposition)
        assertEquals("in", guide.usages[1].preposition)
        assertEquals("da", guide.usages[2].preposition)
        assertEquals("Domani vado dal dentista.", guide.usages[2].exampleIt)
        assertEquals(
            "🔀 Giới từ: a • in • da",
            com.example.italianlearningapp.ui.components.formatPrepositionPillLabel(guide)
        )
    }

    @Test
    fun `parseFlashcardJson keeps preposition_guide null for concrete nouns and sanitizePrepositionGuide filters empty`() {
        val raw = """
            {
              "italian_word": "tavolo",
              "article": "il",
              "part_of_speech": "sostantivo",
              "cefr_level": "A1",
              "meaning_vi": "cái bàn",
              "nuance_note": "Danh từ giống đực.",
              "preposition_guide": null,
              "examples": [],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)
        assertNull(parsed.prepositionGuide)
        assertNull(
            com.example.italianlearningapp.data.repository.WordRepository.sanitizePrepositionGuide(
                PrepositionGuide(contrastTip = "tip only", usages = emptyList())
            )
        )
        assertNull(
            com.example.italianlearningapp.ui.components.decodePrepositionGuideOrNull("")
        )
        assertEquals(4, com.example.italianlearningapp.data.local.AppDatabase.MIGRATION_4_5.startVersion)
        assertEquals(5, com.example.italianlearningapp.data.local.AppDatabase.MIGRATION_4_5.endVersion)
    }

    @Test
    fun `parseFlashcardJson unwraps array-wrapped LLM response`() {
        val raw = """
            [
              {
                "italian_word": "pensare",
                "article": null,
                "part_of_speech": "verbo",
                "cefr_level": "A2",
                "meaning_vi": "nghĩ, suy nghĩ",
                "nuance_note": "Phân biệt pensare a và pensare di.",
                "senses": null,
                "related_words": null,
                "preposition_guide": null,
                "examples": null,
                "conjugation": null
              }
            ]
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("pensare", parsed.italianWord)
        assertEquals("verbo", parsed.partOfSpeech)
        assertEquals("nghĩ, suy nghĩ", parsed.meaningVi)
        assertTrue(parsed.senses.isEmpty())
        assertTrue(parsed.relatedWords.isEmpty())
        assertTrue(parsed.examples.isEmpty())
        assertNull(parsed.prepositionGuide)
    }

    @Test
    fun `parseFlashcardJson unwraps single-key wrapper objects and stray surrounding prose`() {
        val wrapped = """
            Ecco il JSON richiesto:
            {"data": {"italian_word": "parlare", "part_of_speech": "verbo", "meaning_vi": "nói chuyện"}}
            Spero che sia utile!
        """.trimIndent()

        val parsed = service.parseFlashcardJson(wrapped)

        assertEquals("parlare", parsed.italianWord)
        assertEquals("verbo", parsed.partOfSpeech)
        assertEquals("nói chuyện", parsed.meaningVi)
    }

    @Test
    fun `parseFlashcardJson handles think tags combined with fenced JSON array`() {
        val raw = """
            <think>
            Let me format the Italian verb pensare carefully...
            </think>
            ```json
            [
              {
                "italian_word": "pensare",
                "part_of_speech": "verbo",
                "meaning_vi": "suy nghĩ, cho rằng"
              }
            ]
            ```
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("pensare", parsed.italianWord)
        assertEquals("suy nghĩ, cho rằng", parsed.meaningVi)
    }

    @Test
    fun `parseFlashcardJson throws clear Vietnamese error for empty JSON array`() {
        val failure = runCatching { service.parseFlashcardJson("[]") }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(failure?.message.orEmpty().contains("danh sách rỗng"))
    }

    @Test
    fun `parseFlashcardJson strips duplicated article and parses gender_forms`() {
        val raw = """
            {
              "italian_word": "il il cibo",
              "article": "il",
              "part_of_speech": "sostantivo",
              "cefr_level": "A1",
              "meaning_vi": "thức ăn, đồ ăn",
              "gender_forms": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)
        assertEquals("cibo", parsed.italianWord)
        assertEquals("il", parsed.article)
        assertNull(parsed.genderForms)

        val adjRaw = """
            {
              "italian_word": "frequentata",
              "article": null,
              "part_of_speech": "aggettivo",
              "cefr_level": "B1",
              "meaning_vi": "đông đúc",
              "gender_forms": {
                "masculine_singular": "frequentato",
                "feminine_singular": "frequentata",
                "masculine_plural": "frequentati",
                "feminine_plural": "frequentate",
                "note": "Chia theo giống và số."
              }
            }
        """.trimIndent()

        val parsedAdj = service.parseFlashcardJson(adjRaw)
        assertNotNull(parsedAdj.genderForms)
        assertEquals("frequentato", parsedAdj.genderForms?.masculineSingular)
        assertEquals("frequentata", parsedAdj.genderForms?.feminineSingular)
        assertEquals("frequentati", parsedAdj.genderForms?.masculinePlural)
        assertEquals("frequentate", parsedAdj.genderForms?.femininePlural)
    }

    @Test
    fun `parseFlashcardJson corrects phonologically wrong articles from AI response`() {
        val impastoRaw = """
            {
              "italian_word": "impasto",
              "article": "il",
              "part_of_speech": "sostantivo",
              "cefr_level": "B1",
              "meaning_vi": "bột nhào, hỗn hợp"
            }
        """.trimIndent()

        val parsedImpasto = service.parseFlashcardJson(impastoRaw)
        assertEquals("impasto", parsedImpasto.italianWord)
        assertEquals("l'", parsedImpasto.article)

        val studenteRaw = """
            {
              "italian_word": "il studente",
              "article": "il",
              "part_of_speech": "sostantivo",
              "cefr_level": "A1",
              "meaning_vi": "học sinh, sinh viên"
            }
        """.trimIndent()

        val parsedStudente = service.parseFlashcardJson(studenteRaw)
        assertEquals("studente", parsedStudente.italianWord)
        assertEquals("lo", parsedStudente.article)
    }

    @Test
    fun `parseFlashcardJson rejects blank or malformed italian_word and missing Vietnamese meaning`() {
        val blankWordJson = """
            {
              "italian_word": "   ",
              "part_of_speech": "sostantivo",
              "meaning_vi": "ngôi nhà"
            }
        """.trimIndent()
        val blankWordError = runCatching { service.parseFlashcardJson(blankWordJson) }.exceptionOrNull()
        assertNotNull(blankWordError)
        assertTrue(blankWordError?.message.orEmpty().contains("từ tiếng Ý không hợp lệ"))

        val placeholderWordJson = """
            {
              "italian_word": "null",
              "part_of_speech": "sostantivo",
              "meaning_vi": "ngôi nhà"
            }
        """.trimIndent()
        assertNotNull(runCatching { service.parseFlashcardJson(placeholderWordJson) }.exceptionOrNull())

        val missingMeaningJson = """
            {
              "italian_word": "casa",
              "article": "la",
              "part_of_speech": "sostantivo",
              "meaning_vi": "   ",
              "senses": [
                { "part_of_speech": "sostantivo", "meaning_vi": "   " }
              ]
            }
        """.trimIndent()
        val missingMeaningError = runCatching { service.parseFlashcardJson(missingMeaningJson) }.exceptionOrNull()
        assertNotNull(missingMeaningError)
        assertTrue(missingMeaningError?.message.orEmpty().contains("nghĩa tiếng Việt"))
    }

    @Test
    fun `parseFlashcardJson derives meaning_vi from valid senses and drops empty examples and broken conjugation`() {
        val raw = """
            {
              "italian_word": "parlare",
              "part_of_speech": "verbo",
              "cefr_level": "A1",
              "meaning_vi": "",
              "senses": [
                { "part_of_speech": "verbo", "meaning_vi": "   " },
                { "part_of_speech": "verbo", "meaning_vi": "nói chuyện", "synonyms": ["", "conversare"] },
                { "part_of_speech": "verbo", "meaning_vi": "phát biểu" }
              ],
              "examples": [
                { "it": "Parlo italiano.", "vi": "Tôi nói tiếng Ý." },
                { "it": "Missing vi", "vi": "   " },
                { "it": "", "vi": "Missing it" }
              ],
              "conjugation": {
                "verb_group": "-are",
                "auxiliary_verb": "avere",
                "past_participle": "parlato",
                "is_irregular": false,
                "tenses": {
                  "presente": { "io": "parlo", "tu": "", "lui_lei": "parla", "noi": "parliamo", "voi": "parlate", "loro": "parlano" },
                  "passato_prossimo": { "io": "ho parlato", "tu": "hai parlato", "lui_lei": "ha parlato", "noi": "abbiamo parlato", "voi": "avete parlato", "loro": "hanno parlato" },
                  "imperfetto": { "io": "parlavo", "tu": "parlavi", "lui_lei": "parlava", "noi": "parlavamo", "voi": "parlavate", "loro": "parlavano" },
                  "futuro_semplice": { "io": "parlerò", "tu": "parlerai", "lui_lei": "parlerà", "noi": "parleremo", "voi": "parlerete", "loro": "parleranno" },
                  "futuro_anteriore": { "io": "avrò parlato", "tu": "avrai parlato", "lui_lei": "avrà parlato", "noi": "avremo parlato", "voi": "avrete parlato", "loro": "avranno parlato" },
                  "condizionale_presente": { "io": "parlerei", "tu": "parleresti", "lui_lei": "parlerebbe", "noi": "parleremmo", "voi": "parlereste", "loro": "parlerebbero" },
                  "congiuntivo_presente": { "io": "parli", "tu": "parli", "lui_lei": "parli", "noi": "parliamo", "voi": "parliate", "loro": "parlino" },
                  "congiuntivo_imperfetto": { "io": "parlassi", "tu": "parlassi", "lui_lei": "parlasse", "noi": "parlassimo", "voi": "parlaste", "loro": "parlassero" }
                }
              }
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("parlare", parsed.italianWord)
        assertEquals("nói chuyện; phát biểu", parsed.meaningVi)
        assertEquals(2, parsed.senses.size)
        assertEquals(listOf("conversare"), parsed.senses[0].synonyms)
        assertEquals(1, parsed.examples.size)
        assertEquals("Parlo italiano.", parsed.examples[0].it)
        assertNull("Malformed conjugation with blank cells must be dropped safely", parsed.conjugation)
    }

    @Test
    fun `non-HTTPS base URL is rejected before sending any HTTP request and secrets are sanitized in errors`() =
        runTest {
            var httpCalls = 0
            val mockClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    httpCalls++
                    okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(401)
                        .message("Unauthorized")
                        .body(
                            """{"error":{"message":"Invalid key Bearer gsk_super_secret_999999"}}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                }
                .build()

            val insecureService = AiDictionaryService(
                apiKeyProvider = { "gsk_super_secret_999999" },
                baseUrlProvider = { "http://insecure.example.com/v1/" },
                client = mockClient
            )

            val flashcardRes = insecureService.generateFlashcard("casa")
            assertTrue(flashcardRes.isFailure)
            assertTrue(flashcardRes.exceptionOrNull()?.message.orEmpty().contains("HTTPS"))

            val testConnRes = insecureService.testConnection()
            assertTrue(testConnRes.isFailure)
            assertTrue(testConnRes.exceptionOrNull()?.message.orEmpty().contains("HTTPS"))
            assertEquals("No HTTP request may be sent for insecure http:// base URL", 0, httpCalls)

            // Verify error sanitization redacts API keys & Bearer tokens
            val httpsService = AiDictionaryService(
                apiKeyProvider = { "gsk_super_secret_999999" },
                baseUrlProvider = { "https://api.groq.com/openai/v1/" },
                client = mockClient
            )
            val errResult = httpsService.askAiAboutWord("casa", "nhà", "Giải thích?")
            assertTrue(errResult.isFailure)
            val errMsg = errResult.exceptionOrNull()?.message.orEmpty()
            assertTrue(errMsg.contains("[REDACTED]"))
            assertEquals(false, errMsg.contains("gsk_super_secret_999999"))
        }

    @Test
    fun `parseFlashcardJson extracts and sanitizes EN glosses and false_friend_note while staying backward compatible`() {
        val withEnglishJson = """
            {
              "italian_word": "attuale",
              "part_of_speech": "aggettivo",
              "cefr_level": "B1",
              "english_meaning": "current; present-day\nextra noise line",
              "meaning_vi": "hiện tại",
              "senses": [
                {
                  "part_of_speech": "aggettivo",
                  "english_meaning": "current, present",
                  "false_friend_note": "attuale ≠ actual (thực tế = effettivo)",
                  "meaning_vi": "hiện tại, đương thời",
                  "example_it": "La situazione attuale è complessa.",
                  "example_vi": "Tình hình hiện tại rất phức tạp."
                }
              ]
            }
        """.trimIndent()
        val parsed = service.parseFlashcardJson(withEnglishJson)
        assertEquals("current; present-day extra noise line", parsed.englishMeaning)
        assertEquals("current, present", parsed.senses.single().englishMeaning)
        assertEquals("attuale ≠ actual (thực tế = effettivo)", parsed.senses.single().falseFriendNote)

        val prompt = service.buildFlashcardUserPrompt(
            inputWord = "attuale",
            wiktionaryReference = "aggettivo: presente",
            contextNote = "nghĩa thời sự"
        )
        assertTrue(prompt.contains("english_meaning"))
        assertTrue(prompt.contains("nghĩa thời sự"))
        assertTrue(prompt.contains("Wiktionary"))
        assertEquals("short gloss", service.sanitizeSingleLineEnglishGloss("  short\ngloss  "))
    }

    @Test
    fun `parseEnglishGlossBatchJson validates IDs, filters blanks, handles wrappers, and sanitizes notes`() {
        val rawArrayJson = """
            ```json
            [
              {"id": 1, "englishMeaning": "habit\ncustom", "falseFriendNote": "note\nline"},
              {"id": 2, "english_meaning": "   "},
              {"id": 999, "englishMeaning": "hallucinated id"},
              {"id": 1, "englishMeaning": "duplicate ignored"},
              {"id": "3", "english_meaning": "maybe; if only"}
            ]
            ```
        """.trimIndent()
        val parsed = service.parseEnglishGlossBatchJson(
            rawJson = rawArrayJson,
            allowedIds = setOf(1L, 2L, 3L, 4L)
        )
        assertEquals(2, parsed.size)
        assertEquals(1L, parsed[0].id)
        assertEquals("habit custom", parsed[0].englishMeaning)
        assertEquals("note line", parsed[0].falseFriendNote)
        assertEquals(3L, parsed[1].id)
        assertEquals("maybe; if only", parsed[1].englishMeaning)

        val wrappedJson = """
            {
              "items": [
                {"id": 4, "englishMeaning": "to realize"}
              ]
            }
        """.trimIndent()
        val wrapped = service.parseEnglishGlossBatchJson(
            rawJson = wrappedJson,
            allowedIds = setOf(4L)
        )
        assertEquals(1, wrapped.size)
        assertEquals(4L, wrapped.single().id)
        assertEquals("to realize", wrapped.single().englishMeaning)
    }
}
