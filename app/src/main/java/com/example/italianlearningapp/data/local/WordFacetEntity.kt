package com.example.italianlearningapp.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "word_facets",
    primaryKeys = ["wordId", "facetKey"],
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["wordId"])
    ]
)
data class WordFacetEntity(
    val wordId: Long,
    val facetKey: String,
    val passCount: Int = 0,
    val failCount: Int = 0,
    val isMastered: Boolean = false,
    val lastTestedAt: Long? = null
)
