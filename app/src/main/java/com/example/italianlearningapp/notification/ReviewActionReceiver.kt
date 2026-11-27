package com.example.italianlearningapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReviewActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REVIEW_FROM_NOTIFICATION) return

        val wordId = intent.getLongExtra(EXTRA_WORD_ID, -1L)
        val ratingName = intent.getStringExtra(EXTRA_RATING) ?: return
        val rating = runCatching { ReviewRating.valueOf(ratingName) }.getOrNull() ?: return
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            ReviewNotificationHelper.REVIEW_NOTIFICATION_ID
        )

        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (wordId > 0L) {
                    val wordDao = AppDatabase.getInstance(appContext).wordDao()
                    val currentProgress = wordDao.getSrsProgress(wordId)
                    if (currentProgress != null) {
                        val updated = SrsScheduler.schedule(
                            progress = currentProgress,
                            rating = rating,
                            now = System.currentTimeMillis()
                        )
                        wordDao.updateSrsProgress(updated)
                    }
                }
            } finally {
                NotificationManagerCompat.from(appContext).cancel(notificationId)
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REVIEW_FROM_NOTIFICATION =
            "com.example.italianlearningapp.ACTION_REVIEW_FROM_NOTIFICATION"
        const val EXTRA_WORD_ID = "extra_word_id"
        const val EXTRA_RATING = "extra_rating"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
