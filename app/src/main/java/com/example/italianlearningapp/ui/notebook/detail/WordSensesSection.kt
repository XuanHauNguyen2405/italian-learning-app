package com.example.italianlearningapp.ui.notebook.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.ui.components.GroupedWordSensesSection
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.SoftPurple

@Composable
internal fun WordSensesSection(
    senses: List<WordSense>,
    isEditingSenses: Boolean,
    hasExistingWord: Boolean,
    italianWord: String,
    lemma: String,
    partOfSpeech: String,
    textFieldColors: TextFieldColors,
    onToggleEditing: () -> Unit,
    onSensesChange: (List<WordSense>) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    val colors = AppTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "📚 Các trường nghĩa từ điển (${senses.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                if (lemma.isNotBlank() && !lemma.equals(italianWord, ignoreCase = true)) {
                    Text(
                        text = "Bao gồm cả nghĩa của từ gốc \"$lemma\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftPurple
                    )
                }
            }
            TextButton(onClick = onToggleEditing) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isEditingSenses) "Xem gọn" else "Chỉnh sửa",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (senses.isEmpty() && !isEditingSenses) {
            Surface(
                color = colors.elevatedSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (hasExistingWord) {
                        "Chưa có dữ liệu đa trường nghĩa. Bấm nút \"✨ Cập nhật đủ trường nghĩa (Từ điển + AI)\" ở trên để tự động bổ sung từ Wiktionary + AI mà không mất tiến độ SRS."
                    } else {
                        "Chưa có trường nghĩa chi tiết. Bấm \"Chỉnh sửa\" để tự thêm hoặc tạo từ bằng AI."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else if (!isEditingSenses) {
            GroupedWordSensesSection(
                senses = senses,
                onSpeakSentence = onSpeakSentence
            )
        } else {
            senses.forEachIndexed { index, sense ->
                EditableWordSenseCard(
                    index = index,
                    sense = sense,
                    textFieldColors = textFieldColors,
                    onUpdate = { updatedSense ->
                        onSensesChange(senses.toMutableList().apply { set(index, updatedSense) })
                    },
                    onRemove = {
                        onSensesChange(senses.toMutableList().apply { removeAt(index) })
                    }
                )
            }

            OutlinedButton(
                onClick = {
                    onSensesChange(
                        senses + WordSense(
                            partOfSpeech = partOfSpeech,
                            meaningVi = ""
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.skyBlue.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Thêm trường nghĩa mới", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditableWordSenseCard(
    index: Int,
    sense: WordSense,
    textFieldColors: TextFieldColors,
    onUpdate: (WordSense) -> Unit,
    onRemove: () -> Unit
) {
    val colors = AppTheme.colors
    var collocationsText by remember(index, sense.collocations) {
        mutableStateOf(sense.collocations.joinToString(", "))
    }
    var synonymsText by remember(index, sense.synonyms) {
        mutableStateOf(sense.synonyms.joinToString(", "))
    }

    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trường nghĩa #${index + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Xóa trường nghĩa",
                        tint = colors.coralRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PART_OF_SPEECH_OPTIONS.forEach { pos ->
                    val selected = sense.partOfSpeech.equals(pos, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdate(sense.copy(partOfSpeech = pos)) },
                        label = { Text(pos, style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }

            OutlinedTextField(
                value = sense.meaningVi,
                onValueChange = { onUpdate(sense.copy(meaningVi = it)) },
                label = { Text("Nghĩa tiếng Việt *") },
                shape = RoundedCornerShape(14.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sense.usageContext,
                onValueChange = { onUpdate(sense.copy(usageContext = it)) },
                label = { Text("Ngữ cảnh sử dụng") },
                placeholder = { Text("VD: Địa điểm đông người, Học tập...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = collocationsText,
                onValueChange = { text ->
                    collocationsText = text
                    onUpdate(
                        sense.copy(
                            collocations = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        )
                    )
                },
                label = { Text("Cụm từ đi kèm (ngăn cách dấu phẩy)") },
                shape = RoundedCornerShape(14.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = synonymsText,
                onValueChange = { text ->
                    synonymsText = text
                    onUpdate(
                        sense.copy(
                            synonyms = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        )
                    )
                },
                label = { Text("Từ đồng nghĩa (ngăn cách dấu phẩy)") },
                shape = RoundedCornerShape(14.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sense.exampleIt,
                onValueChange = { onUpdate(sense.copy(exampleIt = it)) },
                label = { Text("Ví dụ tiếng Ý") },
                shape = RoundedCornerShape(14.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sense.exampleVi,
                onValueChange = { onUpdate(sense.copy(exampleVi = it)) },
                label = { Text("Dịch ví dụ tiếng Việt") },
                shape = RoundedCornerShape(14.dp),
                colors = textFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
