package com.example.italianlearningapp.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WordFacetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(facet: WordFacetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(facets: List<WordFacetEntity>)

    @Query("DELETE FROM word_facets WHERE wordId = :wordId AND facetKey = :facetKey")
    suspend fun deleteByKey(wordId: Long, facetKey: String)

    @Query("SELECT * FROM word_facets")
    fun observeAllFacets(): Flow<List<WordFacetEntity>>

    @Query("SELECT * FROM word_facets WHERE wordId = :wordId")
    fun observeFacetsForWord(wordId: Long): Flow<List<WordFacetEntity>>

    @Query("SELECT * FROM word_facets WHERE wordId = :wordId")
    suspend fun getFacetsForWord(wordId: Long): List<WordFacetEntity>

    @Query("SELECT COUNT(*) FROM word_facets")
    suspend fun countFacets(): Int

    @Query("SELECT * FROM word_facets ORDER BY wordId ASC, facetKey ASC")
    suspend fun getAllFacetsOnce(): List<WordFacetEntity>

    @Query("DELETE FROM word_facets")
    suspend fun deleteAllFacets()
}
