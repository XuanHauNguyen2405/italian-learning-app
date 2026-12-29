package com.example.italianlearningapp.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.practice.StudyMode
import kotlin.math.abs
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.notification.StudySessionOrder
import com.example.italianlearningapp.ui.study.StudyModeSegmentedBar
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.OnSunnyYellow

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyAppearanceSection(
    isDarkTheme: Boolean,
    studyMode: StudyMode,
    dailyReviewLimit: Int,
    dailyNewWordLimit: Int = ReminderSettings.DEFAULT_DAILY_NEW_WORD_LIMIT,
    studySessionOrder: StudySessionOrder = ReminderSettings.DEFAULT_STUDY_SESSION_ORDER,
    desiredRetention: Double = SrsScheduler.DEFAULT_DESIRED_RETENTION,
    rescueDelayMinutes: Int = ReminderSettings.DEFAULT_RESCUE_DELAY_MINUTES,
    requireCorrectionOnTypingError: Boolean = true,
    atomicSensePrompts: Boolean = true,
    showEnglishGloss: Boolean = true,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSelectStudyMode: (StudyMode) -> Unit,
    onSelectDailyReviewLimit: (Int) -> Unit,
    onSelectDailyNewWordLimit: (Int) -> Unit = {},
    onSelectStudySessionOrder: (StudySessionOrder) -> Unit = {},
    onSelectDesiredRetention: (Double) -> Unit = {},
    onSelectRescueDelayMinutes: (Int) -> Unit = {},
    onToggleRequireCorrectionOnTypingError: (Boolean) -> Unit = {},
    onToggleAtomicSensePrompts: (Boolean) -> Unit = {},
    onToggleShowEnglishGloss: (Boolean) -> Unit = {}
) {
    val colors = AppTheme.colors
    var showAdvancedReviewCap by rememberSaveable { mutableStateOf(dailyReviewLimit > 0) }

    // 1. Light / Dark Theme Switcher Card
    SettingsSectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = colors.sunnyYellowDepth
            )
            Text(
                text = "Giao diện (Sáng / Tối)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.elevatedSurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ThemeOptionPill(
                label = "Sáng (Ấm áp)",
                icon = Icons.Rounded.LightMode,
                selected = !isDarkTheme,
                activeBg = colors.sunnyYellow,
                activeContent = OnSunnyYellow,
                onClick = { onToggleDarkTheme(false) },
                modifier = Modifier.weight(1f)
            )
            ThemeOptionPill(
                label = "Tối (Dịu mắt)",
                icon = Icons.Rounded.DarkMode,
                selected = isDarkTheme,
                activeBg = colors.skyBlue,
                activeContent = OnSkyBlue,
                onClick = { onToggleDarkTheme(true) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    // 1b. Active Recall Study Mode Selector Card
    SettingsSectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = colors.primaryGreen
            )
            Text(
                text = "Chế độ ôn tập (Active Recall)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        StudyModeSegmentedBar(
            selectedMode = studyMode,
            onSelectMode = onSelectStudyMode,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = studyMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        HorizontalDivider(color = colors.cardBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Gõ lại đáp án đúng khi sai",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Gõ lại chính tả tiếng Ý đúng giúp củng cố trí nhớ tốt hơn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = requireCorrectionOnTypingError,
                onCheckedChange = onToggleRequireCorrectionOnTypingError,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnActionGreen,
                    checkedTrackColor = colors.primaryGreen,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.elevatedSurface
                )
            )
        }

        HorizontalDivider(color = colors.cardBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Tách riêng từng nghĩa (từ đa nghĩa)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Mỗi lượt chỉ hỏi 1 nghĩa trọng tâm giúp giảm tải trí nhớ khi ôn từ nhiều nghĩa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = atomicSensePrompts,
                onCheckedChange = onToggleAtomicSensePrompts,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnActionGreen,
                    checkedTrackColor = colors.primaryGreen,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.elevatedSurface
                )
            )
        }

        HorizontalDivider(color = colors.cardBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Hiện dòng nghĩa tiếng Anh (L3)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Hiển thị chú thích EN ngắn gọn sau khi lật thẻ hoặc trả lời câu hỏi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = showEnglishGloss,
                onCheckedChange = onToggleShowEnglishGloss,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnActionGreen,
                    checkedTrackColor = colors.primaryGreen,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.elevatedSurface
                )
            )
        }
    }

    // 1c. Split Daily Limits: New Words/Day, Session Order, & Optional Advanced Review Cap
    SettingsSectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Flag,
                contentDescription = null,
                tint = colors.skyBlue
            )
            Text(
                text = "Số từ mới mỗi ngày",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReminderSettings.NEW_WORD_LIMIT_PRESETS.forEach { preset ->
                val isSelected = dailyNewWordLimit == preset
                val label = when (preset) {
                    0 -> "0 (Tạm dừng)"
                    ReminderSettings.UNLIMITED_NEW_WORD_LIMIT -> "Không giới hạn"
                    else -> "$preset"
                }
                Surface(
                    onClick = { onSelectDailyNewWordLimit(preset) },
                    color = if (isSelected) colors.primaryGreen else colors.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) colors.primaryGreen else colors.cardBorder
                    )
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isSelected) OnActionGreen else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        val newWordHelperText = when (dailyNewWordLimit) {
            0 -> "Tạm dừng thêm từ mới — vẫn nhắc và ôn đầy đủ các từ cũ đến hạn."
            ReminderSettings.UNLIMITED_NEW_WORD_LIMIT ->
                "Không giới hạn từ mới — nên kiểm soát nhịp thêm từ để tránh tồn đọng."
            else -> null
        }
        if (newWordHelperText != null) {
            Text(
                text = newWordHelperText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        HorizontalDivider(color = colors.cardBorder)

        Text(
            text = "Thứ tự phiên ôn",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudySessionOrder.entries.forEach { order ->
                val isSelected = studySessionOrder == order
                Surface(
                    onClick = { onSelectStudySessionOrder(order) },
                    color = if (isSelected) colors.primaryGreen else colors.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) colors.primaryGreen else colors.cardBorder
                    )
                ) {
                    Text(
                        text = order.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isSelected) OnActionGreen else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { showAdvancedReviewCap = !showAdvancedReviewCap }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Tùy chọn nâng cao",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary
            )
            Icon(
                imageVector = if (showAdvancedReviewCap) {
                    Icons.Rounded.ExpandLess
                } else {
                    Icons.Rounded.ExpandMore
                },
                contentDescription = null,
                tint = colors.textSecondary
            )
        }

        AnimatedVisibility(visible = showAdvancedReviewCap) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Giới hạn ôn từ cũ tối đa/ngày",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderSettings.DAILY_LIMIT_PRESETS.forEach { preset ->
                        val isSelected = dailyReviewLimit == preset
                        val label = if (preset == ReminderSettings.UNLIMITED_DAILY_REVIEW_LIMIT) {
                            "Không giới hạn (Khuyên dùng cho FSRS)"
                        } else {
                            "$preset từ"
                        }
                        Surface(
                            onClick = { onSelectDailyReviewLimit(preset) },
                            color = if (isSelected) colors.primaryGreen else colors.elevatedSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) colors.primaryGreen else colors.cardBorder
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) OnActionGreen else colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Mặc định không giới hạn để FSRS-6 nhắc đúng thời điểm vàng. Chỉ bật giới hạn nếu bạn muốn trần an toàn mỗi ngày.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }

    // 1d. FSRS-6 Desired Retention Selector Card
    SettingsSectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Psychology,
                contentDescription = null,
                tint = colors.primaryGreen
            )
            Text(
                text = "Mục tiêu tỷ lệ nhớ (FSRS-6)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReminderSettings.DESIRED_RETENTION_PRESETS.forEach { preset ->
                val isSelected = abs(desiredRetention - preset.retention) < 0.005
                Surface(
                    onClick = { onSelectDesiredRetention(preset.retention) },
                    color = if (isSelected) colors.primaryGreen else colors.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) colors.primaryGreen else colors.cardBorder
                    )
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isSelected) OnActionGreen else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        Text(
            text = "So với mức 90%: 85% giãn khoảng ~1.9×, 88% ~1.3× (cân bằng), 95% ~0.4× (ôn rất sát).",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        HorizontalDivider(color = colors.cardBorder)

        Text(
            text = "Thời gian chờ ôn bù từ quên (Rescue)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReminderSettings.RESCUE_DELAY_OPTIONS.forEach { minutes ->
                val isSelected = rescueDelayMinutes == minutes
                Surface(
                    onClick = { onSelectRescueDelayMinutes(minutes) },
                    color = if (isSelected) colors.primaryGreen else colors.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) colors.primaryGreen else colors.cardBorder
                    )
                ) {
                    Text(
                        text = "$minutes phút",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isSelected) OnActionGreen else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        Text(
            text = "Gom các từ vừa quên trong phiên thành 1 đợt nhắc duy nhất sau khi kết thúc.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun ThemeOptionPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    activeBg: Color,
    activeContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        onClick = onClick,
        color = if (selected) activeBg else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeContent else colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) activeContent else colors.textSecondary
            )
        }
    }
}
