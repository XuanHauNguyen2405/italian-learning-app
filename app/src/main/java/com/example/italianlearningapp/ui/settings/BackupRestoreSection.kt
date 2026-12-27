package com.example.italianlearningapp.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.backup.BackupPreview
import com.example.italianlearningapp.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BackupRestoreSection(
    lastBackupAtMillis: Long?,
    isBusy: Boolean,
    busyLabel: String,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    val colors = AppTheme.colors

    SettingsSectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Backup,
                contentDescription = null,
                tint = colors.primaryGreen
            )
            Text(
                text = "Sao lưu & Khôi phục",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        Text(
            text = if (lastBackupAtMillis != null && lastBackupAtMillis > 0L) {
                "Lần sao lưu gần nhất: ${formatBackupTimestamp(lastBackupAtMillis)}"
            } else {
                "Chưa có bản sao lưu nào"
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (lastBackupAtMillis != null && lastBackupAtMillis > 0L) {
                colors.primaryGreen
            } else {
                colors.textSecondary
            }
        )

        Surface(
            color = colors.elevatedSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Tệp JSON gồm từ vựng, lịch FSRS-6, lịch sử ôn và tiến độ kỹ năng (không gồm API Key).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        if (isBusy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 2.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.primaryGreen
                )
                Text(
                    text = busyLabel.ifBlank { "Đang xử lý..." },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                )
            }
        }

        Button(
            onClick = onExportClick,
            enabled = !isBusy,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primaryGreen,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Xuất sao lưu (.json)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedButton(
            onClick = onImportClick,
            enabled = !isBusy,
            border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = colors.skyBlue
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Restore,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Khôi phục từ tệp (.json)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun BackupImportPreviewDialog(
    preview: BackupPreview,
    restorePreferencesChecked: Boolean,
    isBusy: Boolean,
    onToggleRestorePreferences: (Boolean) -> Unit,
    onMergeConfirm: () -> Unit,
    onReplaceRequest: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = colors.cardSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Xem trước bản sao lưu",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = buildString {
                        append("Ngày tạo: ")
                        append(
                            if (preview.exportedAtMillis > 0L) {
                                formatBackupTimestamp(preview.exportedAtMillis)
                            } else {
                                "Không rõ"
                            }
                        )
                        if (preview.appVersion.isNotBlank()) {
                            append("\nPhiên bản app: v${preview.appVersion} (schema v${preview.dbSchemaVersion})")
                        } else {
                            append("\nSchema: v${preview.dbSchemaVersion}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                Surface(
                    color = colors.elevatedSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PreviewCountRow("Từ vựng", "${preview.wordsCount} từ vựng")
                        PreviewCountRow(
                            "Chia động từ",
                            "${preview.verbConjugationsCount} bảng chia động từ"
                        )
                        PreviewCountRow("Lịch sử ôn", "${preview.reviewLogsCount} lượt ôn")
                        PreviewCountRow("Kỹ năng", "${preview.wordFacetsCount} kỹ năng")
                    }
                }

                if (preview.hasPreferences) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isBusy) {
                                onToggleRestorePreferences(!restorePreferencesChecked)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = restorePreferencesChecked,
                            onCheckedChange = if (isBusy) null else onToggleRestorePreferences,
                            colors = CheckboxDefaults.colors(checkedColor = colors.primaryGreen)
                        )
                        Text(
                            text = "Khôi phục cả tùy chọn học (không bao gồm API Key)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onMergeConfirm,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryGreen,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Gộp thêm (An toàn)",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onReplaceRequest,
                    enabled = !isBusy,
                    border = BorderStroke(1.5.dp, colors.coralRed),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.coralRed
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ghi đè toàn bộ",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text("Đóng", color = colors.textSecondary)
            }
        }
    )
}

@Composable
internal fun ReplaceAllConfirmDialog(
    wordsCount: Int,
    onConfirmReplace: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = colors.coralRed
            )
        },
        title = {
            Text(
                text = "Xác nhận ghi đè toàn bộ?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = "Toàn bộ từ vựng, lịch FSRS-6, lịch sử ôn và tiến độ kỹ năng hiện tại trên máy sẽ bị thay thế bằng $wordsCount từ từ bản sao lưu. API Key của bạn vẫn được giữ nguyên.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmReplace,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.coralRed,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Xác nhận ghi đè", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy", color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun PreviewCountRow(
    label: String,
    value: String
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
    }
}

internal fun formatBackupTimestamp(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    return formatter.format(Date(timestampMillis))
}
