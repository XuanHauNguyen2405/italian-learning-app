package com.example.italianlearningapp.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.ui.study.StudyModeSegmentedBar
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.OnSunnyYellow

@Composable
internal fun StudyAppearanceSection(
    isDarkTheme: Boolean,
    studyMode: StudyMode,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSelectStudyMode: (StudyMode) -> Unit
) {
    val colors = AppTheme.colors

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
