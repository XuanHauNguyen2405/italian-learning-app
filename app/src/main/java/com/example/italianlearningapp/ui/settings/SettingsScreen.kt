package com.example.italianlearningapp.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.BuildConfig
import com.example.italianlearningapp.R
import com.example.italianlearningapp.data.remote.AiConfigPreferences
import com.example.italianlearningapp.data.remote.AiConfigSettings
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.notification.ReminderTime
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.notification.SrsNotificationCoordinator
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.study.StudyModeSegmentedBar
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.OnSunnyYellow
import kotlinx.coroutines.launch

data class AiConnectionTestUiState(
    val isTesting: Boolean = false,
    val isSuccess: Boolean? = null,
    val message: String? = null
)

private enum class QuietHoursEditTarget {
    NONE,
    START,
    END
}

@Composable
fun SettingsScreen(
    totalWordsCount: Int,
    dueWordsCount: Int,
    earliestUpcomingReviewAt: Long?,
    isTtsReady: Boolean,
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    reminderPreferences: ReminderPreferences,
    aiConfigPreferences: AiConfigPreferences,
    onTestAiConnection: suspend (apiKey: String, baseUrl: String, modelId: String) -> Result<String>,
    onTestTts: () -> Unit,
    onSeedSampleWords: () -> Unit,
    showBackButton: Boolean = false,
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val reminderSettings by reminderPreferences.settings.collectAsStateWithLifecycle()
    val aiSettings by aiConfigPreferences.settings.collectAsStateWithLifecycle()

    var apiKeyInput by remember(aiSettings.userApiKey) { mutableStateOf(aiSettings.userApiKey) }
    var modelIdInput by remember(aiSettings.modelId) { mutableStateOf(aiSettings.modelId) }
    var baseUrlInput by remember(aiSettings.baseUrl) { mutableStateOf(aiSettings.baseUrl) }
    var connectionTestState by remember { mutableStateOf(AiConnectionTestUiState()) }

    var hasNotificationPermission by remember {
        mutableStateOf(ReviewNotificationHelper.hasPostNotificationPermission(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(SrsNotificationCoordinator.canScheduleExactAlarms(context))
    }
    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(isIgnoringBatteryOptimization(context))
    }
    var quietHoursEditTarget by remember { mutableStateOf(QuietHoursEditTarget.NONE) }
    var activePreviewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activePreviewPlayer?.release() }
            activePreviewPlayer = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission =
                    ReviewNotificationHelper.hasPostNotificationPermission(context)
                hasExactAlarmPermission = SrsNotificationCoordinator.canScheduleExactAlarms(context)
                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimization(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        scope.launch {
            if (granted) {
                SrsNotificationCoordinator.syncNotificationsAndAlarm(context)
                snackbarHostState.showSnackbar("Đã cấp quyền thông báo!")
            } else {
                snackbarHostState.showSnackbar(
                    "Bạn chưa cấp quyền thông báo. Có thể bật trong Cài đặt ứng dụng."
                )
            }
        }
    }

    SettingsScreenContent(
        totalWordsCount = totalWordsCount,
        dueWordsCount = dueWordsCount,
        earliestUpcomingReviewAt = earliestUpcomingReviewAt,
        isTtsReady = isTtsReady,
        isDarkTheme = isDarkTheme,
        onToggleDarkTheme = onToggleDarkTheme,
        reminderSettings = reminderSettings,
        aiSettings = aiSettings,
        hasBuildConfigApiKey = BuildConfig.AI_API_KEY.isNotBlank(),
        apiKeyInput = apiKeyInput,
        modelIdInput = modelIdInput,
        baseUrlInput = baseUrlInput,
        connectionTestState = connectionTestState,
        hasNotificationPermission = hasNotificationPermission,
        hasExactAlarmPermission = hasExactAlarmPermission,
        isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
        snackbarHostState = snackbarHostState,
        showBackButton = showBackButton,
        onSelectStudyMode = { mode ->
            reminderPreferences.setStudyMode(mode)
        },
        onToggleNotifications = { enabled ->
            reminderPreferences.setNotificationsEnabled(enabled)
            SrsNotificationCoordinator.syncAsync(context)
        },
        onToggleLiveCountdown = { enabled ->
            reminderPreferences.setLiveCountdownEnabled(enabled)
            if (enabled && !ReviewNotificationHelper.hasPostNotificationPermission(context)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            SrsNotificationCoordinator.syncAsync(context)
        },
        onToggleKengSound = { enabled ->
            reminderPreferences.setKengSoundEnabled(enabled)
        },
        onPreviewKengSound = {
            runCatching { activePreviewPlayer?.release() }
            activePreviewPlayer = null
            runCatching {
                val player = MediaPlayer.create(context, R.raw.review_keng)
                if (player != null) {
                    activePreviewPlayer = player
                    player.setOnCompletionListener { mp ->
                        mp.release()
                        if (activePreviewPlayer === mp) {
                            activePreviewPlayer = null
                        }
                    }
                    player.setOnErrorListener { mp, _, _ ->
                        mp.release()
                        if (activePreviewPlayer === mp) {
                            activePreviewPlayer = null
                        }
                        true
                    }
                    player.start()
                }
            }
        },
        onToggleQuietHours = { enabled ->
            reminderPreferences.setQuietHoursEnabled(enabled)
            SrsNotificationCoordinator.syncAsync(context)
        },
        onEditQuietHoursStart = { quietHoursEditTarget = QuietHoursEditTarget.START },
        onEditQuietHoursEnd = { quietHoursEditTarget = QuietHoursEditTarget.END },
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        },
        onRequestExactAlarmPermission = { openExactAlarmSettings(context) },
        onOpenBatteryOptimization = { openSamsungBatteryOptimizationSettings(context) },
        onSendTestNotification = {
            if (!ReviewNotificationHelper.hasPostNotificationPermission(context)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                scope.launch {
                    SrsNotificationCoordinator.syncNotificationsAndAlarm(context)
                    val sent = ReviewNotificationHelper.showDueWordNotification(
                        context = context,
                        forceDemoIfEmpty = true
                    )
                    snackbarHostState.showSnackbar(
                        if (sent) {
                            "Đã làm mới đếm ngược & gửi thông báo thử! Kéo thanh thông báo để kiểm tra."
                        } else {
                            "Không thể gửi thông báo. Vui lòng kiểm tra quyền thông báo."
                        }
                    )
                }
            }
        },
        onStartTestCountdown10s = {
            if (!ReviewNotificationHelper.hasPostNotificationPermission(context)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                val targetMillis = SrsNotificationCoordinator.scheduleTestCountdown10s(context)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (targetMillis != null) {
                            "Đã bắt đầu đếm ngược 10 giây! Kéo thanh thông báo để nghe tiếng keng đúng 00:00."
                        } else {
                            "Không thể bật đếm ngược thử. Vui lòng kiểm tra quyền thông báo."
                        }
                    )
                }
            }
        },
        onApiKeyInputChange = {
            apiKeyInput = it
            connectionTestState = AiConnectionTestUiState()
        },
        onPasteApiKey = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            val clipText = clipboard?.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(context)
                ?.toString()
                ?.trim()
                .orEmpty()
            if (clipText.isEmpty()) {
                scope.launch { snackbarHostState.showSnackbar("Clipboard đang trống.") }
            } else {
                apiKeyInput = clipText
                aiConfigPreferences.saveApiKey(clipText)
                connectionTestState = AiConnectionTestUiState()
                focusManager.clearFocus()
                scope.launch { snackbarHostState.showSnackbar("Đã dán và lưu API Key!") }
            }
        },
        onSaveAiConfig = {
            val saveResult = aiConfigPreferences.saveAll(
                apiKey = apiKeyInput,
                modelId = modelIdInput,
                baseUrl = baseUrlInput
            )
            focusManager.clearFocus()
            saveResult.onSuccess {
                baseUrlInput = aiConfigPreferences.getEffectiveBaseUrl()
                scope.launch { snackbarHostState.showSnackbar("Đã lưu cấu hình AI!") }
            }.onFailure { err ->
                val message = err.message ?: "Base URL không hợp lệ."
                connectionTestState = AiConnectionTestUiState(
                    isTesting = false,
                    isSuccess = false,
                    message = message
                )
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        },
        onClearApiKey = {
            aiConfigPreferences.saveApiKey("")
            apiKeyInput = ""
            connectionTestState = AiConnectionTestUiState()
            focusManager.clearFocus()
            scope.launch { snackbarHostState.showSnackbar("Đã xóa API Key đã lưu.") }
        },
        onOpenGroqKeysUrl = { openGroqKeysPage(context) },
        onModelIdInputChange = {
            modelIdInput = it
            connectionTestState = AiConnectionTestUiState()
        },
        onSelectQuickModel = { selected ->
            modelIdInput = selected
            aiConfigPreferences.saveModelId(selected)
            connectionTestState = AiConnectionTestUiState()
        },
        onBaseUrlInputChange = {
            baseUrlInput = it
            connectionTestState = AiConnectionTestUiState()
        },
        onResetBaseUrl = {
            aiConfigPreferences.resetBaseUrl()
            baseUrlInput = GeminiService.BASE_URL
            connectionTestState = AiConnectionTestUiState()
            scope.launch {
                snackbarHostState.showSnackbar("Đã khôi phục Base URL mặc định.")
            }
        },
        onTestConnection = {
            if (connectionTestState.isTesting) return@SettingsScreenContent
            focusManager.clearFocus()
            val saveResult = aiConfigPreferences.saveAll(
                apiKey = apiKeyInput,
                modelId = modelIdInput,
                baseUrl = baseUrlInput
            )
            if (saveResult.isFailure) {
                val message = saveResult.exceptionOrNull()?.message ?: "Base URL không hợp lệ."
                connectionTestState = AiConnectionTestUiState(
                    isTesting = false,
                    isSuccess = false,
                    message = message
                )
                scope.launch { snackbarHostState.showSnackbar(message) }
                return@SettingsScreenContent
            }
            baseUrlInput = aiConfigPreferences.getEffectiveBaseUrl()
            val effectiveKey = aiConfigPreferences.getEffectiveApiKey()
            val effectiveUrl = aiConfigPreferences.getEffectiveBaseUrl()
            val effectiveModel = aiConfigPreferences.getEffectiveModelId()

            scope.launch {
                connectionTestState = AiConnectionTestUiState(isTesting = true)
                val result = onTestAiConnection(effectiveKey, effectiveUrl, effectiveModel)
                connectionTestState = result.fold(
                    onSuccess = { msg ->
                        AiConnectionTestUiState(isTesting = false, isSuccess = true, message = msg)
                    },
                    onFailure = { err ->
                        AiConnectionTestUiState(
                            isTesting = false,
                            isSuccess = false,
                            message = err.message ?: "Kiểm tra kết nối thất bại."
                        )
                    }
                )
            }
        },
        onToggleAutoAddLemma = { enabled ->
            aiConfigPreferences.setAutoAddLemmaEnabled(enabled)
        },
        onTestTts = onTestTts,
        onSeedSampleWords = onSeedSampleWords,
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )

    if (quietHoursEditTarget != QuietHoursEditTarget.NONE) {
        val isStart = quietHoursEditTarget == QuietHoursEditTarget.START
        val initialTime = if (isStart) {
            reminderSettings.quietHoursStart
        } else {
            reminderSettings.quietHoursEnd
        }
        ReminderTimePickerDialog(
            title = if (isStart) {
                "Bắt đầu giờ nghỉ ngơi"
            } else {
                "Kết thúc giờ nghỉ ngơi"
            },
            initialTime = initialTime,
            onConfirm = { hour, minute ->
                if (isStart) {
                    reminderPreferences.setQuietHoursStart(hour, minute)
                } else {
                    reminderPreferences.setQuietHoursEnd(hour, minute)
                }
                SrsNotificationCoordinator.syncAsync(context)
                quietHoursEditTarget = QuietHoursEditTarget.NONE
            },
            onDismiss = { quietHoursEditTarget = QuietHoursEditTarget.NONE }
        )
    }
}

@Composable
fun SettingsScreenContent(
    totalWordsCount: Int,
    dueWordsCount: Int,
    earliestUpcomingReviewAt: Long?,
    isTtsReady: Boolean,
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    reminderSettings: ReminderSettings,
    aiSettings: AiConfigSettings,
    hasBuildConfigApiKey: Boolean,
    apiKeyInput: String,
    modelIdInput: String,
    baseUrlInput: String,
    connectionTestState: AiConnectionTestUiState,
    hasNotificationPermission: Boolean,
    hasExactAlarmPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    snackbarHostState: SnackbarHostState,
    showBackButton: Boolean,
    onSelectStudyMode: (StudyMode) -> Unit = {},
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
    onSendTestNotification: () -> Unit,
    onStartTestCountdown10s: () -> Unit,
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
    onTestTts: () -> Unit,
    onSeedSampleWords: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var isApiKeyVisible by remember { mutableStateOf(false) }
    var isAdvancedUrlExpanded by remember { mutableStateOf(false) }
    val hasEffectiveApiKey = aiSettings.userApiKey.isNotBlank() || hasBuildConfigApiKey
    val hasUnsavedChanges = apiKeyInput.trim() != aiSettings.userApiKey ||
        modelIdInput.trim().ifBlank { GeminiService.MODEL_ID } != aiSettings.modelId ||
        baseUrlInput.trim().ifBlank { GeminiService.BASE_URL } != aiSettings.baseUrl

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.skyBlue,
        unfocusedBorderColor = colors.cardBorder,
        focusedContainerColor = colors.elevatedSurface,
        unfocusedContainerColor = colors.elevatedSurface,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = "Cài đặt",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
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
                        selectedMode = reminderSettings.studyMode,
                        onSelectMode = onSelectStudyMode,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = reminderSettings.studyMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                // 2. AI Configuration Card (Groq / OpenAI-Compatible BYOK)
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
                            placeholder = { Text(GeminiService.MODEL_ID, color = colors.textMuted) },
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
                            GeminiService.QUICK_MODELS.forEach { presetModel ->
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
                                        Text(GeminiService.BASE_URL, color = colors.textMuted)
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

                    Text(
                        text = "API Key được lưu cục bộ trên thiết bị và không bao giờ gửi ra ngoài ngoại trừ nhà cung cấp AI bạn chọn.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }

                // 3. Dynamic SRS Reminders, Live Countdown & Quiet Hours Card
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

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    content: @Composable () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun ThemeOptionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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

private fun formatLiveScheduleStatus(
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
private fun ReminderTimePickerDialog(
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

private fun isIgnoringBatteryOptimization(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

private fun openAppNotificationSettings(context: Context) {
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

private fun openExactAlarmSettings(context: Context) {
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
private fun openSamsungBatteryOptimizationSettings(context: Context) {
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    val launched = runCatching { context.startActivity(requestIntent) }.isSuccess
    if (!launched) {
        openAppDetailsSettings(context)
    }
}

private const val GROQ_KEYS_URL = "https://console.groq.com/keys"

private fun openGroqKeysPage(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GROQ_KEYS_URL))
    runCatching { context.startActivity(intent) }
}

private fun openAppDetailsSettings(context: Context) {
    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(fallbackIntent) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun SettingsScreenPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        SettingsScreenContent(
            totalWordsCount = 12,
            dueWordsCount = 0,
            earliestUpcomingReviewAt = System.currentTimeMillis() + 72L * 60L * 1000L,
            isTtsReady = true,
            isDarkTheme = false,
            onToggleDarkTheme = {},
            reminderSettings = ReminderSettings(),
            aiSettings = AiConfigSettings(),
            hasBuildConfigApiKey = false,
            apiKeyInput = "",
            modelIdInput = GeminiService.MODEL_ID,
            baseUrlInput = GeminiService.BASE_URL,
            connectionTestState = AiConnectionTestUiState(),
            hasNotificationPermission = true,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = false,
            snackbarHostState = remember { SnackbarHostState() },
            showBackButton = false,
            onToggleNotifications = {},
            onToggleLiveCountdown = {},
            onToggleKengSound = {},
            onPreviewKengSound = {},
            onToggleQuietHours = {},
            onEditQuietHoursStart = {},
            onEditQuietHoursEnd = {},
            onRequestNotificationPermission = {},
            onRequestExactAlarmPermission = {},
            onOpenBatteryOptimization = {},
            onSendTestNotification = {},
            onStartTestCountdown10s = {},
            onApiKeyInputChange = {},
            onPasteApiKey = {},
            onSaveAiConfig = {},
            onClearApiKey = {},
            onOpenGroqKeysUrl = {},
            onModelIdInputChange = {},
            onSelectQuickModel = {},
            onBaseUrlInputChange = {},
            onResetBaseUrl = {},
            onTestConnection = {},
            onToggleAutoAddLemma = {},
            onTestTts = {},
            onSeedSampleWords = {},
            onNavigateBack = {}
        )
    }
}
