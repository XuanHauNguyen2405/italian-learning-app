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
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.domain.DailyReviewQueueSelector
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.ui.home.formatItalianDisplayWord
import com.example.italianlearningapp.ui.preview.SampleData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object ReviewNotificationHelper {

    // Channel B: Dynamic SRS Golden Time Alert (High importance + loud crisp "keng" chime)
    private const val LEGACY_REVIEW_CHANNEL_V1 = "italian_srs_review"
    private const val LEGACY_REVIEW_CHANNEL_V2 = "italian_srs_review_keng_v2"
    const val CHANNEL_ID = "italian_srs_review_keng_v3"
    const val SILENT_REVIEW_UPDATE_CHANNEL_ID = "italian_srs_review_silent_update_v1"
    const val REVIEW_NOTIFICATION_ID = 1001

    // Channel A: Persistent Pinned Live Countdown / Snooze State (Low importance, silent, ongoing)
    const val LIVE_COUNTDOWN_CHANNEL_ID = "italian_srs_live_countdown"
    const val LIVE_COUNTDOWN_NOTIFICATION_ID = 1002

    const val EXTRA_OPEN_STUDY = "extra_open_study"
    const val EXTRA_OPEN_RESCUE_ONLY = "extra_open_rescue_only"

    private const val ACTION_REQUEST_CODE_GOOD = 101
    private const val ACTION_REQUEST_CODE_AGAIN = 102
    private const val ACTION_REQUEST_CODE_SNOOZE = 108
    private const val PINNED_ACTION_REQUEST_CODE_GOOD = 105
    private const val PINNED_ACTION_REQUEST_CODE_AGAIN = 106
    private const val CONTENT_REQUEST_CODE_ALERT = 100
    private const val CONTENT_REQUEST_CODE_LIVE_STUDY = 103
    private const val CONTENT_REQUEST_CODE_LIVE_HOME = 104
    private const val DISMISS_REQUEST_CODE_LIVE = 107

    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    private const val MIN_CHRONOMETER_REMAINING_MS = 1_000L

    @Volatile
    private var lastPostedAlertSignature: Pair<String, String>? = null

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

            // Silent update channel for updating an already-active due alert count without re-chiming
            val silentReviewUpdateChannel = NotificationChannel(
                SILENT_REVIEW_UPDATE_CHANNEL_ID,
                "Cập nhật số từ đến hạn (Im lặng)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Cập nhật số lượng từ cần ôn trên thông báo đang hiển thị mà không phát lại chuông"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            }

            manager.createNotificationChannel(liveCountdownChannel)
            manager.createNotificationChannel(reviewAlertChannel)
            manager.createNotificationChannel(silentReviewUpdateChannel)
        }
    }

    /**
     * Checks whether the due review alert notification (ID [REVIEW_NOTIFICATION_ID]) is currently
     * visible in the system notification shade.
     */
    fun isDueAlertNotificationActive(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java)
            ?: return false
        return runCatching {
            manager.activeNotifications.any { it.id == REVIEW_NOTIFICATION_ID }
        }.getOrDefault(false)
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
        nowMillis: Long = System.currentTimeMillis(),
        isRescueBatch: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        // Strict Case A: never display a countdown notification while unfinished due words exist.
        if (dueCount > 0) {
            cancelLiveCountdownNotification(appContext)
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
            // Imminent transition (<= 1s left): cancel countdown cleanly rather than showing negative time
            remainingMillis != null && remainingMillis <= MIN_CHRONOMETER_REMAINING_MS -> {
                cancelLiveCountdownNotification(appContext)
                return false
            }

            // Empty DB (or no upcoming schedule)
            totalWordCount <= 0 || earliestNextReviewAt == null || remainingMillis == null -> {
                val homePendingIntent = createOpenAppPendingIntent(
                    context = appContext,
                    requestCode = CONTENT_REQUEST_CODE_LIVE_HOME,
                    openStudyDirectly = false
                )
                builder
                    .setContentTitle("Italian SRS")
                    .setContentText("📚 Chưa có từ vựng nào — Thêm từ để bắt đầu SRS")
                    .setShowWhen(false)
                    .setUsesChronometer(false)
                    .setContentIntent(homePendingIntent)
            }

            // Rescue Batch waiting on 15-minute cooldown — targeted rescue countdown copy
            isRescueBatch -> {
                val rescuePendingIntent = createOpenAppPendingIntent(
                    context = appContext,
                    requestCode = CONTENT_REQUEST_CODE_LIVE_STUDY,
                    openStudyDirectly = true,
                    openRescueOnly = true
                )
                val safeBatchCount = upcomingBatchCount.coerceAtLeast(1)
                val remainingMinutes = ((remainingMillis + 59_999L) / 60_000L).coerceAtLeast(1L)

                builder
                    .setContentTitle("⏳ Nhắc lại $safeBatchCount từ vừa quên")
                    .setContentText("Còn ${remainingMinutes}p • Nhắc lại $safeBatchCount từ vừa quên")
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(earliestNextReviewAt)
                    .setContentIntent(rescuePendingIntent)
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

    /**
     * Channel A — Silent snooze countdown shown while `now < snoozeUntil` after the user taps
     * "Nhắc sau 30p" on a due notification.
     */
    @SuppressLint("MissingPermission")
    fun showSnoozeCountdownNotification(
        context: Context,
        snoozeUntilMillis: Long,
        dueCount: Int
    ): Boolean {
        val appContext = context.applicationContext
        createNotificationChannels(appContext)
        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val dismissPendingIntent = createDismissPendingIntent(appContext)
        val studyPendingIntent = createOpenAppPendingIntent(
            context = appContext,
            requestCode = CONTENT_REQUEST_CODE_LIVE_STUDY,
            openStudyDirectly = true
        )
        val formattedHourMinute = formatTimeHHmm(snoozeUntilMillis)
        val safeDueCount = dueCount.coerceAtLeast(1)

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
            .setContentTitle("⏳ Đã tạm hoãn ôn tập")
            .setContentText("Nhắc lại lúc $formattedHourMinute • $safeDueCount từ đang chờ")
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(snoozeUntilMillis)
            .setContentIntent(studyPendingIntent)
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
        lastPostedAlertSignature = null
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(REVIEW_NOTIFICATION_ID)
    }

    internal fun buildAlertTitleAndBody(
        details: WordWithDetails,
        dueCount: Int,
        isDemo: Boolean,
        remainingNewWordsMorningHint: Int = 0
    ): Pair<String, String> {
        val displayWord = formatItalianDisplayWord(details.word)
        val progress = details.srsProgress
        val isStrugglingWord = !isDemo && SrsScheduler.isStruggling(progress)
        val safeDueCount = dueCount.coerceAtLeast(1)

        val title = if (isDemo) {
            "🔥 Có $safeDueCount từ đến Thời điểm vàng! (Thử nghiệm)"
        } else {
            "🔥 Có $safeDueCount từ đến Thời điểm vàng!"
        }

        val examples = runCatching {
            AiDictionaryService.defaultJson()
                .decodeFromString<List<BilingualExample>>(details.word.examplesJson)
        }.getOrDefault(emptyList())

        val bodyText = buildString {
            if (isStrugglingWord) {
                append("⚠️ ")
            }
            append(displayWord)
            append(" — ")
            append(details.word.meaningVi)
            if (isStrugglingWord) {
                append(" (Quên ${progress.forgetCount} • Nhớ ${progress.rememberCount})")
            }
            val firstExample = examples.firstOrNull()?.italian
            if (!firstExample.isNullOrBlank()) {
                append("\n\"")
                append(firstExample)
                append("\"")
            } else {
                append("\nChọn \"Đã nhớ\", \"Ôn lại\" hoặc \"Nhắc sau 30p\".")
            }
            if (!isDemo && remainingNewWordsMorningHint > 0) {
                append("\nCòn $remainingNewWordsMorningHint từ mới hôm nay")
            }
        }
        return title to bodyText
    }

    internal fun buildRescueAlertTitleAndBody(rescueCount: Int): Pair<String, String> {
        val safeCount = rescueCount.coerceAtLeast(1)
        val title = "Ôn lại $safeCount từ vừa quên"
        val body = "Chốt lại ngay để đưa vào nhóm đã nhớ!"
        return title to body
    }

    /**
     * Fast-path Channel B alert (zero Room DB calls): posts immediately on the first lines of
     * ReminderAlarmReceiver.onReceive() using pre-packaged Intent extras, or updates an existing
     * alert silently when [silentUpdate] is `true`.
     */
    @SuppressLint("MissingPermission")
    fun showPrepackagedDueAlert(
        context: Context,
        title: String,
        body: String,
        wordId: Long,
        kengSoundEnabled: Boolean,
        silentUpdate: Boolean = false,
        bypassForegroundSuppression: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
        openRescueOnly: Boolean = false
    ): Boolean {
        if (!bypassForegroundSuppression && StudySessionState.isReviewingInForeground) {
            return false
        }

        val appContext = context.applicationContext
        createNotificationChannels(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val signature = title to body
        if (silentUpdate &&
            lastPostedAlertSignature == signature &&
            isDueAlertNotificationActive(appContext)
        ) {
            return true
        }

        val contentPendingIntent = createOpenAppPendingIntent(
            context = appContext,
            requestCode = CONTENT_REQUEST_CODE_ALERT,
            openStudyDirectly = true,
            openRescueOnly = openRescueOnly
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
        val snoozePendingIntent = createSnoozeActionPendingIntent(
            context = appContext,
            notificationIdToCancel = REVIEW_NOTIFICATION_ID
        )

        val channelId = if (silentUpdate) SILENT_REVIEW_UPDATE_CHANNEL_ID else CHANNEL_ID
        val summaryLine = body.lineSequence().firstOrNull()?.trim().orEmpty()
        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_italiano)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(body)
            )
            .setOnlyAlertOnce(true)
            .setPriority(
                if (silentUpdate) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Đã nhớ", rememberedPendingIntent)
            .addAction(0, "Ôn lại", againPendingIntent)
            .addAction(0, "Nhắc sau 30p", snoozePendingIntent)

        if (silentUpdate) {
            builder
                .setSilent(true)
                .setDefaults(0)
        } else if (kengSoundEnabled) {
            // Explicitly avoid DEFAULT_SOUND / DEFAULT_ALL so the custom channel "keng" sound plays
            builder
                .setSilent(false)
                .setDefaults(0)
                .setSound(getKengSoundUri(appContext))
        } else {
            builder.setSilent(true)
        }

        NotificationManagerCompat.from(appContext).notify(REVIEW_NOTIFICATION_ID, builder.build())
        lastPostedAlertSignature = signature
        if (!silentUpdate) {
            ReminderPreferences(appContext).setLastAlertTimestamp(nowMillis)
        }
        return true
    }

    /**
     * Channel B — High-priority actionable Golden Time alert on italian_srs_review_keng_v3
     * with custom "keng" chime and "Đã nhớ" / "Ôn lại" / "Nhắc sau 30p" quick actions.
     */
    @SuppressLint("MissingPermission")
    suspend fun showDueWordNotification(
        context: Context,
        forceDemoIfEmpty: Boolean = false,
        silentUpdate: Boolean = false,
        bypassForegroundSuppression: Boolean = forceDemoIfEmpty,
        nowMillis: Long = System.currentTimeMillis(),
        isRescueBatch: Boolean = false
    ): Boolean {
        if (!bypassForegroundSuppression && StudySessionState.isReviewingInForeground) {
            return false
        }

        val appContext = context.applicationContext
        createNotificationChannels(appContext)

        if (!hasPostNotificationPermission(appContext)) {
            return false
        }

        val prefs = ReminderPreferences(appContext)
        val settings = prefs.refreshDailyQuota(nowMillis)
        val kengSoundEnabled = settings.kengSoundEnabled
        val remainingQuota = settings.remainingDailyQuota()

        val wordDao = AppDatabase.getInstance(appContext).wordDao()
        val allWords = wordDao.getAllWordsOnce()
        val lanes = DailyReviewQueueSelector.selectReviewLanes(
            allWords = allWords,
            remainingQuota = remainingQuota,
            nowMillis = nowMillis,
            remainingNewWordQuota = settings.remainingNewWordQuota()
        )

        if (isRescueBatch || (!forceDemoIfEmpty && lanes.dueRescueWords.isNotEmpty() && !settings.isDailyLimitUnlimited && remainingQuota <= 0)) {
            val dueRescue = lanes.dueRescueWords
            if (dueRescue.isEmpty() && !forceDemoIfEmpty) {
                return false
            }
            val topRescue = SrsNotificationCoordinator.selectPriorityDueWord(dueRescue)
            val (title, bodyText) = buildRescueAlertTitleAndBody(dueRescue.size.coerceAtLeast(1))
            return showPrepackagedDueAlert(
                context = appContext,
                title = title,
                body = bodyText,
                wordId = topRescue?.word?.id ?: -1L,
                kengSoundEnabled = kengSoundEnabled,
                silentUpdate = silentUpdate,
                bypassForegroundSuppression = bypassForegroundSuppression,
                nowMillis = nowMillis,
                openRescueOnly = true
            )
        }

        if (!forceDemoIfEmpty && !settings.isDailyLimitUnlimited && remainingQuota <= 0) {
            cancelReviewNotification(appContext)
            return false
        }

        val dueWords = if (forceDemoIfEmpty && remainingQuota <= 0) {
            wordDao.getDueWordsOnce(nowMillis)
        } else {
            lanes.dueReviewWords
        }

        val targetDetails = SrsNotificationCoordinator.selectPriorityDueWord(dueWords)
        if (targetDetails == null && !forceDemoIfEmpty) {
            return false
        }

        val effectiveDetails = targetDetails ?: SampleData.rendersiWord
        val isDemo = targetDetails == null
        val hourOfDay = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        val morningNewHint = if (
            !isDemo &&
            hourOfDay in 7..11 &&
            !settings.isNewWordLimitPaused &&
            settings.introducedNewWordCountToday() == 0 &&
            lanes.availableNewWords.isNotEmpty()
        ) {
            lanes.availableNewWords.size
        } else {
            0
        }
        val (title, bodyText) = buildAlertTitleAndBody(
            details = effectiveDetails,
            dueCount = dueWords.size.coerceAtLeast(1),
            isDemo = isDemo,
            remainingNewWordsMorningHint = morningNewHint
        )
        val wordIdForAction = if (isDemo) -1L else effectiveDetails.word.id

        return showPrepackagedDueAlert(
            context = appContext,
            title = title,
            body = bodyText,
            wordId = wordIdForAction,
            kengSoundEnabled = kengSoundEnabled,
            silentUpdate = silentUpdate,
            bypassForegroundSuppression = bypassForegroundSuppression,
            nowMillis = nowMillis,
            openRescueOnly = false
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
        openStudyDirectly: Boolean,
        openRescueOnly: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_STUDY, openStudyDirectly)
            putExtra(EXTRA_OPEN_RESCUE_ONLY, openRescueOnly)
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

    private fun createSnoozeActionPendingIntent(
        context: Context,
        notificationIdToCancel: Int
    ): PendingIntent {
        val intent = Intent(context, ReviewActionReceiver::class.java).apply {
            action = ReviewActionReceiver.ACTION_SNOOZE_REVIEW
            putExtra(ReviewActionReceiver.EXTRA_NOTIFICATION_ID, notificationIdToCancel)
            putExtra(
                ReviewActionReceiver.EXTRA_SNOOZE_DURATION_MILLIS,
                SrsNotificationCoordinator.SNOOZE_DURATION_MILLIS
            )
        }
        return PendingIntent.getBroadcast(
            context,
            ACTION_REQUEST_CODE_SNOOZE,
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
