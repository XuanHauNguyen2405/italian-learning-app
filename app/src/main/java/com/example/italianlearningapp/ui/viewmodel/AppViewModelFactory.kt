package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.italianlearningapp.audio.AudioReviewSpeaker
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.ui.audio.AudioReviewViewModel

class AppViewModelFactory(
    private val repository: WordRepository,
    private val streakPreferences: StudyStreakPreferences,
    private val reminderPreferences: ReminderPreferences? = null,
    private val autoAddLemmaProvider: () -> Boolean = { true },
    private val onDailyQuotaChanged: () -> Unit = {},
    private val studyModeProvider: () -> StudyMode = { StudyMode.MIXED },
    private val onStudyModeChanged: (StudyMode) -> Unit = {},
    private val audioReviewSpeakerFactory: (() -> AudioReviewSpeaker)? = null
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> {
                HomeViewModel(
                    repository = repository,
                    reminderPreferences = reminderPreferences,
                    autoAddLemmaProvider = autoAddLemmaProvider,
                    onDailyQuotaChanged = onDailyQuotaChanged
                ) as T
            }
            modelClass.isAssignableFrom(StudyViewModel::class.java) -> {
                StudyViewModel(
                    repository = repository,
                    streakPreferences = streakPreferences,
                    reminderPreferences = reminderPreferences,
                    studyModeProvider = studyModeProvider,
                    onStudyModeChanged = onStudyModeChanged
                ) as T
            }
            modelClass.isAssignableFrom(AudioReviewViewModel::class.java) -> {
                val speaker = requireNotNull(audioReviewSpeakerFactory) {
                    "audioReviewSpeakerFactory must be provided to instantiate AudioReviewViewModel"
                }.invoke()
                AudioReviewViewModel(
                    repository = repository,
                    speaker = speaker,
                    reminderPreferences = reminderPreferences
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
