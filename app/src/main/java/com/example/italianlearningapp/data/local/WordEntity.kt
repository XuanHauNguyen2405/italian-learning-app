package com.example.italianlearningapp.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
data class BilingualExample(
    val italian: String,
    val vietnamese: String
)

@Entity(
    tableName = "words",
    indices = [
        Index(value = ["italianWord"]),
        Index(value = ["meaningVi"])
    ]
)
data class WordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val italianWord: String,
    val article: String? = null,
    val partOfSpeech: String, // "verbo", "sostantivo", "aggettivo", "avverbio", "espressione"
    val cefrLevel: String = "B1",
    val meaningVi: String,
    val englishMeaning: String = "",
    val nuanceNote: String = "",
    val examplesJson: String = "[]",
    val lemma: String? = null,
    val sensesJson: String = "[]",
    val relatedWordsJson: String = "[]",
    val prepositionGuideJson: String = "",
    val genderFormsJson: String = "",
    val enrichmentVersion: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val CURRENT_ENRICHMENT_VERSION = 2
    }
}
