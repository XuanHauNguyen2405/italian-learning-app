package com.example.italianlearningapp.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.ExerciseTypeKey
import com.example.italianlearningapp.domain.DailyReviewVolume
import com.example.italianlearningapp.domain.ExerciseAccuracyStat
import com.example.italianlearningapp.domain.RetentionAnalyticsSummary
import com.example.italianlearningapp.domain.RetentionInsightStatus
import com.example.italianlearningapp.domain.RetentionWindowStats
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RetentionStatsSheet(
    summary: RetentionAnalyticsSummary,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        RetentionStatsSheetContent(
            summary = summary,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun RetentionStatsSheetContent(
    summary: RetentionAnalyticsSummary,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val targetPercent = (summary.desiredRetention * 100.0).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.primaryGreen.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = null,
                        tint = colors.primaryGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = "Hiệu quả ghi nhớ",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "FSRS-6 True Retention • Mục tiêu $targetPercent%",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
            }

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Đóng",
                    tint = colors.textMuted
                )
            }
        }

        // 1. True Retention Comparison Cards (7 ngày / 30 ngày / Toàn bộ)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RetentionWindowCard(
                title = "7 ngày",
                stats = summary.last7Days,
                desiredRetention = summary.desiredRetention,
                modifier = Modifier.weight(1f)
            )
            RetentionWindowCard(
                title = "30 ngày",
                stats = summary.last30Days,
                desiredRetention = summary.desiredRetention,
                isPrimary = true,
                modifier = Modifier.weight(1f)
            )
            RetentionWindowCard(
                title = "Toàn bộ",
                stats = summary.allTime,
                desiredRetention = summary.desiredRetention,
                modifier = Modifier.weight(1f)
            )
        }

        // Personalized FSRS target insight banner
        RetentionInsightBanner(
            status = summary.insightStatus,
            message = summary.insightMessage,
            targetPercent = targetPercent
        )

        // 2. Compact 7-day review activity bar strip
        SevenDayActivityCard(
            dailyVolumes = summary.dailyVolumesLast7Days
        )

        // 3. Accuracy breakdown by exercise type
        ExerciseAccuracyCard(
            accuracies = summary.exerciseAccuracies
        )
    }
}

@Composable
private fun RetentionWindowCard(
    title: String,
    stats: RetentionWindowStats,
    desiredRetention: Double,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false
) {
    val colors = AppTheme.colors
    val retention = stats.trueRetention
    val metricColor = when {
        retention == null -> colors.textMuted
        retention >= desiredRetention - 0.03 -> colors.primaryGreen
        retention >= desiredRetention - 0.08 -> colors.warmOrange
        else -> colors.coralRed
    }
    val borderColor = if (isPrimary) {
        colors.primaryGreen.copy(alpha = 0.55f)
    } else {
        colors.cardBorder
    }

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isPrimary) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isPrimary) 3.dp else 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isPrimary) FontWeight.ExtraBold else FontWeight.Bold,
                color = if (isPrimary) colors.primaryGreen else colors.textSecondary
            )

            Text(
                text = retention?.let { "${(it * 100.0).roundToInt()}%" } ?: "—",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.ExtraBold,
                color = metricColor
            )

            Text(
                text = if (stats.reviewStateTotal > 0) {
                    "${stats.reviewStatePassed}/${stats.reviewStateTotal} thẻ nhớ"
                } else {
                    "Chưa có mẫu"
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${stats.totalReviews} lượt ôn",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = colors.textMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RetentionInsightBanner(
    status: RetentionInsightStatus,
    message: String,
    targetPercent: Int
) {
    val colors = AppTheme.colors
    val accent = when (status) {
        RetentionInsightStatus.ON_TARGET -> colors.primaryGreen
        RetentionInsightStatus.ABOVE_TARGET -> colors.skyBlue
        RetentionInsightStatus.BELOW_TARGET -> colors.warmOrange
        RetentionInsightStatus.INSUFFICIENT_DATA -> colors.textSecondary
    }
    val icon = when (status) {
        RetentionInsightStatus.ON_TARGET -> Icons.Rounded.CheckCircle
        RetentionInsightStatus.ABOVE_TARGET -> Icons.AutoMirrored.Rounded.TrendingUp
        RetentionInsightStatus.BELOW_TARGET -> Icons.AutoMirrored.Rounded.TrendingDown
        RetentionInsightStatus.INSUFFICIENT_DATA -> Icons.Rounded.Insights
    }
    val bgColor = when (status) {
        RetentionInsightStatus.ON_TARGET -> colors.mintBannerBg
        RetentionInsightStatus.ABOVE_TARGET -> if (colors.isDark) Color(0xFF162532) else Color(0xFFEAF7FF)
        RetentionInsightStatus.BELOW_TARGET -> if (colors.isDark) Color(0xFF2D2118) else Color(0xFFFFF4E8)
        RetentionInsightStatus.INSUFFICIENT_DATA -> colors.elevatedSurface
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "So với mục tiêu $targetPercent%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun SevenDayActivityCard(
    dailyVolumes: List<DailyReviewVolume>
) {
    val colors = AppTheme.colors
    val totalLast7Days = dailyVolumes.sumOf { it.reviewCount }
    val maxDayCount = max(1, dailyVolumes.maxOfOrNull { it.reviewCount } ?: 0)

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hoạt động ôn tập 7 ngày",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "$totalLast7Days lượt",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.skyBlue
                )
            }

            if (dailyVolumes.isEmpty()) {
                Text(
                    text = "Chưa có lượt ôn tập nào trong 7 ngày qua.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    dailyVolumes.forEach { day ->
                        val barFraction = if (day.reviewCount == 0) {
                            0.08f
                        } else {
                            (day.reviewCount.toFloat() / maxDayCount.toFloat()).coerceIn(0.18f, 1f)
                        }
                        val barColor = when {
                            day.reviewCount == 0 -> colors.cardBorder
                            day.isToday -> colors.primaryGreen
                            else -> colors.skyBlue
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                text = if (day.reviewCount > 0) "${day.reviewCount}" else "",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = if (day.isToday) colors.primaryGreen else colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.elevatedSurface),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(barFraction)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(barColor)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = day.dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (day.isToday) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (day.isToday) colors.primaryGreen else colors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseAccuracyCard(
    accuracies: List<ExerciseAccuracyStat>
) {
    val colors = AppTheme.colors
    val weakestType = accuracies.firstOrNull()?.takeIf { weakest ->
        weakest.accuracy < 0.85 || (accuracies.size > 1 && weakest.accuracy < accuracies.last().accuracy)
    }?.exerciseType

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Độ chính xác theo dạng bài tập",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Sắp xếp từ kỹ năng cần cải thiện nhất đến tốt nhất",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            if (accuracies.isEmpty()) {
                Text(
                    text = "Hoàn thành vài lượt ôn tập thường để xem độ chính xác theo từng kỹ năng (Chia động từ, Giới từ, Điền từ, Gõ từ, Mạo từ, Giống, Trắc nghiệm, Lật thẻ).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    accuracies.forEach { stat ->
                        val isWeakest = stat.exerciseType == weakestType
                        val pct = (stat.accuracy * 100.0).roundToInt()
                        val barColor = when {
                            stat.accuracy >= 0.85 -> colors.primaryGreen
                            stat.accuracy >= 0.70 -> colors.warmOrange
                            else -> colors.coralRed
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stat.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    if (isWeakest) {
                                        Surface(
                                            color = colors.warmOrange.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = "Cần luyện thêm",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.warmOrange,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "$pct% (${stat.passed}/${stat.total})",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = barColor
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.elevatedSurface)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(stat.accuracy.toFloat().coerceIn(0.03f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(barColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412)
@Composable
private fun RetentionStatsSheetPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        Surface(color = AppTheme.colors.background) {
            RetentionStatsSheetContent(
                summary = RetentionAnalyticsSummary(
                    last7Days = RetentionWindowStats(0.88, 22, 25, 34),
                    last30Days = RetentionWindowStats(0.90, 90, 100, 142),
                    allTime = RetentionWindowStats(0.89, 178, 200, 290),
                    desiredRetention = 0.90,
                    primaryTrueRetention = 0.90,
                    remainingSamplesNeeded = 0,
                    insightStatus = RetentionInsightStatus.ON_TARGET,
                    insightMessage = "Đang khớp mục tiêu (~90%)",
                    exerciseAccuracies = listOf(
                        ExerciseAccuracyStat(ExerciseTypeKey.ARTICLE_REFLEX, "Mạo từ", 14, 20, 0.70),
                        ExerciseAccuracyStat(ExerciseTypeKey.CLOZE_TYPING, "Điền từ", 25, 30, 0.833),
                        ExerciseAccuracyStat(ExerciseTypeKey.FLASHCARD, "Lật thẻ", 46, 50, 0.92)
                    ),
                    dailyVolumesLast7Days = listOf(
                        DailyReviewVolume("2026-11-29", "CN", false, 12),
                        DailyReviewVolume("2026-11-30", "T2", false, 18),
                        DailyReviewVolume("2026-12-01", "T3", false, 20),
                        DailyReviewVolume("2026-12-02", "T4", false, 8),
                        DailyReviewVolume("2026-12-03", "T5", false, 24),
                        DailyReviewVolume("2026-12-04", "T6", false, 15),
                        DailyReviewVolume("2026-12-05", "T7", true, 20)
                    )
                ),
                onDismiss = {}
            )
        }
    }
}
