package com.example.italianlearningapp.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.italianlearningapp.MainActivity
import com.example.italianlearningapp.R
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.ui.home.formatItalianDisplayWord
import com.example.italianlearningapp.ui.preview.SampleData

object ReviewNotificationHelper {

    const val CHANNEL_ID = "italian_srs_review"
    const val REVIEW_NOTIFICATION_ID = 1001

    private const val ACTION_REQUEST_CODE_GOOD = 101
    private const val ACTION_REQUEST_CODE_AGAIN = 102
    private const val CONTENT_REQUEST_CODE = 100

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Ôn tập tiếng Ý (SRS)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Nhắc nhở từ vựng tiếng Ý đến hạn ôn tập hằng ngày"
                enableVibration(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun showDueWordNotification(
        context: Context,
        forceDemoIfEmpty: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannel(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val now = System.currentTimeMillis()
        val wordDao = AppDatabase.getInstance(appContext).wordDao()
        val dueWords = wordDao.getDueWordsOnce(now)

        val targetDetails = dueWords.firstOrNull()
        if (targetDetails == null && !forceDemoIfEmpty) {
            return false
        }

        val effectiveDetails = targetDetails ?: SampleData.rendersiWord
        val isDemo = targetDetails == null
        val displayWord = formatItalianDisplayWord(effectiveDetails.word)
        val title = if (isDemo) {
            "Ôn tiếng Ý (Thử nghiệm) — $displayWord"
        } else {
            "Ôn tiếng Ý (${dueWords.size} từ đến hạn) — $displayWord"
        }

        val examples = runCatching {
            GeminiService.defaultJson()
                .decodeFromString<List<BilingualExample>>(effectiveDetails.word.examplesJson)
        }.getOrDefault(emptyList())

        val bodyText = buildString {
            append(effectiveDetails.word.meaningVi)
            val firstExample = examples.firstOrNull()?.italian
            if (!firstExample.isNullOrBlank()) {
                append("\n\"")
                append(firstExample)
                append("\"")
            } else {
                append("\nChọn \"Đã nhớ\" hoặc \"Ôn lại\" ngay bên dưới.")
            }
        }

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            CONTENT_REQUEST_CODE,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wordIdForAction = if (isDemo) -1L else effectiveDetails.word.id
        val rememberedPendingIntent = createReviewActionPendingIntent(
            context = appContext,
            requestCode = ACTION_REQUEST_CODE_GOOD,
            wordId = wordIdForAction,
            rating = ReviewRating.GOOD
        )
        val againPendingIntent = createReviewActionPendingIntent(
            context = appContext,
            requestCode = ACTION_REQUEST_CODE_AGAIN,
            wordId = wordIdForAction,
            rating = ReviewRating.AGAIN
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(effectiveDetails.word.meaningVi)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(bodyText)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Đã nhớ", rememberedPendingIntent)
            .addAction(0, "Ôn lại", againPendingIntent)
            .build()

        NotificationManagerCompat.from(appContext).notify(REVIEW_NOTIFICATION_ID, notification)
        ReminderPreferences(appContext).markNotifiedNow(now)
        return true
    }

    private fun createReviewActionPendingIntent(
        context: Context,
        requestCode: Int,
        wordId: Long,
        rating: ReviewRating
    ): PendingIntent {
        val intent = Intent(context, ReviewActionReceiver::class.java).apply {
            action = ReviewActionReceiver.ACTION_REVIEW_FROM_NOTIFICATION
            putExtra(ReviewActionReceiver.EXTRA_WORD_ID, wordId)
            putExtra(ReviewActionReceiver.EXTRA_RATING, rating.name)
            putExtra(ReviewActionReceiver.EXTRA_NOTIFICATION_ID, REVIEW_NOTIFICATION_ID)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
