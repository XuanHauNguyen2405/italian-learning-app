package com.example.italianlearningapp.ui.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.notification.SrsNotificationCoordinator
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.ActionGreen
import com.example.italianlearningapp.ui.theme.ActionGreenDepth
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.ItalyGreen
import com.example.italianlearningapp.ui.theme.ItalyRed
import com.example.italianlearningapp.ui.theme.ItalyWhite
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.OnSunnyYellow

enum class OnboardingPermissionType {
    NOTIFICATIONS,
    EXACT_ALARM,
    BATTERY_OPTIMIZATION
}

data class OnboardingPermissionState(
    val showNotifications: Boolean,
    val hasNotificationPermission: Boolean,
    val showExactAlarm: Boolean,
    val hasExactAlarmPermission: Boolean,
    val showBatteryOptimization: Boolean,
    val isIgnoringBatteryOptimizations: Boolean
) {
    val applicableItems: List<OnboardingPermissionType>
        get() = buildList {
            if (showNotifications) add(OnboardingPermissionType.NOTIFICATIONS)
            if (showExactAlarm) add(OnboardingPermissionType.EXACT_ALARM)
            if (showBatteryOptimization) add(OnboardingPermissionType.BATTERY_OPTIMIZATION)
        }

    fun isGranted(type: OnboardingPermissionType): Boolean = when (type) {
        OnboardingPermissionType.NOTIFICATIONS -> !showNotifications || hasNotificationPermission
        OnboardingPermissionType.EXACT_ALARM -> !showExactAlarm || hasExactAlarmPermission
        OnboardingPermissionType.BATTERY_OPTIMIZATION ->
            !showBatteryOptimization || isIgnoringBatteryOptimizations
    }

    val totalApplicableCount: Int
        get() = applicableItems.size

    val grantedCount: Int
        get() = applicableItems.count { isGranted(it) }

    /**
     * Returns the next ungranted applicable permission in priority order:
     * Notification -> Exact Alarm -> Battery Optimization.
     */
    val nextUngrantedPermission: OnboardingPermissionType?
        get() = applicableItems.firstOrNull { !isGranted(it) }

    val allApplicableGranted: Boolean
        get() = nextUngrantedPermission == null

    val hasAnyMissingPermission: Boolean
        get() = nextUngrantedPermission != null
}

internal fun buildOnboardingPermissionState(
    sdkInt: Int,
    hasNotificationPermission: Boolean,
    hasExactAlarmPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean
): OnboardingPermissionState {
    val showNotifications = sdkInt >= Build.VERSION_CODES.TIRAMISU
    val showExactAlarm = sdkInt >= Build.VERSION_CODES.S
    val showBatteryOptimization = sdkInt >= Build.VERSION_CODES.M
    return OnboardingPermissionState(
        showNotifications = showNotifications,
        hasNotificationPermission = if (showNotifications) hasNotificationPermission else true,
        showExactAlarm = showExactAlarm,
        hasExactAlarmPermission = if (showExactAlarm) hasExactAlarmPermission else true,
        showBatteryOptimization = showBatteryOptimization,
        isIgnoringBatteryOptimizations = if (showBatteryOptimization) {
            isIgnoringBatteryOptimizations
        } else {
            true
        }
    )
}

fun shouldShowPermissionOnboarding(
    hasCompletedOnboarding: Boolean,
    permissionState: OnboardingPermissionState
): Boolean = !hasCompletedOnboarding && permissionState.hasAnyMissingPermission

fun readOnboardingPermissionState(context: Context): OnboardingPermissionState {
    val powerManager = context.getSystemService(PowerManager::class.java)
    val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    return buildOnboardingPermissionState(
        sdkInt = Build.VERSION.SDK_INT,
        hasNotificationPermission = ReviewNotificationHelper.hasPostNotificationPermission(context),
        hasExactAlarmPermission = SrsNotificationCoordinator.canScheduleExactAlarms(context),
        isIgnoringBatteryOptimizations = ignoringBattery
    )
}

@Composable
fun PermissionOnboardingScreen(
    onFinishOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissionState by remember {
        mutableStateOf(readOnboardingPermissionState(context))
    }
    var hasRequestedNotificationOnce by rememberSaveable { mutableStateOf(false) }

    val refreshPermissions = {
        permissionState = readOnboardingPermissionState(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRequestedNotificationOnce = true
        refreshPermissions()
        if (granted) {
            SrsNotificationCoordinator.syncAsync(context)
        }
    }

    // Re-check all 3 permissions immediately whenever the user returns from system settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Sync notifications immediately as soon as all applicable permissions become granted.
    LaunchedEffect(permissionState.allApplicableGranted) {
        if (permissionState.allApplicableGranted) {
            SrsNotificationCoordinator.syncAsync(context)
        }
    }

    val requestPermission: (OnboardingPermissionType) -> Unit = { type ->
        when (type) {
            OnboardingPermissionType.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val activity = context.findActivity()
                    val shouldFallbackToSettings = hasRequestedNotificationOnce &&
                        activity != null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    if (shouldFallbackToSettings) {
                        openAppNotificationSettings(context)
                    } else {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            OnboardingPermissionType.EXACT_ALARM -> {
                openExactAlarmSettings(context)
            }

            OnboardingPermissionType.BATTERY_OPTIMIZATION -> {
                openBatteryOptimizationSettings(context)
            }
        }
    }

    PermissionOnboardingContent(
        permissionState = permissionState,
        onRequestPermission = requestPermission,
        onFinishOnboarding = onFinishOnboarding,
        modifier = modifier
    )
}

@Composable
internal fun PermissionOnboardingContent(
    permissionState: OnboardingPermissionState,
    onRequestPermission: (OnboardingPermissionType) -> Unit,
    onFinishOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val nextPermission = permissionState.nextUngrantedPermission
    val allGranted = permissionState.allApplicableGranted

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                // Friendly MochiMochi hero emblem with Italian tricolore touch
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (allGranted) colors.mintBannerBg else colors.goldenBannerBg,
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = if (allGranted) colors.mintBannerBorder else colors.goldenBannerBorder
                    ),
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier.size(84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (allGranted) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.NotificationsActive
                            },
                            contentDescription = null,
                            tint = if (allGranted) colors.primaryGreen else colors.warmOrange,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Subtle Italian flag tricolore pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .height(5.dp)
                        .width(54.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(ItalyGreen)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (colors.isDark) Color(0xFFE5E7EB) else ItalyWhite)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(ItalyRed)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Chào mừng đến với Italiano SRS!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Cấp quyền nhanh để app đếm ngược và báo tiếng keng đúng Thời điểm vàng.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Progress summary pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (allGranted) colors.mintBannerBg else colors.elevatedSurface,
                    border = BorderStroke(
                        1.dp,
                        if (allGranted) colors.mintBannerBorder else colors.cardBorder
                    )
                ) {
                    Text(
                        text = if (allGranted) {
                            "✓ Đã bật đủ ${permissionState.totalApplicableCount}/${permissionState.totalApplicableCount} quyền!"
                        } else {
                            "Đã bật ${permissionState.grantedCount}/${permissionState.totalApplicableCount} quyền cần thiết"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            allGranted && colors.isDark -> colors.primaryGreen
                            allGranted -> colors.primaryGreenDepth
                            else -> colors.textSecondary
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Checklist of applicable permission cards
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (permissionState.showNotifications) {
                        OnboardingPermissionCard(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Nhận thông báo ôn tập",
                            subtitle = "Hiển thị đồng hồ đếm ngược và nhắc từ vựng đến hạn học.",
                            isGranted = permissionState.hasNotificationPermission,
                            isHighlightedNext = nextPermission == OnboardingPermissionType.NOTIFICATIONS,
                            onActionClick = {
                                onRequestPermission(OnboardingPermissionType.NOTIFICATIONS)
                            }
                        )
                    }

                    if (permissionState.showExactAlarm) {
                        OnboardingPermissionCard(
                            icon = Icons.Rounded.Alarm,
                            title = "Báo đúng giờ (tiếng keng 00:00)",
                            subtitle = "Đổ chuông keng chính xác ngay khoảnh khắc đếm ngược về 00:00.",
                            isGranted = permissionState.hasExactAlarmPermission,
                            isHighlightedNext = nextPermission == OnboardingPermissionType.EXACT_ALARM,
                            onActionClick = {
                                onRequestPermission(OnboardingPermissionType.EXACT_ALARM)
                            }
                        )
                    }

                    if (permissionState.showBatteryOptimization) {
                        OnboardingPermissionCard(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "Chạy nền không bị giới hạn pin",
                            subtitle = "Ngăn hệ thống ngủ sâu làm trễ lịch nhắc ôn tập Thời điểm vàng.",
                            isGranted = permissionState.isIgnoringBatteryOptimizations,
                            isHighlightedNext = nextPermission == OnboardingPermissionType.BATTERY_OPTIMIZATION,
                            onActionClick = {
                                onRequestPermission(OnboardingPermissionType.BATTERY_OPTIMIZATION)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Bottom primary CTA & skip bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ChunkyButton(
                    onClick = {
                        if (nextPermission != null) {
                            onRequestPermission(nextPermission)
                        } else {
                            onFinishOnboarding()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ActionGreen,
                    depthColor = ActionGreenDepth,
                    contentColor = OnActionGreen,
                    cornerRadius = 20.dp,
                    minHeight = 56.dp
                ) {
                    Text(
                        text = if (allGranted) {
                            "🚀 Bắt đầu học ngay!"
                        } else {
                            "✨ Cấp quyền tiếp theo"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                AnimatedVisibility(
                    visible = !allGranted,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    TextButton(
                        onClick = onFinishOnboarding,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "Để sau",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    isHighlightedNext: Boolean,
    onActionClick: () -> Unit
) {
    val colors = AppTheme.colors
    val cardBg by animateColorAsState(
        targetValue = if (isGranted) colors.mintBannerBg else colors.cardSurface,
        label = "onboarding_card_bg"
    )
    val cardBorder by animateColorAsState(
        targetValue = when {
            isGranted -> colors.mintBannerBorder
            isHighlightedNext -> colors.skyBlue.copy(alpha = 0.65f)
            else -> colors.cardBorder
        },
        label = "onboarding_card_border"
    )

    val shape = RoundedCornerShape(24.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = !isGranted, onClick = onActionClick),
        shape = shape,
        color = cardBg,
        border = BorderStroke(
            width = if (isGranted || isHighlightedNext) 1.5.dp else 1.dp,
            color = cardBorder
        ),
        shadowElevation = if (isGranted) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        if (isGranted) {
                            colors.primaryGreen.copy(alpha = 0.16f)
                        } else if (isHighlightedNext) {
                            colors.skyBlue.copy(alpha = 0.14f)
                        } else {
                            colors.elevatedSurface
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = when {
                        isGranted -> colors.primaryGreen
                        isHighlightedNext -> colors.skyBlue
                        else -> colors.textSecondary
                    },
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            if (isGranted) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.primaryGreen.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, colors.primaryGreen.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "✓ Đã bật",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (colors.isDark) colors.primaryGreen else colors.primaryGreenDepth,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isHighlightedNext) colors.skyBlue else colors.sunnyYellow
                ) {
                    Text(
                        text = "Bật ngay",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isHighlightedNext) OnSkyBlue else OnSunnyYellow,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:${context.packageName}".toUri()
        }
    }
    runCatching { context.startActivity(intent) }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = "package:${context.packageName}".toUri()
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
private fun openBatteryOptimizationSettings(context: Context) {
    val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = "package:${context.packageName}".toUri()
    }
    if (runCatching { context.startActivity(directIntent) }.isSuccess) return

    val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    if (runCatching { context.startActivity(batteryListIntent) }.isSuccess) return

    openAppDetailsSettings(context)
}

private fun openAppDetailsSettings(context: Context) {
    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:${context.packageName}".toUri()
    }
    runCatching { context.startActivity(fallbackIntent) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PermissionOnboardingLightPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        PermissionOnboardingContent(
            permissionState = OnboardingPermissionState(
                showNotifications = true,
                hasNotificationPermission = true,
                showExactAlarm = true,
                hasExactAlarmPermission = false,
                showBatteryOptimization = true,
                isIgnoringBatteryOptimizations = false
            ),
            onRequestPermission = {},
            onFinishOnboarding = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PermissionOnboardingAllGrantedDarkPreview() {
    ItalianLearningAppTheme(darkTheme = true) {
        PermissionOnboardingContent(
            permissionState = OnboardingPermissionState(
                showNotifications = true,
                hasNotificationPermission = true,
                showExactAlarm = true,
                hasExactAlarmPermission = true,
                showBatteryOptimization = true,
                isIgnoringBatteryOptimizations = true
            ),
            onRequestPermission = {},
            onFinishOnboarding = {}
        )
    }
}
