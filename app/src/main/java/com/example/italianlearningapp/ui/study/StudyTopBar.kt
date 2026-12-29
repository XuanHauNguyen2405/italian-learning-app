package com.example.italianlearningapp.ui.study

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen

@Composable
internal fun StudyTopBar(
    completedCount: Int,
    totalCount: Int,
    remainingCount: Int,
    onNavigateBack: () -> Unit,
    canUndo: Boolean = false,
    onUndo: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val targetProgress = if (totalCount <= 0) {
        1f
    } else {
        (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "study_progress"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier
                .size(48.dp)
                .padding(4.dp)
                .clip(CircleShape)
                .background(colors.cardSurface)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Đóng phiên ôn tập",
                tint = colors.textPrimary
            )
        }

        LinearProgressIndicator(
            progress = { animatedProgress },
            color = colors.primaryGreen,
            trackColor = colors.elevatedSurface,
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(RoundedCornerShape(999.dp))
        )

        if (onUndo != null) {
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.size(48.dp)
            ) {
                Surface(
                    color = if (canUndo) colors.cardSurface else colors.elevatedSurface.copy(alpha = 0.55f),
                    shape = CircleShape,
                    border = BorderStroke(
                        1.5.dp,
                        if (canUndo) colors.skyBlue.copy(alpha = 0.55f) else colors.cardBorder
                    ),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Hoàn tác",
                        tint = if (canUndo) colors.skyBlue else colors.textMuted,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }

        Surface(
            color = colors.cardSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.5.dp, colors.cardBorder)
        ) {
            Text(
                text = if (remainingCount > 0) "Còn $remainingCount" else "$completedCount/$totalCount",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primaryGreen,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun StudyModeSegmentedBar(
    selectedMode: StudyMode,
    onSelectMode: (StudyMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudyMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                Surface(
                    color = if (isSelected) colors.primaryGreen else Color.Transparent,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelectMode(mode) }
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isSelected) OnActionGreen else colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
