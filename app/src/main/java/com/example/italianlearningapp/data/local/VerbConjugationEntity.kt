package com.example.italianlearningapp.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "verb_conjugations",
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class VerbConjugationEntity(
    @PrimaryKey
    val wordId: Long,
    val verbGroup: String,
    val auxiliaryVerb: String,
    val pastParticiple: String,
    val isIrregular: Boolean,
    val tensesJson: String // JSON map of tense name -> 6 person forms (io, tu, lui/lei, noi, voi, loro)
)
