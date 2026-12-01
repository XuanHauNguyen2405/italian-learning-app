package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.practice.StudyMode

class AppViewModelFactory(
    private val repository: WordRepository,
    private val streakPreferences: StudyStreakPreferences,
    private val autoAddLemmaProvider: () -> Boolean = { true },
    private val studyModeProvider: () -> StudyMode = { StudyMode.MIXED },
    private val onStudyModeChanged: (StudyMode) -> Unit = {}
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> {
                HomeViewModel(
                    repository = repository,
                    autoAddLemmaProvider = autoAddLemmaProvider
                ) as T
            }
            modelClass.isAssignableFrom(StudyViewModel::class.java) -> {
                StudyViewModel(
                    repository = repository,
                    streakPreferences = streakPreferences,
                    studyModeProvider = studyModeProvider,
                    onStudyModeChanged = onStudyModeChanged
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
