package com.example.italianlearningapp.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.italianlearningapp.data.backup.BackupManager
import com.example.italianlearningapp.data.backup.BackupPreview
import com.example.italianlearningapp.data.backup.RestoreMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream

data class BackupRestoreUiState(
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val pendingPreview: BackupPreview? = null,
    val restorePreferencesChecked: Boolean = true,
    val showReplaceConfirmDialog: Boolean = false,
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val backupManager: BackupManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupRestoreUiState())
    val uiState: StateFlow<BackupRestoreUiState> = _uiState.asStateFlow()

    fun exportToStream(streamProvider: () -> OutputStream?) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Đang xuất bản sao lưu...") }
            val result = try {
                val stream = streamProvider()
                    ?: return@launch _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            feedbackMessage = "Không thể mở vị trí tệp để lưu bản sao lưu."
                        )
                    }
                stream.use { output -> backupManager.exportBackup(output) }
            } catch (e: Exception) {
                Result.failure(e)
            }
            _uiState.update { state ->
                val message = result.fold(
                    onSuccess = { summary ->
                        "Đã sao lưu ${summary.wordsCount} từ thành công"
                    },
                    onFailure = { error ->
                        error.message ?: "Sao lưu thất bại. Vui lòng thử lại."
                    }
                )
                state.copy(
                    isBusy = false,
                    busyLabel = "",
                    feedbackMessage = message
                )
            }
        }
    }

    fun inspectFromStream(streamProvider: () -> InputStream?) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyLabel = "Đang đọc và kiểm tra tệp...") }
            val result = try {
                val stream = streamProvider()
                    ?: return@launch _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyLabel = "",
                            feedbackMessage = "Không thể mở tệp sao lưu đã chọn."
                        )
                    }
                stream.use { input -> backupManager.inspectBackup(input) }
            } catch (e: Exception) {
                Result.failure(e)
            }
            _uiState.update { state ->
                result.fold(
                    onSuccess = { preview ->
                        state.copy(
                            isBusy = false,
                            busyLabel = "",
                            pendingPreview = preview,
                            restorePreferencesChecked = preview.hasPreferences,
                            showReplaceConfirmDialog = false
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            isBusy = false,
                            busyLabel = "",
                            feedbackMessage = error.message ?: "Tệp sao lưu không hợp lệ."
                        )
                    }
                )
            }
        }
    }

    fun toggleRestorePreferences(checked: Boolean) {
        _uiState.update { it.copy(restorePreferencesChecked = checked) }
    }

    fun dismissPreview() {
        if (_uiState.value.isBusy) return
        _uiState.update {
            it.copy(
                pendingPreview = null,
                showReplaceConfirmDialog = false
            )
        }
    }

    fun requestReplaceConfirmation() {
        if (_uiState.value.isBusy || _uiState.value.pendingPreview == null) return
        _uiState.update { it.copy(showReplaceConfirmDialog = true) }
    }

    fun dismissReplaceConfirmation() {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(showReplaceConfirmDialog = false) }
    }

    fun confirmImport(mode: RestoreMode) {
        val state = _uiState.value
        val preview = state.pendingPreview ?: return
        if (state.isBusy) return

        viewModelScope.launch {
            val busyText = if (mode == RestoreMode.MERGE) {
                "Đang gộp dữ liệu an toàn..."
            } else {
                "Đang khôi phục toàn bộ dữ liệu..."
            }
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyLabel = busyText,
                    showReplaceConfirmDialog = false
                )
            }
            val result = backupManager.importBackup(
                payload = preview.payload,
                mode = mode,
                restorePreferences = preview.hasPreferences && state.restorePreferencesChecked
            )
            _uiState.update { current ->
                val message = result.fold(
                    onSuccess = { summary ->
                        when (summary.mode) {
                            RestoreMode.MERGE ->
                                "Đã gộp thêm ${summary.insertedWordsCount} từ mới, cập nhật ${summary.updatedSrsCount} tiến độ SRS"

                            RestoreMode.REPLACE_ALL ->
                                "Đã khôi phục toàn bộ ${summary.insertedWordsCount} từ vựng thành công"
                        }
                    },
                    onFailure = { error ->
                        error.message ?: "Khôi phục thất bại. Dữ liệu hiện tại được giữ nguyên."
                    }
                )
                current.copy(
                    isBusy = false,
                    busyLabel = "",
                    pendingPreview = if (result.isSuccess) null else current.pendingPreview,
                    showReplaceConfirmDialog = false,
                    feedbackMessage = message
                )
            }
        }
    }

    fun consumeFeedbackMessage() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun suggestedBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        return BackupManager.defaultBackupFileName(nowMillis)
    }
}
