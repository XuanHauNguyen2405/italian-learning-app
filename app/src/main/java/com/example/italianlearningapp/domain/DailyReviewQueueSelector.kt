package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordWithDetails

data class DailyReviewSelection(
    val todayDueWords: List<WordWithDetails>,
    val totalDueCount: Int,
    val deferredBacklogCount: Int
)

/**
 * Dual-lane daily queue breakdown separating forgotten words (`LEARNING` / `RELEARNING`) into an
 * always-accessible Rescue Cohort exempt from the daily review cap while keeping regular `NEW` and
 * `REVIEW` words capped cleanly by `remainingDailyQuota`.
 */
data class ReviewLanesSelection(
    val rescueWords: List<WordWithDetails>,
    val dueRescueWords: List<WordWithDetails>,
    val upcomingRescueWords: List<WordWithDetails>,
    val earliestRescueDueAt: Long?,
    val earliestUpcomingRescueAt: Long?,
    val regularDueWords: List<WordWithDetails>,
    val totalRegularDueCount: Int,
    val deferredBacklogCount: Int
)

/**
 * Pure domain selector that caps today's regular due review batch to the remaining daily quota
 * while separating `LEARNING` / `RELEARNING` words into an exempt Rescue Batch lane.
 */
object DailyReviewQueueSelector {

    fun isRescueWord(progress: SrsProgressEntity): Boolean {
        return progress.fsrsState == FsrsState.LEARNING ||
            progress.fsrsState == FsrsState.RELEARNING
    }

    /**
     * Priority comparator for regular (`NEW` / `REVIEW`) cards evaluated at [nowMillis]:
     * 1. Lowest current FSRS-6 retrievability `currentRetrievability(progress, nowMillis)`
     * 2. Higher lifetime `lapses` (more error-prone words first)
     * 3. Lower FSRS-6 stability `fsrsStability` (falling back to `intervalDays` for legacy rows)
     * 4. Earlier `nextReviewAt` (oldest overdue words first)
     * 5. Deterministic tie-breaker on `word.id`
     */
    fun regularComparatorFor(nowMillis: Long): Comparator<WordWithDetails> =
        compareBy<WordWithDetails> { item ->
            SrsScheduler.currentRetrievability(item.srsProgress, nowMillis)
        }
            .thenByDescending { it.srsProgress.lapses }
            .thenBy { item ->
                val stability = item.srsProgress.fsrsStability
                if (stability > 0.0) stability else item.srsProgress.intervalDays.toDouble()
            }
            .thenBy { it.srsProgress.nextReviewAt }
            .thenBy { it.word.id }

    /**
     * Priority comparator for Rescue Cohort (`LEARNING` / `RELEARNING`) cards:
     * earliest `nextReviewAt` first, then lowest retrievability, highest lapses, and `word.id`.
     */
    fun rescueComparatorFor(nowMillis: Long): Comparator<WordWithDetails> =
        compareBy<WordWithDetails> { it.srsProgress.nextReviewAt }
            .thenBy { item ->
                SrsScheduler.currentRetrievability(item.srsProgress, nowMillis)
            }
            .thenByDescending { it.srsProgress.lapses }
            .thenBy { it.word.id }

    /**
     * Combined priority comparator evaluated at [nowMillis]:
     * `LEARNING` / `RELEARNING` cards first, then [regularComparatorFor].
     */
    fun comparatorFor(nowMillis: Long): Comparator<WordWithDetails> =
        compareBy<WordWithDetails> { item ->
            if (isRescueWord(item.srsProgress)) 0 else 1
        }.then(regularComparatorFor(nowMillis))

    /**
     * Splits [allWords] into two distinct lanes:
     * - **Lane 1 — Rescue Cohort (`rescueWords`):** All `LEARNING` / `RELEARNING` words (both
     *   already due and waiting on their 15-minute cooldown). Exempt from [remainingQuota] and
     *   never mixed into [ReviewLanesSelection.deferredBacklogCount].
     * - **Lane 2 — Regular Daily Queue (`regularDueWords`):** Due `NEW` / `REVIEW` words capped
     *   by [remainingQuota], with overflow reported exclusively in `deferredBacklogCount`.
     */
    fun selectReviewLanes(
        allWords: List<WordWithDetails>,
        remainingQuota: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ReviewLanesSelection {
        val rescueAll = allWords
            .filter { isRescueWord(it.srsProgress) }
            .sortedWith(rescueComparatorFor(nowMillis))
        val dueRescue = rescueAll.filter { it.srsProgress.nextReviewAt <= nowMillis }
        val upcomingRescue = rescueAll.filter { it.srsProgress.nextReviewAt > nowMillis }

        val regularDueAll = allWords
            .filter { !isRescueWord(it.srsProgress) && it.srsProgress.nextReviewAt <= nowMillis }
        val safeQuota = remainingQuota.coerceAtLeast(0)
        val regularCapped = if (regularDueAll.isEmpty() || safeQuota == 0) {
            emptyList()
        } else {
            val prioritized = regularDueAll.sortedWith(regularComparatorFor(nowMillis))
            if (safeQuota >= prioritized.size) prioritized else prioritized.take(safeQuota)
        }

        return ReviewLanesSelection(
            rescueWords = rescueAll,
            dueRescueWords = dueRescue,
            upcomingRescueWords = upcomingRescue,
            earliestRescueDueAt = rescueAll.minOfOrNull { it.srsProgress.nextReviewAt },
            earliestUpcomingRescueAt = upcomingRescue.minOfOrNull { it.srsProgress.nextReviewAt },
            regularDueWords = regularCapped,
            totalRegularDueCount = regularDueAll.size,
            deferredBacklogCount = (regularDueAll.size - regularCapped.size).coerceAtLeast(0)
        )
    }

    fun selectForToday(
        dueWords: List<WordWithDetails>,
        remainingQuota: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyReviewSelection {
        val totalDue = dueWords.size
        if (totalDue == 0 || remainingQuota <= 0) {
            return DailyReviewSelection(
                todayDueWords = emptyList(),
                totalDueCount = totalDue,
                deferredBacklogCount = totalDue
            )
        }

        val prioritized = dueWords.sortedWith(comparatorFor(nowMillis))
        val capped = if (remainingQuota >= prioritized.size) {
            prioritized
        } else {
            prioritized.take(remainingQuota)
        }

        return DailyReviewSelection(
            todayDueWords = capped,
            totalDueCount = totalDue,
            deferredBacklogCount = (totalDue - capped.size).coerceAtLeast(0)
        )
    }
}
