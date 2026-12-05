package com.example.italianlearningapp.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.practice.GradeResult
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.SoftPurple

@Composable
fun PracticeOnlyBanner(modifier: Modifier = Modifier) {
    Surface(
        color = SoftPurple.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Text(
            text = "🎯 Chế độ luyện tập • Không đổi lịch SRS",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SoftPurple,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        )
    }
}

@Composable
internal fun SwipeStampBadge(
    title: String,
    subtitle: String,
    color: Color,
    rotationDegrees: Float,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AppTheme.colors.cardSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(3.dp, color),
        shadowElevation = 6.dp,
        modifier = modifier
            .alpha(alpha)
            .graphicsLayer { rotationZ = rotationDegrees }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = color
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
internal fun ExerciseResultBanner(
    result: GradeResult,
    fullWordDisplay: String,
    nuanceNote: String,
    completedSentence: String?,
    onReplayAudio: () -> Unit
) {
    val colors = AppTheme.colors
    val (bgColor, borderColor, accentColor, icon, headline, subtitle) = when (result) {
        GradeResult.ExactMatch -> ResultBannerStyle(
            bgColor = colors.mintBannerBg,
            borderColor = colors.primaryGreen.copy(alpha = 0.55f),
            accentColor = colors.primaryGreen,
            icon = Icons.Rounded.CheckCircle,
            headline = "Chính xác!",
            subtitle = fullWordDisplay
        )

        is GradeResult.AccentWarning -> ResultBannerStyle(
            bgColor = colors.nuanceTintBg,
            borderColor = colors.warmOrange.copy(alpha = 0.65f),
            accentColor = colors.warmOrange,
            icon = Icons.Rounded.WarningAmber,
            headline = "Chuẩn rồi! Chú ý dấu trọng âm: ${result.correctForm}",
            subtitle = fullWordDisplay
        )

        is GradeResult.Incorrect -> ResultBannerStyle(
            bgColor = colors.coralRed.copy(alpha = 0.12f),
            borderColor = colors.coralRed.copy(alpha = 0.55f),
            accentColor = colors.coralRed,
            icon = Icons.Rounded.ErrorOutline,
            headline = "Chưa chính xác",
            subtitle = "Đáp án đúng: ${result.correctForm}"
        )
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
                Surface(
                    onClick = onReplayAudio,
                    color = colors.cardSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe lại phát âm",
                            tint = colors.skyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (!completedSentence.isNullOrBlank()) {
                Text(
                    text = completedSentence,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }

            if (result is GradeResult.Incorrect && nuanceNote.isNotBlank()) {
                Text(
                    text = "💡 $nuanceNote",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

private data class ResultBannerStyle(
    val bgColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val icon: ImageVector,
    val headline: String,
    val subtitle: String
)

@Composable
internal fun ExercisePostGradeBottomBar(
    result: GradeResult,
    isPracticeOnly: Boolean,
    ratingPreviews: Map<ReviewRating, Long>,
    onRate: (ReviewRating) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    if (isPracticeOnly) {
        val isPass = result.isPass
        ChunkyButton(
            onClick = { onRate(if (isPass) ReviewRating.GOOD else ReviewRating.AGAIN) },
            containerColor = if (isPass) colors.primaryGreen else colors.skyBlue,
            depthColor = if (isPass) colors.primaryGreenDepth else colors.skyBlueDepth,
            contentColor = if (isPass) OnActionGreen else OnSkyBlue,
            minHeight = 52.dp,
            cornerRadius = 16.dp,
            modifier = modifier
        ) {
            Text(
                text = "Tiếp tục →",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }
        return
    }

    val recommendedRating = if (result.isPass) ReviewRating.GOOD else ReviewRating.AGAIN
    FsrsRatingBottomBar(
        ratingPreviews = ratingPreviews,
        onRate = onRate,
        recommendedRating = recommendedRating,
        modifier = modifier
    )
}
