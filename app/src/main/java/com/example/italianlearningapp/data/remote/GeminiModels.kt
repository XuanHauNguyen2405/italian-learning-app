package com.example.italianlearningapp.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GeminiFlashcardResponse(
    @SerialName("italian_word")
    val italianWord: String,
    val article: String? = null,
    @SerialName("part_of_speech")
    val partOfSpeech: String,
    @SerialName("cefr_level")
    val cefrLevel: String = "B1",
    @SerialName("meaning_vi")
    val meaningVi: String,
    @SerialName("nuance_note")
    val nuanceNote: String = "",
    val examples: List<GeminiExampleDto> = emptyList(),
    val conjugation: GeminiConjugationDto? = null
)

@Serializable
data class GeminiExampleDto(
    val it: String,
    val vi: String
)

@Serializable
data class GeminiConjugationDto(
    @SerialName("verb_group")
    val verbGroup: String,
    @SerialName("auxiliary_verb")
    val auxiliaryVerb: String,
    @SerialName("past_participle")
    val pastParticiple: String,
    @SerialName("is_irregular")
    val isIrregular: Boolean,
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
