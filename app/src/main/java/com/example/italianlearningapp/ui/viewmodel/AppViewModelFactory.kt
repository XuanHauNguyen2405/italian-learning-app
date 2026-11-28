package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.repository.WordRepository

class AppViewModelFactory(
    private val repository: WordRepository,
    private val streakPreferences: StudyStreakPreferences,
    private val autoAddLemmaProvider: () -> Boolean = { true }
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
                StudyViewModel(repository, streakPreferences) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
