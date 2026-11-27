package com.example.italianlearningapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.ReminderScheduler
import com.example.italianlearningapp.notification.ReviewNotificationHelper
import com.example.italianlearningapp.ui.home.HomeScreen
import com.example.italianlearningapp.ui.settings.SettingsScreen
import com.example.italianlearningapp.ui.study.StudyScreen
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.viewmodel.AppViewModelFactory
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import com.example.italianlearningapp.ui.viewmodel.StudyViewModel
import com.example.italianlearningapp.util.rememberItalianTtsManager

private enum class AppDestination {
    HOME,
    STUDY,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ReviewNotificationHelper.createNotificationChannel(applicationContext)
        ReminderScheduler.scheduleAllReminders(applicationContext)

        val repository = WordRepository(
            wordDao = AppDatabase.getInstance(applicationContext).wordDao(),
            geminiService = GeminiService()
        )
        val viewModelFactory = AppViewModelFactory(repository)

        setContent {
            ItalianLearningAppTheme {
                ItalianLearningAppRoot(viewModelFactory = viewModelFactory)
            }
        }
    }
}

@Composable
private fun ItalianLearningAppRoot(
    viewModelFactory: AppViewModelFactory
) {
    val context = LocalContext.current
    val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
    val studyViewModel: StudyViewModel = viewModel(factory = viewModelFactory)
    val ttsManager = rememberItalianTtsManager()
    val reminderPreferences = remember(context) { ReminderPreferences(context) }

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }

    BackHandler(enabled = currentDestination != AppDestination.HOME) {
        ttsManager.stop()
        currentDestination = AppDestination.HOME
    }

    when (currentDestination) {
        AppDestination.HOME -> {
            HomeScreen(
                viewModel = homeViewModel,
                onStartStudy = { currentDestination = AppDestination.STUDY },
                onOpenSettings = { currentDestination = AppDestination.SETTINGS },
                onSpeakWord = { word, article ->
                    ttsManager.speakWord(word = word, article = article)
                }
            )
        }

        AppDestination.STUDY -> {
            StudyScreen(
                viewModel = studyViewModel,
                onNavigateBack = {
                    ttsManager.stop()
                    currentDestination = AppDestination.HOME
                },
                onSpeakWord = { word, article ->
                    ttsManager.speakWord(word = word, article = article)
                },
                onSpeakSentence = { sentence ->
                    ttsManager.speakSentence(sentence)
                }
            )
        }

        AppDestination.SETTINGS -> {
            val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()
            val isTtsReady by ttsManager.isReady.collectAsStateWithLifecycle()

            SettingsScreen(
                totalWordsCount = homeUiState.totalCount,
                dueWordsCount = homeUiState.dueCount,
                isTtsReady = isTtsReady,
                reminderPreferences = reminderPreferences,
                onTestTts = { ttsManager.speakSentence("Piacere di conoscerti!") },
                onSeedSampleWords = {
                    homeViewModel.seedSampleWords()
                    currentDestination = AppDestination.HOME
                },
                onNavigateBack = { currentDestination = AppDestination.HOME }
            )
        }
    }
}