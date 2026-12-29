package com.example.italianlearningapp.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        WHERE srs_progress.nextReviewAt <= :now
        ORDER BY srs_progress.nextReviewAt ASC
        """
    )
    fun getDueWords(now: Long): Flow<List<WordWithDetails>>

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        WHERE srs_progress.nextReviewAt <= :now
        ORDER BY srs_progress.nextReviewAt ASC
        """
    )
    suspend fun getDueWordsOnce(now: Long): List<WordWithDetails>

    @Query("SELECT COUNT(*) FROM srs_progress WHERE nextReviewAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM srs_progress WHERE nextReviewAt <= :now")
    suspend fun getDueCount(now: Long): Int

    @Query("SELECT COUNT(*) FROM words")
    suspend fun getTotalWordCount(): Int

    @Query("SELECT MIN(nextReviewAt) FROM srs_progress WHERE nextReviewAt > :now")
    suspend fun getEarliestUpcomingReviewAt(now: Long): Long?

    @Query(
        """
        SELECT COUNT(*) FROM srs_progress
        WHERE nextReviewAt >= :targetTime
          AND nextReviewAt <= (:targetTime + :windowMillis)
        """
    )
    suspend fun getUpcomingBatchCount(
        targetTime: Long,
        windowMillis: Long = 15L * 60L * 1000L
    ): Int

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        WHERE srs_progress.nextReviewAt >= :targetTime
          AND srs_progress.nextReviewAt <= (:targetTime + :windowMillis)
        ORDER BY srs_progress.nextReviewAt ASC
        """
    )
    suspend fun getUpcomingBatchWordsOnce(
        targetTime: Long,
        windowMillis: Long = 15L * 60L * 1000L
    ): List<WordWithDetails>

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        WHERE words.italianWord LIKE '%' || :query || '%'
           OR words.meaningVi LIKE '%' || :query || '%'
        ORDER BY words.italianWord COLLATE NOCASE ASC
        """
    )
    fun searchWords(query: String): Flow<List<WordWithDetails>>

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        ORDER BY words.createdAt DESC
        """
    )
    fun getAllWords(): Flow<List<WordWithDetails>>

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        ORDER BY words.createdAt DESC
        """
    )
    suspend fun getAllWordsOnce(): List<WordWithDetails>

    @Transaction
    @Query(
        """
        SELECT words.* FROM words
        INNER JOIN srs_progress ON words.id = srs_progress.wordId
        WHERE words.id = :wordId
        LIMIT 1
        """
    )
    fun getWordById(wordId: Long): Flow<WordWithDetails?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWord(word: WordEntity): Long

    @Update
    suspend fun updateWord(word: WordEntity)

    @Query("UPDATE words SET englishMeaning = :englishMeaning WHERE id = :wordId")
    suspend fun updateEnglishMeaning(wordId: Long, englishMeaning: String): Int

    @Transaction
    suspend fun updateEnglishMeaningsBatch(updates: Map<Long, String>): Int {
        var updatedCount = 0
        for ((wordId, gloss) in updates) {
            val cleanGloss = gloss.trim()
            if (cleanGloss.isNotEmpty()) {
                updatedCount += updateEnglishMeaning(wordId = wordId, englishMeaning = cleanGloss)
            }
        }
        return updatedCount
    }

    @Query("DELETE FROM words WHERE id = :wordId")
    suspend fun deleteWordById(wordId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerbConjugation(conjugation: VerbConjugationEntity)

    @Query("DELETE FROM verb_conjugations WHERE wordId = :wordId")
    suspend fun deleteVerbConjugationByWordId(wordId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSrsProgress(progress: SrsProgressEntity)

    @Update
    suspend fun updateSrsProgress(progress: SrsProgressEntity)

    @Query("SELECT * FROM srs_progress WHERE wordId = :wordId LIMIT 1")
    suspend fun getSrsProgress(wordId: Long): SrsProgressEntity?

    // Backup & Restore snapshot/atomic helpers (no schema change)
    @Query("SELECT * FROM words ORDER BY id ASC")
    suspend fun getAllWordEntitiesOnce(): List<WordEntity>

    @Query("SELECT * FROM srs_progress ORDER BY wordId ASC")
    suspend fun getAllSrsProgressOnce(): List<SrsProgressEntity>

    @Query("SELECT * FROM verb_conjugations ORDER BY wordId ASC")
    suspend fun getAllVerbConjugationsOnce(): List<VerbConjugationEntity>

    @Query("DELETE FROM words")
    suspend fun deleteAllWords()

    @Query("DELETE FROM srs_progress")
    suspend fun deleteAllSrsProgress()

    @Query("DELETE FROM verb_conjugations")
    suspend fun deleteAllVerbConjugations()

    @Transaction
    suspend fun insertWordWithDetails(
        word: WordEntity,
        verbConjugation: VerbConjugationEntity? = null,
        initialNextReviewAt: Long = System.currentTimeMillis()
    ): Long {
        val wordId = insertWord(word)
        if (verbConjugation != null) {
            insertVerbConjugation(verbConjugation.copy(wordId = wordId))
        }
        insertSrsProgress(
            SrsProgressEntity(
                wordId = wordId,
                repetitions = 0,
                easeFactor = 2.5f,
                intervalDays = 0,
                nextReviewAt = initialNextReviewAt,
                lastReviewedAt = null
            )
        )
        return wordId
    }

    @Transaction
    suspend fun updateWordWithDetails(
        word: WordEntity,
        verbConjugation: VerbConjugationEntity? = null
    ) {
        updateWord(word)
        if (verbConjugation != null) {
            insertVerbConjugation(verbConjugation.copy(wordId = word.id))
        } else {
            deleteVerbConjugationByWordId(word.id)
        }
    }
}
