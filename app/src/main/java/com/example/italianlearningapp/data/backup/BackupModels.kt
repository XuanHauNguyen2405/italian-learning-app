package com.example.italianlearningapp.data.backup

import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.data.local.ReviewLogEntity
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

object BackupConstants {
    const val FORMAT = "italian_srs_backup"
    const val LEGACY_FORMAT = "italiano_srs_backup"
    val SUPPORTED_FORMATS = setOf(FORMAT, LEGACY_FORMAT)
    const val BACKUP_VERSION = 1
    const val MAX_BACKUP_BYTES = 25 * 1024 * 1024 // 25 MB
    const val DEFAULT_FILE_PREFIX = "italian-srs-backup-"
}

@Serializable
data class BackupPayload(
    val format: String = BackupConstants.FORMAT,
    val backupVersion: Int = BackupConstants.BACKUP_VERSION,
    val dbSchemaVersion: Int = AppDatabase.CURRENT_VERSION,
    val appVersion: String = "",
    val exportedAtMillis: Long = 0L,
    val words: List<BackupWordRecord> = emptyList(),
    val srsProgress: List<BackupSrsProgressRecord> = emptyList(),
    val verbConjugations: List<BackupVerbConjugationRecord> = emptyList(),
    val reviewLogs: List<BackupReviewLogRecord> = emptyList(),
    val wordFacets: List<BackupWordFacetRecord> = emptyList(),
    val preferences: BackupPreferences? = null
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BackupWordRecord(
    val id: Long = 0L,
    val italianWord: String = "",
    val article: String? = null,
    val partOfSpeech: String = "sostantivo",
    val cefrLevel: String = "B1",
    @JsonNames("vietnameseMeaning")
    val meaningVi: String = "",
    val englishMeaning: String = "",
    val nuanceNote: String = "",
    val examplesJson: String = "[]",
    val lemma: String? = null,
    val sensesJson: String = "[]",
    val relatedWordsJson: String = "[]",
    val prepositionGuideJson: String = "",
    val genderFormsJson: String = "",
    val enrichmentVersion: Int = 0,
    val createdAt: Long = 0L
) {
    fun toEntity(idOverride: Long = 0L): WordEntity = WordEntity(
        id = idOverride,
        italianWord = italianWord.trim(),
        article = article?.trim()?.takeIf { it.isNotEmpty() },
        partOfSpeech = partOfSpeech.trim().ifEmpty { "sostantivo" },
        cefrLevel = cefrLevel.trim().ifEmpty { "B1" },
        meaningVi = meaningVi.trim(),
        englishMeaning = englishMeaning.trim(),
        nuanceNote = nuanceNote.trim(),
        examplesJson = examplesJson.ifBlank { "[]" },
        lemma = lemma?.trim()?.takeIf { it.isNotEmpty() },
        sensesJson = sensesJson.ifBlank { "[]" },
        relatedWordsJson = relatedWordsJson.ifBlank { "[]" },
        prepositionGuideJson = prepositionGuideJson,
        genderFormsJson = genderFormsJson,
        enrichmentVersion = enrichmentVersion.coerceAtLeast(0),
        createdAt = createdAt
    )

    companion object {
        fun fromEntity(entity: WordEntity): BackupWordRecord = BackupWordRecord(
            id = entity.id,
            italianWord = entity.italianWord,
            article = entity.article,
            partOfSpeech = entity.partOfSpeech,
            cefrLevel = entity.cefrLevel,
            meaningVi = entity.meaningVi,
            englishMeaning = entity.englishMeaning,
            nuanceNote = entity.nuanceNote,
            examplesJson = entity.examplesJson,
            lemma = entity.lemma,
            sensesJson = entity.sensesJson,
            relatedWordsJson = entity.relatedWordsJson,
            prepositionGuideJson = entity.prepositionGuideJson,
            genderFormsJson = entity.genderFormsJson,
            enrichmentVersion = entity.enrichmentVersion,
            createdAt = entity.createdAt
        )
    }
}

@Serializable
data class BackupSrsProgressRecord(
    val wordId: Long,
    val repetitions: Int = 0,
    val easeFactor: Float = 2.5f,
    val intervalDays: Int = 0,
    val nextReviewAt: Long = 0L,
    val lastReviewedAt: Long? = null,
    val rememberCount: Int = 0,
    val forgetCount: Int = 0,
    val fsrsStability: Double = 0.0,
    val fsrsDifficulty: Double = 0.0,
    val fsrsState: Int = 0,
    val lapses: Int = 0
) {
    fun toEntity(mappedWordId: Long): SrsProgressEntity = SrsProgressEntity(
        wordId = mappedWordId,
        repetitions = repetitions.coerceAtLeast(0),
        easeFactor = easeFactor.coerceAtLeast(1.3f),
        intervalDays = intervalDays.coerceAtLeast(0),
        nextReviewAt = nextReviewAt,
        lastReviewedAt = lastReviewedAt,
        rememberCount = rememberCount.coerceAtLeast(0),
        forgetCount = forgetCount.coerceAtLeast(0),
        fsrsStability = fsrsStability.coerceAtLeast(0.0),
        fsrsDifficulty = fsrsDifficulty.coerceIn(0.0, 10.0),
        fsrsState = fsrsState.coerceIn(0, 3),
        lapses = lapses.coerceAtLeast(0)
    )

    companion object {
        fun fromEntity(entity: SrsProgressEntity): BackupSrsProgressRecord =
            BackupSrsProgressRecord(
                wordId = entity.wordId,
                repetitions = entity.repetitions,
                easeFactor = entity.easeFactor,
                intervalDays = entity.intervalDays,
                nextReviewAt = entity.nextReviewAt,
                lastReviewedAt = entity.lastReviewedAt,
                rememberCount = entity.rememberCount,
                forgetCount = entity.forgetCount,
                fsrsStability = entity.fsrsStability,
                fsrsDifficulty = entity.fsrsDifficulty,
                fsrsState = entity.fsrsState,
                lapses = entity.lapses
            )
    }
}

@Serializable
data class BackupVerbConjugationRecord(
    val wordId: Long,
    val verbGroup: String = "",
    val auxiliaryVerb: String = "",
    val pastParticiple: String = "",
    val isIrregular: Boolean = false,
    val tensesJson: String = "{}"
) {
    fun toEntity(mappedWordId: Long): VerbConjugationEntity = VerbConjugationEntity(
        wordId = mappedWordId,
        verbGroup = verbGroup,
        auxiliaryVerb = auxiliaryVerb,
        pastParticiple = pastParticiple,
        isIrregular = isIrregular,
        tensesJson = tensesJson.ifBlank { "{}" }
    )

    companion object {
        fun fromEntity(entity: VerbConjugationEntity): BackupVerbConjugationRecord =
            BackupVerbConjugationRecord(
                wordId = entity.wordId,
                verbGroup = entity.verbGroup,
                auxiliaryVerb = entity.auxiliaryVerb,
                pastParticiple = entity.pastParticiple,
                isIrregular = entity.isIrregular,
                tensesJson = entity.tensesJson
            )
    }
}

@Serializable
data class BackupReviewLogRecord(
    val id: Long = 0L,
    val wordId: Long,
    val reviewedAt: Long,
    val rating: Int,
    val previousState: Int = 0,
    val newState: Int = 0,
    val elapsedDays: Double = 0.0,
    val scheduledDays: Double = 0.0,
    val stabilityAfter: Double = 0.0,
    val difficultyAfter: Double = 0.0,
    val exerciseType: String = ExerciseTypeKey.FLASHCARD
) {
    fun toEntity(mappedWordId: Long): ReviewLogEntity = ReviewLogEntity(
        id = 0L,
        wordId = mappedWordId,
        reviewedAt = reviewedAt,
        rating = rating,
        previousState = previousState,
        newState = newState,
        elapsedDays = elapsedDays.coerceAtLeast(0.0),
        scheduledDays = scheduledDays.coerceAtLeast(0.0),
        stabilityAfter = stabilityAfter.coerceAtLeast(0.0),
        difficultyAfter = difficultyAfter.coerceIn(0.0, 10.0),
        exerciseType = exerciseType.ifBlank { ExerciseTypeKey.FLASHCARD }
    )

    companion object {
        fun fromEntity(entity: ReviewLogEntity): BackupReviewLogRecord = BackupReviewLogRecord(
            id = entity.id,
            wordId = entity.wordId,
            reviewedAt = entity.reviewedAt,
            rating = entity.rating,
            previousState = entity.previousState,
            newState = entity.newState,
            elapsedDays = entity.elapsedDays,
            scheduledDays = entity.scheduledDays,
            stabilityAfter = entity.stabilityAfter,
            difficultyAfter = entity.difficultyAfter,
            exerciseType = entity.exerciseType
        )
    }
}

@Serializable
data class BackupWordFacetRecord(
    val wordId: Long,
    val facetKey: String = "",
    val passCount: Int = 0,
    val failCount: Int = 0,
    val isMastered: Boolean = false,
    val lastTestedAt: Long? = null
) {
    fun toEntity(mappedWordId: Long): WordFacetEntity = WordFacetEntity(
        wordId = mappedWordId,
        facetKey = facetKey.trim(),
        passCount = passCount.coerceAtLeast(0),
        failCount = failCount.coerceAtLeast(0),
        isMastered = isMastered,
        lastTestedAt = lastTestedAt
    )

    companion object {
        fun fromEntity(entity: WordFacetEntity): BackupWordFacetRecord = BackupWordFacetRecord(
            wordId = entity.wordId,
            facetKey = entity.facetKey,
            passCount = entity.passCount,
            failCount = entity.failCount,
            isMastered = entity.isMastered,
            lastTestedAt = entity.lastTestedAt
        )
    }
}

/**
 * Strictly allowlisted non-sensitive study preferences safe for cross-device backup.
 * NEVER add API keys, Keystore ciphertext, alarm IDs, `lastAlertedCardIds`, or `lastBackupAtMillis`.
 */
@Serializable
data class BackupPreferences(
    val dailyReviewLimit: Int? = null,
    val dailyNewWordLimit: Int? = null,
    val studySessionOrder: String? = null,
    val desiredRetention: Double? = null,
    val rescueDelayMinutes: Int? = null,
    val showEnglishGloss: Boolean? = null,
    val requireCorrectionOnTypingError: Boolean? = null,
    val atomicSensePrompts: Boolean? = null,
    val audioReviewDirection: String? = null,
    val audioThinkPauseSeconds: Int? = null,
    val audioSpeechRate: Float? = null,
    val audioIncludeExample: Boolean? = null,
    val quietHoursEnabled: Boolean? = null,
    val quietHoursStartHour: Int? = null,
    val quietHoursStartMinute: Int? = null,
    val quietHoursEndHour: Int? = null,
    val quietHoursEndMinute: Int? = null,
    val streakCount: Int? = null,
    val lastReviewDayKey: Long? = null,
    val reviewedTodayCount: Int? = null
)

enum class RestoreMode {
    MERGE,
    REPLACE_ALL
}

data class BackupSummary(
    val exportedAtMillis: Long,
    val wordsCount: Int,
    val srsProgressCount: Int,
    val verbConjugationsCount: Int,
    val reviewLogsCount: Int,
    val wordFacetsCount: Int,
    val includesPreferences: Boolean
)

data class BackupPreview(
    val payload: BackupPayload,
    val exportedAtMillis: Long,
    val appVersion: String,
    val dbSchemaVersion: Int,
    val wordsCount: Int,
    val verbConjugationsCount: Int,
    val reviewLogsCount: Int,
    val wordFacetsCount: Int,
    val hasPreferences: Boolean
)

data class BackupImportSummary(
    val mode: RestoreMode,
    val insertedWordsCount: Int,
    val updatedWordsCount: Int,
    val skippedWordsCount: Int,
    val updatedSrsCount: Int,
    val importedConjugationsCount: Int,
    val importedReviewLogsCount: Int,
    val mergedFacetsCount: Int,
    val skippedOrphanCount: Int,
    val preferencesRestored: Boolean
)
