package com.example.italianlearningapp.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.italianlearningapp.MainActivity
import com.example.italianlearningapp.R
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.ui.home.formatItalianDisplayWord
import com.example.italianlearningapp.ui.preview.SampleData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReviewNotificationHelper {

    // Channel B: Dynamic SRS Golden Time Alert (High importance + loud crisp "keng" chime)
    private const val LEGACY_REVIEW_CHANNEL_V1 = "italian_srs_review"
    private const val LEGACY_REVIEW_CHANNEL_V2 = "italian_srs_review_keng_v2"
    const val CHANNEL_ID = "italian_srs_review_keng_v3"
    const val REVIEW_NOTIFICATION_ID = 1001

    // Channel A: Persistent Pinned Live Countdown / Due State (Low importance, silent, ongoing)
    const val LIVE_COUNTDOWN_CHANNEL_ID = "italian_srs_live_countdown"
    const val LIVE_COUNTDOWN_NOTIFICATION_ID = 1002

    const val EXTRA_OPEN_STUDY = "extra_open_study"

    private const val ACTION_REQUEST_CODE_GOOD = 101
    private const val ACTION_REQUEST_CODE_AGAIN = 102
    private const val PINNED_ACTION_REQUEST_CODE_GOOD = 105
    private const val PINNED_ACTION_REQUEST_CODE_AGAIN = 106
    private const val CONTENT_REQUEST_CODE_ALERT = 100
    private const val CONTENT_REQUEST_CODE_LIVE_STUDY = 103
    private const val CONTENT_REQUEST_CODE_LIVE_HOME = 104
    private const val DISMISS_REQUEST_CODE_LIVE = 107

    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    private const val MIN_CHRONOMETER_REMAINING_MS = 1_000L

    fun getKengSoundUri(context: Context): Uri {
        return Uri.parse("android.resource://${context.packageName}/${R.raw.review_keng}")
    }

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            // Clean up old cached channels so the fresh v3 custom-sound channel is always active
            manager.deleteNotificationChannel(LEGACY_REVIEW_CHANNEL_V1)
            manager.deleteNotificationChannel(LEGACY_REVIEW_CHANNEL_V2)

            // Channel A: Persistent Pinned Live Countdown / Due State (silent, no vibration)
            val liveCountdownChannel = NotificationChannel(
                LIVE_COUNTDOWN_CHANNEL_ID,
                "Đếm ngược Thời điểm vàng (SRS)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hiển thị đếm ngược im lặng đến đợt ôn tiếng Ý kế tiếp trên thanh thông báo"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }

            // Channel B: High-priority Dynamic SRS Golden Time Alert with custom "keng" chime
            val soundUri = getKengSoundUri(context)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val reviewAlertChannel = NotificationChannel(
                CHANNEL_ID,
                "Ôn tập tiếng Ý (SRS)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Nhắc nhở đúng Thời điểm vàng với âm thanh tiếng keng khi có từ đến hạn"
                enableVibration(true)
                setSound(soundUri, audioAttributes)
            }

            manager.createNotificationChannel(liveCountdownChannel)
            manager.createNotificationChannel(reviewAlertChannel)
        }
    }

    // Backwards-compatible alias
    fun createNotificationChannel(context: Context) {
        createNotificationChannels(context)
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

    /**
     * Channel A — Persistent pinned notification posted via NotificationManagerCompat
     * (no Foreground Service, no setTimeoutAfter so it NEVER disappears at 00:00).
     *
     * Immune to "Clear all" via FLAG_ONGOING_EVENT | FLAG_NO_CLEAR, and automatically re-posts
     * via CountdownDismissedReceiver if manually swiped away on Android 14+.
     */
    @SuppressLint("MissingPermission")
    fun updateLiveCountdownNotification(
        context: Context,
        totalWordCount: Int,
        dueCount: Int,
        priorityDueWord: WordWithDetails? = null,
        earliestNextReviewAt: Long?,
        upcomingBatchCount: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val dismissPendingIntent = createDismissPendingIntent(appContext)

        val builder = NotificationCompat.Builder(appContext, LIVE_COUNTDOWN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_italiano)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDeleteIntent(dismissPendingIntent)

        val remainingMillis = earliestNextReviewAt?.let { it - nowMillis }

        when {
            // Case 1: Static Due / Golden Time state — stays pinned until all due words are reviewed
            dueCount > 0 || (remainingMillis != null && remainingMillis <= MIN_CHRONOMETER_REMAINING_MS) -> {
                val effectiveDueCount = if (dueCount > 0) dueCount else upcomingBatchCount.coerceAtLeast(1)
                val studyPendingIntent = createOpenAppPendingIntent(
                    context = appContext,
                    requestCode = CONTENT_REQUEST_CODE_LIVE_STUDY,
                    openStudyDirectly = true
                )
                val contentText = if (priorityDueWord != null) {
                    val displayWord = formatItalianDisplayWord(priorityDueWord.word)
                    "Có $effectiveDueCount từ tiếng Ý cần ôn ngay • $displayWord (${priorityDueWord.word.meaningVi})"
                } else {
                    "Có $effectiveDueCount từ tiếng Ý cần ôn ngay"
                }

                builder
                    .setContentTitle("🔥 Đã đến Thời điểm vàng!")
                    .setContentText(contentText)
                    .setShowWhen(false)
                    .setUsesChronometer(false)
                    .setContentIntent(studyPendingIntent)

                if (priorityDueWord != null) {
                    val wordId = priorityDueWord.word.id
                    val rememberedIntent = createReviewActionPendingIntent(
                        context = appContext,
                        requestCode = PINNED_ACTION_REQUEST_CODE_GOOD,
                        wordId = wordId,
                        rating = ReviewRating.GOOD,
                        notificationIdToCancel = REVIEW_NOTIFICATION_ID
                    )
                    val againIntent = createReviewActionPendingIntent(
                        context = appContext,
                        requestCode = PINNED_ACTION_REQUEST_CODE_AGAIN,
                        wordId = wordId,
                        rating = ReviewRating.AGAIN,
                        notificationIdToCancel = REVIEW_NOTIFICATION_ID
                    )
                    builder
                        .addAction(0, "Đã nhớ", rememberedIntent)
                        .addAction(0, "Ôn lại", againIntent)
                }
            }

            // Case 4: No words in DB (or no upcoming schedule)
            totalWordCount <= 0 || earliestNextReviewAt == null || remainingMillis == null -> {
                val homePendingIntent = createOpenAppPendingIntent(
                    context = appContext,
                    requestCode = CONTENT_REQUEST_CODE_LIVE_HOME,
                    openStudyDirectly = false
                )
                builder
                    .setContentTitle("Italiano SRS")
                    .setContentText("📚 Chưa có từ vựng nào — Thêm từ để bắt đầu SRS")
                    .setShowWhen(false)
                    .setUsesChronometer(false)
                    .setContentIntent(homePendingIntent)
            }

            // Case 2: Upcoming review within 24 hours — zero-battery native chronometer countdown
            // (NO setTimeoutAfter so it never disappears; setAlarmClock flips it to Case 1 right at 00:00)
            remainingMillis <= DAY_MILLIS -> {
                val homePendingIntent = createOpenAppPendingIntent(
                    context = appContext,
                    requestCode = CONTENT_REQUEST_CODE_LIVE_HOME,
                    openStudyDirectly = false
                )
                val formattedHourMinute = formatTimeHHmm(earliestNextReviewAt)
                val safeBatchCount = upcomingBatchCount.coerceAtLeast(1)

                builder
                    .setContentTitle("⏳ Đợt ôn tiếng Ý tiếp theo")
                    .setContentText("Lúc $formattedHourMinute • $safeBatchCount từ sắp đến hạn")
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(earliestNextReviewAt)
                    .setContentIntent(homePendingIntent)
            }

            // Case 3: Upcoming review more than 24 hours away
            else -> {
                val homePendingIntent = createOpenAppPendingIntent(
                    context = appContext,
                    requestCode = CONTENT_REQUEST_CODE_LIVE_HOME,
                    openStudyDirectly = false
                )
                val days = (remainingMillis / DAY_MILLIS).coerceAtLeast(1L)
                val formattedDateTime = formatDateTime(earliestNextReviewAt)

                builder
                    .setContentTitle("⏳ Đợt ôn tiếng Ý tiếp theo")
                    .setContentText("⏳ Đợt ôn tiếp theo sau $days ngày ($formattedDateTime)")
                    .setShowWhen(false)
                    .setUsesChronometer(false)
                    .setContentIntent(homePendingIntent)
            }
        }

        val notification = builder.build().apply {
            flags = flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
        }

        NotificationManagerCompat.from(appContext)
            .notify(LIVE_COUNTDOWN_NOTIFICATION_ID, notification)
        return true
    }

    /**
     * Fast-path Channel A update (zero Room DB calls): immediately flips the pinned notification
     * to the static "🔥 Đã đến Thời điểm vàng!" state right at 00:00 with chronometer turned off.
     */
    @SuppressLint("MissingPermission")
    fun showPinnedGoldenTimeNow(
        context: Context,
        dueCount: Int,
        wordId: Long = -1L,
        wordTitle: String? = null,
        wordBody: String? = null
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)
        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val safeDueCount = dueCount.coerceAtLeast(1)
        val dismissPendingIntent = createDismissPendingIntent(appContext)
        val studyPendingIntent = createOpenAppPendingIntent(
            context = appContext,
            requestCode = CONTENT_REQUEST_CODE_LIVE_STUDY,
            openStudyDirectly = true
        )

        val shortWord = wordTitle?.substringAfter("— ", missingDelimiterValue = "")?.trim()
        val shortMeaning = wordBody?.lineSequence()?.firstOrNull()?.trim()
        val contentText = if (!shortWord.isNullOrBlank() && !shortMeaning.isNullOrBlank()) {
            "Có $safeDueCount từ tiếng Ý cần ôn ngay • $shortWord ($shortMeaning)"
        } else {
            "Có $safeDueCount từ tiếng Ý cần ôn ngay"
        }

        val builder = NotificationCompat.Builder(appContext, LIVE_COUNTDOWN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_italiano)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDeleteIntent(dismissPendingIntent)
            .setContentTitle("🔥 Đã đến Thời điểm vàng!")
            .setContentText(contentText)
            .setShowWhen(false)
            .setUsesChronometer(false)
            .setContentIntent(studyPendingIntent)

        val rememberedIntent = createReviewActionPendingIntent(
            context = appContext,
            requestCode = PINNED_ACTION_REQUEST_CODE_GOOD,
            wordId = wordId,
            rating = ReviewRating.GOOD,
            notificationIdToCancel = REVIEW_NOTIFICATION_ID
        )
        val againIntent = createReviewActionPendingIntent(
            context = appContext,
            requestCode = PINNED_ACTION_REQUEST_CODE_AGAIN,
            wordId = wordId,
            rating = ReviewRating.AGAIN,
            notificationIdToCancel = REVIEW_NOTIFICATION_ID
        )
        builder
            .addAction(0, "Đã nhớ", rememberedIntent)
            .addAction(0, "Ôn lại", againIntent)

        val notification = builder.build().apply {
            flags = flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
        }

        NotificationManagerCompat.from(appContext)
            .notify(LIVE_COUNTDOWN_NOTIFICATION_ID, notification)
        return true
    }

    /**
     * Channel A — 10-second synchronized test countdown using exact whole-second targetMillis.
     */
    @SuppressLint("MissingPermission")
    fun showTestCountdownNotification(
        context: Context,
        targetMillis: Long
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)
        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val dismissPendingIntent = createDismissPendingIntent(appContext)
        val homePendingIntent = createOpenAppPendingIntent(
            context = appContext,
            requestCode = CONTENT_REQUEST_CODE_LIVE_HOME,
            openStudyDirectly = false
        )
        val formattedHourMinute = formatTimeHHmm(targetMillis)

        val notification = NotificationCompat.Builder(appContext, LIVE_COUNTDOWN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_italiano)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDeleteIntent(dismissPendingIntent)
            .setContentTitle("⏳ Test đếm ngược 10 giây")
            .setContentText("Lúc $formattedHourMinute • Chuông keng sẽ kêu ngay khi chạm 00:00")
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(targetMillis)
            .setContentIntent(homePendingIntent)
            .build()
            .apply {
                flags = flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
            }

        NotificationManagerCompat.from(appContext)
            .notify(LIVE_COUNTDOWN_NOTIFICATION_ID, notification)
        return true
    }

    fun cancelLiveCountdownNotification(context: Context) {
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(LIVE_COUNTDOWN_NOTIFICATION_ID)
    }

    fun cancelReviewNotification(context: Context) {
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(REVIEW_NOTIFICATION_ID)
    }

    internal fun buildAlertTitleAndBody(
        details: WordWithDetails,
        dueCount: Int,
        isDemo: Boolean
    ): Pair<String, String> {
        val displayWord = formatItalianDisplayWord(details.word)
        val progress = details.srsProgress
        val isStrugglingWord = !isDemo && SrsScheduler.isStruggling(progress)
        val safeDueCount = dueCount.coerceAtLeast(1)

        val title = when {
            isDemo -> "🔥 Thời điểm vàng (Thử nghiệm) — $displayWord"
            isStrugglingWord ->
                "⚠️ Hay quên (Quên ${progress.forgetCount} • Nhớ ${progress.rememberCount}) — $displayWord"
            else -> "🔥 Thời điểm vàng ($safeDueCount từ) — $displayWord"
        }

        val examples = runCatching {
            GeminiService.defaultJson()
                .decodeFromString<List<BilingualExample>>(details.word.examplesJson)
        }.getOrDefault(emptyList())

        val bodyText = buildString {
            append(details.word.meaningVi)
            if (isStrugglingWord && safeDueCount > 1) {
                append(" ($safeDueCount từ đang đến hạn)")
            }
            val firstExample = examples.firstOrNull()?.italian
            if (!firstExample.isNullOrBlank()) {
                append("\n\"")
                append(firstExample)
                append("\"")
            } else {
                append("\nChọn \"Đã nhớ\" hoặc \"Ôn lại\" ngay bên dưới.")
            }
        }
        return title to bodyText
    }

    /**
     * Fast-path Channel B alert (zero Room DB calls): posts immediately on the first lines of
     * ReminderAlarmReceiver.onReceive() using pre-packaged Intent extras.
     */
    @SuppressLint("MissingPermission")
    fun showPrepackagedDueAlert(
        context: Context,
        title: String,
        body: String,
        wordId: Long,
        kengSoundEnabled: Boolean
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val contentPendingIntent = createOpenAppPendingIntent(
            context = appContext,
            requestCode = CONTENT_REQUEST_CODE_ALERT,
            openStudyDirectly = true
        )
        val rememberedPendingIntent = createReviewActionPendingIntent(
            context = appContext,
            requestCode = ACTION_REQUEST_CODE_GOOD,
            wordId = wordId,
            rating = ReviewRating.GOOD,
            notificationIdToCancel = REVIEW_NOTIFICATION_ID
        )
        val againPendingIntent = createReviewActionPendingIntent(
            context = appContext,
            requestCode = ACTION_REQUEST_CODE_AGAIN,
            wordId = wordId,
            rating = ReviewRating.AGAIN,
            notificationIdToCancel = REVIEW_NOTIFICATION_ID
        )

        val summaryLine = body.lineSequence().firstOrNull()?.trim().orEmpty()
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_italiano)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(body)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Đã nhớ", rememberedPendingIntent)
            .addAction(0, "Ôn lại", againPendingIntent)

        if (kengSoundEnabled) {
            // Explicitly avoid DEFAULT_SOUND / DEFAULT_ALL so the custom channel "keng" sound plays
            builder
                .setSilent(false)
                .setDefaults(0)
                .setSound(getKengSoundUri(appContext))
        } else {
            builder.setSilent(true)
        }

        NotificationManagerCompat.from(appContext).notify(REVIEW_NOTIFICATION_ID, builder.build())
        ReminderPreferences(appContext).markNotifiedNow(System.currentTimeMillis())
        return true
    }

    /**
     * Channel B — High-priority actionable Golden Time alert on italian_srs_review_keng_v3
     * with custom "keng" chime and "Đã nhớ" / "Ôn lại" quick actions.
     */
    @SuppressLint("MissingPermission")
    suspend fun showDueWordNotification(
        context: Context,
        forceDemoIfEmpty: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val prefs = ReminderPreferences(appContext)
        val kengSoundEnabled = prefs.getSettings().kengSoundEnabled
        val wordDao = AppDatabase.getInstance(appContext).wordDao()
        val dueWords = wordDao.getDueWordsOnce(nowMillis)

        val targetDetails = SrsNotificationCoordinator.selectPriorityDueWord(dueWords)
        if (targetDetails == null && !forceDemoIfEmpty) {
            return false
        }

        val effectiveDetails = targetDetails ?: SampleData.rendersiWord
        val isDemo = targetDetails == null
        val (title, bodyText) = buildAlertTitleAndBody(
            details = effectiveDetails,
            dueCount = dueWords.size.coerceAtLeast(1),
            isDemo = isDemo
        )
        val wordIdForAction = if (isDemo) -1L else effectiveDetails.word.id

        return showPrepackagedDueAlert(
            context = appContext,
            title = title,
            body = bodyText,
            wordId = wordIdForAction,
            kengSoundEnabled = kengSoundEnabled
        )
    }

    private fun createDismissPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, CountdownDismissedReceiver::class.java).apply {
            action = CountdownDismissedReceiver.ACTION_COUNTDOWN_DISMISSED
        }
        return PendingIntent.getBroadcast(
            context,
            DISMISS_REQUEST_CODE_LIVE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenAppPendingIntent(
        context: Context,
        requestCode: Int,
        openStudyDirectly: Boolean
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_STUDY, openStudyDirectly)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createReviewActionPendingIntent(
        context: Context,
        requestCode: Int,
        wordId: Long,
        rating: ReviewRating,
        notificationIdToCancel: Int
    ): PendingIntent {
        val intent = Intent(context, ReviewActionReceiver::class.java).apply {
            action = ReviewActionReceiver.ACTION_REVIEW_FROM_NOTIFICATION
            putExtra(ReviewActionReceiver.EXTRA_WORD_ID, wordId)
            putExtra(ReviewActionReceiver.EXTRA_RATING, rating.name)
            putExtra(ReviewActionReceiver.EXTRA_NOTIFICATION_ID, notificationIdToCancel)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun formatTimeHHmm(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    internal fun formatDateTime(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }
}
