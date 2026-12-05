package com.example.italianlearningapp

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.remote.AiConfigPreferences
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.notification.SrsNotificationCoordinator
import com.example.italianlearningapp.notification.StudySessionState
import com.example.italianlearningapp.ui.dashboard.DashboardScreen
import com.example.italianlearningapp.ui.home.HomeScreen
import com.example.italianlearningapp.ui.onboarding.PermissionOnboardingScreen
import com.example.italianlearningapp.ui.onboarding.readOnboardingPermissionState
import com.example.italianlearningapp.ui.onboarding.shouldShowPermissionOnboarding
import com.example.italianlearningapp.ui.settings.SettingsScreen
import com.example.italianlearningapp.ui.study.StudyScreen
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.AppThemePreferences
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.viewmodel.AppViewModelFactory
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import com.example.italianlearningapp.ui.viewmodel.StudyViewModel
import androidx.lifecycle.lifecycleScope
import com.example.italianlearningapp.util.rememberItalianTtsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
) {
    DASHBOARD("Ôn tập", Icons.Rounded.AutoAwesome),
    NOTEBOOK("Sổ từ", Icons.AutoMirrored.Rounded.MenuBook),
    SETTINGS("Cài đặt", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {

    private val _openStudyRequest = MutableStateFlow(false)
    private val openStudyRequest: StateFlow<Boolean> = _openStudyRequest.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        if (intent?.getBooleanExtra(ReviewNotificationHelper.EXTRA_OPEN_STUDY, false) == true) {
            _openStudyRequest.value = true
        }

        ReviewNotificationHelper.createNotificationChannels(applicationContext)
        SrsNotificationCoordinator.syncAsync(applicationContext)

        val aiConfigPreferences = AiConfigPreferences(applicationContext)
        val appThemePreferences = AppThemePreferences(applicationContext)
        val streakPreferences = StudyStreakPreferences(applicationContext)
        val reminderPreferences = ReminderPreferences(applicationContext)
        val repository = WordRepository(
            wordDao = AppDatabase.getInstance(applicationContext).wordDao(),
            aiDictionaryService = AiDictionaryService(
                apiKeyProvider = { aiConfigPreferences.getEffectiveApiKey() },
                baseUrlProvider = { aiConfigPreferences.getEffectiveBaseUrl() },
                modelIdProvider = { aiConfigPreferences.getEffectiveModelId() }
            ),
            onWordsChanged = {
                SrsNotificationCoordinator.syncAsync(applicationContext)
            },
            onReviewCompleted = {
                reminderPreferences.clearSnoozeUntil()
            }
        )
        if (reminderPreferences.needsArticleCleanup()) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    repository.cleanupDuplicateArticles()
                    reminderPreferences.markArticleCleanupCompleted()
                }
            }
        }
        val viewModelFactory = AppViewModelFactory(
            repository = repository,
            streakPreferences = streakPreferences,
            reminderPreferences = reminderPreferences,
            autoAddLemmaProvider = { aiConfigPreferences.isAutoAddLemmaEnabled() },
            onDailyQuotaChanged = {
                SrsNotificationCoordinator.syncAsync(applicationContext, isAlarmTrigger = false)
            },
            studyModeProvider = { reminderPreferences.getStudyMode() },
            onStudyModeChanged = { mode -> reminderPreferences.setStudyMode(mode) }
        )

        setContent {
            val isDarkTheme by appThemePreferences.isDarkTheme.collectAsStateWithLifecycle()

            LaunchedEffect(isDarkTheme) {
                if (isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            AndroidColor.TRANSPARENT,
                            AndroidColor.TRANSPARENT
                        )
                    )
                }
            }

            ItalianLearningAppTheme(darkTheme = isDarkTheme) {
                ItalianLearningAppRoot(
                    viewModelFactory = viewModelFactory,
                    aiConfigPreferences = aiConfigPreferences,
                    streakPreferences = streakPreferences,
                    reminderPreferences = reminderPreferences,
                    isDarkTheme = isDarkTheme,
                    openStudyRequest = openStudyRequest,
                    onConsumeOpenStudyRequest = { _openStudyRequest.value = false },
                    onToggleDarkTheme = { enabled -> appThemePreferences.setDarkTheme(enabled) },
                    onTestAiConnection = { apiKey, baseUrl, modelId ->
                        repository.testAiConnection(
                            apiKeyOverride = apiKey,
                            baseUrlOverride = baseUrl,
                            modelIdOverride = modelId
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ReviewNotificationHelper.EXTRA_OPEN_STUDY, false)) {
            _openStudyRequest.value = true
        }
    }
}

@Composable
private fun ItalianLearningAppRoot(
    viewModelFactory: AppViewModelFactory,
    aiConfigPreferences: AiConfigPreferences,
    streakPreferences: StudyStreakPreferences,
    reminderPreferences: ReminderPreferences,
    isDarkTheme: Boolean,
    openStudyRequest: StateFlow<Boolean>,
    onConsumeOpenStudyRequest: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onTestAiConnection: suspend (String, String, String) -> Result<String>
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
    val studyViewModel: StudyViewModel = viewModel(factory = viewModelFactory)
    val ttsManager = rememberItalianTtsManager()

    val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val streakState by streakPreferences.streakState.collectAsStateWithLifecycle()
    val isTtsReady by ttsManager.isReady.collectAsStateWithLifecycle()
    val shouldOpenStudy by openStudyRequest.collectAsStateWithLifecycle()

    var showPermissionOnboarding by rememberSaveable {
        mutableStateOf(
            shouldShowPermissionOnboarding(
                hasCompletedOnboarding = reminderPreferences.hasCompletedPermissionOnboarding(),
                permissionState = readOnboardingPermissionState(context)
            )
        )
    }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var isStudying by rememberSaveable { mutableStateOf(false) }
    var isPracticeOnlySession by rememberSaveable { mutableStateOf(false) }
    var returnToStudyFromSettings by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(shouldOpenStudy) {
        if (shouldOpenStudy) {
            showPermissionOnboarding = false
            returnToStudyFromSettings = false
            isPracticeOnlySession = false
            isStudying = true
            onConsumeOpenStudyRequest()
        }
    }

    // Track foreground lifecycle & study session state so review chimes are suppressed while
    // actively studying, and re-sync quietly upon leaving the study screen or backgrounding.
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            StudySessionState.onAppResumed()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    StudySessionState.onAppResumed()
                    homeViewModel.refreshNow()
                    streakPreferences.refresh()
                    SrsNotificationCoordinator.syncAsync(context, isAlarmTrigger = false)
                }

                Lifecycle.Event.ON_PAUSE -> {
                    val wasReviewing = StudySessionState.isReviewingInForeground
                    StudySessionState.onAppPaused()
                    if (wasReviewing) {
                        SrsNotificationCoordinator.syncAsync(context, isAlarmTrigger = false)
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            StudySessionState.onAppPaused()
        }
    }

    // When dueCount transitions from 0 -> > 0 while on Home, reconcile notifications quietly
    // (cancels any expired countdown without spamming chimes).
    var previousDueCount by remember { mutableIntStateOf(homeUiState.dueCount) }
    LaunchedEffect(homeUiState.dueCount) {
        val transitionedToDue = previousDueCount == 0 && homeUiState.dueCount > 0
        previousDueCount = homeUiState.dueCount
        if (transitionedToDue) {
            SrsNotificationCoordinator.syncAsync(context, isAlarmTrigger = false)
        }
    }

    DisposableEffect(isStudying) {
        if (isStudying) {
            StudySessionState.onStudyScreenEntered()
            ReviewNotificationHelper.cancelReviewNotification(context)
        } else {
            StudySessionState.onStudyScreenExited()
        }
        onDispose {
            if (isStudying) {
                StudySessionState.onStudyScreenExited()
                SrsNotificationCoordinator.syncAsync(context, isAlarmTrigger = false)
            }
        }
    }

    if (showPermissionOnboarding) {
        PermissionOnboardingScreen(
            onFinishOnboarding = {
                reminderPreferences.setHasCompletedPermissionOnboarding(true)
                showPermissionOnboarding = false
                val appContext = context.applicationContext
                scope.launch(Dispatchers.IO) {
                    SrsNotificationCoordinator.syncNotificationsAndAlarm(appContext)
                }
            }
        )
        return
    }

    BackHandler(enabled = isStudying || selectedTab != MainTab.DASHBOARD) {
        when {
            isStudying -> {
                ttsManager.stop()
                isStudying = false
                isPracticeOnlySession = false
                streakPreferences.refresh()
            }

            selectedTab == MainTab.SETTINGS && returnToStudyFromSettings -> {
                returnToStudyFromSettings = false
                isStudying = true
            }

            else -> {
                selectedTab = MainTab.DASHBOARD
            }
        }
    }

    if (isStudying) {
        StudyScreen(
            viewModel = studyViewModel,
            isPracticeOnly = isPracticeOnlySession,
            existingWordsByNormalizedKey = homeUiState.wordsByNormalizedKey,
            queuedRelatedNormalizedKeys = homeUiState.queuedRelatedNormalizedKeys,
            onEnqueueRelatedWord = { suggestion ->
                homeViewModel.enqueueRelatedWord(suggestion)
            },
            onEnrichWordWithAi = { existing, onComplete ->
                homeViewModel.enrichExistingWordWithAi(existing, onComplete)
            },
            onSaveEditedWord = { updated, existingConj ->
                homeViewModel.saveManualWord(updated, existingConj)
            },
            onDeleteWord = { wordId ->
                homeViewModel.deleteWord(wordId)
            },
            onNavigateBack = {
                ttsManager.stop()
                isStudying = false
                isPracticeOnlySession = false
                streakPreferences.refresh()
            },
            onOpenAiSettings = {
                ttsManager.stop()
                isStudying = false
                returnToStudyFromSettings = true
                selectedTab = MainTab.SETTINGS
            },
            onSpeakWord = { word, article ->
                ttsManager.speakWord(word = word, article = article)
            },
            onSpeakWordSlow = { word, article ->
                ttsManager.speakWordSlow(word = word, article = article)
            },
            onSpeakSentence = { sentence ->
                ttsManager.speakSentence(sentence)
            }
        )
    } else {
        val colors = AppTheme.colors

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                ItalianBottomNavigationBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        if (tab != MainTab.SETTINGS) {
                            returnToStudyFromSettings = false
                        }
                        selectedTab = tab
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                when (selectedTab) {
                    MainTab.DASHBOARD -> {
                        DashboardScreen(
                            uiState = homeUiState,
                            countdownStateFlow = homeViewModel.countdownState,
                            streakDays = streakState.currentStreak,
                            onStartStudy = {
                                returnToStudyFromSettings = false
                                isPracticeOnlySession = false
                                isStudying = true
                            },
                            onStartQuickPractice = {
                                returnToStudyFromSettings = false
                                isPracticeOnlySession = true
                                isStudying = true
                            },
                            onAddDailyBonusQuota = {
                                homeViewModel.addDailyBonusQuota(ReminderPreferences.DEFAULT_BONUS_QUOTA)
                            },
                            onSelectMemoryLevel = { level ->
                                homeViewModel.filterByMemoryLevel(level)
                                selectedTab = MainTab.NOTEBOOK
                            },
                            onGoToNotebook = {
                                selectedTab = MainTab.NOTEBOOK
                            },
                            onSeedSampleWords = {
                                homeViewModel.seedSampleWords()
                            }
                        )
                    }

                    MainTab.NOTEBOOK -> {
                        HomeScreen(
                            viewModel = homeViewModel,
                            onOpenSettings = {
                                returnToStudyFromSettings = false
                                selectedTab = MainTab.SETTINGS
                            },
                            onSpeakWord = { word, article ->
                                ttsManager.speakWord(word = word, article = article)
                            },
                            onSpeakSentence = { sentence ->
                                ttsManager.speakSentence(sentence)
                            }
                        )
                    }

                    MainTab.SETTINGS -> {
                        SettingsScreen(
                            totalWordsCount = homeUiState.totalCount,
                            dueWordsCount = homeUiState.dueCount,
                            earliestUpcomingReviewAt = homeUiState.nextDailyResetAt
                                ?: homeUiState.earliestUpcomingReviewAt,
                            isTtsReady = isTtsReady,
                            isDarkTheme = isDarkTheme,
                            onToggleDarkTheme = onToggleDarkTheme,
                            reminderPreferences = reminderPreferences,
                            aiConfigPreferences = aiConfigPreferences,
                            onTestAiConnection = onTestAiConnection,
                            onTestTts = { ttsManager.speakSentence("Piacere di conoscerti!") },
                            onSeedSampleWords = {
                                homeViewModel.seedSampleWords()
                                returnToStudyFromSettings = false
                                selectedTab = MainTab.DASHBOARD
                            },
                            showBackButton = returnToStudyFromSettings,
                            onNavigateBack = {
                                returnToStudyFromSettings = false
                                isStudying = true
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ItalianBottomNavigationBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.cardSurface,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Box {
            HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)
            NavigationBar(
                modifier = Modifier.navigationBarsPadding(),
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                MainTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { onSelectTab(tab) },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.primaryGreen,
                            selectedTextColor = colors.primaryGreen,
                            indicatorColor = colors.primaryGreen.copy(alpha = 0.14f),
                            unselectedIconColor = colors.textMuted,
                            unselectedTextColor = colors.textMuted
                        )
                    )
                }
            }
        }
    }
}
