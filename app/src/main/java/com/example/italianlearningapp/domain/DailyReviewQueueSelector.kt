package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.notification.StudySessionOrder

data class DailyReviewSelection(
    val todayDueWords: List<WordWithDetails>,
    val totalDueCount: Int,
    val deferredBacklogCount: Int
)

/**
 * Three-lane daily queue breakdown:
 * 1. [rescueWords]: `LEARNING` / `RELEARNING` words (always shown & exempt from all daily caps).
 * 2. [dueReviewWords]: due `REVIEW` words (`nextReviewAt <= now`), uncapped by default under FSRS-6.
 * 3. [availableNewWords]: unseen `NEW` words (`repetitions == 0 && lastReviewedAt == null`),
 *    strictly capped by `remainingNewWordQuota`.
 */
data class ReviewLanesSelection(
    val rescueWords: List<WordWithDetails>,
    val dueRescueWords: List<WordWithDetails>,
    val upcomingRescueWords: List<WordWithDetails>,
    val earliestRescueDueAt: Long?,
    val earliestUpcomingRescueAt: Long?,
    val dueReviewWords: List<WordWithDetails>,
    val totalDueReviewCount: Int,
    val deferredReviewBacklogCount: Int,
    val availableNewWords: List<WordWithDetails>,
    val totalAvailableNewCount: Int,
    val regularDueWords: List<WordWithDetails>,
    val totalRegularDueCount: Int,
    val deferredBacklogCount: Int
)

/**
 * Pure domain selector implementing split daily limits:
 * - Rescue Cohort (`LEARNING` / `RELEARNING`) is always exempt from caps.
 * - Due Reviews (`REVIEW`) are uncapped by default unless the user sets an optional advanced cap.
 * - Unseen New Words (`NEW`) are capped strictly by the daily new-word limit.
 */
object DailyReviewQueueSelector {

    fun isRescueWord(progress: SrsProgressEntity): Boolean {
        return progress.fsrsState == FsrsState.LEARNING ||
            progress.fsrsState == FsrsState.RELEARNING
    }

    fun isNewWord(progress: SrsProgressEntity): Boolean {
        return progress.fsrsState == FsrsState.NEW &&
            progress.repetitions == 0 &&
            progress.lastReviewedAt == null
    }

    /**
     * Priority comparator for due `REVIEW` cards evaluated at [nowMillis]:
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
     * Priority comparator for unseen `NEW` words: FIFO by `createdAt`, then `word.id`.
     */
    fun newWordComparator(): Comparator<WordWithDetails> =
        compareBy<WordWithDetails> { it.word.createdAt }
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
     * Orders due reviews and available new words according to the user's [StudySessionOrder].
     */
    fun combineSessionQueue(
        dueReviewWords: List<WordWithDetails>,
        availableNewWords: List<WordWithDetails>,
        sessionOrder: StudySessionOrder
    ): List<WordWithDetails> {
        if (dueReviewWords.isEmpty()) return availableNewWords
        if (availableNewWords.isEmpty()) return dueReviewWords
        return when (sessionOrder) {
            StudySessionOrder.REVIEWS_FIRST -> dueReviewWords + availableNewWords
            StudySessionOrder.NEW_FIRST -> availableNewWords + dueReviewWords
            StudySessionOrder.MIXED -> {
                val combined = ArrayList<WordWithDetails>(dueReviewWords.size + availableNewWords.size)
                var r = 0
                var n = 0
                while (r < dueReviewWords.size || n < availableNewWords.size) {
                    if (r < dueReviewWords.size) combined.add(dueReviewWords[r++])
                    if (n < availableNewWords.size) combined.add(availableNewWords[n++])
                }
                combined
            }
        }
    }

    /**
     * Splits [allWords] into three transparent buckets:
     * - **Bucket 1 — Rescue Cohort (`rescueWords`):** All `LEARNING` / `RELEARNING` words (both
     *   already due and waiting on their cooldown). Exempt from all daily caps.
     * - **Bucket 2 — Due Reviews (`dueReviewWords`):** Non-rescue, non-new words with
     *   `nextReviewAt <= nowMillis`, prioritized by lowest FSRS-6 retrievability and capped only
     *   by [remainingQuota] (pass `Int.MAX_VALUE` for uncapped FSRS reviews).
     * - **Bucket 3 — Available New Words (`availableNewWords`):** Unseen `NEW` words
     *   (`repetitions == 0 && lastReviewedAt == null`), capped strictly by [remainingNewWordQuota].
     */
    fun selectReviewLanes(
        allWords: List<WordWithDetails>,
        remainingQuota: Int,
        nowMillis: Long = System.currentTimeMillis(),
        remainingNewWordQuota: Int = Int.MAX_VALUE
    ): ReviewLanesSelection {
        val rescueAll = allWords
            .filter { isRescueWord(it.srsProgress) }
            .sortedWith(rescueComparatorFor(nowMillis))
        val dueRescue = rescueAll.filter { it.srsProgress.nextReviewAt <= nowMillis }
        val upcomingRescue = rescueAll.filter { it.srsProgress.nextReviewAt > nowMillis }

        val dueReviewAll = allWords
            .filter {
                !isRescueWord(it.srsProgress) &&
                    !isNewWord(it.srsProgress) &&
                    it.srsProgress.nextReviewAt <= nowMillis
            }
        val safeReviewQuota = remainingQuota.coerceAtLeast(0)
        val dueReviewCapped = if (dueReviewAll.isEmpty() || safeReviewQuota == 0) {
            emptyList()
        } else {
            val prioritized = dueReviewAll.sortedWith(regularComparatorFor(nowMillis))
            if (safeReviewQuota >= prioritized.size) prioritized else prioritized.take(safeReviewQuota)
        }
        val deferredReviews = (dueReviewAll.size - dueReviewCapped.size).coerceAtLeast(0)

        val newAll = allWords
            .filter { isNewWord(it.srsProgress) }
        val safeNewQuota = remainingNewWordQuota.coerceAtLeast(0)
        val availableNewCapped = if (newAll.isEmpty() || safeNewQuota == 0) {
            emptyList()
        } else {
            val orderedNew = newAll.sortedWith(newWordComparator())
            if (safeNewQuota >= orderedNew.size) orderedNew else orderedNew.take(safeNewQuota)
        }

        val combinedRegular = dueReviewCapped + availableNewCapped
        val totalRegularCount = dueReviewAll.size + newAll.size

        return ReviewLanesSelection(
            rescueWords = rescueAll,
            dueRescueWords = dueRescue,
            upcomingRescueWords = upcomingRescue,
            earliestRescueDueAt = rescueAll.minOfOrNull { it.srsProgress.nextReviewAt },
            earliestUpcomingRescueAt = upcomingRescue.minOfOrNull { it.srsProgress.nextReviewAt },
            dueReviewWords = dueReviewCapped,
            totalDueReviewCount = dueReviewAll.size,
            deferredReviewBacklogCount = deferredReviews,
            availableNewWords = availableNewCapped,
            totalAvailableNewCount = newAll.size,
            regularDueWords = combinedRegular,
            totalRegularDueCount = totalRegularCount,
            deferredBacklogCount = deferredReviews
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
