package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.WordWithDetails

data class DailyReviewSelection(
    val todayDueWords: List<WordWithDetails>,
    val totalDueCount: Int,
    val deferredBacklogCount: Int
)

/**
 * Pure domain selector that caps today's due review batch to the remaining daily quota while
 * prioritizing FSRS-6 learning/relearning cards and words with the lowest current retrievability.
 */
object DailyReviewQueueSelector {

    /**
     * Builds a deterministic priority comparator evaluated at [nowMillis]:
     * 1. `LEARNING` / `RELEARNING` cards first (`fsrsState == 1 || fsrsState == 3`)
     * 2. Lowest current FSRS-6 retrievability `currentRetrievability(progress, nowMillis)`
     * 3. Lower FSRS-6 stability `fsrsStability` (falling back to `intervalDays` for legacy rows)
     * 4. Earlier `nextReviewAt` (oldest overdue words first)
     * 5. Deterministic tie-breaker on `word.id`
     */
    fun comparatorFor(nowMillis: Long): Comparator<WordWithDetails> =
        compareBy<WordWithDetails> { item ->
            val state = item.srsProgress.fsrsState
            if (state == FsrsState.LEARNING || state == FsrsState.RELEARNING) 0 else 1
        }
            .thenBy { item ->
                SrsScheduler.currentRetrievability(item.srsProgress, nowMillis)
            }
            .thenBy { item ->
                val stability = item.srsProgress.fsrsStability
                if (stability > 0.0) stability else item.srsProgress.intervalDays.toDouble()
            }
            .thenBy { it.srsProgress.nextReviewAt }
            .thenBy { it.word.id }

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
