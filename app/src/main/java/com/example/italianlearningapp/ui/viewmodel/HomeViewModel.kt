package com.example.italianlearningapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.ui.preview.SampleData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val searchQuery: String = "",
    val quickAddInput: String = "",
    val isGeneratingWord: Boolean = false,
    val words: List<WordWithDetails> = emptyList(),
    val totalCount: Int = 0,
    val dueCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: WordRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _quickAddInput = MutableStateFlow("")
    private val _isGeneratingWord = MutableStateFlow(false)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val filteredWordsFlow = _searchQuery.flatMapLatest { query ->
        repository.searchWords(query)
    }

    private val allWordsFlow = repository.getAllWords()

    val uiState: StateFlow<HomeUiState> = combine(
        _searchQuery,
        _quickAddInput,
        _isGeneratingWord,
        filteredWordsFlow,
        allWordsFlow
    ) { searchQuery, quickAddInput, isGenerating, filteredWords, allWords ->
        val now = System.currentTimeMillis()
        HomeUiState(
            searchQuery = searchQuery,
            quickAddInput = quickAddInput,
            isGeneratingWord = isGenerating,
            words = filteredWords,
            totalCount = allWords.size,
            dueCount = allWords.count { it.srsProgress.nextReviewAt <= now }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onQuickAddInputChange(input: String) {
        _quickAddInput.value = input
    }

    fun generateWordWithAi() {
        val rawInput = _quickAddInput.value.trim()
        if (rawInput.isEmpty() || _isGeneratingWord.value) return

        viewModelScope.launch {
            _isGeneratingWord.value = true
            val result = repository.addWordWithAi(rawInput)
            _isGeneratingWord.value = false

            result.onSuccess {
                _quickAddInput.value = ""
                _snackbarEvents.emit("Đã tạo flashcard cho \"$rawInput\"!")
            }.onFailure { error ->
                _snackbarEvents.emit(toFriendlyVietnameseError(error))
            }
        }
    }

    fun saveManualWord(word: WordEntity) {
        viewModelScope.launch {
            if (word.id == 0L) {
                repository.addManualWord(word)
                _snackbarEvents.emit("Đã thêm \"${word.italianWord}\".")
            } else {
                repository.updateWord(word)
                _snackbarEvents.emit("Đã cập nhật \"${word.italianWord}\".")
            }
        }
    }

    fun deleteWord(wordId: Long) {
        viewModelScope.launch {
            repository.deleteWord(wordId)
            _snackbarEvents.emit("Đã xóa từ khỏi danh sách.")
        }
    }

    fun seedSampleWords() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            SampleData.sampleWordList.forEachIndexed { index, sample ->
                val wordCopy = sample.word.copy(
                    id = 0L,
                    createdAt = now - index * 1_000L
                )
                val conjugationCopy = sample.verbConjugation?.copy(wordId = 0L)
                repository.addManualWord(
                    word = wordCopy,
                    verbConjugation = conjugationCopy,
                    initialNextReviewAt = now
                )
            }
            _snackbarEvents.emit("Đã thêm 3 từ mẫu B1–B2 để học thử!")
        }
    }

    private fun toFriendlyVietnameseError(error: Throwable): String {
        val message = error.message.orEmpty()
        return when {
            message.contains("AI_API_KEY", ignoreCase = true) ||
                message.contains("GEMINI_API_KEY", ignoreCase = true) ->
                "Chưa có AI_API_KEY trong local.properties. Hãy thêm key hoặc dùng nút + để tạo thủ công."
            message.contains("Unable to resolve host", ignoreCase = true) ||
                message.contains("Failed to connect", ignoreCase = true) ||
                message.contains("timeout", ignoreCase = true) ->
                "Không thể kết nối mạng tới Gemini. Vui lòng kiểm tra Wi-Fi/4G và thử lại."
            else ->
                "Không thể tạo từ bằng AI: ${message.ifBlank { "Lỗi không xác định" }}"
        }
    }
}
