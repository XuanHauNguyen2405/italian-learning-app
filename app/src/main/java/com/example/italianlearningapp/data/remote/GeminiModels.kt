package com.example.italianlearningapp.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WordSense(
    @SerialName("part_of_speech")
    val partOfSpeech: String = "",
    @SerialName("english_meaning")
    val englishMeaning: String = "",
    @SerialName("meaning_vi")
    val meaningVi: String = "",
    @SerialName("false_friend_note")
    val falseFriendNote: String = "",
    @SerialName("usage_context")
    val usageContext: String = "",
    val collocations: List<String> = emptyList(),
    val synonyms: List<String> = emptyList(),
    @SerialName("example_it")
    val exampleIt: String = "",
    @SerialName("example_vi")
    val exampleVi: String = ""
)

@Serializable
data class RelatedWordSuggestion(
    val word: String = "",
    @SerialName("part_of_speech")
    val partOfSpeech: String = "",
    @SerialName("relation_type")
    val relationType: String = "family", // "lemma", "family", "synonym", "antonym", "phrase"
    @SerialName("short_meaning_vi")
    val shortMeaningVi: String = ""
)

@Serializable
data class PrepositionUsage(
    val preposition: String = "",
    val pattern: String = "",
    @SerialName("meaning_vi")
    val meaningVi: String = "",
    @SerialName("when_to_use")
    val whenToUse: String = "",
    @SerialName("example_it")
    val exampleIt: String = "",
    @SerialName("example_vi")
    val exampleVi: String = ""
)

@Serializable
data class PrepositionGuide(
    @SerialName("contrast_tip")
    val contrastTip: String = "",
    val usages: List<PrepositionUsage> = emptyList()
)

@Serializable
data class GenderForms(
    @SerialName("masculine_singular")
    val masculineSingular: String = "",
    @SerialName("feminine_singular")
    val feminineSingular: String = "",
    @SerialName("masculine_plural")
    val masculinePlural: String = "",
    @SerialName("feminine_plural")
    val femininePlural: String = "",
    val note: String = ""
)

@Serializable
data class GeminiFlashcardResponse(
    @SerialName("italian_word")
    val italianWord: String = "",
    val article: String? = null,
    @SerialName("part_of_speech")
    val partOfSpeech: String = "sostantivo",
    @SerialName("cefr_level")
    val cefrLevel: String = "B1",
    @SerialName("english_meaning")
    val englishMeaning: String = "",
    @SerialName("meaning_vi")
    val meaningVi: String = "",
    @SerialName("nuance_note")
    val nuanceNote: String = "",
    val lemma: String? = null,
    val senses: List<WordSense> = emptyList(),
    @SerialName("related_words")
    val relatedWords: List<RelatedWordSuggestion> = emptyList(),
    @SerialName("preposition_guide")
    val prepositionGuide: PrepositionGuide? = null,
    @SerialName("gender_forms")
    val genderForms: GenderForms? = null,
    val examples: List<GeminiExampleDto> = emptyList(),
    val conjugation: GeminiConjugationDto? = null
)

@Serializable
data class GeminiExampleDto(
    val it: String = "",
    val vi: String = ""
)

@Serializable
data class GeminiConjugationDto(
    @SerialName("verb_group")
    val verbGroup: String = "",
    @SerialName("auxiliary_verb")
    val auxiliaryVerb: String = "",
    @SerialName("past_participle")
    val pastParticiple: String = "",
    @SerialName("is_irregular")
    val isIrregular: Boolean = false,
    val tenses: GeminiTensesDto
)

@Serializable
data class GeminiTensesDto(
    val presente: GeminiTensePersonsDto,
    @SerialName("passato_prossimo")
    val passatoProssimo: GeminiTensePersonsDto,
    val imperfetto: GeminiTensePersonsDto,
    @SerialName("futuro_semplice")
    val futuroSemplice: GeminiTensePersonsDto,
    @SerialName("futuro_anteriore")
    val futuroAnteriore: GeminiTensePersonsDto,
    @SerialName("condizionale_presente")
    val condizionalePresente: GeminiTensePersonsDto,
    @SerialName("congiuntivo_presente")
    val congiuntivoPresente: GeminiTensePersonsDto,
    @SerialName("congiuntivo_imperfetto")
    val congiuntivoImperfetto: GeminiTensePersonsDto
)

@Serializable
data class GeminiTensePersonsDto(
    val io: String,
    val tu: String,
    @SerialName("lui_lei")
    val luiLei: String,
    val noi: String,
    val voi: String,
    val loro: String
)

@Serializable
internal data class OpenAiChatCompletionResponse(
    val id: String? = null,
    val choices: List<OpenAiChoice> = emptyList(),
    val error: OpenAiApiError? = null
)

@Serializable
internal data class OpenAiChoice(
    val index: Int = 0,
    val message: OpenAiMessage? = null,
    @SerialName("finish_reason")
    val finishReason: String? = null
)

@Serializable
internal data class OpenAiMessage(
    val role: String? = null,
    val content: String? = null
)

@Serializable
internal data class OpenAiApiError(
    val message: String? = null,
    val type: String? = null,
    val code: kotlinx.serialization.json.JsonPrimitive? = null
)

@Serializable
data class EnglishGlossBatchInput(
    val id: Long,
    val italianWord: String,
    val vietnameseMeaning: String,
    val partOfSpeech: String = "",
    val contextExample: String = ""
)

@Serializable
data class EnglishGlossBatchResult(
    val id: Long,
    val englishMeaning: String = "",
    val falseFriendNote: String = ""
)

/**
 * Typed error taxonomy for multi-word batch AI calls so backfill runners can distinguish
 * rate limits, fatal auth/config errors, and retryable transient failures.
 */
sealed class AiBatchError(
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    class RateLimit(
        val retryAfterSeconds: Int?,
        message: String,
        cause: Throwable? = null
    ) : AiBatchError(message, cause)

    class FatalAuthOrConfig(
        message: String,
        val httpCode: Int? = null,
        cause: Throwable? = null
    ) : AiBatchError(message, cause)

    class Transient(
        message: String,
        val httpCode: Int? = null,
        val isParseError: Boolean = false,
        cause: Throwable? = null
    ) : AiBatchError(message, cause)
}
