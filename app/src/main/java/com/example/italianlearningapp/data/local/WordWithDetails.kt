package com.example.italianlearningapp.data.local

import androidx.room.Embedded
import androidx.room.Relation

data class WordWithDetails(
    @Embedded
    val word: WordEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "wordId"
    )
    val verbConjugation: VerbConjugationEntity? = null,
    @Relation(
        parentColumn = "id",
        entityColumn = "wordId"
    )
    val srsProgress: SrsProgressEntity
)
