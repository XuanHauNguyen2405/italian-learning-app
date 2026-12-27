package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MemoryLevelTest {

    private fun progress(wordId: Long = 1L, repetitions: Int, intervalDays: Int): SrsProgressEntity {
        return SrsProgressEntity(
            wordId = wordId,
            repetitions = repetitions,
            intervalDays = intervalDays,
            nextReviewAt = 0L
        )
    }

    private fun wordWithProgress(id: Long, repetitions: Int, intervalDays: Int): WordWithDetails {
        return WordWithDetails(
            word = WordEntity(
                id = id,
                italianWord = "parola$id",
                partOfSpeech = "sostantivo",
                meaningVi = "nghĩa $id"
            ),
            verbConjugation = null,
            srsProgress = progress(wordId = id, repetitions = repetitions, intervalDays = intervalDays)
        )
    }

    @Test
    fun `maps repetitions 0 or interval less than 1 to LEVEL_1`() {
        assertEquals(MemoryLevel.LEVEL_1, MemoryLevel.fromProgress(progress(repetitions = 0, intervalDays = 0)))
        assertEquals(MemoryLevel.LEVEL_1, MemoryLevel.fromProgress(progress(repetitions = 0, intervalDays = 5)))
        assertEquals(MemoryLevel.LEVEL_1, MemoryLevel.fromProgress(progress(repetitions = 2, intervalDays = 0)))
    }

    @Test
    fun `maps interval 1 to 2 days to LEVEL_2`() {
        assertEquals(MemoryLevel.LEVEL_2, progress(repetitions = 1, intervalDays = 1).toMemoryLevel())
        assertEquals(MemoryLevel.LEVEL_2, progress(repetitions = 1, intervalDays = 2).toMemoryLevel())
    }

    @Test
    fun `maps interval 3 to 6 days to LEVEL_3`() {
        assertEquals(MemoryLevel.LEVEL_3, progress(repetitions = 2, intervalDays = 3).toMemoryLevel())
        assertEquals(MemoryLevel.LEVEL_3, progress(repetitions = 2, intervalDays = 6).toMemoryLevel())
    }

    @Test
    fun `maps interval 7 to 20 days to LEVEL_4`() {
        assertEquals(MemoryLevel.LEVEL_4, progress(repetitions = 3, intervalDays = 7).toMemoryLevel())
        assertEquals(MemoryLevel.LEVEL_4, progress(repetitions = 4, intervalDays = 20).toMemoryLevel())
    }

    @Test
    fun `maps interval 21 or more days to LEVEL_5`() {
        assertEquals(MemoryLevel.LEVEL_5, progress(repetitions = 5, intervalDays = 21).toMemoryLevel())
        assertEquals(MemoryLevel.LEVEL_5, progress(repetitions = 8, intervalDays = 60).toMemoryLevel())
    }

    @Test
    fun `countByLevel tallies all 5 levels including zero counts`() {
        val words = listOf(
            wordWithProgress(id = 1, repetitions = 0, intervalDays = 0),
            wordWithProgress(id = 2, repetitions = 1, intervalDays = 1),
            wordWithProgress(id = 3, repetitions = 2, intervalDays = 4),
            wordWithProgress(id = 4, repetitions = 4, intervalDays = 14),
            wordWithProgress(id = 5, repetitions = 6, intervalDays = 30),
            wordWithProgress(id = 6, repetitions = 7, intervalDays = 45)
        )

        val counts = MemoryLevel.countByLevel(words)

        assertEquals(1, counts[MemoryLevel.LEVEL_1])
        assertEquals(1, counts[MemoryLevel.LEVEL_2])
        assertEquals(1, counts[MemoryLevel.LEVEL_3])
        assertEquals(1, counts[MemoryLevel.LEVEL_4])
        assertEquals(2, counts[MemoryLevel.LEVEL_5])
    }

    @Test
    fun `localDayNumber increments by 1 across midnight in local timezone`() {
        val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        val day1Late = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 10, 23, 59, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val day2Early = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 11, 0, 1, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val d1 = StudyStreakPreferences.localDayNumber(day1Late, tz)
        val d2 = StudyStreakPreferences.localDayNumber(day2Early, tz)

        assertEquals(d1 + 1L, d2)
    }

    @Test
    fun `LEVEL_5 displayName matches honest mastery label`() {
        assertEquals("Nhớ hẳn", MemoryLevel.LEVEL_5.displayName)
    }
}
