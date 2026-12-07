package com.example.italianlearningapp.ui.audio

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.SoftPurple
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioDeckSourceStrip(
    selectedSource: AudioDeckSource,
    onSelectSource: (AudioDeckSource) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AudioDeckSource.entries.forEach { source ->
            val isSelected = source == selectedSource
            Surface(
                onClick = { onSelectSource(source) },
                color = if (isSelected) colors.primaryGreen else colors.cardSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    width = 1.2.dp,
                    color = if (isSelected) colors.primaryGreen else colors.cardBorder
                )
            ) {
                Text(
                    text = source.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (isSelected) OnActionGreen else colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioReviewConfigPanel(
    direction: AudioReviewDirection,
    thinkPauseSeconds: Int,
    speechRate: Float,
    includeExample: Boolean,
    onSelectDirection: (AudioReviewDirection) -> Unit,
    onSelectThinkPauseSeconds: (Int) -> Unit,
    onSelectSpeechRate: (Float) -> Unit,
    onToggleIncludeExample: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Direction selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Chiều luyện nghe – nói",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioReviewDirection.entries.forEach { option ->
                        val selected = option == direction
                        Surface(
                            onClick = { onSelectDirection(option) },
                            color = if (selected) colors.skyBlue else colors.elevatedSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (selected) colors.skyBlue else colors.cardBorder
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selected) OnSkyBlue else colors.textPrimary
                                )
                                Text(
                                    text = option.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) OnSkyBlue.copy(alpha = 0.9f) else colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder)

            // Think pause duration
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Thời gian dừng để tự nhớ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderSettings.AUDIO_THINK_PAUSE_OPTIONS.forEach { sec ->
                        val selected = sec == thinkPauseSeconds
                        ConfigOptionChip(
                            label = "${sec}s",
                            selected = selected,
                            activeBg = colors.primaryGreen,
                            activeText = OnActionGreen,
                            onClick = { onSelectThinkPauseSeconds(sec) }
                        )
                    }
                }
            }

            // Speech rate
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tốc độ đọc tiếng Ý",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderSettings.AUDIO_SPEECH_RATE_OPTIONS.forEach { rate ->
                        val selected = abs(rate - speechRate) < 0.03f
                        val label = String.format(Locale.US, "%.2fx", rate)
                            .replace(".00x", ".0x")
                            .replace("0x", "x")
                        ConfigOptionChip(
                            label = label,
                            selected = selected,
                            activeBg = SoftPurple,
                            activeText = Color.White,
                            onClick = { onSelectSpeechRate(rate) }
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder)

            // Include example toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Đọc kèm câu ví dụ tiếng Ý",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Sau khi nghe đáp án sẽ đọc thêm câu ví dụ đúng nghĩa đang ôn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = includeExample,
                    onCheckedChange = onToggleIncludeExample,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnActionGreen,
                        checkedTrackColor = colors.primaryGreen,
                        uncheckedThumbColor = colors.textMuted,
                        uncheckedTrackColor = colors.elevatedSurface
                    )
                )
            }
        }
    }
}

@Composable
private fun ConfigOptionChip(
    label: String,
    selected: Boolean,
    activeBg: Color,
    activeText: Color,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        onClick = onClick,
        color = if (selected) activeBg else colors.elevatedSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) activeBg else colors.cardBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) activeText else colors.textPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
internal fun MissingVietnameseTtsNotice(
    currentDirection: AudioReviewDirection,
    onSwitchToItToVi: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.goldenBannerBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, colors.warmOrange.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = colors.warmOrange,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Text(
                    text = "Máy chưa cài giọng đọc tiếng Việt (vi-VN). App vẫn hiển thị gợi ý tiếng Việt trên màn hình — bạn có thể cài dữ liệu giọng nói trong Cài đặt TTS hoặc chuyển sang chế độ Ý → Việt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng thông báo",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentDirection == AudioReviewDirection.VI_TO_IT) {
                    Surface(
                        onClick = onSwitchToItToVi,
                        color = colors.skyBlue.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.skyBlue.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Đổi sang Ý → Việt",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.skyBlue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    onClick = onOpenTtsSettings,
                    color = colors.cardSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Text(
                        text = "Cài đặt TTS Android",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun AudioReviewTransportBar(
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    hasCards: Boolean,
    isCurrentMarkedRepeat: Boolean,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onReplayCurrent: () -> Unit,
    onMarkRepeatLater: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.cardSurface,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = colors.cardBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Primary oversized hands-free transport row: Previous | Play/Pause | Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onPrevious,
                        enabled = hasCards && hasPrevious,
                        color = if (hasCards && hasPrevious) colors.elevatedSurface else colors.elevatedSurface.copy(alpha = 0.45f),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, colors.cardBorder),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Thẻ trước",
                                tint = if (hasCards && hasPrevious) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onTogglePlayPause,
                        enabled = hasCards,
                        color = if (!hasCards) {
                            colors.textMuted.copy(alpha = 0.35f)
                        } else if (isPlaying) {
                            colors.warmOrange
                        } else {
                            colors.primaryGreen
                        },
                        shape = CircleShape,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(78.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Tạm dừng" else "Bắt đầu nghe",
                                tint = Color.White,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onNext,
                        enabled = hasCards && hasNext,
                        color = if (hasCards && hasNext) colors.elevatedSurface else colors.elevatedSurface.copy(alpha = 0.45f),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, colors.cardBorder),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Thẻ tiếp theo",
                                tint = if (hasCards && hasNext) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                // Secondary quick actions: Replay + Mark Repeat Later
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReplayCurrent,
                        enabled = hasCards,
                        border = BorderStroke(1.4.dp, colors.skyBlue.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.skyBlue.copy(alpha = 0.08f),
                            contentColor = colors.skyBlue
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Nghe lại",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val repeatColor = if (isCurrentMarkedRepeat) colors.primaryGreen else colors.warmOrange
                    OutlinedButton(
                        onClick = onMarkRepeatLater,
                        enabled = hasCards,
                        border = BorderStroke(1.4.dp, repeatColor.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = repeatColor.copy(alpha = 0.10f),
                            contentColor = repeatColor
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCurrentMarkedRepeat) "Đã hẹn cuối phiên" else "Nhắc lại cuối phiên",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

internal fun openAndroidTtsSettings(context: Context) {
    val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
