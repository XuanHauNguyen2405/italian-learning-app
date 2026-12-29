package com.example.italianlearningapp.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.backfill.BackfillProgressState
import com.example.italianlearningapp.data.remote.AiConfigSettings
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue

data class AiConnectionTestUiState(
    val isTesting: Boolean = false,
    val isSuccess: Boolean? = null,
    val message: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiConfigSection(
    aiSettings: AiConfigSettings,
    hasBuildConfigApiKey: Boolean,
    apiKeyInput: String,
    modelIdInput: String,
    baseUrlInput: String,
    connectionTestState: AiConnectionTestUiState,
    onApiKeyInputChange: (String) -> Unit,
    onPasteApiKey: () -> Unit,
    onSaveAiConfig: () -> Unit,
    onClearApiKey: () -> Unit,
    onOpenGroqKeysUrl: () -> Unit,
    onModelIdInputChange: (String) -> Unit,
    onSelectQuickModel: (String) -> Unit,
    onBaseUrlInputChange: (String) -> Unit,
    onResetBaseUrl: () -> Unit,
    onTestConnection: () -> Unit,
    onToggleAutoAddLemma: (Boolean) -> Unit,
    englishGlossMissingCount: Int = 0,
    englishBackfillState: BackfillProgressState = BackfillProgressState(),
    onStartEnglishBackfill: () -> Unit = {},
    onCancelEnglishBackfill: () -> Unit = {},
    onRetryFailedEnglishBackfill: () -> Unit = {}
) {
    val colors = AppTheme.colors
    var isApiKeyVisible by remember { mutableStateOf(false) }
    var isAdvancedUrlExpanded by remember { mutableStateOf(false) }
    val hasEffectiveApiKey = aiSettings.userApiKey.isNotBlank() || hasBuildConfigApiKey
    val hasUnsavedChanges = apiKeyInput.trim() != aiSettings.userApiKey ||
        modelIdInput.trim().ifBlank { AiDictionaryService.MODEL_ID } != aiSettings.modelId ||
        baseUrlInput.trim().ifBlank { AiDictionaryService.BASE_URL } != aiSettings.baseUrl

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.skyBlue,
        unfocusedBorderColor = colors.cardBorder,
        focusedContainerColor = colors.elevatedSurface,
        unfocusedContainerColor = colors.elevatedSurface,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    SettingsSectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = colors.skyBlue
            )
            Text(
                text = "Cấu hình AI (Groq / OpenAI-Compatible)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        val keyStatusText = when {
            aiSettings.userApiKey.isNotBlank() ->
                "Trạng thái: Đã lưu API Key cá nhân trên thiết bị."
            hasBuildConfigApiKey ->
                "Trạng thái: Đang dùng AI_API_KEY mặc định từ local.properties."
            else ->
                "Trạng thái: Chưa có API Key. Lấy key Groq miễn phí (không cần thẻ) và dán vào bên dưới."
        }
        Text(
            text = keyStatusText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasEffectiveApiKey) colors.primaryGreen else colors.coralRed
        )

        OutlinedButton(
            onClick = onOpenGroqKeysUrl,
            border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Lấy API Key Groq miễn phí",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // API Key input + Paste button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = onApiKeyInputChange,
                label = { Text("API Key", color = colors.textSecondary) },
                placeholder = { Text("gsk_...", color = colors.textMuted) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = colors.skyBlue
                    )
                },
                trailingIcon = {
                    IconButton(onClick = { isApiKeyVisible = !isApiKeyVisible }) {
                        Icon(
                            imageVector = if (isApiKeyVisible) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (isApiKeyVisible) {
                                "Ẩn API Key"
                            } else {
                                "Hiện API Key"
                            },
                            tint = colors.textMuted
                        )
                    }
                },
                visualTransformation = if (isApiKeyVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSaveAiConfig() }),
                shape = RoundedCornerShape(16.dp),
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )

            OutlinedButton(
                onClick = onPasteApiKey,
                border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Dán",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Dán", fontWeight = FontWeight.Bold)
            }
        }

        HorizontalDivider(color = colors.cardBorder)

        // Model ID selector + quick chips
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = modelIdInput,
                onValueChange = onModelIdInputChange,
                label = { Text("Model ID", color = colors.textSecondary) },
                placeholder = { Text(AiDictionaryService.MODEL_ID, color = colors.textMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSaveAiConfig() }),
                shape = RoundedCornerShape(16.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiDictionaryService.QUICK_MODELS.forEach { presetModel ->
                    val selected = modelIdInput.trim() == presetModel
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectQuickModel(presetModel) },
                        label = {
                            Text(
                                text = presetModel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.elevatedSurface,
                            labelColor = colors.textSecondary,
                            selectedContainerColor = colors.skyBlue.copy(alpha = 0.16f),
                            selectedLabelColor = colors.skyBlue
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.cardBorder,
                            selectedBorderColor = colors.skyBlue.copy(alpha = 0.6f)
                        )
                    )
                }
            }
        }

        // Collapsible Advanced Base URL
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { isAdvancedUrlExpanded = !isAdvancedUrlExpanded }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Nâng cao: Base URL (Groq / OpenRouter / DeepSeek)",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Icon(
                    imageVector = if (isAdvancedUrlExpanded) {
                        Icons.Rounded.ExpandLess
                    } else {
                        Icons.Rounded.ExpandMore
                    },
                    contentDescription = null,
                    tint = colors.textMuted
                )
            }

            AnimatedVisibility(visible = isAdvancedUrlExpanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = onBaseUrlInputChange,
                        label = { Text("Base URL", color = colors.textSecondary) },
                        placeholder = {
                            Text(AiDictionaryService.BASE_URL, color = colors.textMuted)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onSaveAiConfig() }),
                        shape = RoundedCornerShape(16.dp),
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onResetBaseUrl) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = colors.skyBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Khôi phục mặc định",
                                color = colors.skyBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Save & Clear buttons row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChunkyButton(
                onClick = onSaveAiConfig,
                enabled = hasUnsavedChanges,
                containerColor = colors.primaryGreen,
                depthColor = colors.primaryGreenDepth,
                contentColor = OnActionGreen,
                minHeight = 46.dp,
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Lưu cấu hình",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (aiSettings.userApiKey.isNotBlank()) {
                OutlinedButton(
                    onClick = onClearApiKey,
                    border = BorderStroke(1.5.dp, colors.coralRed.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.coralRed
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(
                        text = "Xóa key",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Test connection button
        ChunkyButton(
            onClick = onTestConnection,
            enabled = !connectionTestState.isTesting,
            containerColor = colors.skyBlue,
            depthColor = colors.skyBlueDepth,
            contentColor = OnSkyBlue,
            minHeight = 48.dp,
            cornerRadius = 14.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (connectionTestState.isTesting) {
                CircularProgressIndicator(
                    color = OnSkyBlue,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Đang kiểm tra kết nối...",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.WifiFind,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Kiểm tra kết nối",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val testMessage = connectionTestState.message
        if (testMessage != null) {
            val isSuccess = connectionTestState.isSuccess == true
            val resultColor = if (isSuccess) colors.primaryGreen else colors.coralRed
            Surface(
                color = resultColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, resultColor.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isSuccess) {
                            Icons.Rounded.CheckCircleOutline
                        } else {
                            Icons.Rounded.ErrorOutline
                        },
                        contentDescription = null,
                        tint = resultColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = testMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = resultColor
                    )
                }
            }
        }

        HorizontalDivider(color = colors.cardBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = "Tự động thêm từ gốc (Lemma)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Tự động tạo thêm thẻ từ gốc ở chế độ nền khi lưu dạng biến đổi (VD: frequentata → frequentare)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = aiSettings.autoAddLemmaEnabled,
                onCheckedChange = onToggleAutoAddLemma,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.primaryGreen,
                    uncheckedThumbColor = colors.textMuted,
                    uncheckedTrackColor = colors.elevatedSurface
                )
            )
        }

        HorizontalDivider(color = colors.cardBorder)

        val view = LocalView.current
        DisposableEffect(englishBackfillState.isRunning) {
            if (englishBackfillState.isRunning) {
                val previousKeepScreenOn = view.keepScreenOn
                view.keepScreenOn = true
                onDispose {
                    view.keepScreenOn = previousKeepScreenOn
                }
            } else {
                onDispose {}
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Bổ sung nghĩa tiếng Anh cho từ cũ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (englishGlossMissingCount > 0) {
                            "Còn $englishGlossMissingCount từ chưa có nghĩa tiếng Anh"
                        } else {
                            "Tất cả từ đã có nghĩa tiếng Anh ✓"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (englishGlossMissingCount > 0) colors.textSecondary else colors.primaryGreen
                    )
                }
                if (englishBackfillState.isRunning && englishBackfillState.totalChunks > 0) {
                    Surface(
                        color = colors.skyBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Lô ${englishBackfillState.currentChunk}/${englishBackfillState.totalChunks}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.skyBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (englishBackfillState.isRunning) {
                val progress = if (englishBackfillState.totalRemainingAtStart > 0) {
                    englishBackfillState.processedCount.toFloat() /
                        englishBackfillState.totalRemainingAtStart.toFloat()
                } else {
                    0f
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = colors.skyBlue,
                        trackColor = colors.elevatedSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = englishBackfillState.statusMessage
                            ?: "Đang xử lý ${englishBackfillState.processedCount}/${englishBackfillState.totalRemainingAtStart} từ...",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (englishBackfillState.waitSeconds != null) colors.warmOrange else colors.skyBlue
                    )
                    Text(
                        text = "Các lô đã hoàn tất đều được lưu tự động.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    OutlinedButton(
                        onClick = onCancelEnglishBackfill,
                        border = BorderStroke(1.2.dp, colors.coralRed.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.coralRed),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tạm dừng / Dừng",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                val statusMsg = englishBackfillState.statusMessage
                if (!statusMsg.isNullOrBlank()) {
                    Text(
                        text = statusMsg,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            englishBackfillState.isAuthError -> colors.coralRed
                            englishBackfillState.failedCount > 0 -> colors.warmOrange
                            englishBackfillState.isCompleted -> colors.primaryGreen
                            else -> colors.textSecondary
                        }
                    )
                }

                if (englishBackfillState.failedCount > 0 && englishBackfillState.failedWordIds.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onRetryFailedEnglishBackfill,
                        border = BorderStroke(1.3.dp, colors.warmOrange.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.warmOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Thử lại ${englishBackfillState.failedCount} từ lỗi",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onStartEnglishBackfill,
                    enabled = englishGlossMissingCount > 0,
                    border = BorderStroke(
                        1.3.dp,
                        if (englishGlossMissingCount > 0) {
                            colors.skyBlue.copy(alpha = 0.6f)
                        } else {
                            colors.cardBorder
                        }
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.skyBlue,
                        disabledContentColor = colors.primaryGreen
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (englishGlossMissingCount > 0) {
                            Icons.Rounded.AutoAwesome
                        } else {
                            Icons.Rounded.CheckCircleOutline
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (englishGlossMissingCount > 0) {
                            "Cập nhật tất cả ($englishGlossMissingCount từ)"
                        } else {
                            "Tất cả từ đã có nghĩa tiếng Anh ✓"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
            text = "API Key được lưu cục bộ trên thiết bị và không bao giờ gửi ra ngoài ngoại trừ nhà cung cấp AI bạn chọn.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
    }
}

private const val GROQ_KEYS_URL = "https://console.groq.com/keys"

internal fun openGroqKeysPage(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GROQ_KEYS_URL))
    runCatching { context.startActivity(intent) }
}
