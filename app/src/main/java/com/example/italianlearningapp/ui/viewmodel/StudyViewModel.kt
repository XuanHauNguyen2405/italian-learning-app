package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudyUiState(
    val isLoading: Boolean = true,
    val dueQueue: List<WordWithDetails> = emptyList(),
    val initialTotalCount: Int = 0,
    val completedCount: Int = 0,
    val isFlipped: Boolean = false,
    val intervalPreviews: Map<ReviewRating, String> = emptyMap(),
    val showConjugationSheet: Boolean = false,
    val showAiDialog: Boolean = false,
    val aiQuestion: String = "",
    val aiAnswer: String? = null,
    val aiError: String? = null,
    val isAskingAi: Boolean = false
) {
    val currentWord: WordWithDetails?
        get() = dueQueue.firstOrNull()
}

class StudyViewModel(
    private val repository: WordRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StudyUiState())
    val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

    fun startSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val now = System.currentTimeMillis()
            val dueWords = repository.getDueWordsOnce(now)
            val firstPreviews = dueWords.firstOrNull()?.let {
                SrsScheduler.previewIntervals(it.srsProgress, now)
            }.orEmpty()

            _uiState.value = StudyUiState(
                isLoading = false,
                dueQueue = dueWords,
                initialTotalCount = dueWords.size,
                completedCount = 0,
                isFlipped = false,
                intervalPreviews = firstPreviews
            )
        }
    }

    fun flipCard() {
        _uiState.update { state ->
            if (state.currentWord == null) state else state.copy(isFlipped = !state.isFlipped)
        }
    }

    fun rateCurrentCard(rating: ReviewRating) {
        val current = _uiState.value.currentWord ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val updatedProgress = repository.recordReview(
                progress = current.srsProgress,
                rating = rating,
                now = now
            )

            _uiState.update { state ->
                val remaining = state.dueQueue.drop(1)
                val nextQueue = if (rating == ReviewRating.AGAIN && remaining.isNotEmpty()) {
                    // Re-queue lapsed card at the end of this session if user wants immediate reinforcement,
                    // or keep only cards due now. Keeping updatedProgress in queue end is optional;
                    // dropping from dueQueue matches Room's `nextReviewAt = now + 10m` due filter cleanly.
                    remaining
                } else {
                    remaining
                }
                val nextPreviews = nextQueue.firstOrNull()?.let {
                    SrsScheduler.previewIntervals(it.srsProgress, now)
                }.orEmpty()

                state.copy(
                    dueQueue = nextQueue,
                    completedCount = state.completedCount + 1,
                    isFlipped = false,
                    intervalPreviews = nextPreviews,
                    showConjugationSheet = false,
                    showAiDialog = false,
                    aiQuestion = "",
                    aiAnswer = null,
                    aiError = null,
                    isAskingAi = false
                )
            }
            // Reference updatedProgress to avoid unused warning if needed
            updatedProgress.wordId
        }
    }

    fun openConjugationSheet() {
        _uiState.update { it.copy(showConjugationSheet = true) }
    }

    fun closeConjugationSheet() {
        _uiState.update { it.copy(showConjugationSheet = false) }
    }

    fun openAiDialog() {
        _uiState.update {
            it.copy(
                showAiDialog = true,
                aiError = null
            )
        }
    }

    fun closeAiDialog() {
        _uiState.update {
            it.copy(
                showAiDialog = false,
                isAskingAi = false
            )
        }
    }

    fun onAiQuestionChange(question: String) {
        _uiState.update { it.copy(aiQuestion = question, aiError = null) }
    }

    fun submitAiQuestion(presetQuestion: String? = null) {
        val state = _uiState.value
        val current = state.currentWord ?: return
        val questionToAsk = (presetQuestion ?: state.aiQuestion).trim()
        if (questionToAsk.isEmpty() || state.isAskingAi) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiQuestion = questionToAsk,
                    isAskingAi = true,
                    aiError = null
                )
            }

            val result = repository.askAiAboutWord(
                word = current.word.italianWord,
                contextMeaning = current.word.meaningVi,
                question = questionToAsk
            )

            result.onSuccess { answer ->
                _uiState.update {
                    it.copy(
                        isAskingAi = false,
                        aiAnswer = answer,
                        aiError = null
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAskingAi = false,
                        aiError = error.message ?: "Không thể kết nối Gemini AI."
                    )
                }
            }
        }
    }
}
