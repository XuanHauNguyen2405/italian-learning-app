package com.example.italianlearningapp.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.ui.theme.AppTheme

@Composable
internal fun DiagnosticsAndAboutSection(
    isTtsReady: Boolean,
    totalWordsCount: Int,
    dueWordsCount: Int,
    onTestTts: () -> Unit,
    onSeedSampleWords: () -> Unit
) {
    val colors = AppTheme.colors

    // 4. Italian TTS check card
    SettingsSectionCard {
        Text(
            text = "Phát âm tiếng Ý (Text-to-Speech)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Text(
            text = if (isTtsReady) {
                "Giọng đọc Locale.ITALIAN đã sẵn sàng (tốc độ chuẩn 1.0x & chậm 0.75x)."
            } else {
                "Đang khởi tạo hoặc thiết bị chưa tải gói giọng đọc tiếng Ý."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (isTtsReady) colors.primaryGreen else colors.textSecondary
        )
        OutlinedButton(
            onClick = onTestTts,
            border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Nghe thử: \"Piacere di conoscerti!\"", fontWeight = FontWeight.SemiBold)
        }
    }

    // 5. Stats & Offline Seed Data card
    SettingsSectionCard {
        Text(
            text = "Dữ liệu học tập Offline (Room)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatBox(
                title = "Tổng số từ",
                value = totalWordsCount.toString(),
                valueColor = colors.skyBlue,
                modifier = Modifier.weight(1f)
            )
            StatBox(
                title = "Đến hạn ôn",
                value = dueWordsCount.toString(),
                valueColor = colors.primaryGreen,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedButton(
            onClick = onSeedSampleWords,
            border = BorderStroke(1.5.dp, colors.cardBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = colors.textPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryAdd,
                contentDescription = null,
                tint = colors.primaryGreen
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Thêm 3 từ mẫu B1–B2 (rendersi, abitudine, magari)")
        }
    }
}

@Composable
private fun StatBox(
    title: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor
            )
        }
    }
}

internal fun isIgnoringBatteryOptimization(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

internal fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
    runCatching { context.startActivity(intent) }
}

internal fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val launched = runCatching { context.startActivity(intent) }.isSuccess
        if (!launched) {
            openAppDetailsSettings(context)
        }
    } else {
        openAppDetailsSettings(context)
    }
}

@SuppressLint("BatteryLife")
internal fun openSamsungBatteryOptimizationSettings(context: Context) {
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    val launched = runCatching { context.startActivity(requestIntent) }.isSuccess
    if (!launched) {
        openAppDetailsSettings(context)
    }
}

internal fun openAppDetailsSettings(context: Context) {
    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(fallbackIntent) }
}
