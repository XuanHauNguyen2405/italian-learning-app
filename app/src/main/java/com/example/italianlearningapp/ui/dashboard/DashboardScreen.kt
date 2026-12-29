package com.example.italianlearningapp.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.domain.MemoryLevel
import com.example.italianlearningapp.domain.RetentionAnalyticsSummary
import com.example.italianlearningapp.domain.RetentionInsightStatus
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.ItalyGreen
import com.example.italianlearningapp.ui.theme.ItalyRed
import com.example.italianlearningapp.ui.theme.ItalyWhite
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSunnyYellow
import com.example.italianlearningapp.ui.viewmodel.CountdownTickerUiState
import com.example.italianlearningapp.ui.viewmodel.HomeUiState
import com.example.italianlearningapp.ui.viewmodel.RescueCountdownUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    uiState: HomeUiState,
    countdownStateFlow: StateFlow<CountdownTickerUiState>,
    streakDays: Int,
    onStartStudy: () -> Unit,
    onStartNewWordsStudy: () -> Unit = {},
    onStartRescueStudy: () -> Unit = {},
    onStartQuickPractice: () -> Unit = {},
    onStartAudioReview: () -> Unit = {},
    onAddDailyBonusQuota: () -> Unit = {},
    onAddDailyBonusNewWords: () -> Unit = {},
    onSelectMemoryLevel: (MemoryLevel) -> Unit,
    onGoToNotebook: () -> Unit,
    onSeedSampleWords: () -> Unit,
    rescueCountdownStateFlow: StateFlow<RescueCountdownUiState> = MutableStateFlow(RescueCountdownUiState()),
    retentionSummaryFlow: StateFlow<RetentionAnalyticsSummary> = MutableStateFlow(RetentionAnalyticsSummary()),
    modifier: Modifier = Modifier
) {
    DashboardScreenContent(
        totalCount = uiState.totalCount,
        dueCount = uiState.dueReviewCount,
        availableNewCount = uiState.availableNewCount,
        totalAvailableNewCount = uiState.totalAvailableNewCount,
        introducedNewTodayCount = uiState.introducedNewTodayCount,
        effectiveNewWordLimit = uiState.effectiveNewWordLimit,
        isNewWordGoalReached = uiState.isNewWordGoalReached,
        isNewWordLimitPaused = uiState.isNewWordLimitPaused,
        isNewWordLimitUnlimited = uiState.isNewWordLimitUnlimited,
        rescueWordsCount = uiState.rescueWords.size,
        dueRescueCount = uiState.dueRescueCount,
        upcomingRescueCount = uiState.upcomingRescueCount,
        earliestRescueDueAt = uiState.earliestRescueDueAt,
        deferredBacklogCount = uiState.deferredBacklogCount,
        effectiveDailyLimit = uiState.effectiveDailyLimit,
        reviewedTodayCount = uiState.reviewedTodayCount,
        isDailyGoalReached = uiState.isDailyGoalReached,
        nextDailyResetAt = uiState.nextDailyResetAt,
        masteredCount = uiState.masteredCount,
        streakDays = streakDays,
        levelCounts = uiState.levelCounts,
        earliestUpcomingReviewAt = uiState.earliestUpcomingReviewAt,
        nextBatchCount = uiState.nextBatchCount,
        countdownStateFlow = countdownStateFlow,
        rescueCountdownStateFlow = rescueCountdownStateFlow,
        retentionSummaryFlow = retentionSummaryFlow,
        onStartStudy = onStartStudy,
        onStartNewWordsStudy = onStartNewWordsStudy,
        onStartRescueStudy = onStartRescueStudy,
        onStartQuickPractice = onStartQuickPractice,
        onStartAudioReview = onStartAudioReview,
        onAddDailyBonusQuota = onAddDailyBonusQuota,
        onAddDailyBonusNewWords = onAddDailyBonusNewWords,
        onSelectMemoryLevel = onSelectMemoryLevel,
        onGoToNotebook = onGoToNotebook,
        onSeedSampleWords = onSeedSampleWords,
        modifier = modifier
    )
}

@Composable
fun DashboardScreenContent(
    totalCount: Int,
    dueCount: Int,
    masteredCount: Int,
    streakDays: Int,
    levelCounts: Map<MemoryLevel, Int>,
    earliestUpcomingReviewAt: Long?,
    nextBatchCount: Int,
    countdownStateFlow: StateFlow<CountdownTickerUiState>,
    onStartStudy: () -> Unit,
    onSelectMemoryLevel: (MemoryLevel) -> Unit,
    onGoToNotebook: () -> Unit,
    onSeedSampleWords: () -> Unit,
    availableNewCount: Int = 0,
    totalAvailableNewCount: Int = 0,
    introducedNewTodayCount: Int = 0,
    effectiveNewWordLimit: Int = 10,
    isNewWordGoalReached: Boolean = false,
    isNewWordLimitPaused: Boolean = false,
    isNewWordLimitUnlimited: Boolean = false,
    rescueWordsCount: Int = 0,
    dueRescueCount: Int = 0,
    upcomingRescueCount: Int = 0,
    earliestRescueDueAt: Long? = null,
    rescueCountdownStateFlow: StateFlow<RescueCountdownUiState> = MutableStateFlow(RescueCountdownUiState()),
    retentionSummaryFlow: StateFlow<RetentionAnalyticsSummary> = MutableStateFlow(RetentionAnalyticsSummary()),
    onStartNewWordsStudy: () -> Unit = {},
    onStartRescueStudy: () -> Unit = {},
    deferredBacklogCount: Int = 0,
    effectiveDailyLimit: Int = 0,
    reviewedTodayCount: Int = 0,
    isDailyGoalReached: Boolean = false,
    nextDailyResetAt: Long? = null,
    onStartQuickPractice: () -> Unit = {},
    onStartAudioReview: () -> Unit = {},
    onAddDailyBonusQuota: () -> Unit = {},
    onAddDailyBonusNewWords: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Friendly Greeting Header with Italian Mascot Badge & Streak / Mastered / Daily Quota Pills
        DashboardHeader(
            streakDays = streakDays,
            masteredCount = masteredCount,
            totalCount = totalCount,
            reviewedTodayCount = reviewedTodayCount,
            effectiveDailyLimit = effectiveDailyLimit,
            isDailyGoalReached = isDailyGoalReached
        )

        // 5-Level Memory Bar Chart Card
        MemoryLevelsBarChartCard(
            levelCounts = levelCounts,
            totalCount = totalCount,
            onSelectMemoryLevel = onSelectMemoryLevel
        )

        // Dedicated Rescue Cohort lane (always visible when forgotten words exist, even after daily goal)
        if (rescueWordsCount > 0) {
            RescueCohortCard(
                rescueWordsCount = rescueWordsCount,
                dueRescueCount = dueRescueCount,
                upcomingRescueCount = upcomingRescueCount,
                earliestRescueDueAt = earliestRescueDueAt,
                rescueCountdownStateFlow = rescueCountdownStateFlow,
                onStartRescueStudy = onStartRescueStudy
            )
        }

        // Track 1 — Due Reviews ("Ôn tập đến hạn")
        GoldenTimeCalloutCard(
            totalCount = totalCount,
            dueCount = dueCount,
            deferredBacklogCount = deferredBacklogCount,
            effectiveDailyLimit = effectiveDailyLimit,
            reviewedTodayCount = reviewedTodayCount,
            isDailyGoalReached = isDailyGoalReached,
            nextDailyResetAt = nextDailyResetAt,
            earliestUpcomingReviewAt = earliestUpcomingReviewAt,
            nextBatchCount = nextBatchCount,
            countdownStateFlow = countdownStateFlow,
            onStartStudy = onStartStudy,
            onStartQuickPractice = onStartQuickPractice,
            onStartAudioReview = onStartAudioReview,
            onAddDailyBonusQuota = onAddDailyBonusQuota,
            onGoToNotebook = onGoToNotebook,
            onSeedSampleWords = onSeedSampleWords
        )

        // Track 2 — Daily New Words ("Từ mới hôm nay")
        if (totalCount > 0 && (totalAvailableNewCount > 0 || introducedNewTodayCount > 0 || isNewWordLimitPaused)) {
            DailyNewWordsCard(
                availableNewCount = availableNewCount,
                totalAvailableNewCount = totalAvailableNewCount,
                introducedNewTodayCount = introducedNewTodayCount,
                effectiveNewWordLimit = effectiveNewWordLimit,
                isNewWordGoalReached = isNewWordGoalReached,
                isNewWordLimitPaused = isNewWordLimitPaused,
                isNewWordLimitUnlimited = isNewWordLimitUnlimited,
                onStartNewWordsStudy = onStartNewWordsStudy,
                onAddDailyBonusNewWords = onAddDailyBonusNewWords,
                onGoToNotebook = onGoToNotebook
            )
        }

        // Compact, tappable True Retention analytics card (isolated from 1-second countdown tickers)
        RetentionSummaryCard(
            retentionSummaryFlow = retentionSummaryFlow
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun RetentionSummaryCard(
    retentionSummaryFlow: StateFlow<RetentionAnalyticsSummary>
) {
    val colors = AppTheme.colors
    val summary by retentionSummaryFlow.collectAsStateWithLifecycle()
    var showRetentionSheet by rememberSaveable { mutableStateOf(false) }

    val targetPct = (summary.desiredRetention * 100.0).roundToInt()
    val primaryRetention = summary.primaryTrueRetention
    val metricColor = when (summary.insightStatus) {
        RetentionInsightStatus.ON_TARGET -> colors.primaryGreen
        RetentionInsightStatus.ABOVE_TARGET -> colors.skyBlue
        RetentionInsightStatus.BELOW_TARGET -> colors.warmOrange
        RetentionInsightStatus.INSUFFICIENT_DATA -> colors.textSecondary
    }
    val metricText = if (primaryRetention != null) {
        "${(primaryRetention * 100.0).roundToInt()}% / Mục tiêu $targetPct%"
    } else {
        "Cần thêm ${summary.remainingSamplesNeeded} lượt ôn"
    }

    Surface(
        onClick = { showRetentionSheet = true },
        color = colors.cardSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(metricColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoGraph,
                    contentDescription = null,
                    tint = metricColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Hiệu quả ghi nhớ (True Retention)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = metricText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = metricColor
                )
            }

            Surface(
                color = colors.elevatedSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Xem chi tiết",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    if (showRetentionSheet) {
        RetentionStatsSheet(
            summary = summary,
            onDismiss = { showRetentionSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardHeader(
    streakDays: Int,
    masteredCount: Int,
    totalCount: Int,
    reviewedTodayCount: Int,
    effectiveDailyLimit: Int,
    isDailyGoalReached: Boolean
) {
    val colors = AppTheme.colors

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItalianMascotBadge()

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ciao! Học tiếng Ý thôi",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Italian SRS • $totalCount từ trong sổ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }

        // Streak, Mastered, and Daily Quota pill badges
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = colors.cardSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, colors.warmOrange.copy(alpha = 0.45f)),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = colors.warmOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$streakDays ngày",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            Surface(
                color = colors.cardSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, colors.primaryGreen.copy(alpha = 0.45f)),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = colors.sunnyYellow,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$masteredCount nhớ hẳn",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            if (effectiveDailyLimit > 0) {
                val dailyAccent = if (isDailyGoalReached) colors.primaryGreen else colors.skyBlue
                Surface(
                    color = colors.cardSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, dailyAccent.copy(alpha = 0.45f)),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isDailyGoalReached) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Flag
                            },
                            contentDescription = null,
                            tint = dailyAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Hôm nay: $reviewedTodayCount/$effectiveDailyLimit từ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ItalianMascotBadge() {
    val colors = AppTheme.colors

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.size(54.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stripeW = w / 3f

                // Soft rounded Italian tricolore badge
                drawRoundRect(
                    color = ItalyGreen,
                    topLeft = Offset(0f, 0f),
                    size = Size(stripeW + 4f, h),
                    cornerRadius = CornerRadius(12f, 12f)
                )
                drawRect(
                    color = ItalyWhite,
                    topLeft = Offset(stripeW, 0f),
                    size = Size(stripeW, h)
                )
                drawRoundRect(
                    color = ItalyRed,
                    topLeft = Offset(stripeW * 2f - 4f, 0f),
                    size = Size(stripeW + 4f, h),
                    cornerRadius = CornerRadius(12f, 12f)
                )
                // Friendly cute eyes & smile in the center white stripe
                val centerX = w / 2f
                val eyeY = h * 0.43f
                drawCircle(
                    color = Color(0xFF2B2D42),
                    radius = w * 0.055f,
                    center = Offset(centerX - w * 0.1f, eyeY)
                )
                drawCircle(
                    color = Color(0xFF2B2D42),
                    radius = w * 0.055f,
                    center = Offset(centerX + w * 0.1f, eyeY)
                )
                drawCircle(
                    color = Color(0xFFFFCB05),
                    radius = w * 0.075f,
                    center = Offset(centerX, h * 0.65f)
                )
            }
        }
    }
}

@Composable
private fun MemoryLevelsBarChartCard(
    levelCounts: Map<MemoryLevel, Int>,
    totalCount: Int,
    onSelectMemoryLevel: (MemoryLevel) -> Unit
) {
    val colors = AppTheme.colors
    val maxCount = max(1, levelCounts.values.maxOrNull() ?: 0)

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Biểu đồ trí nhớ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Chạm vào cột để lọc từ theo cấp độ",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }

                Surface(
                    color = colors.elevatedSurface,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "$totalCount từ",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 5 Animated Rounded Columns
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                MemoryLevel.entries.forEach { level ->
                    val count = levelCounts[level] ?: 0
                    val targetFraction = if (count == 0) {
                        0.08f
                    } else {
                        (count.toFloat() / maxCount.toFloat()).coerceIn(0.18f, 1f)
                    }
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
                        label = "bar_${level.name}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectMemoryLevel(level) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (count > 0) level.color else colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.elevatedSurface),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            // Colored rounded bar scaled on GPU layer to skip Composition/Layout per frame
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleY = animatedFraction
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    }
                                    .background(
                                        if (count > 0) level.color else level.color.copy(alpha = 0.25f)
                                    )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = level.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RescueCohortCard(
    rescueWordsCount: Int,
    dueRescueCount: Int,
    upcomingRescueCount: Int,
    earliestRescueDueAt: Long?,
    rescueCountdownStateFlow: StateFlow<RescueCountdownUiState>,
    onStartRescueStudy: () -> Unit
) {
    val colors = AppTheme.colors

    if (dueRescueCount > 0) {
        val bannerBg = if (colors.isDark) Color(0xFF2F1F18) else Color(0xFFFFF1E6)
        val bannerBorder = colors.warmOrange.copy(alpha = if (colors.isDark) 0.65f else 0.75f)
        Surface(
            color = bannerBg,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.5.dp, bannerBorder),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "🔥 Ôn lại $dueRescueCount từ vừa quên",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Nhớ lại lần này để ghép chung vào đợt ôn sau 1 ngày",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                ChunkyButton(
                    onClick = onStartRescueStudy,
                    containerColor = colors.warmOrange,
                    depthColor = colors.warmOrangeDepth,
                    contentColor = Color.White,
                    minHeight = 52.dp,
                    cornerRadius = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ôn ngay $dueRescueCount từ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    } else if (upcomingRescueCount > 0) {
        val waitingBg = if (colors.isDark) Color(0xFF282119) else Color(0xFFFFF6EC)
        val waitingBorder = colors.warmOrange.copy(alpha = 0.45f)
        Surface(
            color = waitingBg,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, waitingBorder),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RescueWaitingCountdownText(
                    rescueCountdownStateFlow = rescueCountdownStateFlow,
                    fallbackTargetDueAt = earliestRescueDueAt,
                    fallbackRescueCount = rescueWordsCount,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = onStartRescueStudy,
                    color = colors.warmOrange.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.warmOrange.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "Ôn luôn ngay",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.warmOrange,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

/**
 * Isolated composable scope so 1-second rescue cooldown ticks recompose ONLY this text node.
 */
@Composable
private fun RescueWaitingCountdownText(
    rescueCountdownStateFlow: StateFlow<RescueCountdownUiState>,
    fallbackTargetDueAt: Long?,
    fallbackRescueCount: Int,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val ticker by rescueCountdownStateFlow.collectAsStateWithLifecycle()
    val count = if (ticker.rescueCount > 0) ticker.rescueCount else fallbackRescueCount
    val formatted = ticker.formattedCountdown.ifEmpty {
        val remaining = fallbackTargetDueAt?.let { (it - System.currentTimeMillis()).coerceAtLeast(0L) } ?: 0L
        formatLiveCountdownDuration(remaining)
    }

    Text(
        text = "⏳ $count từ vừa quên sẽ nhắc sau $formatted",
        style = MaterialTheme.typography.labelLarge.copy(
            fontFeatureSettings = "tnum"
        ),
        fontWeight = FontWeight.Bold,
        color = colors.textPrimary,
        modifier = modifier
    )
}

private enum class GoldenTimeCardState {
    DUE_READY,
    DAILY_GOAL_REACHED,
    COMPLETED_COUNTDOWN,
    EMPTY_DECK
}

@Composable
private fun GoldenTimeCalloutCard(
    totalCount: Int,
    dueCount: Int,
    deferredBacklogCount: Int,
    effectiveDailyLimit: Int,
    reviewedTodayCount: Int,
    isDailyGoalReached: Boolean,
    nextDailyResetAt: Long?,
    earliestUpcomingReviewAt: Long?,
    nextBatchCount: Int,
    countdownStateFlow: StateFlow<CountdownTickerUiState>,
    onStartStudy: () -> Unit,
    onStartQuickPractice: () -> Unit,
    onStartAudioReview: () -> Unit,
    onAddDailyBonusQuota: () -> Unit,
    onGoToNotebook: () -> Unit,
    onSeedSampleWords: () -> Unit
) {
    val colors = AppTheme.colors
    val cardState = when {
        isDailyGoalReached && totalCount > 0 -> GoldenTimeCardState.DAILY_GOAL_REACHED
        dueCount > 0 -> GoldenTimeCardState.DUE_READY
        totalCount > 0 && earliestUpcomingReviewAt != null -> GoldenTimeCardState.COMPLETED_COUNTDOWN
        else -> GoldenTimeCardState.EMPTY_DECK
    }

    AnimatedContent(
        targetState = cardState,
        transitionSpec = {
            (fadeIn(animationSpec = tween(320)) + scaleIn(initialScale = 0.96f, animationSpec = tween(320)))
                .togetherWith(fadeOut(animationSpec = tween(220)))
        },
        label = "golden_time_card_transition"
    ) { state ->
        when (state) {
            GoldenTimeCardState.DUE_READY -> {
                // Golden Time Ready!
                Surface(
                    color = colors.goldenBannerBg,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, colors.goldenBannerBorder),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = colors.sunnyYellow,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = OnSunnyYellow,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "THỜI ĐIỂM VÀNG",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = OnSunnyYellow
                                )
                            }
                        }

                        Text(
                            text = "Ôn tập đến hạn",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )

                        Text(
                            text = if (deferredBacklogCount > 0) {
                                "Hôm nay có $dueCount từ cũ đến hạn (+$deferredBacklogCount từ chờ theo giới hạn nâng cao)."
                            } else {
                                "Bạn có $dueCount từ cũ đang chuẩn bị quên. Ôn ngay để giữ đúng nhịp FSRS-6!"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        ChunkyButton(
                            onClick = onStartStudy,
                            containerColor = colors.primaryGreen,
                            depthColor = colors.primaryGreenDepth,
                            contentColor = OnActionGreen,
                            minHeight = 56.dp,
                            cornerRadius = 18.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ôn tập ngay! ($dueCount từ)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        if (deferredBacklogCount > 0) {
                            Text(
                                text = "+$deferredBacklogCount từ chờ ngày mai • Các từ dễ quên nhất được ưu tiên trước",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        AudioReviewEntryButton(
                            enabled = totalCount > 0,
                            onClick = onStartAudioReview
                        )
                    }
                }
            }

            GoldenTimeCardState.DAILY_GOAL_REACHED -> {
                Surface(
                    color = colors.mintBannerBg,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, colors.mintBannerBorder),
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(colors.primaryGreen.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = colors.primaryGreen,
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Text(
                            text = "Bạn đã hoàn thành mục tiêu hôm nay!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        Surface(
                            color = colors.primaryGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "$reviewedTodayCount/$effectiveDailyLimit từ đã ôn hôm nay",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryGreen,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }

                        if (deferredBacklogCount > 0) {
                            Text(
                                text = "Còn $deferredBacklogCount từ để dành cho ngày mai",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Isolated composable scope so 1-second countdown ticks recompose ONLY this pill
                        LiveCountdownPill(
                            countdownStateFlow = countdownStateFlow,
                            fallbackTargetReviewAt = nextDailyResetAt ?: earliestUpcomingReviewAt,
                            fallbackNextBatchCount = deferredBacklogCount.takeIf { it > 0 } ?: nextBatchCount,
                            fallbackIsDailyGoal = true
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        OutlinedButton(
                            onClick = onAddDailyBonusQuota,
                            border = BorderStroke(1.8.dp, colors.primaryGreen.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.cardSurface.copy(alpha = 0.92f),
                                contentColor = colors.primaryGreen
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = "+ Ôn thêm 10 từ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        if (totalCount >= 3) {
                            OutlinedButton(
                                onClick = onStartQuickPractice,
                                border = BorderStroke(1.8.dp, colors.skyBlue.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.cardSurface.copy(alpha = 0.9f),
                                    contentColor = colors.skyBlue
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Text(
                                    text = "🎯 Luyện nhanh 5 câu",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        AudioReviewEntryButton(
                            enabled = totalCount > 0,
                            onClick = onStartAudioReview
                        )

                        ChunkyButton(
                            onClick = onGoToNotebook,
                            containerColor = colors.sunnyYellow,
                            depthColor = colors.sunnyYellowDepth,
                            contentColor = OnSunnyYellow,
                            minHeight = 50.dp,
                            cornerRadius = 16.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Thêm từ mới vào Sổ từ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            GoldenTimeCardState.COMPLETED_COUNTDOWN -> {
                Surface(
                    color = colors.mintBannerBg,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, colors.mintBannerBorder),
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(colors.primaryGreen.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = colors.primaryGreen,
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Text(
                            text = "Không có từ cũ đến hạn",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        // Isolated composable scope so 1-second countdown ticks recompose ONLY this pill
                        LiveCountdownPill(
                            countdownStateFlow = countdownStateFlow,
                            fallbackTargetReviewAt = earliestUpcomingReviewAt,
                            fallbackNextBatchCount = nextBatchCount,
                            fallbackIsDailyGoal = false
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        if (totalCount >= 3) {
                            OutlinedButton(
                                onClick = onStartQuickPractice,
                                border = BorderStroke(1.8.dp, colors.skyBlue.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.cardSurface.copy(alpha = 0.9f),
                                    contentColor = colors.skyBlue
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Text(
                                    text = "🎯 Luyện nhanh 5 câu",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        AudioReviewEntryButton(
                            enabled = totalCount > 0,
                            onClick = onStartAudioReview
                        )

                        ChunkyButton(
                            onClick = onGoToNotebook,
                            containerColor = colors.sunnyYellow,
                            depthColor = colors.sunnyYellowDepth,
                            contentColor = OnSunnyYellow,
                            minHeight = 50.dp,
                            cornerRadius = 16.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Thêm từ mới vào Sổ từ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            GoldenTimeCardState.EMPTY_DECK -> {
                // Empty vocabulary welcome card
                Surface(
                    color = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, colors.cardBorder),
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Bắt đầu hành trình tiếng Ý!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Hãy thêm từ mới để bắt đầu! Bạn có thể tạo từ bằng AI trong Sổ từ hoặc nạp nhanh 3 từ mẫu B1–B2.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        ChunkyButton(
                            onClick = onGoToNotebook,
                            containerColor = colors.sunnyYellow,
                            depthColor = colors.sunnyYellowDepth,
                            contentColor = OnSunnyYellow,
                            minHeight = 52.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mở Sổ từ để thêm từ mới",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onSeedSampleWords,
                            border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Thêm 3 từ mẫu B1–B2",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        AudioReviewEntryButton(
                            enabled = false,
                            onClick = onStartAudioReview
                        )
                        Text(
                            text = "Thêm ít nhất 1 từ vào Sổ từ để bật Nghe – Nhẩm rảnh tay",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyNewWordsCard(
    availableNewCount: Int,
    totalAvailableNewCount: Int,
    introducedNewTodayCount: Int,
    effectiveNewWordLimit: Int,
    isNewWordGoalReached: Boolean,
    isNewWordLimitPaused: Boolean,
    isNewWordLimitUnlimited: Boolean,
    onStartNewWordsStudy: () -> Unit,
    onAddDailyBonusNewWords: () -> Unit,
    onGoToNotebook: () -> Unit
) {
    val colors = AppTheme.colors
    val accent = when {
        isNewWordLimitPaused -> colors.textMuted
        isNewWordGoalReached -> colors.primaryGreen
        else -> colors.skyBlue
    }
    val statusText = when {
        isNewWordLimitPaused -> "Đang tạm dừng từ mới (0/ngày)"
        isNewWordLimitUnlimited -> "Đã học $introducedNewTodayCount từ mới hôm nay"
        else -> "Đã học $introducedNewTodayCount/$effectiveNewWordLimit từ mới"
    }

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Từ mới hôm nay",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            when {
                isNewWordLimitPaused -> {
                    Text(
                        text = "Bạn đang tạm dừng học từ mới để tập trung ôn từ cũ. Đổi lại bất cứ lúc nào trong Cài đặt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                isNewWordGoalReached -> {
                    Text(
                        text = "Đã đủ mục tiêu từ mới",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryGreen
                    )
                    if (totalAvailableNewCount > 0) {
                        OutlinedButton(
                            onClick = onAddDailyBonusNewWords,
                            border = BorderStroke(1.5.dp, colors.primaryGreen.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.cardSurface,
                                contentColor = colors.primaryGreen
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = "+ Học thêm 5 từ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                availableNewCount > 0 -> {
                    ChunkyButton(
                        onClick = onStartNewWordsStudy,
                        containerColor = colors.skyBlue,
                        depthColor = colors.skyBlueDepth,
                        contentColor = Color.White,
                        minHeight = 50.dp,
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Học $availableNewCount từ mới",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                else -> {
                    Text(
                        text = "Không còn từ mới chưa học. Thêm từ mới trong Sổ từ khi bạn sẵn sàng!",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    OutlinedButton(
                        onClick = onGoToNotebook,
                        border = BorderStroke(1.4.dp, colors.skyBlue.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Thêm từ mới vào Sổ từ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioReviewEntryButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val accent = if (enabled) colors.warmOrange else colors.textMuted
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.6.dp, accent.copy(alpha = if (enabled) 0.72f else 0.35f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.cardSurface.copy(alpha = if (enabled) 0.92f else 0.55f),
            contentColor = accent,
            disabledContainerColor = colors.elevatedSurface.copy(alpha = 0.6f),
            disabledContentColor = colors.textMuted
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Text(
            text = "🎧 Nghe – Nhẩm rảnh tay",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun LiveCountdownPill(
    countdownStateFlow: StateFlow<CountdownTickerUiState>,
    fallbackTargetReviewAt: Long?,
    fallbackNextBatchCount: Int,
    fallbackIsDailyGoal: Boolean = false
) {
    val colors = AppTheme.colors
    val ticker by countdownStateFlow.collectAsStateWithLifecycle()
    val targetReviewAt = ticker.targetReviewAt ?: fallbackTargetReviewAt
    val formattedCountdown = ticker.formattedCountdown.ifEmpty {
        val remaining = targetReviewAt?.let { (it - System.currentTimeMillis()).coerceAtLeast(0L) } ?: 0L
        formatLiveCountdownDuration(remaining)
    }
    val batchCount = if (ticker.targetReviewAt != null) ticker.nextBatchCount else fallbackNextBatchCount
    val isDailyGoal = if (ticker.targetReviewAt != null) ticker.isDailyGoalCountdown else fallbackIsDailyGoal
    val formattedTimeHHmm = targetReviewAt?.let { ReviewNotificationHelper.formatTimeHHmm(it) }.orEmpty()

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = colors.skyBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isDailyGoal) {
                        "Mở đợt ôn mới sau: $formattedCountdown"
                    } else {
                        "Đợt ôn sau: $formattedCountdown"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            if (formattedTimeHHmm.isNotEmpty()) {
                val subText = if (batchCount > 0) {
                    "$batchCount từ lúc $formattedTimeHHmm"
                } else {
                    "Bắt đầu lúc $formattedTimeHHmm"
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Formats a remaining duration in milliseconds for the live ticking countdown pill:
 * - `>= 24h`: `"${days} ngày %02d:%02d:%02d"`
 * - `>= 1h`:  `"%02d:%02d:%02d"` (e.g., `"01:12:45"`)
 * - `< 1h`:   `"%02d:%02d"` (e.g., `"04:59"`)
 */
internal fun formatLiveCountdownDuration(remainingMillis: Long): String {
    val safeMillis = remainingMillis.coerceAtLeast(0L)
    val totalSeconds = if (safeMillis == 0L) 0L else (safeMillis + 999L) / 1_000L
    val days = totalSeconds / (24L * 3_600L)
    val hours = (totalSeconds % (24L * 3_600L)) / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return when {
        days > 0L -> String.format(Locale.US, "%d ngày %02d:%02d:%02d", days, hours, minutes, seconds)
        hours > 0L -> String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        else -> String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun DashboardGoldenTimePreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        DashboardScreenContent(
            totalCount = 32,
            dueCount = 7,
            masteredCount = 9,
            streakDays = 5,
            levelCounts = mapOf(
                MemoryLevel.LEVEL_1 to 4,
                MemoryLevel.LEVEL_2 to 6,
                MemoryLevel.LEVEL_3 to 8,
                MemoryLevel.LEVEL_4 to 5,
                MemoryLevel.LEVEL_5 to 9
            ),
            earliestUpcomingReviewAt = null,
            nextBatchCount = 0,
            countdownStateFlow = MutableStateFlow(CountdownTickerUiState()),
            onStartStudy = {},
            onSelectMemoryLevel = {},
            onGoToNotebook = {},
            onSeedSampleWords = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun DashboardCompletedPreview() {
    val remainingMillis = (2L * 60L + 15L) * 60_000L
    val targetAt = 1_000L + remainingMillis
    ItalianLearningAppTheme(darkTheme = false) {
        DashboardScreenContent(
            totalCount = 24,
            dueCount = 0,
            masteredCount = 11,
            streakDays = 12,
            levelCounts = mapOf(
                MemoryLevel.LEVEL_1 to 1,
                MemoryLevel.LEVEL_2 to 3,
                MemoryLevel.LEVEL_3 to 4,
                MemoryLevel.LEVEL_4 to 5,
                MemoryLevel.LEVEL_5 to 11
            ),
            earliestUpcomingReviewAt = targetAt,
            nextBatchCount = 3,
            countdownStateFlow = MutableStateFlow(
                CountdownTickerUiState(
                    targetReviewAt = targetAt,
                    remainingMillis = remainingMillis,
                    formattedCountdown = formatLiveCountdownDuration(remainingMillis),
                    nextBatchCount = 3
                )
            ),
            onStartStudy = {},
            onSelectMemoryLevel = {},
            onGoToNotebook = {},
            onSeedSampleWords = {}
        )
    }
}
