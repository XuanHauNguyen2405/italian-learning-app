package com.example.italianlearningapp.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.italianlearningapp.domain.practice.StudyExercise

object ExerciseTypeKey {
    const val FLASHCARD = "FLASHCARD"
    const val MULTIPLE_CHOICE = "MULTIPLE_CHOICE"
    const val ARTICLE_REFLEX = "ARTICLE_REFLEX"
    const val GENDER_REFLEX = "GENDER_REFLEX"
    const val CLOZE_TYPING = "CLOZE_TYPING"
    const val DIRECT_TYPING = "DIRECT_TYPING"
    const val CONJUGATION_TYPING = "CONJUGATION_TYPING"
    const val PREPOSITION_FILL = "PREPOSITION_FILL"

    fun fromExercise(exercise: StudyExercise): String = when (exercise) {
        StudyExercise.Flashcard -> FLASHCARD
        is StudyExercise.MultipleChoice -> MULTIPLE_CHOICE
        is StudyExercise.ArticleReflex -> ARTICLE_REFLEX
        is StudyExercise.GenderReflex -> GENDER_REFLEX
        is StudyExercise.ClozeTyping -> CLOZE_TYPING
        is StudyExercise.DirectTyping -> DIRECT_TYPING
        is StudyExercise.ConjugationTyping -> CONJUGATION_TYPING
        is StudyExercise.PrepositionFill -> PREPOSITION_FILL
    }
}

@Entity(
    tableName = "review_logs",
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["wordId"]),
        Index(value = ["reviewedAt"])
    ]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val wordId: Long,
    val reviewedAt: Long,
    val rating: Int,
    val previousState: Int,
    val newState: Int,
    val elapsedDays: Double,
    val scheduledDays: Double,
    val stabilityAfter: Double,
    val difficultyAfter: Double,
    val exerciseType: String
)
