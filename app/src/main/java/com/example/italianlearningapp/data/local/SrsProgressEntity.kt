package com.example.italianlearningapp.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "srs_progress",
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["nextReviewAt"])
    ]
)
data class SrsProgressEntity(
    @PrimaryKey
    val wordId: Long,
    val repetitions: Int = 0,
    val easeFactor: Float = 2.5f,
    val intervalDays: Int = 0,
    val nextReviewAt: Long,
    val lastReviewedAt: Long? = null,
    val rememberCount: Int = 0,
    val forgetCount: Int = 0,
    val fsrsStability: Double = 0.0,
    val fsrsDifficulty: Double = 0.0,
    val fsrsState: Int = 0,
    val lapses: Int = 0
)
