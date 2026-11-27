package com.example.italianlearningapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.ui.preview.SampleData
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

private val PART_OF_SPEECH_OPTIONS = listOf(
    "verbo",
    "sostantivo",
    "aggettivo",
    "avverbio",
    "espressione"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDetailEditSheet(
    existingWord: WordWithDetails?,
    onSpeak: (String, String?) -> Unit,
    onSave: (WordEntity) -> Unit,
    onDelete: ((Long) -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AmoledSurface,
        contentColor = TextPrimary
    ) {
        WordDetailEditSheetContent(
            existingWord = existingWord,
            onSpeak = onSpeak,
            onSave = onSave,
            onDelete = onDelete,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun WordDetailEditSheetContent(
    existingWord: WordWithDetails?,
    onSpeak: (String, String?) -> Unit,
    onSave: (WordEntity) -> Unit,
    onDelete: ((Long) -> Unit)?,
    onDismiss: () -> Unit
) {
    val initialWord = existingWord?.word
    val initialExamples = remember(initialWord?.examplesJson) {
        runCatching {
            GeminiService.defaultJson()
                .decodeFromString<List<BilingualExample>>(initialWord?.examplesJson ?: "[]")
        }.getOrDefault(emptyList())
    }

    var italianWord by remember(initialWord) { mutableStateOf(initialWord?.italianWord.orEmpty()) }
    var article by remember(initialWord) { mutableStateOf(initialWord?.article.orEmpty()) }
    var partOfSpeech by remember(initialWord) {
        mutableStateOf(initialWord?.partOfSpeech ?: "sostantivo")
    }
    var cefrLevel by remember(initialWord) { mutableStateOf(initialWord?.cefrLevel ?: "B1") }
    var meaningVi by remember(initialWord) { mutableStateOf(initialWord?.meaningVi.orEmpty()) }
    var nuanceNote by remember(initialWord) { mutableStateOf(initialWord?.nuanceNote.orEmpty()) }
    var exampleIt by remember(initialExamples) {
        mutableStateOf(initialExamples.firstOrNull()?.italian.orEmpty())
    }
    var exampleVi by remember(initialExamples) {
        mutableStateOf(initialExamples.firstOrNull()?.vietnamese.orEmpty())
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryAccent,
        unfocusedBorderColor = OutlineDark,
        focusedContainerColor = AmoledElevatedSurface,
        unfocusedContainerColor = AmoledElevatedSurface,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = PrimaryAccent,
        unfocusedLabelColor = TextMuted
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (initialWord == null) "Thêm từ thủ công" else "Chi tiết & Chỉnh sửa",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Row {
                if (italianWord.isNotBlank()) {
                    IconButton(onClick = { onSpeak(italianWord, article.ifBlank { null }) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe phát âm",
                            tint = SecondaryAccent
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng",
                        tint = TextMuted
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = article,
                onValueChange = { article = it },
                label = { Text("Mạo từ") },
                placeholder = { Text("il / l'") },
                singleLine = true,
                colors = textFieldColors,
                modifier = Modifier.width(108.dp)
            )
            OutlinedTextField(
                value = italianWord,
                onValueChange = { italianWord = it },
                label = { Text("Từ tiếng Ý *") },
                singleLine = true,
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        // Part of speech selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Từ loại",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PART_OF_SPEECH_OPTIONS.take(3).forEach { pos ->
                    FilterChip(
                        selected = partOfSpeech == pos,
                        onClick = { partOfSpeech = pos },
                        label = { Text(pos, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryAccent.copy(alpha = 0.2f),
                            selectedLabelColor = PrimaryAccent
                        )
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PART_OF_SPEECH_OPTIONS.drop(3).forEach { pos ->
                    FilterChip(
                        selected = partOfSpeech == pos,
                        onClick = { partOfSpeech = pos },
                        label = { Text(pos, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryAccent.copy(alpha = 0.2f),
                            selectedLabelColor = PrimaryAccent
                        )
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = cefrLevel,
                onValueChange = { cefrLevel = it.uppercase().take(2) },
                label = { Text("CEFR") },
                singleLine = true,
                colors = textFieldColors,
                modifier = Modifier.width(96.dp)
            )
            OutlinedTextField(
                value = meaningVi,
                onValueChange = { meaningVi = it },
                label = { Text("Nghĩa tiếng Việt *") },
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = nuanceNote,
            onValueChange = { nuanceNote = it },
            label = { Text("Sắc thái & Ghi chú ngữ pháp") },
            minLines = 2,
            maxLines = 4,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        Surface(
            color = AmoledElevatedSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, OutlineDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Ví dụ minh họa",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = exampleIt,
                    onValueChange = { exampleIt = it },
                    label = { Text("Câu tiếng Ý") },
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = exampleVi,
                    onValueChange = { exampleVi = it },
                    label = { Text("Dịch tiếng Việt") },
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (initialWord != null && onDelete != null) {
                OutlinedButton(
                    onClick = { onDelete(initialWord.id) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorAgain),
                    border = BorderStroke(1.dp, ErrorAgain.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Xóa từ",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xóa")
                }
            }

            Button(
                onClick = {
                    val updatedExamples = buildList {
                        if (exampleIt.isNotBlank()) {
                            add(
                                BilingualExample(
                                    italian = exampleIt.trim(),
                                    vietnamese = exampleVi.trim()
                                )
                            )
                        }
                        if (initialExamples.size > 1) {
                            addAll(initialExamples.drop(1))
                        }
                    }
                    val jsonString = GeminiService.defaultJson().encodeToString(updatedExamples)
                    val entity = WordEntity(
                        id = initialWord?.id ?: 0L,
                        italianWord = italianWord.trim(),
                        article = article.trim().ifBlank { null },
                        partOfSpeech = partOfSpeech,
                        cefrLevel = cefrLevel.trim().ifBlank { "B1" },
                        meaningVi = meaningVi.trim(),
                        nuanceNote = nuanceNote.trim(),
                        examplesJson = jsonString,
                        createdAt = initialWord?.createdAt ?: System.currentTimeMillis()
                    )
                    onSave(entity)
                },
                enabled = italianWord.isNotBlank() && meaningVi.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryAccent,
                    contentColor = Color(0xFF052E16)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (initialWord == null) "Lưu từ mới" else "Cập nhật")
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121212, widthDp = 412)
@Composable
private fun WordDetailEditSheetPreview() {
    ItalianLearningAppTheme {
        WordDetailEditSheetContent(
            existingWord = SampleData.abitudineWord,
            onSpeak = { _, _ -> },
            onSave = {},
            onDelete = {},
            onDismiss = {}
        )
    }
}
