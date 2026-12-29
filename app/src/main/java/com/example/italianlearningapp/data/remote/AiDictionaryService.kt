package com.example.italianlearningapp.data.remote

import com.example.italianlearningapp.BuildConfig
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

data class AiRateLimitStatus(
    val remainingTokens: Int? = null,
    val resetAfterSeconds: Int? = null,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Provider-neutral OpenAI-compatible AI dictionary & grammar Q&A client
 * (defaults to Groq's free tier, supports custom HTTPS OpenAI-compatible providers).
 */
class AiDictionaryService(
    private val apiKeyProvider: () -> String,
    private val baseUrlProvider: () -> String = { BASE_URL },
    private val modelIdProvider: () -> String = { MODEL_ID },
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = defaultJson(),
    private val wiktionaryService: WiktionaryService = WiktionaryService(),
    private val clockProvider: () -> Long = { System.currentTimeMillis() },
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {
    constructor(
        apiKey: String = BuildConfig.AI_API_KEY,
        baseUrl: String = BASE_URL,
        modelId: String = MODEL_ID,
        client: OkHttpClient = defaultOkHttpClient(),
        json: Json = defaultJson(),
        wiktionaryService: WiktionaryService = WiktionaryService()
    ) : this(
        apiKeyProvider = { apiKey },
        baseUrlProvider = { baseUrl },
        modelIdProvider = { modelId },
        client = client,
        json = json,
        wiktionaryService = wiktionaryService
    )

    @Volatile
    private var latestRateLimitStatus: AiRateLimitStatus = AiRateLimitStatus()

    fun hasApiKey(): Boolean = apiKeyProvider().trim().isNotBlank()

    fun getLatestRateLimitStatus(): AiRateLimitStatus = latestRateLimitStatus

    fun clearRateLimitStatus() {
        latestRateLimitStatus = AiRateLimitStatus()
    }

    suspend fun generateFlashcard(
        inputWord: String,
        contextNote: String? = null
    ): Result<GeminiFlashcardResponse> {
        val trimmed = inputWord.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Input word cannot be empty"))
        }

        // Fast-fail before hitting Wiktionary if API key is missing or Base URL is insecure/invalid
        if (!hasApiKey()) {
            return Result.failure(
                IllegalStateException(
                    "AI_API_KEY is missing. Enter an API key in Settings or add AI_API_KEY=... to local.properties."
                )
            )
        }
        val baseUrlValidation = AiConfigPreferences.validateBaseUrl(baseUrlProvider())
        if (baseUrlValidation.isFailure) {
            return Result.failure(
                baseUrlValidation.exceptionOrNull()
                    ?: IllegalArgumentException("Base URL không hợp lệ.")
            )
        }

        val wiktionaryReference = wiktionaryService.fetchItalianDictionaryReference(trimmed)
        val resolvedModel = modelIdProvider().trim().ifBlank { MODEL_ID }
        val userPrompt = buildFlashcardUserPrompt(
            inputWord = trimmed,
            wiktionaryReference = wiktionaryReference,
            contextNote = contextNote
        )

        val requestPayload = buildJsonObject {
            put("model", resolvedModel)
            put("temperature", 0.15)
            put("reasoning_effort", REASONING_EFFORT)
            put("max_completion_tokens", MAX_COMPLETION_TOKENS)
            putJsonObject("response_format") {
                put("type", "json_object")
            }
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", FLASHCARD_SYSTEM_PROMPT)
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

        return executeChatCompletion(requestPayload).mapCatching { responseText ->
            parseFlashcardJson(responseText)
        }
    }

    internal fun buildFlashcardUserPrompt(
        inputWord: String,
        wiktionaryReference: String?,
        contextNote: String? = null
    ): String = buildString {
        appendLine("Target Italian word: \"$inputWord\"")
        val cleanContext = contextNote?.trim().orEmpty()
        if (cleanContext.isNotEmpty()) {
            appendLine("Learner context note (prioritize accurate meaning for this context): \"$cleanContext\"")
        }
        if (!wiktionaryReference.isNullOrBlank()) {
            appendLine()
            appendLine("Wiktionary Italian dictionary reference:")
            appendLine(wiktionaryReference.take(WiktionaryService.MAX_REFERENCE_CHARS))
        }
        appendLine()
        append(
            "Generate `english_meaning` and each sense's `english_meaning` FIRST (concise everyday English glosses), " +
                "then write natural Vietnamese ordered strictly by everyday spoken Italian frequency (B1-B2 first; rare/archaic last). " +
                "Include `false_friend_note` when relevant (e.g. 'attuale -> EN: current (≠ actual)'). " +
                "Use natural idiomatic/reflexive Vietnamese (no word-for-word calques) and verify verb transitivity/auxiliary (essere vs avere). " +
                "Put article ONLY in `article` and ONLY the bare word in `italian_word`. " +
                "Set `lemma` if inflected, populate `conjugation` for the infinitive if a verb, " +
                "populate `gender_forms` ONLY for adjectives or gendered noun pairs (else null), " +
                "populate `preposition_guide` ONLY if the word/lemma has important preposition contrasts (else null), " +
                "and list 3-5 `related_words` (lemma first if inflected, include noun articles, exclude the input word)."
        )
    }.trim()

    suspend fun askAiAboutWord(
        word: String,
        contextMeaning: String,
        question: String
    ): Result<String> {
        val trimmedQuestion = question.trim()
        if (trimmedQuestion.isEmpty()) {
            return Result.failure(IllegalArgumentException("Question cannot be empty"))
        }

        val resolvedModel = modelIdProvider().trim().ifBlank { MODEL_ID }
        val userPrompt = buildString {
            appendLine("Italian word/expression: $word")
            if (contextMeaning.isNotBlank()) {
                appendLine("Vietnamese meaning in flashcard: $contextMeaning")
            }
            appendLine("Learner's question: $trimmedQuestion")
        }

        val requestPayload = buildJsonObject {
            put("model", resolvedModel)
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

    /**
     * Generates concise 1-line English glosses (L3 bridge) for a batch of legacy words in ONE
     * compact JSON-array AI call without regenerating Vietnamese meanings, examples, or conjugations.
     * Single-attempt HTTP execution returns typed [AiBatchError] instances so callers control
     * retry/backoff countdowns cleanly.
     */
    suspend fun generateEnglishGlossBatch(
        items: List<EnglishGlossBatchInput>
    ): Result<List<EnglishGlossBatchResult>> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext Result.success(emptyList())
        }

        val resolvedKey = apiKeyProvider().trim()
        if (resolvedKey.isBlank()) {
            return@withContext Result.failure(
                AiBatchError.FatalAuthOrConfig(
                    message = "Chưa có AI_API_KEY. Hãy vào Cài đặt để nhập API key."
                )
            )
        }
        val validatedBaseUrl = AiConfigPreferences.validateBaseUrl(baseUrlProvider())
            .getOrElse { error ->
                return@withContext Result.failure(
                    AiBatchError.FatalAuthOrConfig(
                        message = error.message.orEmpty().ifBlank { "Base URL không hợp lệ." },
                        cause = error
                    )
                )
            }
        val endpoint = "${validatedBaseUrl.trimEnd('/')}/chat/completions"
        val resolvedModel = modelIdProvider().trim().ifBlank { MODEL_ID }
        val userPrompt = buildEnglishGlossBatchUserPrompt(items)

        val requestPayload = buildJsonObject {
            put("model", resolvedModel)
            put("temperature", 0.15)
            put("reasoning_effort", REASONING_EFFORT)
            put("max_completion_tokens", BATCH_GLOSS_MAX_COMPLETION_TOKENS)
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "system")
                        put("content", ENGLISH_GLOSS_BATCH_SYSTEM_PROMPT)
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

        val outcome = executeSingleAttempt(
            endpoint = endpoint,
            apiKey = resolvedKey,
            payload = requestPayload
        )
        if (outcome.result.isFailure) {
            val error = outcome.result.exceptionOrNull()
            val safeMessage = sanitizeSensitiveError(
                raw = error?.message.orEmpty().ifBlank { "Lỗi kết nối máy chủ AI." },
                apiKey = resolvedKey
            )
            val typedError: AiBatchError = when (val code = outcome.httpCode) {
                401, 403 -> AiBatchError.FatalAuthOrConfig(
                    message = "API Key không hợp lệ hoặc bị từ chối (HTTP $code).",
                    httpCode = code,
                    cause = error
                )
                HTTP_TOO_MANY_REQUESTS -> {
                    val hasExplicitWait = !outcome.retryAfterHeader.isNullOrBlank() ||
                        (!outcome.rawErrorBody.isNullOrBlank() &&
                            TRY_AGAIN_SECONDS_REGEX.containsMatchIn(outcome.rawErrorBody))
                    val parsedWait = if (hasExplicitWait) {
                        parseRetryAfterSeconds(
                            retryAfterHeader = outcome.retryAfterHeader,
                            errorBody = outcome.rawErrorBody,
                            maxWaitSeconds = MAX_BATCH_RETRY_WAIT_SECONDS
                        )
                    } else {
                        null
                    }
                    AiBatchError.RateLimit(
                        retryAfterSeconds = parsedWait,
                        message = safeMessage,
                        cause = error
                    )
                }
                else -> AiBatchError.Transient(
                    message = safeMessage,
                    httpCode = code,
                    isParseError = false,
                    cause = error
                )
            }
            return@withContext Result.failure(typedError)
        }

        val rawContent = outcome.result.getOrNull().orEmpty()
        val allowedIds = items.mapTo(HashSet(items.size)) { it.id }
        return@withContext runCatching {
            parseEnglishGlossBatchJson(rawContent, allowedIds)
        }.recoverCatching { parseError ->
            throw AiBatchError.Transient(
                message = parseError.message.orEmpty()
                    .ifBlank { "AI trả về JSON không hợp lệ cho lô nghĩa tiếng Anh." },
                httpCode = outcome.httpCode,
                isParseError = true,
                cause = parseError
            )
        }
    }

    internal fun buildEnglishGlossBatchUserPrompt(items: List<EnglishGlossBatchInput>): String {
        val payload = buildJsonArray {
            for (item in items) {
                add(
                    buildJsonObject {
                        put("id", item.id)
                        put("it", item.italianWord.trim())
                        put("vi", item.vietnameseMeaning.trim())
                        if (item.partOfSpeech.isNotBlank()) {
                            put("pos", item.partOfSpeech.trim())
                        }
                        if (item.contextExample.isNotBlank()) {
                            put("ex", item.contextExample.trim().take(120))
                        }
                    }
                )
            }
        }
        return payload.toString()
    }

    internal fun parseEnglishGlossBatchJson(
        rawJson: String,
        allowedIds: Set<Long>
    ): List<EnglishGlossBatchResult> {
        val withoutThinkTags = rawJson
            .replace(THINK_TAG_REGEX, "")
            .trim()
        val cleaned = withoutThinkTags
            .replace(OPENING_FENCE_REGEX, "")
            .replace(CLOSING_FENCE_REGEX, "")
            .trim()

        val rootElement = parseResilientJsonElement(cleaned)
        val arrayElement = extractBatchJsonArray(rootElement)
            ?: throw IllegalStateException("AI không trả về mảng JSON hợp lệ cho nghĩa tiếng Anh.")

        val results = mutableListOf<EnglishGlossBatchResult>()
        val seenIds = mutableSetOf<Long>()
        for (entry in arrayElement) {
            val obj = entry as? JsonObject ?: continue
            val rawId = obj["id"]?.let { el ->
                (el as? JsonPrimitive)?.longOrNull
                    ?: (el as? JsonPrimitive)?.contentOrNull?.trim()?.toLongOrNull()
            } ?: continue
            if (rawId !in allowedIds || !seenIds.add(rawId)) continue

            val rawEnglish = (obj["englishMeaning"] ?: obj["english_meaning"])
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
                .orEmpty()
            val sanitizedEnglish = sanitizeSingleLineEnglishGloss(rawEnglish)
            if (sanitizedEnglish.isEmpty()) continue

            val rawFalseFriend = (obj["falseFriendNote"] ?: obj["false_friend_note"])
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
                .orEmpty()
            val sanitizedFalseFriend = sanitizeFalseFriendNote(rawFalseFriend)

            results += EnglishGlossBatchResult(
                id = rawId,
                englishMeaning = sanitizedEnglish,
                falseFriendNote = sanitizedFalseFriend
            )
        }
        return results
    }

    private fun extractBatchJsonArray(element: JsonElement, depth: Int = 0): JsonArray? {
        if (depth > 2) return null
        return when (element) {
            is JsonArray -> element
            is JsonObject -> {
                val candidate = element["items"]
                    ?: element["results"]
                    ?: element["data"]
                    ?: if (element.size == 1) element.values.first() else null
                when (candidate) {
                    is JsonArray -> candidate
                    is JsonObject -> extractBatchJsonArray(candidate, depth + 1)
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun sanitizeFalseFriendNote(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .trim('"', '\'', '“', '”')
        if (cleaned.isEmpty() || isPlaceholderValue(cleaned)) return ""
        return if (cleaned.length <= MAX_FALSE_FRIEND_NOTE_LENGTH) {
            cleaned
        } else {
            cleaned.take(MAX_FALSE_FRIEND_NOTE_LENGTH - 1).trimEnd(' ', ',', ';') + "…"
        }
    }

    suspend fun testConnection(
        apiKeyOverride: String? = null,
        baseUrlOverride: String? = null,
        modelIdOverride: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val resolvedKey = (apiKeyOverride ?: apiKeyProvider()).trim()
        if (resolvedKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Vui lòng nhập API Key trước khi kiểm tra.")
            )
        }

        val validatedBaseUrl = AiConfigPreferences.validateBaseUrl(
            baseUrlOverride ?: baseUrlProvider()
        ).getOrElse { error ->
            return@withContext Result.failure(error)
        }
        val resolvedModel = (modelIdOverride ?: modelIdProvider()).trim().ifBlank { MODEL_ID }
        val endpoint = "${validatedBaseUrl.trimEnd('/')}/chat/completions"

        val payload = buildJsonObject {
            put("model", resolvedModel)
            put("temperature", 0.0)
            put("reasoning_effort", REASONING_EFFORT)
            put("max_completion_tokens", TEST_MAX_COMPLETION_TOKENS)
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("content", "Reply with OK.")
                    }
                )
            }
        }

        val request = try {
            Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $resolvedKey")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
        } catch (_: IllegalArgumentException) {
            return@withContext Result.failure(
                IllegalArgumentException("Base URL không hợp lệ.")
            )
        }

        try {
            client.newCall(request).execute().use { response ->
                recordRateLimitHeaders(response.headers)
                val rawBody = response.body.string()
                val parsedEnvelope = runCatching {
                    json.decodeFromString<OpenAiChatCompletionResponse>(rawBody)
                }.getOrNull()

                if (!response.isSuccessful) {
                    val serverMsg = sanitizeSensitiveError(
                        raw = parsedEnvelope?.error?.message.orEmpty(),
                        apiKey = resolvedKey
                    )
                    val friendlyMessage = mapTestConnectionError(
                        httpCode = response.code,
                        serverMessage = serverMsg,
                        modelId = resolvedModel
                    )
                    return@withContext Result.failure(IOException(friendlyMessage))
                }

                if (parsedEnvelope?.error != null) {
                    val serverMsg = sanitizeSensitiveError(
                        raw = parsedEnvelope.error.message.orEmpty(),
                        apiKey = resolvedKey
                    )
                    val friendlyMessage = mapTestConnectionError(
                        httpCode = response.code,
                        serverMessage = serverMsg,
                        modelId = resolvedModel
                    )
                    return@withContext Result.failure(IOException(friendlyMessage))
                }

                val hasChoice = parsedEnvelope?.choices?.isNotEmpty() == true
                if (!hasChoice) {
                    return@withContext Result.failure(
                        IllegalStateException("Máy chủ không trả về phản hồi hợp lệ.")
                    )
                }

                Result.success("Kết nối thành công! ($resolvedModel)")
            }
        } catch (_: UnknownHostException) {
            Result.failure(IOException("Không có kết nối mạng"))
        } catch (_: ConnectException) {
            Result.failure(IOException("Không có kết nối mạng"))
        } catch (_: SocketTimeoutException) {
            Result.failure(IOException("Quá thời gian kết nối. Vui lòng kiểm tra mạng."))
        } catch (_: IOException) {
            Result.failure(IOException("Không có kết nối mạng"))
        } catch (e: Exception) {
            val safeMessage = sanitizeSensitiveError(
                raw = e.message.orEmpty(),
                apiKey = resolvedKey
            ).ifBlank { "Không thể kết nối tới máy chủ AI." }
            Result.failure(IllegalStateException(safeMessage))
        }
    }

    internal fun parseFlashcardJson(rawJson: String): GeminiFlashcardResponse {
        val withoutThinkTags = rawJson
            .replace(THINK_TAG_REGEX, "")
            .trim()
        val cleaned = withoutThinkTags
            .replace(OPENING_FENCE_REGEX, "")
            .replace(CLOSING_FENCE_REGEX, "")
            .trim()

        val rootElement = parseResilientJsonElement(cleaned)
        val targetObject = extractFlashcardJsonObject(rootElement)
        val parsed = json.decodeFromJsonElement<GeminiFlashcardResponse>(targetObject)
        return validateAndSanitizeFlashcard(parsed)
    }

    internal fun validateAndSanitizeFlashcard(
        parsed: GeminiFlashcardResponse
    ): GeminiFlashcardResponse {
        val (cleanArticle, cleanWord) = ItalianWordFormatter.normalizeWordAndArticle(
            rawWord = parsed.italianWord,
            rawArticle = parsed.article
        )
        if (!isValidHeadword(cleanWord)) {
            throw IllegalStateException(
                "AI trả về từ tiếng Ý không hợp lệ hoặc bị trống. Vui lòng thử lại."
            )
        }

        val normalizedPos = parsed.partOfSpeech
            .trim()
            .lowercase()
            .takeIf { it.isNotEmpty() && !isPlaceholderValue(it) }
            ?: "sostantivo"

        val sanitizedSenses = parsed.senses.mapNotNull { sense ->
            val meaning = sense.meaningVi.trim()
            if (meaning.isEmpty() || isPlaceholderValue(meaning)) {
                return@mapNotNull null
            }
            val sensePos = sense.partOfSpeech
                .trim()
                .lowercase()
                .takeIf { it.isNotEmpty() && !isPlaceholderValue(it) }
                ?: normalizedPos
            sense.copy(
                partOfSpeech = sensePos,
                englishMeaning = sanitizeSingleLineEnglishGloss(sense.englishMeaning),
                meaningVi = meaning,
                falseFriendNote = sense.falseFriendNote
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .takeUnless { isPlaceholderValue(it) }
                    .orEmpty(),
                usageContext = sense.usageContext.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                collocations = sense.collocations
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !isPlaceholderValue(it) },
                synonyms = sense.synonyms
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !isPlaceholderValue(it) },
                exampleIt = sense.exampleIt.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                exampleVi = sense.exampleVi.trim().takeUnless { isPlaceholderValue(it) }.orEmpty()
            )
        }

        val resolvedEnglishMeaning = sanitizeSingleLineEnglishGloss(parsed.englishMeaning)
            .ifEmpty {
                sanitizedSenses
                    .map { it.englishMeaning }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(2)
                    .joinToString("; ")
                    .let { sanitizeSingleLineEnglishGloss(it) }
            }

        val rawMeaning = parsed.meaningVi.trim().takeUnless { isPlaceholderValue(it) }.orEmpty()
        val resolvedMeaning = rawMeaning.ifEmpty {
            sanitizedSenses
                .map { it.meaningVi }
                .distinct()
                .take(2)
                .joinToString("; ")
        }
        if (resolvedMeaning.isEmpty()) {
            throw IllegalStateException(
                "AI không trả về nghĩa tiếng Việt hợp lệ cho \"$cleanWord\". Vui lòng thử lại."
            )
        }

        val sanitizedExamples = parsed.examples.mapNotNull { example ->
            val itText = example.it.trim()
            val viText = example.vi.trim()
            if (itText.isEmpty() || viText.isEmpty() ||
                isPlaceholderValue(itText) || isPlaceholderValue(viText)
            ) {
                null
            } else {
                GeminiExampleDto(it = itText, vi = viText)
            }
        }

        val sanitizedRelated = parsed.relatedWords.mapNotNull { rel ->
            val word = rel.word.trim()
            if (word.isEmpty() || isPlaceholderValue(word) || !isValidHeadword(word)) {
                null
            } else {
                rel.copy(
                    word = word,
                    partOfSpeech = rel.partOfSpeech.trim().lowercase().ifEmpty { "sostantivo" },
                    relationType = rel.relationType.trim().lowercase().ifEmpty { "family" },
                    shortMeaningVi = rel.shortMeaningVi.trim().takeUnless { isPlaceholderValue(it) }.orEmpty()
                )
            }
        }

        val sanitizedPrepGuide = parsed.prepositionGuide?.let { guide ->
            val validUsages = guide.usages.mapNotNull { usage ->
                val prep = usage.preposition.trim()
                val meaning = usage.meaningVi.trim()
                if (prep.isEmpty() || meaning.isEmpty() ||
                    isPlaceholderValue(prep) || isPlaceholderValue(meaning)
                ) {
                    null
                } else {
                    usage.copy(
                        preposition = prep,
                        pattern = usage.pattern.trim().ifEmpty { prep },
                        meaningVi = meaning,
                        whenToUse = usage.whenToUse.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                        exampleIt = usage.exampleIt.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                        exampleVi = usage.exampleVi.trim().takeUnless { isPlaceholderValue(it) }.orEmpty()
                    )
                }
            }
            if (validUsages.isEmpty()) null
            else PrepositionGuide(
                contrastTip = guide.contrastTip.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                usages = validUsages
            )
        }

        val sanitizedGenderForms = parsed.genderForms?.let { gender ->
            val mascSg = gender.masculineSingular.trim()
            val femSg = gender.feminineSingular.trim()
            if (mascSg.isEmpty() || femSg.isEmpty() ||
                isPlaceholderValue(mascSg) || isPlaceholderValue(femSg)
            ) {
                null
            } else {
                GenderForms(
                    masculineSingular = mascSg,
                    feminineSingular = femSg,
                    masculinePlural = gender.masculinePlural.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                    femininePlural = gender.femininePlural.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
                    note = gender.note.trim().takeUnless { isPlaceholderValue(it) }.orEmpty()
                )
            }
        }

        val sanitizedConjugation = sanitizeConjugation(parsed.conjugation)

        val cleanLemma = parsed.lemma
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !isPlaceholderValue(it) && isValidHeadword(it) }

        val cleanCefr = parsed.cefrLevel
            .trim()
            .uppercase()
            .takeIf { it in VALID_CEFR_LEVELS }
            ?: "B1"

        return parsed.copy(
            italianWord = cleanWord,
            article = cleanArticle,
            partOfSpeech = normalizedPos,
            cefrLevel = cleanCefr,
            englishMeaning = resolvedEnglishMeaning,
            meaningVi = resolvedMeaning,
            nuanceNote = parsed.nuanceNote.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
            lemma = cleanLemma,
            senses = sanitizedSenses,
            relatedWords = sanitizedRelated,
            prepositionGuide = sanitizedPrepGuide,
            genderForms = sanitizedGenderForms,
            examples = sanitizedExamples,
            conjugation = sanitizedConjugation
        )
    }

    private fun sanitizeConjugation(raw: GeminiConjugationDto?): GeminiConjugationDto? {
        if (raw == null) return null
        val t = raw.tenses
        val sanitizedTenses = GeminiTensesDto(
            presente = sanitizeTenseRow(t.presente) ?: return null,
            passatoProssimo = sanitizeTenseRow(t.passatoProssimo) ?: return null,
            imperfetto = sanitizeTenseRow(t.imperfetto) ?: return null,
            futuroSemplice = sanitizeTenseRow(t.futuroSemplice) ?: return null,
            futuroAnteriore = sanitizeTenseRow(t.futuroAnteriore) ?: return null,
            condizionalePresente = sanitizeTenseRow(t.condizionalePresente) ?: return null,
            congiuntivoPresente = sanitizeTenseRow(t.congiuntivoPresente) ?: return null,
            congiuntivoImperfetto = sanitizeTenseRow(t.congiuntivoImperfetto) ?: return null
        )
        return raw.copy(
            verbGroup = raw.verbGroup.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
            auxiliaryVerb = raw.auxiliaryVerb.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
            pastParticiple = raw.pastParticiple.trim().takeUnless { isPlaceholderValue(it) }.orEmpty(),
            tenses = sanitizedTenses
        )
    }

    private fun sanitizeTenseRow(row: GeminiTensePersonsDto): GeminiTensePersonsDto? {
        val io = sanitizeConjugationCell(row.io) ?: return null
        val tu = sanitizeConjugationCell(row.tu) ?: return null
        val luiLei = sanitizeConjugationCell(row.luiLei) ?: return null
        val noi = sanitizeConjugationCell(row.noi) ?: return null
        val voi = sanitizeConjugationCell(row.voi) ?: return null
        val loro = sanitizeConjugationCell(row.loro) ?: return null
        return GeminiTensePersonsDto(
            io = io,
            tu = tu,
            luiLei = luiLei,
            noi = noi,
            voi = voi,
            loro = loro
        )
    }

    private fun sanitizeConjugationCell(value: String): String? {
        val trimmed = value.trim()
        if (trimmed.isEmpty() || isPlaceholderValue(trimmed)) return null
        if (trimmed.length > MAX_CONJUGATION_CELL_LENGTH) return null
        if (trimmed.any { it in FORBIDDEN_HEADWORD_CHARS }) return null
        if (!trimmed.any { it.isLetter() }) return null
        return trimmed
    }

    private fun isValidHeadword(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_HEADWORD_LENGTH) return false
        if (isPlaceholderValue(trimmed)) return false
        if (trimmed.any { it in FORBIDDEN_HEADWORD_CHARS }) return false
        return trimmed.any { it.isLetter() }
    }

    private fun isPlaceholderValue(value: String): Boolean {
        return value.trim().lowercase() in PLACEHOLDER_VALUES
    }

    internal fun sanitizeSingleLineEnglishGloss(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .trim('"', '\'', '“', '”')
        if (cleaned.isEmpty() || isPlaceholderValue(cleaned)) return ""
        return if (cleaned.length <= MAX_ENGLISH_GLOSS_LENGTH) {
            cleaned
        } else {
            cleaned.take(MAX_ENGLISH_GLOSS_LENGTH - 1).trimEnd(' ', ',', ';') + "…"
        }
    }

    private fun parseResilientJsonElement(cleaned: String): JsonElement {
        if (cleaned.isBlank()) {
            throw IllegalStateException("AI trả về phản hồi rỗng, không có dữ liệu JSON.")
        }
        val direct = runCatching { json.parseToJsonElement(cleaned) }.getOrNull()
        if (direct != null) return direct

        val extracted = extractJsonSubstring(cleaned)
            ?: throw IllegalStateException("AI trả về dữ liệu không phải JSON hợp lệ.")
        return runCatching { json.parseToJsonElement(extracted) }.getOrElse { err ->
            throw IllegalStateException(
                "Không thể phân tích dữ liệu JSON từ AI: ${err.message.orEmpty()}",
                err
            )
        }
    }

    private fun extractJsonSubstring(text: String): String? {
        val firstObj = text.indexOf('{')
        val lastObj = text.lastIndexOf('}')
        val firstArr = text.indexOf('[')
        val lastArr = text.lastIndexOf(']')

        val hasObj = firstObj >= 0 && lastObj > firstObj
        val hasArr = firstArr >= 0 && lastArr > firstArr

        return when {
            hasObj && hasArr -> {
                if (firstObj < firstArr) {
                    text.substring(firstObj, lastObj + 1)
                } else {
                    text.substring(firstArr, lastArr + 1)
                }
            }
            hasObj -> text.substring(firstObj, lastObj + 1)
            hasArr -> text.substring(firstArr, lastArr + 1)
            else -> null
        }
    }

    private fun extractFlashcardJsonObject(
        element: JsonElement,
        depth: Int = 0
    ): JsonObject {
        if (depth > 3) {
            throw IllegalStateException("Cấu trúc JSON từ AI lồng nhau quá sâu, không thể đọc.")
        }
        return when (element) {
            is JsonObject -> {
                if (element.containsKey("italian_word") || element.containsKey("meaning_vi")) {
                    element
                } else if (element.size == 1) {
                    val soleValue = element.values.first()
                    when (soleValue) {
                        is JsonObject, is JsonArray -> extractFlashcardJsonObject(soleValue, depth + 1)
                        else -> element
                    }
                } else {
                    element
                }
            }
            is JsonArray -> {
                val firstObject = element.firstOrNull { it is JsonObject }
                    ?: throw IllegalStateException(
                        "AI trả về danh sách rỗng, không tìm thấy dữ liệu flashcard hợp lệ."
                    )
                extractFlashcardJsonObject(firstObject, depth + 1)
            }
            else -> throw IllegalStateException("AI trả về dữ liệu JSON không phải đối tượng hợp lệ.")
        }
    }

    private data class SingleAttemptOutcome(
        val result: Result<String>,
        val httpCode: Int? = null,
        val retryAfterHeader: String? = null,
        val rawErrorBody: String? = null
    )

    private suspend fun executeChatCompletion(payload: JsonObject): Result<String> =
        withContext(Dispatchers.IO) {
            val resolvedKey = apiKeyProvider().trim()
            if (resolvedKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "AI_API_KEY is missing. Enter an API key in Settings or add AI_API_KEY=... to local.properties."
                    )
                )
            }

            val validatedBaseUrl = AiConfigPreferences.validateBaseUrl(baseUrlProvider())
                .getOrElse { error ->
                    return@withContext Result.failure(error)
                }
            val endpoint = "${validatedBaseUrl.trimEnd('/')}/chat/completions"

            val firstAttempt = executeSingleAttempt(
                endpoint = endpoint,
                apiKey = resolvedKey,
                payload = payload
            )
            if (firstAttempt.result.isSuccess || firstAttempt.httpCode != HTTP_TOO_MANY_REQUESTS) {
                return@withContext firstAttempt.result
            }

            val firstWaitSeconds = parseRetryAfterSeconds(
                retryAfterHeader = firstAttempt.retryAfterHeader,
                errorBody = firstAttempt.rawErrorBody
            )
            val requestedModel = payload["model"]?.jsonPrimitive?.contentOrNull.orEmpty()

            val retryPayload = if (shouldFallbackToFastModel(requestedModel, firstWaitSeconds)) {
                withFallbackModel(payload)
            } else {
                delayFn(firstWaitSeconds * 1_000L)
                payload
            }

            val secondAttempt = executeSingleAttempt(
                endpoint = endpoint,
                apiKey = resolvedKey,
                payload = retryPayload
            )
            if (secondAttempt.result.isSuccess) {
                return@withContext secondAttempt.result
            }
            if (secondAttempt.httpCode == HTTP_TOO_MANY_REQUESTS) {
                val finalWaitSeconds = parseRetryAfterSeconds(
                    retryAfterHeader = secondAttempt.retryAfterHeader,
                    errorBody = secondAttempt.rawErrorBody,
                    defaultSeconds = firstWaitSeconds
                )
                return@withContext Result.failure(
                    IOException(formatRateLimitErrorMessage(finalWaitSeconds))
                )
            }

            secondAttempt.result
        }

    private fun executeSingleAttempt(
        endpoint: String,
        apiKey: String,
        payload: JsonObject
    ): SingleAttemptOutcome {
        val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = try {
            Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .post(requestBody)
                .build()
        } catch (_: IllegalArgumentException) {
            return SingleAttemptOutcome(
                result = Result.failure(
                    IllegalArgumentException("Base URL không hợp lệ.")
                )
            )
        }

        return try {
            client.newCall(request).execute().use { response ->
                recordRateLimitHeaders(response.headers)
                val rawBody = response.body.string()
                val parsedEnvelope = runCatching {
                    json.decodeFromString<OpenAiChatCompletionResponse>(rawBody)
                }.getOrNull()

                if (!response.isSuccessful) {
                    val errorMessage = sanitizeSensitiveError(
                        raw = parsedEnvelope?.error?.message
                            ?: "AI API HTTP ${response.code}: ${response.message}",
                        apiKey = apiKey
                    )
                    return@use SingleAttemptOutcome(
                        result = Result.failure(IOException(errorMessage)),
                        httpCode = response.code,
                        retryAfterHeader = response.header("Retry-After"),
                        rawErrorBody = sanitizeSensitiveError(
                            raw = parsedEnvelope?.error?.message ?: rawBody,
                            apiKey = apiKey
                        )
                    )
                }

                if (parsedEnvelope?.error != null) {
                    val err = parsedEnvelope.error
                    val safeError = sanitizeSensitiveError(
                        raw = err.message ?: "AI API error (${err.code?.content})",
                        apiKey = apiKey
                    )
                    return@use SingleAttemptOutcome(
                        result = Result.failure(IOException(safeError)),
                        httpCode = response.code,
                        rawErrorBody = safeError
                    )
                }

                val text = parsedEnvelope
                    ?.choices
                    ?.firstOrNull()
                    ?.message
                    ?.content
                    ?.trim()

                if (text.isNullOrEmpty()) {
                    return@use SingleAttemptOutcome(
                        result = Result.failure(
                            IllegalStateException("AI provider returned an empty response")
                        ),
                        httpCode = response.code
                    )
                }

                SingleAttemptOutcome(
                    result = Result.success(text),
                    httpCode = response.code
                )
            }
        } catch (e: Exception) {
            val sanitizedMessage = sanitizeSensitiveError(e.message.orEmpty(), apiKey)
            val safeException = if (sanitizedMessage == e.message.orEmpty()) {
                e
            } else {
                IOException(sanitizedMessage)
            }
            SingleAttemptOutcome(result = Result.failure(safeException))
        }
    }

    private fun recordRateLimitHeaders(headers: Headers) {
        val remaining = headers["x-ratelimit-remaining-tokens"]?.trim()?.toIntOrNull()
        val resetHeader = headers["x-ratelimit-reset-tokens"]
        val resetSeconds = parseResetDurationSeconds(resetHeader)
        if (remaining != null || resetSeconds != null) {
            latestRateLimitStatus = AiRateLimitStatus(
                remainingTokens = remaining ?: latestRateLimitStatus.remainingTokens,
                resetAfterSeconds = resetSeconds,
                recordedAtMillis = clockProvider()
            )
        }
    }

    private fun withFallbackModel(payload: JsonObject): JsonObject {
        val updated = LinkedHashMap(payload)
        updated["model"] = JsonPrimitive(FALLBACK_MODEL_ID)
        return JsonObject(updated)
    }

    private fun mapTestConnectionError(
        httpCode: Int,
        serverMessage: String,
        modelId: String
    ): String {
        val lower = serverMessage.lowercase()
        return when {
            httpCode == 401 || httpCode == 403 -> "API Key không hợp lệ ($httpCode)"
            httpCode == 404 ||
                (lower.contains("model") &&
                    (lower.contains("not found") ||
                        lower.contains("does not exist") ||
                        lower.contains("decommissioned") ||
                        lower.contains("invalid"))) ->
                "Model không khả dụng ($modelId)"
            httpCode == HTTP_TOO_MANY_REQUESTS ->
                "Vượt giới hạn lượt gọi (429). Thử lại sau hoặc chọn model khác."
            serverMessage.isNotBlank() ->
                "Lỗi kết nối ($httpCode): $serverMessage"
            else ->
                "Lỗi kết nối máy chủ ($httpCode)"
        }
    }

    companion object {
        const val BASE_URL = "https://api.groq.com/openai/v1/"
        const val MODEL_ID = "openai/gpt-oss-120b"
        const val FALLBACK_MODEL_ID = "openai/gpt-oss-20b"
        val QUICK_MODELS = listOf(
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "qwen/qwen3.8-27b"
        )
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val REASONING_EFFORT = "low"
        internal const val MAX_COMPLETION_TOKENS = 2500
        internal const val BATCH_GLOSS_MAX_COMPLETION_TOKENS = 1200
        private const val TEST_MAX_COMPLETION_TOKENS = 128

        internal const val MIN_RETRY_WAIT_SECONDS = 2
        internal const val MAX_RETRY_WAIT_SECONDS = 30
        internal const val MAX_BATCH_RETRY_WAIT_SECONDS = 60
        internal const val RETRY_SAFETY_BUFFER_SECONDS = 1
        internal const val FALLBACK_WAIT_THRESHOLD_SECONDS = 10
        private const val DEFAULT_RETRY_WAIT_SECONDS = 5

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val THINK_TAG_REGEX = Regex("(?is)<think>.*?</think>")
        private val OPENING_FENCE_REGEX = Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE)
        private val CLOSING_FENCE_REGEX = Regex("\\s*```$")

        private val TRY_AGAIN_SECONDS_REGEX = Regex(
            pattern = "try\\s+again\\s+in\\s+([0-9]+(?:\\.[0-9]+)?)\\s*(ms|s)\\b",
            option = RegexOption.IGNORE_CASE
        )
        private val DURATION_PART_REGEX = Regex(
            pattern = "([0-9]+(?:\\.[0-9]+)?)(ms|m|s)",
            option = RegexOption.IGNORE_CASE
        )
        private val BEARER_TOKEN_REGEX = Regex(
            pattern = "(?i)Bearer\\s+[^\\s,;\"']+"
        )
        private val API_KEY_PATTERN_REGEX = Regex(
            pattern = "\\b(?:gsk|sk)_[A-Za-z0-9_-]{6,}\\b|\\bsk-[A-Za-z0-9_-]{6,}\\b"
        )
        private val VALID_CEFR_LEVELS = setOf("A1", "A2", "B1", "B2", "C1", "C2")
        private val PLACEHOLDER_VALUES = setOf("null", "undefined", "n/a", "none", "unknown", "empty", "-")
        private val FORBIDDEN_HEADWORD_CHARS = setOf('{', '}', '[', ']', '"', '\n', '\r', '\t')
        private const val MAX_HEADWORD_LENGTH = 80
        internal const val MAX_ENGLISH_GLOSS_LENGTH = 80
        internal const val MAX_FALSE_FRIEND_NOTE_LENGTH = 140
        private const val MAX_CONJUGATION_CELL_LENGTH = 64

        internal fun sanitizeSensitiveError(raw: String, apiKey: String): String {
            if (raw.isEmpty()) return ""
            var sanitized = raw
            val trimmedKey = apiKey.trim()
            if (trimmedKey.length >= 6) {
                sanitized = sanitized.replace(trimmedKey, "[REDACTED]")
            }
            sanitized = sanitized.replace(BEARER_TOKEN_REGEX, "Bearer [REDACTED]")
            sanitized = sanitized.replace(API_KEY_PATTERN_REGEX, "[REDACTED]")
            return sanitized
        }

        /**
         * Parses wait time in seconds from `Retry-After` header or Groq's
         * `try again in X.XXs` error message, clamped between [MIN_RETRY_WAIT_SECONDS]
         * and [MAX_RETRY_WAIT_SECONDS] with a [RETRY_SAFETY_BUFFER_SECONDS] buffer.
         */
        internal fun parseRetryAfterSeconds(
            retryAfterHeader: String?,
            errorBody: String?,
            defaultSeconds: Int = DEFAULT_RETRY_WAIT_SECONDS,
            maxWaitSeconds: Int = MAX_RETRY_WAIT_SECONDS
        ): Int {
            val fromHeader = retryAfterHeader
                ?.trim()
                ?.toDoubleOrNull()
                ?.takeIf { it >= 0.0 }

            val fromBody = if (fromHeader == null && !errorBody.isNullOrBlank()) {
                TRY_AGAIN_SECONDS_REGEX.find(errorBody)?.let { match ->
                    val amount = match.groupValues[1].toDoubleOrNull()
                    val unit = match.groupValues[2].lowercase()
                    when {
                        amount == null -> null
                        unit == "ms" -> amount / 1_000.0
                        else -> amount
                    }
                }
            } else {
                null
            }

            val rawSeconds = fromHeader ?: fromBody ?: defaultSeconds.toDouble()
            return (ceil(rawSeconds).toInt() + RETRY_SAFETY_BUFFER_SECONDS)
                .coerceIn(MIN_RETRY_WAIT_SECONDS, maxWaitSeconds)
        }

        /**
         * Parses Groq's `x-ratelimit-reset-tokens` values such as `"12.4s"`, `"1m5.2s"`,
         * `"850ms"`, or `"14"` into whole ceiling seconds.
         */
        internal fun parseResetDurationSeconds(headerValue: String?): Int? {
            val raw = headerValue?.trim().orEmpty()
            if (raw.isEmpty()) return null
            raw.toDoubleOrNull()?.let { numeric ->
                return if (numeric >= 0.0) ceil(numeric).toInt() else null
            }
            var totalSeconds = 0.0
            var matchedAny = false
            for (match in DURATION_PART_REGEX.findAll(raw)) {
                val value = match.groupValues[1].toDoubleOrNull() ?: continue
                when (match.groupValues[2].lowercase()) {
                    "m" -> totalSeconds += value * 60.0
                    "s" -> totalSeconds += value
                    "ms" -> totalSeconds += value / 1_000.0
                }
                matchedAny = true
            }
            return if (matchedAny) ceil(totalSeconds).toInt() else null
        }

        internal fun shouldFallbackToFastModel(
            currentModel: String,
            waitSeconds: Int
        ): Boolean = currentModel.trim().equals(MODEL_ID, ignoreCase = true) &&
            waitSeconds > FALLBACK_WAIT_THRESHOLD_SECONDS

        internal fun formatRateLimitErrorMessage(waitSeconds: Int): String =
            "Groq đang bận giới hạn tốc độ, vui lòng thử lại sau $waitSeconds giây " +
                "hoặc đổi sang model gpt-oss-20b trong Cài đặt."

        private const val FLASHCARD_SYSTEM_PROMPT =
            "Italian lexicographer for Vietnamese B1-B2 learners (EN-anchored L3 bridge). Return ONLY valid JSON matching:\n" +
                "{\"italian_word\":string,\"article\":string|null," +
                "\"part_of_speech\":\"verbo\"|\"sostantivo\"|\"aggettivo\"|\"avverbio\"|\"espressione\"," +
                "\"cefr_level\":\"A1\"-\"C2\",\"lemma\":string|null," +
                "\"english_meaning\":string (generate FIRST: crisp 1-line everyday English gloss, <=80 chars)," +
                "\"meaning_vi\":string (natural Vietnamese top 2-3 senses ordered by spoken B1-B2 frequency, separated by '; ')," +
                "\"nuance_note\":string (concise Vietnamese grammar/usage tip, incl. transitivity/auxiliary essere vs avere for verbs)," +
                "\"senses\":[{\"part_of_speech\":pos,\"english_meaning\":string (concise everyday English gloss),\"meaning_vi\":string,\"false_friend_note\":string (optional, e.g. 'attuale -> EN: current (≠ actual)'),\"usage_context\":string," +
                "\"collocations\":[string],\"synonyms\":[string],\"example_it\":string,\"example_vi\":string}]," +
                "\"related_words\":[{\"word\":string (include article for nouns),\"part_of_speech\":pos," +
                "\"relation_type\":\"lemma\"|\"family\"|\"synonym\"|\"antonym\"|\"phrase\",\"short_meaning_vi\":string (3-6 words)}]," +
                "\"preposition_guide\":null|{\"contrast_tip\":string,\"usages\":[{\"preposition\":string,\"pattern\":string," +
                "\"meaning_vi\":string,\"when_to_use\":string,\"example_it\":string,\"example_vi\":string}]}," +
                "\"gender_forms\":null|{\"masculine_singular\":string,\"feminine_singular\":string," +
                "\"masculine_plural\":string,\"feminine_plural\":string,\"note\":string}," +
                "\"examples\":[{\"it\":string,\"vi\":string}] (2 best examples)," +
                "\"conjugation\":null|{\"verb_group\":string,\"auxiliary_verb\":\"essere\"|\"avere\",\"past_participle\":string,\"is_irregular\":boolean," +
                "\"tenses\":{\"presente\":P,\"passato_prossimo\":P,\"imperfetto\":P,\"futuro_semplice\":P," +
                "\"futuro_anteriore\":P,\"condizionale_presente\":P,\"congiuntivo_presente\":P,\"congiuntivo_imperfetto\":P}}" +
                " where P={\"io\":s,\"tu\":s,\"lui_lei\":s,\"noi\":s,\"voi\":s,\"loro\":s}}\n" +
                "Rules: Generate `english_meaning` and each sense's `english_meaning` FIRST before Vietnamese. " +
                "Order senses strictly by everyday spoken Italian frequency (B1-B2 first; rare/archaic last). " +
                "Translate idiomatic and reflexive usages into natural Vietnamese (NEVER literal word-for-word calques). " +
                "Include a concise `false_friend_note` whenever the Italian word resembles a misleading English cognate (e.g. attuale ≠ actual, parenti ≠ parents). " +
                "Verify verb transitivity and auxiliary (`essere` vs `avere`). " +
                "Put the article ONLY in 'article' (e.g., 'il', 'la', 'l\\'') and put ONLY the bare word WITHOUT the article in 'italian_word' (e.g., 'cibo', NOT 'il cibo'). " +
                "For nouns, ALWAYS apply exact Italian article phonology: use 'l\\'' before vowels (e.g., 'l\\'' for 'impasto', 'amico', 'idea'), 'lo' for masculine nouns before s+consonant/z/gn/ps/pn/x/y (e.g., 'lo' for 'studente', 'zaino'), 'il' for other masculine singular nouns, and 'la' for other feminine singular nouns. " +
                "Set `lemma` to base form if inflected else null; " +
                "populate `conjugation` for the infinitive if input or lemma is a verb (incl. reflexive), else null; " +
                "populate `gender_forms` ONLY for `aggettivo` (and participles used as adjectives or nouns with true masculine/feminine pairs like amico/amica, studente/studentessa); " +
                "set `gender_forms` to null for verbs, adverbs, expressions, and single-gender nouns; " +
                "3-5 `related_words` with `lemma` first when inflected and NEVER include the input word; " +
                "populate `preposition_guide` ONLY when the word/lemma has important prepositional rules or changes meaning with different prepositions " +
                "(e.g., andare, venire, stare, pensare, parlare, credere, provare, cercare, riuscire, cominciare, pronto, bravo, interessato, soddisfatto) " +
                "with 2-5 essential prepositions (a, in, da, di, su, per, con) and a 1-2 sentence Vietnamese `contrast_tip` explaining how to choose; " +
                "otherwise set `preposition_guide` to null. " +
                "Return ONLY ONE single root JSON object starting with '{' and ending with '}'. NEVER wrap the result in a JSON array '[...]'."

        private const val ENGLISH_GLOSS_BATCH_SYSTEM_PROMPT =
            "Italian-to-English gloss assistant for Vietnamese learners. " +
                "Given a JSON array of Italian words with their Vietnamese meanings, return ONLY a valid JSON array " +
                "where every object has strictly: " +
                "{\"id\":number,\"englishMeaning\":string,\"falseFriendNote\":string}. " +
                "Rules: match each input `id` exactly; keep `englishMeaning` a crisp 1-line everyday English gloss (<=80 chars, " +
                "matching the provided Vietnamese meaning and part of speech); put a concise false-friend warning in " +
                "`falseFriendNote` ONLY if misleading for English speakers (e.g. 'attuale ≠ actual'), else \"\"; " +
                "do NOT omit IDs, do NOT invent new IDs, and do NOT wrap in markdown or prose."

        private const val GRAMMAR_QA_SYSTEM_INSTRUCTION =
            "Expert Italian tutor for Vietnamese B1-B2 learners. Answer concisely in Vietnamese " +
                "(prepositions, essere/avere, pronomi, register, synonyms) with short Italian examples + Vietnamese translations."

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
