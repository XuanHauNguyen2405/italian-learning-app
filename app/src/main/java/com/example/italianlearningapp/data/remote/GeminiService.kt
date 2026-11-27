package com.example.italianlearningapp.data.remote

import com.example.italianlearningapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class GeminiService(
    private val apiKey: String = BuildConfig.AI_API_KEY,
    private val baseUrl: String = BASE_URL,
    private val modelId: String = MODEL_ID,
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = defaultJson()
) {

    suspend fun generateFlashcard(inputWord: String): Result<GeminiFlashcardResponse> {
        val trimmed = inputWord.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Input word cannot be empty"))
        }

        val systemPrompt = buildString {
            appendLine(FLASHCARD_SYSTEM_INSTRUCTION)
            appendLine()
            appendLine("Respond ONLY with a valid JSON object matching this exact JSON schema:")
            append(flashcardResponseSchema.toString())
        }

        val requestPayload = buildJsonObject {
            put("model", modelId)
            put("temperature", 0.2)
            put("reasoning_effort", REASONING_EFFORT)
            put("max_completion_tokens", MAX_COMPLETION_TOKENS)
            putJsonObject("response_format") {
                put("type", "json_object")
            }
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    }
                )
                add(
                    buildJsonObject {
                        put("role", "user")
                        put(
                            "content",
                            "Generate a complete Italian flashcard JSON entry for: \"$trimmed\""
                        )
                    }
                )
            }
        }

        return executeChatCompletion(requestPayload).mapCatching { responseText ->
            parseFlashcardJson(responseText)
        }
    }

    suspend fun askAiAboutWord(
        word: String,
        contextMeaning: String,
        question: String
    ): Result<String> {
        val trimmedQuestion = question.trim()
        if (trimmedQuestion.isEmpty()) {
            return Result.failure(IllegalArgumentException("Question cannot be empty"))
        }

        val userPrompt = buildString {
            appendLine("Italian word/expression: $word")
            if (contextMeaning.isNotBlank()) {
                appendLine("Vietnamese meaning in flashcard: $contextMeaning")
            }
            appendLine("Learner's question: $trimmedQuestion")
        }

        val requestPayload = buildJsonObject {
            put("model", modelId)
            put("temperature", 0.4)
            put("reasoning_effort", REASONING_EFFORT)
            put("max_completion_tokens", MAX_COMPLETION_TOKENS)
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", GRAMMAR_QA_SYSTEM_INSTRUCTION)
                    }
                )
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("content", userPrompt)
                    }
                )
            }
        }

        return executeChatCompletion(requestPayload)
    }

    internal fun parseFlashcardJson(rawJson: String): GeminiFlashcardResponse {
        val withoutThinkTags = rawJson
            .replace(THINK_TAG_REGEX, "")
            .trim()
        val cleaned = withoutThinkTags
            .replace(OPENING_FENCE_REGEX, "")
            .replace(CLOSING_FENCE_REGEX, "")
            .trim()
        return json.decodeFromString<GeminiFlashcardResponse>(cleaned)
    }

    private suspend fun executeChatCompletion(payload: JsonObject): Result<String> =
        withContext(Dispatchers.IO) {
            val resolvedKey = apiKey.trim()
            if (resolvedKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "AI_API_KEY is missing. Add AI_API_KEY=... to local.properties."
                    )
                )
            }

            val endpoint = "${baseUrl.trimEnd('/')}/chat/completions"
            val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $resolvedKey")
                .post(requestBody)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body.string()
                    val parsedEnvelope = runCatching {
                        json.decodeFromString<OpenAiChatCompletionResponse>(rawBody)
                    }.getOrNull()

                    if (!response.isSuccessful) {
                        val errorMessage = parsedEnvelope?.error?.message
                            ?: "AI API HTTP ${response.code}: ${response.message}"
                        return@withContext Result.failure(IOException(errorMessage))
                    }

                    if (parsedEnvelope?.error != null) {
                        val err = parsedEnvelope.error
                        return@withContext Result.failure(
                            IOException(err.message ?: "AI API error (${err.code?.content})")
                        )
                    }

                    val text = parsedEnvelope
                        ?.choices
                        ?.firstOrNull()
                        ?.message
                        ?.content
                        ?.trim()

                    if (text.isNullOrEmpty()) {
                        return@withContext Result.failure(
                            IllegalStateException("AI provider returned an empty response")
                        )
                    }

                    Result.success(text)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    companion object {
        const val BASE_URL = "https://api.groq.com/openai/v1/"
        const val MODEL_ID = "openai/gpt-oss-120b"
        private const val REASONING_EFFORT = "low"
        private const val MAX_COMPLETION_TOKENS = 4096

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val THINK_TAG_REGEX = Regex("(?is)<think>.*?</think>")
        private val OPENING_FENCE_REGEX = Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE)
        private val CLOSING_FENCE_REGEX = Regex("\\s*```$")

        private const val FLASHCARD_SYSTEM_INSTRUCTION =
            "You are an expert Italian tutor for Vietnamese learners (B1-B2). " +
                "Given an Italian word or expression, return accurate Vietnamese meaning, " +
                "usage nuance, 2 natural Italian example sentences with Vietnamese translations, " +
                "and full conjugation data ONLY if `part_of_speech` is `verbo` " +
                "(including reflexive verbs like `rendersi`). Otherwise set `conjugation` to null."

        private const val GRAMMAR_QA_SYSTEM_INSTRUCTION =
            "You are an expert Italian tutor for Vietnamese B1-B2 learners. " +
                "Answer the learner's grammar or usage question concisely and clearly in Vietnamese " +
                "(explain prepositions, essere vs avere, pronomi combinati, register, or synonyms " +
                "with short Italian examples and Vietnamese translations)."

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

        private fun tensePersonsSchema(): JsonObject = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("io") { put("type", "STRING") }
                putJsonObject("tu") { put("type", "STRING") }
                putJsonObject("lui_lei") { put("type", "STRING") }
                putJsonObject("noi") { put("type", "STRING") }
                putJsonObject("voi") { put("type", "STRING") }
                putJsonObject("loro") { put("type", "STRING") }
            }
            putJsonArray("required") {
                add("io")
                add("tu")
                add("lui_lei")
                add("noi")
                add("voi")
                add("loro")
            }
        }

        private val flashcardResponseSchema: JsonObject = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("italian_word") { put("type", "STRING") }
                putJsonObject("article") {
                    put("type", "STRING")
                    put("nullable", true)
                }
                putJsonObject("part_of_speech") {
                    put("type", "STRING")
                    putJsonArray("enum") {
                        add("verbo")
                        add("sostantivo")
                        add("aggettivo")
                        add("avverbio")
                        add("espressione")
                    }
                }
                putJsonObject("cefr_level") { put("type", "STRING") }
                putJsonObject("meaning_vi") { put("type", "STRING") }
                putJsonObject("nuance_note") { put("type", "STRING") }
                putJsonObject("examples") {
                    put("type", "ARRAY")
                    putJsonObject("items") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("it") { put("type", "STRING") }
                            putJsonObject("vi") { put("type", "STRING") }
                        }
                        putJsonArray("required") {
                            add("it")
                            add("vi")
                        }
                    }
                }
                putJsonObject("conjugation") {
                    put("type", "OBJECT")
                    put("nullable", true)
                    putJsonObject("properties") {
                        putJsonObject("verb_group") { put("type", "STRING") }
                        putJsonObject("auxiliary_verb") { put("type", "STRING") }
                        putJsonObject("past_participle") { put("type", "STRING") }
                        putJsonObject("is_irregular") { put("type", "BOOLEAN") }
                        putJsonObject("tenses") {
                            put("type", "OBJECT")
                            putJsonObject("properties") {
                                val persons = tensePersonsSchema()
                                put("presente", persons)
                                put("passato_prossimo", persons)
                                put("imperfetto", persons)
                                put("futuro_semplice", persons)
                                put("futuro_anteriore", persons)
                                put("condizionale_presente", persons)
                                put("congiuntivo_presente", persons)
                                put("congiuntivo_imperfetto", persons)
                            }
                            putJsonArray("required") {
                                add("presente")
                                add("passato_prossimo")
                                add("imperfetto")
                                add("futuro_semplice")
                                add("futuro_anteriore")
                                add("condizionale_presente")
                                add("congiuntivo_presente")
                                add("congiuntivo_imperfetto")
                            }
                        }
                    }
                    putJsonArray("required") {
                        add("verb_group")
                        add("auxiliary_verb")
                        add("past_participle")
                        add("is_irregular")
                        add("tenses")
                    }
                }
            }
            putJsonArray("required") {
                add("italian_word")
                add("article")
                add("part_of_speech")
                add("cefr_level")
                add("meaning_vi")
                add("nuance_note")
                add("examples")
                add("conjugation")
            }
        }
    }
}
