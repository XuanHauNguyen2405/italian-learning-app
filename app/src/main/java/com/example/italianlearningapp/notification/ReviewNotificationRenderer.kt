package com.example.italianlearningapp.notification

import android.content.Context
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.ui.preview.SampleData

enum class AlertNotificationAction {
    NONE,
    CANCEL,
    POST_LOUD,
    UPDATE_SILENT
}

sealed interface CountdownNotificationAction {
    data object Cancel : CountdownNotificationAction
    data object ShowEmptyState : CountdownNotificationAction
    data class ShowUpcomingCountdown(
        val targetMillis: Long,
        val batchCount: Int
    ) : CountdownNotificationAction
    data class ShowSnoozeCountdown(
        val snoozeUntilMillis: Long,
        val dueCount: Int
    ) : CountdownNotificationAction
}

/**
 * Single-responsibility renderer that dispatches Channel A (live/snooze countdown) and
 * Channel B (Golden Time due alert / silent update) notifications via [ReviewNotificationHelper]
 * and constructs pre-packaged [AlarmNotificationPayload] instances for zero-latency alarms.
 */
object ReviewNotificationRenderer {

    fun ensureChannels(context: Context) {
        ReviewNotificationHelper.createNotificationChannels(context)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return ReviewNotificationHelper.hasPostNotificationPermission(context)
    }

    fun isDueAlertActive(context: Context): Boolean {
        return ReviewNotificationHelper.isDueAlertNotificationActive(context)
    }

    suspend fun applyPlan(
        context: Context,
        plan: NotificationSyncPlan,
        totalWordCount: Int,
        nowMillis: Long
    ) {
        applyAlertAction(context, plan.alertAction, nowMillis)
        applyCountdownAction(context, plan.countdownAction, totalWordCount, nowMillis)
    }

    fun showTestCountdown(context: Context, targetMillis: Long) {
        ReviewNotificationHelper.showTestCountdownNotification(
            context = context,
            targetMillis = targetMillis
        )
    }

    fun buildTestPayload(targetMillis: Long): AlarmNotificationPayload {
        val sample = SampleData.rendersiWord
        val (title, body) = ReviewNotificationHelper.buildAlertTitleAndBody(
            details = sample,
            dueCount = 1,
            isDemo = true
        )
        return AlarmNotificationPayload(
            targetMillis = targetMillis,
            dueCount = 1,
            wordTitle = title,
            wordBody = body,
            wordId = -1L,
            isTest = true
        )
    }

    fun buildPayloadForTarget(
        targetMillis: Long,
        dueWords: List<WordWithDetails>,
        upcomingBatchWords: List<WordWithDetails>,
        normalizedEarliestNextReviewAt: Long?,
        dailyCap: Int = Int.MAX_VALUE,
        priorityWordSelector: (List<WordWithDetails>) -> WordWithDetails?
    ): AlarmNotificationPayload {
        val includesUpcomingBatch = normalizedEarliestNextReviewAt != null &&
            targetMillis >= normalizedEarliestNextReviewAt
        val projectedWords = when {
            dueWords.isNotEmpty() && includesUpcomingBatch -> dueWords + upcomingBatchWords
            dueWords.isNotEmpty() -> dueWords
            else -> upcomingBatchWords
        }
        val projectedCount = minOf(projectedWords.size, dailyCap).coerceAtLeast(1)
        val topWord = priorityWordSelector(projectedWords)

        val (title, body) = if (topWord != null) {
            ReviewNotificationHelper.buildAlertTitleAndBody(
                details = topWord,
                dueCount = projectedCount,
                isDemo = false
            )
        } else {
            "🔥 Có $projectedCount từ đến Thời điểm vàng!" to
                "Có $projectedCount từ tiếng Ý đã sẵn sàng ôn tập."
        }

        return AlarmNotificationPayload(
            targetMillis = targetMillis,
            dueCount = projectedCount,
            wordTitle = title,
            wordBody = body,
            wordId = topWord?.word?.id ?: -1L,
            isTest = false
        )
    }

    private suspend fun applyAlertAction(
        context: Context,
        action: AlertNotificationAction,
        nowMillis: Long
    ) {
        when (action) {
            AlertNotificationAction.CANCEL -> {
                ReviewNotificationHelper.cancelReviewNotification(context)
            }
            AlertNotificationAction.POST_LOUD -> {
                ReviewNotificationHelper.showDueWordNotification(
                    context = context,
                    forceDemoIfEmpty = false,
                    silentUpdate = false,
                    nowMillis = nowMillis
                )
            }
            AlertNotificationAction.UPDATE_SILENT -> {
                ReviewNotificationHelper.showDueWordNotification(
                    context = context,
                    forceDemoIfEmpty = false,
                    silentUpdate = true,
                    nowMillis = nowMillis
                )
            }
            AlertNotificationAction.NONE -> Unit
        }
    }

    private fun applyCountdownAction(
        context: Context,
        action: CountdownNotificationAction,
        totalWordCount: Int,
        nowMillis: Long
    ) {
        when (action) {
            CountdownNotificationAction.Cancel -> {
                ReviewNotificationHelper.cancelLiveCountdownNotification(context)
            }
            CountdownNotificationAction.ShowEmptyState -> {
                ReviewNotificationHelper.updateLiveCountdownNotification(
                    context = context,
                    totalWordCount = 0,
                    dueCount = 0,
                    priorityDueWord = null,
                    earliestNextReviewAt = null,
                    upcomingBatchCount = 0,
                    nowMillis = nowMillis
                )
            }
            is CountdownNotificationAction.ShowUpcomingCountdown -> {
                ReviewNotificationHelper.updateLiveCountdownNotification(
                    context = context,
                    totalWordCount = totalWordCount,
                    dueCount = 0,
                    priorityDueWord = null,
                    earliestNextReviewAt = action.targetMillis,
                    upcomingBatchCount = action.batchCount,
                    nowMillis = nowMillis
                )
            }
            is CountdownNotificationAction.ShowSnoozeCountdown -> {
                ReviewNotificationHelper.showSnoozeCountdownNotification(
                    context = context,
                    snoozeUntilMillis = action.snoozeUntilMillis,
                    dueCount = action.dueCount
                )
            }
        }
    }
}
