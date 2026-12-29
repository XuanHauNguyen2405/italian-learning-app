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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.practice.DiffSegmentType
import com.example.italianlearningapp.domain.practice.GradeResult
import com.example.italianlearningapp.domain.practice.TypingDiffResult
import com.example.italianlearningapp.domain.practice.TypingDiffSegment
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
fun NewWordPrimerBanner(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Surface(
        color = colors.sunnyYellow.copy(alpha = 0.18f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.sunnyYellowDepth.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Text(
            text = "⚡ Chốt nhanh từ vừa thêm • Không đổi lịch SRS",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = colors.warmOrange,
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
    alphaProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AppTheme.colors.cardSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(3.dp, color),
        shadowElevation = 6.dp,
        modifier = modifier.graphicsLayer {
            rotationZ = rotationDegrees
            alpha = alphaProvider().coerceIn(0f, 1f)
        }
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
    onReplayAudio: () -> Unit,
    typingDiff: TypingDiffResult? = null,
    correctionCompleted: Boolean = false,
    correctionAccentNote: String? = null,
    englishGlossLine: String? = null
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
            subtitle = if (typingDiff == null) "Đáp án đúng: ${result.correctForm}" else ""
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor
                        )
                        if (correctionCompleted) {
                            Surface(
                                color = colors.primaryGreen.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.primaryGreen.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "Đã sửa xong ✓",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.primaryGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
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

            // Visual character-level diff comparison on wrong typing submissions
            if (result is GradeResult.Incorrect && typingDiff != null) {
                TypingDiffComparisonCard(
                    diff = typingDiff,
                    fullCorrectDisplay = result.correctForm
                )
            }

            if (correctionCompleted && !correctionAccentNote.isNullOrBlank()) {
                Text(
                    text = "⚠️ $correctionAccentNote",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.warmOrange
                )
            }

            if (!completedSentence.isNullOrBlank()) {
                Text(
                    text = completedSentence,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }

            if (!englishGlossLine.isNullOrBlank()) {
                Text(
                    text = "EN: $englishGlossLine",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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

@Composable
private fun TypingDiffComparisonCard(
    diff: TypingDiffResult,
    fullCorrectDisplay: String
) {
    val colors = AppTheme.colors
    val userAnnotated = buildUserDiffAnnotatedString(
        segments = diff.userSegments,
        normalColor = colors.textPrimary,
        errorColor = colors.coralRed,
        accentColor = colors.warmOrange
    )
    val expectedAnnotated = buildExpectedDiffAnnotatedString(
        segments = diff.expectedSegments,
        correctColor = colors.primaryGreen,
        accentColor = colors.warmOrange
    )

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Bạn gõ:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary
                )
                Text(
                    text = userAnnotated,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Đáp án đúng:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryGreen
                )
                Text(
                    text = expectedAnnotated,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!fullCorrectDisplay.equals(diff.normalizedExpected, ignoreCase = true) &&
                fullCorrectDisplay.isNotBlank()
            ) {
                Text(
                    text = "Dạng đầy đủ: $fullCorrectDisplay",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

private fun buildUserDiffAnnotatedString(
    segments: List<TypingDiffSegment>,
    normalColor: Color,
    errorColor: Color,
    accentColor: Color
): AnnotatedString = buildAnnotatedString {
    segments.forEach { segment ->
        when (segment.type) {
            DiffSegmentType.MATCH -> {
                withStyle(SpanStyle(color = normalColor)) {
                    append(segment.text)
                }
            }

            DiffSegmentType.WRONG,
            DiffSegmentType.EXTRA -> {
                withStyle(
                    SpanStyle(
                        color = errorColor,
                        fontWeight = FontWeight.ExtraBold,
                        textDecoration = TextDecoration.LineThrough,
                        background = errorColor.copy(alpha = 0.16f)
                    )
                ) {
                    append(segment.text)
                }
            }

            DiffSegmentType.ACCENT_MISMATCH -> {
                withStyle(
                    SpanStyle(
                        color = accentColor,
                        fontWeight = FontWeight.ExtraBold,
                        textDecoration = TextDecoration.Underline,
                        background = accentColor.copy(alpha = 0.18f)
                    )
                ) {
                    append(segment.text)
                }
            }

            DiffSegmentType.MISSING -> Unit
        }
    }
}

private fun buildExpectedDiffAnnotatedString(
    segments: List<TypingDiffSegment>,
    correctColor: Color,
    accentColor: Color
): AnnotatedString = buildAnnotatedString {
    segments.forEach { segment ->
        when (segment.type) {
            DiffSegmentType.MATCH -> {
                withStyle(
                    SpanStyle(
                        color = correctColor,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(segment.text)
                }
            }

            DiffSegmentType.MISSING,
            DiffSegmentType.WRONG -> {
                withStyle(
                    SpanStyle(
                        color = correctColor,
                        fontWeight = FontWeight.Black,
                        textDecoration = TextDecoration.Underline,
                        background = correctColor.copy(alpha = 0.18f)
                    )
                ) {
                    append(segment.text)
                }
            }

            DiffSegmentType.ACCENT_MISMATCH -> {
                withStyle(
                    SpanStyle(
                        color = accentColor,
                        fontWeight = FontWeight.Black,
                        textDecoration = TextDecoration.Underline,
                        background = accentColor.copy(alpha = 0.20f)
                    )
                ) {
                    append(segment.text)
                }
            }

            DiffSegmentType.EXTRA -> Unit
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
