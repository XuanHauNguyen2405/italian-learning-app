package com.example.italianlearningapp.ui.settings

import android.Manifest
import android.content.ClipboardManager
import android.media.MediaPlayer
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.BuildConfig
import com.example.italianlearningapp.R
import com.example.italianlearningapp.data.backup.RestoreMode
import com.example.italianlearningapp.data.remote.AiConfigPreferences
import com.example.italianlearningapp.data.remote.AiConfigSettings
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.notification.SrsNotificationCoordinator
import com.example.italianlearningapp.notification.StudySessionOrder
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import kotlinx.coroutines.launch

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
    englishGlossMissingCount: Int = 0,
    englishBackfillState: com.example.italianlearningapp.data.backfill.BackfillProgressState =
        com.example.italianlearningapp.data.backfill.BackfillProgressState(),
    onStartEnglishBackfill: () -> Unit = {},
    onCancelEnglishBackfill: () -> Unit = {},
    onRetryFailedEnglishBackfill: () -> Unit = {},
    settingsViewModel: SettingsViewModel? = null,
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
    val backupState by settingsViewModel?.uiState?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(BackupRestoreUiState()) }

    LaunchedEffect(backupState.feedbackMessage) {
        val message = backupState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        settingsViewModel?.consumeFeedbackMessage()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && settingsViewModel != null) {
            settingsViewModel.exportToStream {
                context.contentResolver.openOutputStream(uri)
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && settingsViewModel != null) {
            settingsViewModel.inspectFromStream {
                context.contentResolver.openInputStream(uri)
            }
        }
    }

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
        onSelectDailyReviewLimit = { limit ->
            reminderPreferences.setDailyReviewLimit(limit)
            SrsNotificationCoordinator.syncAsync(context)
        },
        onSelectDailyNewWordLimit = { limit ->
            reminderPreferences.setDailyNewWordLimit(limit)
            SrsNotificationCoordinator.syncAsync(context)
        },
        onSelectStudySessionOrder = { order ->
            reminderPreferences.setStudySessionOrder(order)
        },
        onSelectDesiredRetention = { retention ->
            reminderPreferences.setDesiredRetention(retention)
        },
        onSelectRescueDelayMinutes = { minutes ->
            reminderPreferences.setRescueDelayMinutes(minutes)
        },
        onToggleRequireCorrectionOnTypingError = { enabled ->
            reminderPreferences.setRequireCorrectionOnTypingError(enabled)
        },
        onToggleAtomicSensePrompts = { enabled ->
            reminderPreferences.setAtomicSensePromptsEnabled(enabled)
        },
        onToggleShowEnglishGloss = { enabled ->
            reminderPreferences.setShowEnglishGlossEnabled(enabled)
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
            baseUrlInput = AiDictionaryService.BASE_URL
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
        englishGlossMissingCount = englishGlossMissingCount,
        englishBackfillState = englishBackfillState,
        onStartEnglishBackfill = onStartEnglishBackfill,
        onCancelEnglishBackfill = onCancelEnglishBackfill,
        onRetryFailedEnglishBackfill = onRetryFailedEnglishBackfill,
        backupUiState = backupState,
        showBackupSection = settingsViewModel != null,
        onExportBackup = {
            if (settingsViewModel != null) {
                exportBackupLauncher.launch(settingsViewModel.suggestedBackupFileName())
            }
        },
        onImportBackup = {
            if (settingsViewModel != null) {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        },
        onTestTts = onTestTts,
        onSeedSampleWords = onSeedSampleWords,
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )

    val pendingPreview = backupState.pendingPreview
    if (pendingPreview != null && settingsViewModel != null) {
        BackupImportPreviewDialog(
            preview = pendingPreview,
            restorePreferencesChecked = backupState.restorePreferencesChecked,
            isBusy = backupState.isBusy,
            onToggleRestorePreferences = { checked ->
                settingsViewModel.toggleRestorePreferences(checked)
            },
            onMergeConfirm = {
                settingsViewModel.confirmImport(RestoreMode.MERGE)
            },
            onReplaceRequest = {
                settingsViewModel.requestReplaceConfirmation()
            },
            onDismiss = {
                settingsViewModel.dismissPreview()
            }
        )
    }

    if (backupState.showReplaceConfirmDialog && pendingPreview != null && settingsViewModel != null) {
        ReplaceAllConfirmDialog(
            wordsCount = pendingPreview.wordsCount,
            onConfirmReplace = {
                settingsViewModel.confirmImport(RestoreMode.REPLACE_ALL)
            },
            onDismiss = {
                settingsViewModel.dismissReplaceConfirmation()
            }
        )
    }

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
    onSelectDailyReviewLimit: (Int) -> Unit = {},
    onSelectDailyNewWordLimit: (Int) -> Unit = {},
    onSelectStudySessionOrder: (StudySessionOrder) -> Unit = {},
    onSelectDesiredRetention: (Double) -> Unit = {},
    onSelectRescueDelayMinutes: (Int) -> Unit = {},
    onToggleRequireCorrectionOnTypingError: (Boolean) -> Unit = {},
    onToggleAtomicSensePrompts: (Boolean) -> Unit = {},
    onToggleShowEnglishGloss: (Boolean) -> Unit = {},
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
    englishGlossMissingCount: Int = 0,
    englishBackfillState: com.example.italianlearningapp.data.backfill.BackfillProgressState =
        com.example.italianlearningapp.data.backfill.BackfillProgressState(),
    onStartEnglishBackfill: () -> Unit = {},
    onCancelEnglishBackfill: () -> Unit = {},
    onRetryFailedEnglishBackfill: () -> Unit = {},
    backupUiState: BackupRestoreUiState = BackupRestoreUiState(),
    showBackupSection: Boolean = false,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onTestTts: () -> Unit,
    onSeedSampleWords: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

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
                StudyAppearanceSection(
                    isDarkTheme = isDarkTheme,
                    studyMode = reminderSettings.studyMode,
                    dailyReviewLimit = reminderSettings.dailyReviewLimit,
                    dailyNewWordLimit = reminderSettings.dailyNewWordLimit,
                    studySessionOrder = reminderSettings.studySessionOrder,
                    desiredRetention = reminderSettings.desiredRetention,
                    rescueDelayMinutes = reminderSettings.rescueDelayMinutes,
                    requireCorrectionOnTypingError = reminderSettings.requireCorrectionOnTypingError,
                    atomicSensePrompts = reminderSettings.atomicSensePrompts,
                    showEnglishGloss = reminderSettings.showEnglishGloss,
                    onToggleDarkTheme = onToggleDarkTheme,
                    onSelectStudyMode = onSelectStudyMode,
                    onSelectDailyReviewLimit = onSelectDailyReviewLimit,
                    onSelectDailyNewWordLimit = onSelectDailyNewWordLimit,
                    onSelectStudySessionOrder = onSelectStudySessionOrder,
                    onSelectDesiredRetention = onSelectDesiredRetention,
                    onSelectRescueDelayMinutes = onSelectRescueDelayMinutes,
                    onToggleRequireCorrectionOnTypingError = onToggleRequireCorrectionOnTypingError,
                    onToggleAtomicSensePrompts = onToggleAtomicSensePrompts,
                    onToggleShowEnglishGloss = onToggleShowEnglishGloss
                )

                AiConfigSection(
                    aiSettings = aiSettings,
                    hasBuildConfigApiKey = hasBuildConfigApiKey,
                    apiKeyInput = apiKeyInput,
                    modelIdInput = modelIdInput,
                    baseUrlInput = baseUrlInput,
                    connectionTestState = connectionTestState,
                    onApiKeyInputChange = onApiKeyInputChange,
                    onPasteApiKey = onPasteApiKey,
                    onSaveAiConfig = onSaveAiConfig,
                    onClearApiKey = onClearApiKey,
                    onOpenGroqKeysUrl = onOpenGroqKeysUrl,
                    onModelIdInputChange = onModelIdInputChange,
                    onSelectQuickModel = onSelectQuickModel,
                    onBaseUrlInputChange = onBaseUrlInputChange,
                    onResetBaseUrl = onResetBaseUrl,
                    onTestConnection = onTestConnection,
                    onToggleAutoAddLemma = onToggleAutoAddLemma,
                    englishGlossMissingCount = englishGlossMissingCount,
                    englishBackfillState = englishBackfillState,
                    onStartEnglishBackfill = onStartEnglishBackfill,
                    onCancelEnglishBackfill = onCancelEnglishBackfill,
                    onRetryFailedEnglishBackfill = onRetryFailedEnglishBackfill
                )

                ReminderSettingsSection(
                    totalWordsCount = totalWordsCount,
                    dueWordsCount = dueWordsCount,
                    earliestUpcomingReviewAt = earliestUpcomingReviewAt,
                    reminderSettings = reminderSettings,
                    hasNotificationPermission = hasNotificationPermission,
                    hasExactAlarmPermission = hasExactAlarmPermission,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    onToggleNotifications = onToggleNotifications,
                    onToggleLiveCountdown = onToggleLiveCountdown,
                    onToggleKengSound = onToggleKengSound,
                    onPreviewKengSound = onPreviewKengSound,
                    onToggleQuietHours = onToggleQuietHours,
                    onEditQuietHoursStart = onEditQuietHoursStart,
                    onEditQuietHoursEnd = onEditQuietHoursEnd,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                    onOpenBatteryOptimization = onOpenBatteryOptimization,
                    onStartTestCountdown10s = onStartTestCountdown10s,
                    onSendTestNotification = onSendTestNotification
                )

                if (showBackupSection) {
                    BackupRestoreSection(
                        lastBackupAtMillis = reminderSettings.lastBackupAtMillis,
                        isBusy = backupUiState.isBusy,
                        busyLabel = backupUiState.busyLabel,
                        onExportClick = onExportBackup,
                        onImportClick = onImportBackup
                    )
                }

                DiagnosticsAndAboutSection(
                    isTtsReady = isTtsReady,
                    totalWordsCount = totalWordsCount,
                    dueWordsCount = dueWordsCount,
                    onTestTts = onTestTts,
                    onSeedSampleWords = onSeedSampleWords
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
internal fun SettingsSectionCard(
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
            modelIdInput = AiDictionaryService.MODEL_ID,
            baseUrlInput = AiDictionaryService.BASE_URL,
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
