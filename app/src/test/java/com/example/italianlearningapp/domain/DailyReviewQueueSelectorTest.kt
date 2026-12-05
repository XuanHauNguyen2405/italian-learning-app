package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyReviewQueueSelectorTest {

    private fun dueWord(
        id: Long,
        intervalDays: Int,
        repetitions: Int,
        nextReviewAt: Long
    ): WordWithDetails {
        return WordWithDetails(
            word = WordEntity(
                id = id,
                italianWord = "parola_$id",
                partOfSpeech = "sostantivo",
                meaningVi = "nghĩa $id"
            ),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = id,
                repetitions = repetitions,
                easeFactor = 2.5f,
                intervalDays = intervalDays,
                nextReviewAt = nextReviewAt
            )
        )
    }

    @Test
    fun `selectForToday prioritizes lowest intervalDays, then lowest repetitions, then oldest nextReviewAt`() {
        val words = listOf(
            dueWord(id = 1L, intervalDays = 14, repetitions = 5, nextReviewAt = 1_000L),
            dueWord(id = 2L, intervalDays = 1, repetitions = 2, nextReviewAt = 5_000L),
            dueWord(id = 3L, intervalDays = 1, repetitions = 1, nextReviewAt = 8_000L),
            dueWord(id = 4L, intervalDays = 0, repetitions = 0, nextReviewAt = 9_000L),
            dueWord(id = 5L, intervalDays = 1, repetitions = 1, nextReviewAt = 3_000L)
        )

        val selection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = 3
        )

        assertEquals(5, selection.totalDueCount)
        assertEquals(listOf(4L, 5L, 3L), selection.todayDueWords.map { it.word.id })
        assertEquals(2, selection.deferredBacklogCount)
    }

    @Test
    fun `selectForToday returns empty list and full backlog when remainingQuota is zero`() {
        val words = listOf(
            dueWord(id = 1L, intervalDays = 0, repetitions = 0, nextReviewAt = 1_000L),
            dueWord(id = 2L, intervalDays = 2, repetitions = 1, nextReviewAt = 2_000L)
        )

        val selection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = 0
        )

        assertTrue(selection.todayDueWords.isEmpty())
        assertEquals(2, selection.totalDueCount)
        assertEquals(2, selection.deferredBacklogCount)
    }

    @Test
    fun `selectForToday returns all prioritized words with zero backlog when quota is unlimited`() {
        val words = listOf(
            dueWord(id = 10L, intervalDays = 7, repetitions = 3, nextReviewAt = 1_000L),
            dueWord(id = 11L, intervalDays = 0, repetitions = 0, nextReviewAt = 5_000L),
            dueWord(id = 12L, intervalDays = 2, repetitions = 1, nextReviewAt = 2_000L)
        )

        val selection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = Int.MAX_VALUE
        )

        assertEquals(listOf(11L, 12L, 10L), selection.todayDueWords.map { it.word.id })
        assertEquals(3, selection.totalDueCount)
        assertEquals(0, selection.deferredBacklogCount)
    }
}
