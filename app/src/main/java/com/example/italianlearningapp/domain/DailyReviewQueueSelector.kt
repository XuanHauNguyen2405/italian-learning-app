package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.WordWithDetails

data class DailyReviewSelection(
    val todayDueWords: List<WordWithDetails>,
    val totalDueCount: Int,
    val deferredBacklogCount: Int
)

/**
 * Pure domain selector that caps today's due review batch to the remaining daily quota while
 * prioritizing words most vulnerable to forgetting first.
 */
object DailyReviewQueueSelector {

    /**
     * Prioritizes due words most likely to be forgotten:
     * 1. Lower `intervalDays` (newer & weaker words first)
     * 2. Lower SRS `repetitions`
     * 3. Earlier `nextReviewAt` (oldest overdue words next)
     * 4. Deterministic tie-breaker on `word.id`
     */
    val priorityComparator: Comparator<WordWithDetails> =
        compareBy<WordWithDetails> { it.srsProgress.intervalDays }
            .thenBy { it.srsProgress.repetitions }
            .thenBy { it.srsProgress.nextReviewAt }
            .thenBy { it.word.id }

    fun selectForToday(
        dueWords: List<WordWithDetails>,
        remainingQuota: Int
    ): DailyReviewSelection {
        val totalDue = dueWords.size
        if (totalDue == 0 || remainingQuota <= 0) {
            return DailyReviewSelection(
                todayDueWords = emptyList(),
                totalDueCount = totalDue,
                deferredBacklogCount = totalDue
            )
        }

        val prioritized = dueWords.sortedWith(priorityComparator)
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
