package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyReviewQueueSelectorTest {

    private val fixedNow = 1_700_000_000_000L

    private fun dueWord(
        id: Long,
        intervalDays: Int,
        repetitions: Int,
        nextReviewAt: Long,
        lastReviewedAt: Long? = null,
        fsrsStability: Double = 0.0,
        fsrsDifficulty: Double = 0.0,
        fsrsState: Int = FsrsState.NEW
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
                nextReviewAt = nextReviewAt,
                lastReviewedAt = lastReviewedAt,
                fsrsStability = fsrsStability,
                fsrsDifficulty = fsrsDifficulty,
                fsrsState = fsrsState
            )
        )
    }

    @Test
    fun `selectForToday prioritizes LEARNING and RELEARNING first, then lowest retrievability, then stability`() {
        val words = listOf(
            // Freshly due mature REVIEW card (R ≈ 0.90, S = 20.0)
            dueWord(
                id = 1L,
                intervalDays = 20,
                repetitions = 5,
                nextReviewAt = fixedNow,
                lastReviewedAt = fixedNow - 20L * SrsScheduler.ONE_DAY_MS,
                fsrsStability = 20.0,
                fsrsDifficulty = 5.0,
                fsrsState = FsrsState.REVIEW
            ),
            // Severely overdue REVIEW card (elapsed = 20d, S = 5.0 -> much lower R)
            dueWord(
                id = 2L,
                intervalDays = 5,
                repetitions = 3,
                nextReviewAt = fixedNow - 15L * SrsScheduler.ONE_DAY_MS,
                lastReviewedAt = fixedNow - 20L * SrsScheduler.ONE_DAY_MS,
                fsrsStability = 5.0,
                fsrsDifficulty = 5.5,
                fsrsState = FsrsState.REVIEW
            ),
            // RELEARNING card -> highest priority bucket
            dueWord(
                id = 3L,
                intervalDays = 0,
                repetitions = 0,
                nextReviewAt = fixedNow - 60_000L,
                lastReviewedAt = fixedNow - 11L * 60_000L,
                fsrsStability = 3.0,
                fsrsDifficulty = 7.0,
                fsrsState = FsrsState.RELEARNING
            ),
            // LEARNING card -> highest priority bucket (lower stability than id 3, lower R)
            dueWord(
                id = 4L,
                intervalDays = 0,
                repetitions = 0,
                nextReviewAt = fixedNow - 30_000L,
                lastReviewedAt = fixedNow - 15L * 60_000L,
                fsrsStability = 0.212,
                fsrsDifficulty = 6.4,
                fsrsState = FsrsState.LEARNING
            ),
            // Freshly due shorter REVIEW card (R ≈ 0.90, S = 4.0 < id 1's S = 20.0)
            dueWord(
                id = 5L,
                intervalDays = 4,
                repetitions = 2,
                nextReviewAt = fixedNow,
                lastReviewedAt = fixedNow - 4L * SrsScheduler.ONE_DAY_MS,
                fsrsStability = 4.0,
                fsrsDifficulty = 5.0,
                fsrsState = FsrsState.REVIEW
            )
        )

        val selection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = 3,
            nowMillis = fixedNow
        )

        assertEquals(5, selection.totalDueCount)
        // Expected top 3: LEARNING (id 4) & RELEARNING (id 3) first, then severely overdue REVIEW (id 2)
        assertEquals(listOf(4L, 3L, 2L), selection.todayDueWords.map { it.word.id })
        assertEquals(2, selection.deferredBacklogCount)

        // Full order check when quota is unlimited
        val allSelection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = Int.MAX_VALUE,
            nowMillis = fixedNow
        )
        assertEquals(listOf(4L, 3L, 2L, 5L, 1L), allSelection.todayDueWords.map { it.word.id })
    }

    @Test
    fun `selectForToday returns empty list and full backlog when remainingQuota is zero`() {
        val words = listOf(
            dueWord(id = 1L, intervalDays = 0, repetitions = 0, nextReviewAt = fixedNow - 1_000L),
            dueWord(id = 2L, intervalDays = 2, repetitions = 1, nextReviewAt = fixedNow - 2_000L)
        )

        val selection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = 0,
            nowMillis = fixedNow
        )

        assertTrue(selection.todayDueWords.isEmpty())
        assertEquals(2, selection.totalDueCount)
        assertEquals(2, selection.deferredBacklogCount)
    }

    @Test
    fun `selectForToday falls back cleanly to intervalDays and nextReviewAt for legacy rows`() {
        val words = listOf(
            dueWord(id = 10L, intervalDays = 7, repetitions = 3, nextReviewAt = fixedNow),
            dueWord(id = 11L, intervalDays = 0, repetitions = 0, nextReviewAt = fixedNow - 5_000L),
            dueWord(id = 12L, intervalDays = 2, repetitions = 1, nextReviewAt = fixedNow)
        )

        val selection = DailyReviewQueueSelector.selectForToday(
            dueWords = words,
            remainingQuota = Int.MAX_VALUE,
            nowMillis = fixedNow
        )

        assertEquals(listOf(11L, 12L, 10L), selection.todayDueWords.map { it.word.id })
        assertEquals(3, selection.totalDueCount)
        assertEquals(0, selection.deferredBacklogCount)
    }

    @Test
    fun `selectReviewLanes keeps rescue words exempt when remainingQuota is zero and excludes them from deferredBacklogCount`() {
        val rescueDue = dueWord(
            id = 1L,
            intervalDays = 0,
            repetitions = 0,
            nextReviewAt = fixedNow - 60_000L,
            lastReviewedAt = fixedNow - 16L * 60_000L,
            fsrsStability = 0.212,
            fsrsDifficulty = 6.4,
            fsrsState = FsrsState.LEARNING
        )
        val rescueWaiting = dueWord(
            id = 2L,
            intervalDays = 0,
            repetitions = 0,
            nextReviewAt = fixedNow + 10L * 60_000L,
            lastReviewedAt = fixedNow - 5L * 60_000L,
            fsrsStability = 2.5,
            fsrsDifficulty = 7.2,
            fsrsState = FsrsState.RELEARNING
        )
        val regularDue1 = dueWord(
            id = 3L,
            intervalDays = 5,
            repetitions = 2,
            nextReviewAt = fixedNow - 1_000L,
            lastReviewedAt = fixedNow - 5L * SrsScheduler.ONE_DAY_MS,
            fsrsStability = 5.0,
            fsrsDifficulty = 5.0,
            fsrsState = FsrsState.REVIEW
        )
        val regularDue2 = dueWord(
            id = 4L,
            intervalDays = 0,
            repetitions = 0,
            nextReviewAt = fixedNow - 2_000L,
            fsrsState = FsrsState.NEW
        )
        val regularFuture = dueWord(
            id = 5L,
            intervalDays = 10,
            repetitions = 4,
            nextReviewAt = fixedNow + 3L * SrsScheduler.ONE_DAY_MS,
            fsrsStability = 10.0,
            fsrsDifficulty = 4.5,
            fsrsState = FsrsState.REVIEW
        )

        val lanes = DailyReviewQueueSelector.selectReviewLanes(
            allWords = listOf(rescueDue, rescueWaiting, regularDue1, regularDue2, regularFuture),
            remainingQuota = 0,
            nowMillis = fixedNow,
            remainingNewWordQuota = 0
        )

        // Rescue lane stays completely accessible despite remainingQuota == 0
        assertEquals(listOf(1L, 2L), lanes.rescueWords.map { it.word.id })
        assertEquals(listOf(1L), lanes.dueRescueWords.map { it.word.id })
        assertEquals(listOf(2L), lanes.upcomingRescueWords.map { it.word.id })
        assertEquals(fixedNow - 60_000L, lanes.earliestRescueDueAt)
        assertEquals(fixedNow + 10L * 60_000L, lanes.earliestUpcomingRescueAt)

        // Due review lane (id 3) is capped at 0; unseen NEW word (id 4) lives in availableNewWords,
        // NOT in deferredReviewBacklogCount / deferredBacklogCount
        assertTrue(lanes.dueReviewWords.isEmpty())
        assertEquals(1, lanes.totalDueReviewCount)
        assertEquals(1, lanes.deferredReviewBacklogCount)
        assertTrue(lanes.availableNewWords.isEmpty())
        assertEquals(1, lanes.totalAvailableNewCount)
        assertTrue(lanes.regularDueWords.isEmpty())
        assertEquals(2, lanes.totalRegularDueCount)
        assertEquals(1, lanes.deferredBacklogCount)
    }

    @Test
    fun `selectReviewLanes isolates NEW words when remainingNewWordQuota is zero while keeping due reviews uncapped`() {
        val dueReview = dueWord(
            id = 1L,
            intervalDays = 4,
            repetitions = 2,
            nextReviewAt = fixedNow - 10_000L,
            lastReviewedAt = fixedNow - 4L * SrsScheduler.ONE_DAY_MS,
            fsrsStability = 4.0,
            fsrsDifficulty = 5.0,
            fsrsState = FsrsState.REVIEW
        )
        val new1 = dueWord(id = 2L, intervalDays = 0, repetitions = 0, nextReviewAt = fixedNow - 5_000L, fsrsState = FsrsState.NEW)
        val new2 = dueWord(id = 3L, intervalDays = 0, repetitions = 0, nextReviewAt = fixedNow - 4_000L, fsrsState = FsrsState.NEW)

        val lanes = DailyReviewQueueSelector.selectReviewLanes(
            allWords = listOf(dueReview, new1, new2),
            remainingQuota = Int.MAX_VALUE,
            nowMillis = fixedNow,
            remainingNewWordQuota = 0
        )

        assertEquals(listOf(1L), lanes.dueReviewWords.map { it.word.id })
        assertTrue(lanes.availableNewWords.isEmpty())
        assertEquals(2, lanes.totalAvailableNewCount)
        assertEquals(0, lanes.deferredBacklogCount)
    }

    @Test
    fun `combineSessionQueue honors REVIEWS_FIRST, NEW_FIRST, and MIXED ordering`() {
        val r1 = dueWord(id = 1L, intervalDays = 3, repetitions = 1, nextReviewAt = fixedNow, fsrsState = FsrsState.REVIEW)
        val r2 = dueWord(id = 2L, intervalDays = 5, repetitions = 2, nextReviewAt = fixedNow, fsrsState = FsrsState.REVIEW)
        val n1 = dueWord(id = 10L, intervalDays = 0, repetitions = 0, nextReviewAt = fixedNow, fsrsState = FsrsState.NEW)
        val n2 = dueWord(id = 11L, intervalDays = 0, repetitions = 0, nextReviewAt = fixedNow, fsrsState = FsrsState.NEW)

        assertEquals(
            listOf(1L, 2L, 10L, 11L),
            DailyReviewQueueSelector.combineSessionQueue(
                listOf(r1, r2),
                listOf(n1, n2),
                com.example.italianlearningapp.notification.StudySessionOrder.REVIEWS_FIRST
            ).map { it.word.id }
        )
        assertEquals(
            listOf(10L, 11L, 1L, 2L),
            DailyReviewQueueSelector.combineSessionQueue(
                listOf(r1, r2),
                listOf(n1, n2),
                com.example.italianlearningapp.notification.StudySessionOrder.NEW_FIRST
            ).map { it.word.id }
        )
        assertEquals(
            listOf(1L, 10L, 2L, 11L),
            DailyReviewQueueSelector.combineSessionQueue(
                listOf(r1, r2),
                listOf(n1, n2),
                com.example.italianlearningapp.notification.StudySessionOrder.MIXED
            ).map { it.word.id }
        )
    }
}
