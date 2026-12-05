package com.example.italianlearningapp.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.notification.ReminderTime
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnSunnyYellow

@Composable
internal fun ReminderSettingsSection(
    totalWordsCount: Int,
    dueWordsCount: Int,
    earliestUpcomingReviewAt: Long?,
    reminderSettings: ReminderSettings,
    hasNotificationPermission: Boolean,
    hasExactAlarmPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleLiveCountdown: (Boolean) -> Unit,
    onToggleKengSound: (Boolean) -> Unit,
    onPreviewKengSound: () -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onEditQuietHoursStart: () -> Unit,
    onEditQuietHoursEnd: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onStartTestCountdown10s: () -> Unit,
    onSendTestNotification: () -> Unit
) {
    val colors = AppTheme.colors

    SettingsSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = colors.primaryGreen
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Nhắc nhở ôn tập SRS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Tự động báo đúng Thời điểm vàng theo lịch SRS",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }

        // Live SRS schedule status pill
        val statusPillText = formatLiveScheduleStatus(
            totalWordsCount = totalWordsCount,
            dueWordsCount = dueWordsCount,
            earliestUpcomingReviewAt = earliestUpcomingReviewAt
        )
        val isGoldenNow = dueWordsCount > 0
        val statusAccent = if (isGoldenNow) colors.primaryGreen else colors.skyBlue
        Surface(
            color = statusAccent.copy(alpha = 0.12f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isGoldenNow) {
                        Icons.Rounded.NotificationsActive
                    } else {
                        Icons.Rounded.HourglassTop
                    },
                    contentDescription = null,
                    tint = statusAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = statusPillText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusAccent
                )
            }
        }

        HorizontalDivider(color = colors.cardBorder)

        // Toggle 1: Dynamic SRS Alerts
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Nhắc nhở SRS động",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Thông báo ưu tiên cao ngay khi từ đến hạn ôn",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = reminderSettings.notificationsEnabled,
                onCheckedChange = onToggleNotifications,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.primaryGreen,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.elevatedSurface
                )
            )
        }

        // Toggle 2: Persistent Live Countdown on notification shade
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "Luôn hiện đếm ngược trên thanh thông báo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Im lặng, không rung, dùng đồng hồ hệ thống siêu tiết kiệm pin",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = reminderSettings.liveCountdownEnabled,
                onCheckedChange = onToggleLiveCountdown,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.skyBlue,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.elevatedSurface
                )
            )
        }

        // Toggle 3: Custom "Keng" Chime Sound + Preview Chip
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Âm thanh tiếng keng",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Chuông keng trong trẻo khi đến Thời điểm vàng",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = reminderSettings.kengSoundEnabled,
                    onCheckedChange = onToggleKengSound,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.primaryGreen,
                        uncheckedThumbColor = colors.textMuted,
                        uncheckedTrackColor = colors.elevatedSurface
                    )
                )
            }

            Surface(
                onClick = onPreviewKengSound,
                color = colors.sunnyYellow.copy(alpha = 0.22f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.sunnyYellowDepth.copy(alpha = 0.55f))
            ) {
                Text(
                    text = "🔔 Nghe thử tiếng keng",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        HorizontalDivider(color = colors.cardBorder)

        // Quiet Hours (Do Not Disturb) toggle + compact time pills (OFF by default)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = if (reminderSettings.quietHoursEnabled) {
                                colors.skyBlue
                            } else {
                                colors.textSecondary
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Giờ nghỉ ngơi (Không làm phiền)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = if (reminderSettings.quietHoursEnabled) {
                            "Hoãn tiếng keng từ ${reminderSettings.quietHoursStart.format()} đến ${reminderSettings.quietHoursEnd.format()}"
                        } else {
                            "Đang tắt — Thông báo vẫn kêu tiếng keng cả ban đêm"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = reminderSettings.quietHoursEnabled,
                    onCheckedChange = onToggleQuietHours,
                    enabled = reminderSettings.notificationsEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.skyBlue,
                        uncheckedThumbColor = colors.textMuted,
                        uncheckedTrackColor = colors.elevatedSurface
                    )
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuietHoursTimePill(
                    prefix = "Từ",
                    timeText = reminderSettings.quietHoursStart.format(),
                    enabled = reminderSettings.notificationsEnabled &&
                        reminderSettings.quietHoursEnabled,
                    onClick = onEditQuietHoursStart,
                    modifier = Modifier.weight(1f)
                )
                QuietHoursTimePill(
                    prefix = "Đến",
                    timeText = reminderSettings.quietHoursEnd.format(),
                    enabled = reminderSettings.notificationsEnabled &&
                        reminderSettings.quietHoursEnabled,
                    onClick = onEditQuietHoursEnd,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRequestNotificationPermission,
                border = BorderStroke(
                    1.dp,
                    if (hasNotificationPermission) {
                        colors.primaryGreen.copy(alpha = 0.55f)
                    } else {
                        colors.coralRed.copy(alpha = 0.7f)
                    }
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (hasNotificationPermission) {
                        colors.primaryGreen
                    } else {
                        colors.coralRed
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (hasNotificationPermission) {
                        "Thông báo: Đã cấp"
                    } else {
                        "Cấp quyền thông báo"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onRequestExactAlarmPermission,
                border = BorderStroke(
                    1.dp,
                    if (hasExactAlarmPermission) {
                        colors.primaryGreen.copy(alpha = 0.55f)
                    } else {
                        colors.skyBlue.copy(alpha = 0.7f)
                    }
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (hasExactAlarmPermission) {
                        colors.primaryGreen
                    } else {
                        colors.skyBlue
                    }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Alarm,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (hasExactAlarmPermission) {
                        "Báo đúng giờ: Bật"
                    } else {
                        "Bật báo đúng giờ"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        OutlinedButton(
            onClick = onOpenBatteryOptimization,
            border = BorderStroke(
                1.5.dp,
                if (isIgnoringBatteryOptimizations) {
                    colors.primaryGreen.copy(alpha = 0.55f)
                } else {
                    colors.warmOrange.copy(alpha = 0.65f)
                }
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = if (isIgnoringBatteryOptimizations) {
                    colors.primaryGreen
                } else {
                    colors.warmOrange
                }
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.BatteryChargingFull,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isIgnoringBatteryOptimizations) {
                    "Pin Samsung (One UI): Đã tắt giới hạn"
                } else {
                    "Tắt giới hạn pin Samsung (One UI)"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        ChunkyButton(
            onClick = onStartTestCountdown10s,
            containerColor = colors.skyBlue,
            depthColor = colors.skyBlueDepth,
            contentColor = Color.White,
            minHeight = 46.dp,
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.HourglassTop,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Test đếm ngược 10 giây",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        ChunkyButton(
            onClick = onSendTestNotification,
            containerColor = colors.sunnyYellow,
            depthColor = colors.sunnyYellowDepth,
            contentColor = OnSunnyYellow,
            minHeight = 46.dp,
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Gửi thông báo thử ngay",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun QuietHoursTimePill(
    prefix: String,
    timeText: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (enabled) colors.skyBlue.copy(alpha = 0.45f) else colors.cardBorder
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = if (enabled) colors.skyBlue else colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$prefix $timeText",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (enabled) colors.textPrimary else colors.textMuted
            )
        }
    }
}

internal fun formatLiveScheduleStatus(
    totalWordsCount: Int,
    dueWordsCount: Int,
    earliestUpcomingReviewAt: Long?,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (dueWordsCount > 0) {
        return "Đang có $dueWordsCount từ cần ôn ngay"
    }
    if (totalWordsCount <= 0 || earliestUpcomingReviewAt == null) {
        return "Chưa có từ nào trong sổ SRS"
    }
    val remainingMillis = (earliestUpcomingReviewAt - nowMillis).coerceAtLeast(0L)
    val totalMinutes = remainingMillis / 60_000L
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L

    return if (days >= 1L) {
        val dateTimeText = ReviewNotificationHelper.formatDateTime(earliestUpcomingReviewAt)
        "Đợt ôn kế tiếp: $dateTimeText (còn $days ngày)"
    } else {
        val timeText = ReviewNotificationHelper.formatTimeHHmm(earliestUpcomingReviewAt)
        val durationPart = when {
            hours > 0L && minutes > 0L -> "${hours}g ${minutes}p"
            hours > 0L -> "${hours}g"
            minutes > 0L -> "${minutes}p"
            else -> "<1p"
        }
        "Đợt ôn kế tiếp: $timeText (còn $durationPart)"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimePickerDialog(
    title: String,
    initialTime: ReminderTime,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = colors.cardSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = colors.elevatedSurface,
                        selectorColor = colors.primaryGreen,
                        containerColor = colors.cardSurface,
                        clockDialSelectedContentColor = Color.White,
                        clockDialUnselectedContentColor = colors.textPrimary,
                        timeSelectorSelectedContainerColor = colors.primaryGreen.copy(alpha = 0.18f),
                        timeSelectorUnselectedContainerColor = colors.elevatedSurface,
                        timeSelectorSelectedContentColor = colors.primaryGreen,
                        timeSelectorUnselectedContentColor = colors.textSecondary
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Hủy", color = colors.textMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Lưu giờ", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
