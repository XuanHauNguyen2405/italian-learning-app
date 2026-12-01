package com.example.italianlearningapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.availableTenseCount
import com.example.italianlearningapp.domain.conjugationVerbTitle
import com.example.italianlearningapp.domain.hasConjugation
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.SoftPurple
import com.example.italianlearningapp.util.ItalianWordFormatter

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
    onSpeakSentence: (String) -> Unit = { onSpeak(it, null) },
    onEnrichWithAi: (() -> Unit)? = null,
    isEnrichingWithAi: Boolean = false,
    existingWordsByNormalizedKey: Map<String, WordWithDetails> = emptyMap(),
    queuedRelatedNormalizedKeys: Set<String> = emptySet(),
    onOpenRelatedWord: ((WordWithDetails) -> Unit)? = null,
    onEnqueueRelatedWord: ((RelatedWordSuggestion) -> Unit)? = null,
    onSave: (WordEntity) -> Unit,
    onDelete: ((Long) -> Unit)?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AppTheme.colors
    var showConjugationSheet by remember(existingWord?.word?.id) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        WordDetailEditSheetContent(
            existingWord = existingWord,
            onSpeak = onSpeak,
            onSpeakSentence = onSpeakSentence,
            onEnrichWithAi = onEnrichWithAi,
            isEnrichingWithAi = isEnrichingWithAi,
            onOpenConjugation = { showConjugationSheet = true },
            existingWordsByNormalizedKey = existingWordsByNormalizedKey,
            queuedRelatedNormalizedKeys = queuedRelatedNormalizedKeys,
            onOpenRelatedWord = onOpenRelatedWord,
            onEnqueueRelatedWord = onEnqueueRelatedWord,
            onSave = onSave,
            onDelete = onDelete,
            onDismiss = onDismiss
        )
    }

    val verbConjugation = existingWord?.verbConjugation
    if (showConjugationSheet && verbConjugation != null && existingWord.hasConjugation()) {
        ConjugationBottomSheet(
            infinitive = existingWord.word.conjugationVerbTitle(),
            conjugation = verbConjugation,
            onSpeak = onSpeakSentence,
            onDismiss = { showConjugationSheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordDetailEditSheetContent(
    existingWord: WordWithDetails?,
    onSpeak: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit = { onSpeak(it, null) },
    onEnrichWithAi: (() -> Unit)? = null,
    isEnrichingWithAi: Boolean = false,
    onOpenConjugation: () -> Unit = {},
    existingWordsByNormalizedKey: Map<String, WordWithDetails> = emptyMap(),
    queuedRelatedNormalizedKeys: Set<String> = emptySet(),
    onOpenRelatedWord: ((WordWithDetails) -> Unit)? = null,
    onEnqueueRelatedWord: ((RelatedWordSuggestion) -> Unit)? = null,
    onSave: (WordEntity) -> Unit,
    onDelete: ((Long) -> Unit)?,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val initialWord = existingWord?.word
    val initialExamples = remember(initialWord?.examplesJson) {
        runCatching {
            GeminiService.defaultJson()
                .decodeFromString<List<BilingualExample>>(initialWord?.examplesJson ?: "[]")
        }.getOrDefault(emptyList())
    }
    val initialSenses = remember(initialWord?.sensesJson) {
        runCatching {
            GeminiService.defaultJson()
                .decodeFromString<List<WordSense>>(initialWord?.sensesJson ?: "[]")
        }.getOrDefault(emptyList())
    }
    val initialRelatedWords = remember(initialWord?.relatedWordsJson) {
        runCatching {
            GeminiService.defaultJson()
                .decodeFromString<List<RelatedWordSuggestion>>(initialWord?.relatedWordsJson ?: "[]")
        }.getOrDefault(emptyList())
    }
    val initialPrepositionGuide = remember(initialWord?.prepositionGuideJson) {
        decodePrepositionGuideOrNull(initialWord?.prepositionGuideJson.orEmpty())
    }

    val (initialCleanArticle, initialCleanWord) = remember(initialWord) {
        if (initialWord == null) {
            null to ""
        } else {
            ItalianWordFormatter.normalizeWordAndArticle(
                rawWord = initialWord.italianWord,
                rawArticle = initialWord.article
            )
        }
    }
    var italianWord by remember(initialWord) { mutableStateOf(initialCleanWord) }
    var article by remember(initialWord) { mutableStateOf(initialCleanArticle.orEmpty()) }
    var lemma by remember(initialWord) { mutableStateOf(initialWord?.lemma.orEmpty()) }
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
    var senses by remember(initialSenses) { mutableStateOf(initialSenses) }
    var isEditingSenses by remember(initialWord?.id) { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.primaryGreen,
        unfocusedBorderColor = colors.cardBorder,
        focusedContainerColor = colors.elevatedSurface,
        unfocusedContainerColor = colors.elevatedSurface,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.primaryGreen,
        unfocusedLabelColor = colors.textMuted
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
        val formattedHeaderWord = remember(article, italianWord) {
            if (italianWord.isBlank()) {
                ""
            } else {
                ItalianWordFormatter.formatWithArticle(
                    article = article.ifBlank { null },
                    word = italianWord
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (initialWord == null) "Thêm từ thủ công" else "Chi tiết & Chỉnh sửa",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (formattedHeaderWord.isNotBlank()) {
                    Text(
                        text = formattedHeaderWord,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryGreen
                    )
                }
            }
            Row {
                if (italianWord.isNotBlank()) {
                    IconButton(onClick = { onSpeak(italianWord, article.ifBlank { null }) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe phát âm",
                            tint = colors.skyBlue
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng",
                        tint = colors.textMuted
                    )
                }
            }
        }

        // One-tap Wiktionary + AI multi-sense enrichment for already-saved words (preserves SRS progress)
        if (initialWord != null && onEnrichWithAi != null) {
            ChunkyButton(
                onClick = onEnrichWithAi,
                enabled = !isEnrichingWithAi,
                containerColor = colors.skyBlue,
                depthColor = colors.skyBlueDepth,
                contentColor = Color.White,
                minHeight = 46.dp,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isEnrichingWithAi) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Đang tra Wiktionary & cập nhật trường nghĩa...",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "✨ Cập nhật đủ trường nghĩa (Từ điển + AI)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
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
                shape = RoundedCornerShape(16.dp),
                colors = textFieldColors,
                modifier = Modifier.width(108.dp)
            )
            OutlinedTextField(
                value = italianWord,
                onValueChange = { italianWord = it },
                label = { Text("Từ tiếng Ý *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = lemma,
            onValueChange = { lemma = it },
            label = { Text("Từ gốc (lemma, nếu là dạng biến đổi)") },
            placeholder = { Text("VD: frequentare (khi từ là frequentata)") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        // Part of speech selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Từ loại chính",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PART_OF_SPEECH_OPTIONS.forEach { pos ->
                    val selected = partOfSpeech == pos
                    FilterChip(
                        selected = selected,
                        onClick = { partOfSpeech = pos },
                        label = { Text(pos, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.elevatedSurface,
                            labelColor = colors.textSecondary,
                            selectedContainerColor = colors.primaryGreen.copy(alpha = 0.16f),
                            selectedLabelColor = colors.primaryGreen
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.cardBorder,
                            selectedBorderColor = colors.primaryGreen.copy(alpha = 0.5f)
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
                shape = RoundedCornerShape(16.dp),
                colors = textFieldColors,
                modifier = Modifier.width(96.dp)
            )
            OutlinedTextField(
                value = meaningVi,
                onValueChange = { meaningVi = it },
                label = { Text("Nghĩa tóm tắt tiếng Việt *") },
                shape = RoundedCornerShape(16.dp),
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        // Gender & Plural Forms Card (2×2 grid with TTS speaker icons)
        val resolvedGenderForms = remember(
            initialWord?.genderFormsJson,
            italianWord,
            article,
            partOfSpeech
        ) {
            val previewEntity = WordEntity(
                id = initialWord?.id ?: 0L,
                italianWord = italianWord,
                article = article.ifBlank { null },
                partOfSpeech = partOfSpeech,
                meaningVi = meaningVi,
                genderFormsJson = initialWord?.genderFormsJson.orEmpty()
            )
            resolveGenderForms(previewEntity)
        }
        if (resolvedGenderForms != null) {
            GenderFormsDetailCard(
                genderForms = resolvedGenderForms,
                onSpeakForm = { form -> onSpeak(form, null) }
            )
        }

        // Verb Conjugation Section (shown whenever word has conjugation data or POS is "verbo")
        val hasValidConjugation = remember(existingWord) {
            existingWord?.hasConjugation() == true
        }
        val showConjugationSection = hasValidConjugation ||
            partOfSpeech.equals("verbo", ignoreCase = true)
        if (showConjugationSection) {
            val verbTitle = lemma.trim()
                .takeIf { it.isNotEmpty() && !it.equals(italianWord.trim(), ignoreCase = true) }
                ?: italianWord.trim().ifEmpty { "động từ" }
            val tenseCount = remember(existingWord?.verbConjugation) {
                existingWord?.verbConjugation?.availableTenseCount() ?: 0
            }
            val cardBg = if (colors.isDark) {
                colors.skyBlue.copy(alpha = 0.14f)
            } else {
                Color(0xFFE8F7FE)
            }

            Surface(
                color = cardBg,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.2.dp, colors.skyBlue.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "📖 Bảng chia động từ ($verbTitle)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    if (hasValidConjugation) {
                        val aux = existingWord?.verbConjugation?.auxiliaryVerb?.trim().orEmpty()
                        val summary = if (aux.isNotEmpty()) {
                            "$tenseCount thì • 6 ngôi • trợ ĐT: $aux"
                        } else {
                            "$tenseCount thì • 6 ngôi"
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        ChunkyButton(
                            onClick = onOpenConjugation,
                            containerColor = colors.skyBlue,
                            depthColor = colors.skyBlueDepth,
                            contentColor = Color.White,
                            minHeight = 44.dp,
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Xem bảng chia động từ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    } else {
                        Text(
                            text = "Chưa có bảng chia động từ",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        if (initialWord != null && onEnrichWithAi != null) {
                            ChunkyButton(
                                onClick = onEnrichWithAi,
                                enabled = !isEnrichingWithAi,
                                containerColor = colors.skyBlue,
                                depthColor = colors.skyBlueDepth,
                                contentColor = Color.White,
                                minHeight = 44.dp,
                                cornerRadius = 14.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isEnrichingWithAi) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Đang tạo bằng AI...",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Text(
                                        text = "✨ Tạo bằng AI",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = nuanceNote,
            onValueChange = { nuanceNote = it },
            label = { Text("Sắc thái & Ghi chú ngữ pháp") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth()
        )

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
                Text(
                    text = "Ví dụ minh họa chính",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                OutlinedTextField(
                    value = exampleIt,
                    onValueChange = { exampleIt = it },
                    label = { Text("Câu tiếng Ý") },
                    shape = RoundedCornerShape(14.dp),
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = exampleVi,
                    onValueChange = { exampleVi = it },
                    label = { Text("Dịch tiếng Việt") },
                    shape = RoundedCornerShape(14.dp),
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        HorizontalDivider(color = colors.cardBorder)

        // Full Dictionary Multi-Sense section (View grouped by POS + toggleable Editor)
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
                TextButton(
                    onClick = { isEditingSenses = !isEditingSenses }
                ) {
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
                        text = if (initialWord != null) {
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
                            senses = senses.toMutableList().apply { set(index, updatedSense) }
                        },
                        onRemove = {
                            senses = senses.toMutableList().apply { removeAt(index) }
                        }
                    )
                }

                OutlinedButton(
                    onClick = {
                        senses = senses + WordSense(
                            partOfSpeech = partOfSpeech,
                            meaningVi = ""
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

        if (initialPrepositionGuide != null) {
            HorizontalDivider(color = colors.cardBorder)
            PrepositionGuideSection(
                guide = initialPrepositionGuide,
                onSpeakSentence = onSpeakSentence
            )
        }

        if (initialRelatedWords.isNotEmpty() &&
            (onOpenRelatedWord != null || onEnqueueRelatedWord != null)
        ) {
            HorizontalDivider(color = colors.cardBorder)
            RelatedWordsChipsSection(
                relatedWords = initialRelatedWords,
                existingWordsByNormalizedKey = existingWordsByNormalizedKey,
                queuedNormalizedKeys = queuedRelatedNormalizedKeys,
                onOpenExistingWord = { existing -> onOpenRelatedWord?.invoke(existing) },
                onEnqueueRelatedWord = { suggestion -> onEnqueueRelatedWord?.invoke(suggestion) }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (initialWord != null && onDelete != null) {
                OutlinedButton(
                    onClick = { onDelete(initialWord.id) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.coralRed),
                    border = BorderStroke(1.5.dp, colors.coralRed.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.height(54.dp)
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

            ChunkyButton(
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
                    val cleanedSenses = senses.mapNotNull { sense ->
                        val trimmedMeaning = sense.meaningVi.trim()
                        if (trimmedMeaning.isEmpty()) return@mapNotNull null
                        sense.copy(
                            partOfSpeech = sense.partOfSpeech.trim().lowercase().ifEmpty { partOfSpeech },
                            meaningVi = trimmedMeaning,
                            usageContext = sense.usageContext.trim(),
                            collocations = sense.collocations.map { it.trim() }.filter { it.isNotEmpty() },
                            synonyms = sense.synonyms.map { it.trim() }.filter { it.isNotEmpty() },
                            exampleIt = sense.exampleIt.trim(),
                            exampleVi = sense.exampleVi.trim()
                        )
                    }
                    val json = GeminiService.defaultJson()
                    val (cleanArticle, normalizedItalian) = ItalianWordFormatter.normalizeWordAndArticle(
                        rawWord = italianWord,
                        rawArticle = article
                    )
                    val cleanItalian = normalizedItalian.ifEmpty { italianWord.trim() }
                    val cleanLemma = lemma.trim().takeIf {
                        it.isNotEmpty() && !it.equals(cleanItalian, ignoreCase = true)
                    }
                    val entity = WordEntity(
                        id = initialWord?.id ?: 0L,
                        italianWord = cleanItalian,
                        article = cleanArticle,
                        partOfSpeech = partOfSpeech,
                        cefrLevel = cefrLevel.trim().ifBlank { "B1" },
                        meaningVi = meaningVi.trim(),
                        nuanceNote = nuanceNote.trim(),
                        examplesJson = json.encodeToString(updatedExamples),
                        lemma = cleanLemma,
                        sensesJson = json.encodeToString(cleanedSenses),
                        relatedWordsJson = initialWord?.relatedWordsJson ?: "[]",
                        prepositionGuideJson = initialWord?.prepositionGuideJson ?: "",
                        genderFormsJson = initialWord?.genderFormsJson ?: "",
                        enrichmentVersion = initialWord?.enrichmentVersion ?: 0,
                        createdAt = initialWord?.createdAt ?: System.currentTimeMillis()
                    )
                    onSave(entity)
                },
                enabled = italianWord.isNotBlank() && meaningVi.isNotBlank() && !isEnrichingWithAi,
                containerColor = colors.primaryGreen,
                depthColor = colors.primaryGreenDepth,
                contentColor = OnActionGreen,
                minHeight = 50.dp,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (initialWord == null) "Lưu từ mới" else "Cập nhật",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditableWordSenseCard(
    index: Int,
    sense: WordSense,
    textFieldColors: androidx.compose.material3.TextFieldColors,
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

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF, widthDp = 412)
@Composable
private fun WordDetailEditSheetPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        WordDetailEditSheetContent(
            existingWord = SampleData.abitudineWord,
            onSpeak = { _, _ -> },
            onEnrichWithAi = {},
            onSave = {},
            onDelete = {},
            onDismiss = {}
        )
    }
}
