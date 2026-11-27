package com.example.italianlearningapp.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.BuildConfig
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderScheduler
import com.example.italianlearningapp.notification.ReminderSettings
import com.example.italianlearningapp.notification.ReminderTime
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.ui.theme.AmoledBackground
import com.example.italianlearningapp.ui.theme.AmoledElevatedSurface
import com.example.italianlearningapp.ui.theme.AmoledSurface
import com.example.italianlearningapp.ui.theme.ErrorAgain
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OutlineDark
import com.example.italianlearningapp.ui.theme.PrimaryAccent
import com.example.italianlearningapp.ui.theme.SecondaryAccent
import com.example.italianlearningapp.ui.theme.TextMuted
import com.example.italianlearningapp.ui.theme.TextPrimary
import com.example.italianlearningapp.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    totalWordsCount: Int,
    dueWordsCount: Int,
    isTtsReady: Boolean,
    reminderPreferences: ReminderPreferences,
    onTestTts: () -> Unit,
    onSeedSampleWords: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val reminderSettings by reminderPreferences.settings.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(ReviewNotificationHelper.hasPostNotificationPermission(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context))
    }
    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(isIgnoringBatteryOptimization(context))
    }
    var editingSlotIndex by remember { mutableIntStateOf(-1) }

    // Refresh permission/battery status whenever returning from system Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission =
                    ReviewNotificationHelper.hasPostNotificationPermission(context)
                hasExactAlarmPermission = ReminderScheduler.canScheduleExactAlarms(context)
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
                ReminderScheduler.scheduleAllReminders(context)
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
        isTtsReady = isTtsReady,
        reminderSettings = reminderSettings,
        hasNotificationPermission = hasNotificationPermission,
        hasExactAlarmPermission = hasExactAlarmPermission,
        isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
        snackbarHostState = snackbarHostState,
        onToggleNotifications = { enabled ->
            reminderPreferences.setNotificationsEnabled(enabled)
            ReminderScheduler.scheduleAllReminders(context)
        },
        onEditSlot = { index -> editingSlotIndex = index },
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        },
        onRequestExactAlarmPermission = {
            openExactAlarmSettings(context)
        },
        onOpenBatteryOptimization = {
            openSamsungBatteryOptimizationSettings(context)
        },
        onSendTestNotification = {
            if (!ReviewNotificationHelper.hasPostNotificationPermission(context)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                scope.launch {
                    val sent = ReviewNotificationHelper.showDueWordNotification(
                        context = context,
                        forceDemoIfEmpty = true
                    )
                    snackbarHostState.showSnackbar(
                        if (sent) {
                            "Đã gửi thông báo thử! Kéo thanh thông báo để kiểm tra."
                        } else {
                            "Không thể gửi thông báo. Vui lòng kiểm tra quyền thông báo."
                        }
                    )
                }
            }
        },
        onTestTts = onTestTts,
        onSeedSampleWords = onSeedSampleWords,
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )

    if (editingSlotIndex in reminderSettings.slots.indices) {
        val currentSlot = reminderSettings.slots[editingSlotIndex]
        ReminderTimePickerDialog(
            slotIndex = editingSlotIndex,
            initialTime = currentSlot,
            onConfirm = { hour, minute ->
                reminderPreferences.updateSlot(editingSlotIndex, hour, minute)
                ReminderScheduler.scheduleAllReminders(context)
                editingSlotIndex = -1
            },
            onDismiss = { editingSlotIndex = -1 }
        )
    }
}

@Composable
fun SettingsScreenContent(
    totalWordsCount: Int,
    dueWordsCount: Int,
    isTtsReady: Boolean,
    reminderSettings: ReminderSettings,
    hasNotificationPermission: Boolean,
    hasExactAlarmPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    snackbarHostState: SnackbarHostState,
    onToggleNotifications: (Boolean) -> Unit,
    onEditSlot: (Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onSendTestNotification: () -> Unit,
    onTestTts: () -> Unit,
    onSeedSampleWords: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasApiKey = BuildConfig.AI_API_KEY.isNotBlank()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AmoledBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Cài đặt",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Daily SRS Reminders & One UI Survival Card
                Surface(
                    color = AmoledSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = PrimaryAccent
                                )
                                Column {
                                    Text(
                                        text = "Nhắc nhở ôn tập SRS",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "3 khung giờ cố định + WorkManager dự phòng",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                }
                            }
                            Switch(
                                checked = reminderSettings.notificationsEnabled,
                                onCheckedChange = onToggleNotifications,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF052E16),
                                    checkedTrackColor = PrimaryAccent,
                                    uncheckedThumbColor = TextMuted,
                                    uncheckedTrackColor = AmoledElevatedSurface
                                )
                            )
                        }

                        HorizontalDivider(color = OutlineDark)

                        // 3 customizable daily reminder slots
                        val slotLabels = listOf("Buổi sáng", "Buổi trưa", "Buổi tối")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            reminderSettings.slots.forEachIndexed { index, time ->
                                Surface(
                                    color = AmoledElevatedSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (reminderSettings.notificationsEnabled) {
                                            SecondaryAccent.copy(alpha = 0.4f)
                                        } else {
                                            OutlineDark
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = reminderSettings.notificationsEnabled) {
                                            onEditSlot(index)
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = slotLabels.getOrElse(index) { "Khung ${index + 1}" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Schedule,
                                                contentDescription = null,
                                                tint = if (reminderSettings.notificationsEnabled) {
                                                    SecondaryAccent
                                                } else {
                                                    TextMuted
                                                },
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = time.format(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (reminderSettings.notificationsEnabled) {
                                                    TextPrimary
                                                } else {
                                                    TextMuted
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Permissions row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRequestNotificationPermission,
                                border = BorderStroke(
                                    1.dp,
                                    if (hasNotificationPermission) {
                                        PrimaryAccent.copy(alpha = 0.5f)
                                    } else {
                                        ErrorAgain.copy(alpha = 0.7f)
                                    }
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (hasNotificationPermission) PrimaryAccent else ErrorAgain
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (hasNotificationPermission) {
                                        "Thông báo: Đã cấp"
                                    } else {
                                        "Cấp quyền thông báo"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }

                            OutlinedButton(
                                onClick = onRequestExactAlarmPermission,
                                border = BorderStroke(
                                    1.dp,
                                    if (hasExactAlarmPermission) {
                                        PrimaryAccent.copy(alpha = 0.5f)
                                    } else {
                                        SecondaryAccent.copy(alpha = 0.7f)
                                    }
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (hasExactAlarmPermission) PrimaryAccent else SecondaryAccent
                                ),
                                shape = RoundedCornerShape(12.dp),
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
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        // Samsung One UI battery restriction bypass
                        Button(
                            onClick = onOpenBatteryOptimization,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmoledElevatedSurface,
                                contentColor = if (isIgnoringBatteryOptimizations) {
                                    PrimaryAccent
                                } else {
                                    SecondaryAccent
                                }
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isIgnoringBatteryOptimizations) {
                                    PrimaryAccent.copy(alpha = 0.5f)
                                } else {
                                    SecondaryAccent.copy(alpha = 0.55f)
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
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
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        // Instant test notification button
                        Button(
                            onClick = onSendTestNotification,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SecondaryAccent,
                                contentColor = Color(0xFF082F49)
                            ),
                            shape = RoundedCornerShape(12.dp),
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
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                // Gemini Configuration card
                Surface(
                    color = AmoledSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SecondaryAccent
                            )
                            Text(
                                text = "AI Tutor (${GeminiService.MODEL_ID})",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        Text(
                            text = if (hasApiKey) {
                                "Trạng thái: Đã cấu hình AI_API_KEY trong local.properties."
                            } else {
                                "Trạng thái: Chưa cấu hình AI_API_KEY. Thêm AI_API_KEY=your_key vào local.properties để bật tạo flashcard AI và Hỏi AI."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (hasApiKey) PrimaryAccent else ErrorAgain
                        )
                    }
                }

                // Italian TTS check card
                Surface(
                    color = AmoledSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Phát âm tiếng Ý (Text-to-Speech)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isTtsReady) {
                                "Giọng đọc Locale.ITALIAN đã sẵn sàng."
                            } else {
                                "Đang khởi tạo hoặc thiết bị chưa tải gói giọng đọc tiếng Ý."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isTtsReady) PrimaryAccent else TextMuted
                        )
                        OutlinedButton(
                            onClick = onTestTts,
                            border = BorderStroke(1.dp, SecondaryAccent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SecondaryAccent),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Nghe thử: \"Piacere di conoscerti!\"")
                        }
                    }
                }

                // Stats & Offline Seed Data card
                Surface(
                    color = AmoledSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Dữ liệu học tập Offline (Room)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatBox(
                                title = "Tổng số từ",
                                value = "$totalWordsCount",
                                valueColor = SecondaryAccent,
                                modifier = Modifier.weight(1f)
                            )
                            StatBox(
                                title = "Đến hạn ôn",
                                value = "$dueWordsCount",
                                valueColor = PrimaryAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = onSeedSampleWords,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmoledElevatedSurface,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryAdd,
                                contentDescription = null,
                                tint = PrimaryAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Thêm 3 từ mẫu B1–B2 (rendersi, abitudine, magari)")
                        }
                    }
                }
            }

            // Bottom back button for ergonomic one-handed navigation
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = onNavigateBack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryAccent,
                        contentColor = Color(0xFF052E16)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Text(
                        text = "Quay lại Trang chủ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePickerDialog(
    slotIndex: Int,
    initialTime: ReminderTime,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = AmoledSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, OutlineDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Chọn giờ nhắc nhở #${slotIndex + 1}",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )

                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = AmoledElevatedSurface,
                        selectorColor = PrimaryAccent,
                        containerColor = AmoledSurface,
                        clockDialSelectedContentColor = Color(0xFF052E16),
                        clockDialUnselectedContentColor = TextPrimary,
                        timeSelectorSelectedContainerColor = PrimaryAccent.copy(alpha = 0.2f),
                        timeSelectorUnselectedContainerColor = AmoledElevatedSurface,
                        timeSelectorSelectedContentColor = PrimaryAccent,
                        timeSelectorUnselectedContentColor = TextSecondary
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Hủy", color = TextMuted)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryAccent,
                            contentColor = Color(0xFF052E16)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Lưu giờ")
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
    Surface(
        color = AmoledElevatedSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, OutlineDark),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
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

private fun openAppDetailsSettings(context: Context) {
    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(fallbackIntent) }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
private fun SettingsScreenPreview() {
    ItalianLearningAppTheme {
        SettingsScreenContent(
            totalWordsCount = 12,
            dueWordsCount = 4,
            isTtsReady = true,
            reminderSettings = ReminderSettings(),
            hasNotificationPermission = true,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = false,
            snackbarHostState = remember { SnackbarHostState() },
            onToggleNotifications = {},
            onEditSlot = {},
            onRequestNotificationPermission = {},
            onRequestExactAlarmPermission = {},
            onOpenBatteryOptimization = {},
            onSendTestNotification = {},
            onTestTts = {},
            onSeedSampleWords = {},
            onNavigateBack = {}
        )
    }
}
