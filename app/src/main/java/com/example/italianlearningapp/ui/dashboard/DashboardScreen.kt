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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.domain.MemoryLevel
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.max

@Composable
fun DashboardScreen(
    uiState: HomeUiState,
    countdownStateFlow: StateFlow<CountdownTickerUiState>,
    streakDays: Int,
    onStartStudy: () -> Unit,
    onStartQuickPractice: () -> Unit = {},
    onAddDailyBonusQuota: () -> Unit = {},
    onSelectMemoryLevel: (MemoryLevel) -> Unit,
    onGoToNotebook: () -> Unit,
    onSeedSampleWords: () -> Unit,
    modifier: Modifier = Modifier
) {
    DashboardScreenContent(
        totalCount = uiState.totalCount,
        dueCount = uiState.dueCount,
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
        onStartStudy = onStartStudy,
        onStartQuickPractice = onStartQuickPractice,
        onAddDailyBonusQuota = onAddDailyBonusQuota,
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
    deferredBacklogCount: Int = 0,
    effectiveDailyLimit: Int = 20,
    reviewedTodayCount: Int = 0,
    isDailyGoalReached: Boolean = false,
    nextDailyResetAt: Long? = null,
    onStartQuickPractice: () -> Unit = {},
    onAddDailyBonusQuota: () -> Unit = {},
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

        // Golden Time ("Thời điểm vàng") Callout Card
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
            onAddDailyBonusQuota = onAddDailyBonusQuota,
            onGoToNotebook = onGoToNotebook,
            onSeedSampleWords = onSeedSampleWords
        )

        Spacer(modifier = Modifier.height(12.dp))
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
                    text = "Italiano SRS • $totalCount từ trong sổ",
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
                        text = "$masteredCount thành thạo",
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
                            // Colored rounded bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(animatedFraction)
                                    .clip(RoundedCornerShape(14.dp))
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
                            text = "Đã đến Thời điểm vàng!",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )

                        Text(
                            text = if (deferredBacklogCount > 0) {
                                "Hôm nay có $dueCount từ ưu tiên cần ôn (+$deferredBacklogCount từ chờ ngày mai). Ôn đều mỗi ngày giúp nhớ sâu mà không bị quá tải!"
                            } else {
                                "Bạn có $dueCount từ đang chuẩn bị quên. Ôn ngay bây giờ giúp ghi nhớ dài lâu gấp nhiều lần!"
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
                            text = "Bạn đã hoàn thành đợt ôn!",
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
                    }
                }
            }
        }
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
