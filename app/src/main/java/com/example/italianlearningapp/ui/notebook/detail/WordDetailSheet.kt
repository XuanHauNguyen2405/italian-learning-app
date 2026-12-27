package com.example.italianlearningapp.ui.notebook.detail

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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.MasteryEvaluator
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.conjugationVerbTitle
import com.example.italianlearningapp.domain.hasConjugation
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.domain.senseCount
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.components.ConjugationBottomSheet
import com.example.italianlearningapp.ui.components.GenderFormsDetailCard
import com.example.italianlearningapp.ui.components.decodePrepositionGuideOrNull
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.util.ItalianWordFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal val PART_OF_SPEECH_OPTIONS = listOf(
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
    facetStates: Map<String, WordFacetEntity> = emptyMap(),
    showEnglishGloss: Boolean = true,
    onPreviewReEnrichWithAi: ((String?, (Result<WordWithDetails>) -> Unit) -> Unit)? = null,
    onApplyReEnrichPreview: ((WordWithDetails) -> Unit)? = null,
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
            facetStates = facetStates,
            showEnglishGloss = showEnglishGloss,
            onPreviewReEnrichWithAi = onPreviewReEnrichWithAi,
            onApplyReEnrichPreview = onApplyReEnrichPreview,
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
    facetStates: Map<String, WordFacetEntity> = emptyMap(),
    showEnglishGloss: Boolean = true,
    onPreviewReEnrichWithAi: ((String?, (Result<WordWithDetails>) -> Unit) -> Unit)? = null,
    onApplyReEnrichPreview: ((WordWithDetails) -> Unit)? = null,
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
            AiDictionaryService.defaultJson()
                .decodeFromString<List<BilingualExample>>(initialWord?.examplesJson ?: "[]")
        }.getOrDefault(emptyList())
    }
    val initialSenses = remember(initialWord?.sensesJson) {
        runCatching {
            AiDictionaryService.defaultJson()
                .decodeFromString<List<WordSense>>(initialWord?.sensesJson ?: "[]")
        }.getOrDefault(emptyList())
    }
    val initialRelatedWords = remember(initialWord?.relatedWordsJson) {
        runCatching {
            AiDictionaryService.defaultJson()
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
    var reEnrichExpanded by remember(initialWord?.id) { mutableStateOf(false) }
    var reEnrichContextNote by remember(initialWord?.id) { mutableStateOf("") }
    var reEnrichPreview by remember(initialWord?.id) { mutableStateOf<WordWithDetails?>(null) }
    var reEnrichError by remember(initialWord?.id) { mutableStateOf<String?>(null) }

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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formattedHeaderWord,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryGreen
                        )
                        if (existingWord != null && SrsScheduler.isLeech(existingWord.srsProgress)) {
                            Surface(
                                color = colors.goldenBannerBg,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.warmOrange.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "Từ khó nhớ",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.warmOrange,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
                val detailEnglishGloss = initialWord?.englishMeaning?.trim().orEmpty()
                if (showEnglishGloss && detailEnglishGloss.isNotBlank()) {
                    Text(
                        text = "EN: $detailEnglishGloss",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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

        // Compact FSRS-6 insight row for already-reviewed words
        val progressForInsight = existingWord?.srsProgress
        if (progressForInsight != null &&
            (progressForInsight.fsrsStability > 0.0 || progressForInsight.lastReviewedAt != null)
        ) {
            FsrsInsightRow(progress = progressForInsight)
        }

        // Multi-Faceted Mastery ("Nhớ hẳn") Checklist
        if (existingWord != null) {
            MasteryFacetChecklistCard(
                item = existingWord,
                facetStates = facetStates
            )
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

        // Manual AI re-check with optional context note + diff preview before overwriting
        if (existingWord != null && onPreviewReEnrichWithAi != null && onApplyReEnrichPreview != null) {
            ReEnrichWithPreviewCard(
                existingWord = existingWord,
                expanded = reEnrichExpanded,
                contextNote = reEnrichContextNote,
                previewWord = reEnrichPreview,
                errorMessage = reEnrichError,
                isLoading = isEnrichingWithAi,
                textFieldColors = textFieldColors,
                onToggleExpanded = {
                    reEnrichExpanded = !reEnrichExpanded
                    reEnrichError = null
                },
                onContextNoteChange = { reEnrichContextNote = it },
                onRequestPreview = {
                    reEnrichError = null
                    onPreviewReEnrichWithAi(reEnrichContextNote.trim().ifBlank { null }) { result ->
                        result.onSuccess { preview ->
                            reEnrichPreview = preview
                        }.onFailure { err ->
                            reEnrichError = err.message ?: "Không thể rà soát lúc này."
                        }
                    }
                },
                onConfirmPreview = {
                    val preview = reEnrichPreview ?: return@ReEnrichWithPreviewCard
                    onApplyReEnrichPreview(preview)
                    reEnrichPreview = null
                    reEnrichContextNote = ""
                    reEnrichExpanded = false
                },
                onCancelPreview = {
                    reEnrichPreview = null
                    reEnrichError = null
                }
            )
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

        VerbConjugationSection(
            existingWord = existingWord,
            italianWord = italianWord,
            lemma = lemma,
            partOfSpeech = partOfSpeech,
            onOpenConjugation = onOpenConjugation,
            onEnrichWithAi = onEnrichWithAi,
            isEnrichingWithAi = isEnrichingWithAi
        )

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

        WordSensesSection(
            senses = senses,
            isEditingSenses = isEditingSenses,
            hasExistingWord = initialWord != null,
            italianWord = italianWord,
            lemma = lemma,
            partOfSpeech = partOfSpeech,
            textFieldColors = textFieldColors,
            onToggleEditing = { isEditingSenses = !isEditingSenses },
            onSensesChange = { senses = it },
            onSpeakSentence = onSpeakSentence
        )

        PrepositionAndRelatedSection(
            prepositionGuide = initialPrepositionGuide,
            relatedWords = initialRelatedWords,
            existingWordsByNormalizedKey = existingWordsByNormalizedKey,
            queuedRelatedNormalizedKeys = queuedRelatedNormalizedKeys,
            onSpeakSentence = onSpeakSentence,
            onOpenRelatedWord = onOpenRelatedWord,
            onEnqueueRelatedWord = onEnqueueRelatedWord
        )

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
                    val json = AiDictionaryService.defaultJson()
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
                        englishMeaning = initialWord?.englishMeaning.orEmpty(),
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

@Composable
private fun FsrsInsightRow(progress: SrsProgressEntity) {
    val colors = AppTheme.colors
    val stabilityLabel = remember(progress.fsrsStability) {
        SrsScheduler.formatStabilityLabel(progress.fsrsStability)
    }
    val difficultyLabel = remember(progress.fsrsDifficulty) {
        if (progress.fsrsDifficulty > 0.0) {
            String.format(Locale.US, "%.1f/10", progress.fsrsDifficulty)
        } else {
            "—"
        }
    }
    val retrievabilityPercent = remember(progress) {
        (SrsScheduler.currentRetrievability(progress) * 100.0).roundToInt().coerceIn(0, 100)
    }

    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FsrsInsightMetric(
                label = "Độ ổn định (S)",
                value = stabilityLabel,
                valueColor = colors.primaryGreen,
                modifier = Modifier.weight(1f)
            )
            FsrsInsightMetric(
                label = "Độ khó (D)",
                value = difficultyLabel,
                valueColor = if (progress.fsrsDifficulty >= 8.0) colors.warmOrange else colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            FsrsInsightMetric(
                label = "Xác suất nhớ (R)",
                value = "$retrievabilityPercent%",
                valueColor = colors.skyBlue,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FsrsInsightMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasteryFacetChecklistCard(
    item: WordWithDetails,
    facetStates: Map<String, WordFacetEntity>
) {
    val colors = AppTheme.colors
    val status = remember(item, facetStates) {
        MasteryEvaluator.evaluate(item, facetStates)
    }

    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            when {
                status.isFullyMastered -> colors.primaryGreen.copy(alpha = 0.45f)
                status.isCappedAtLevel4 -> colors.warmOrange.copy(alpha = 0.55f)
                else -> colors.cardBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tiến độ nhớ hẳn",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = status.progressLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = when {
                        status.isFullyMastered -> colors.primaryGreen
                        status.isCappedAtLevel4 -> colors.warmOrange
                        else -> colors.skyBlue
                    }
                )
            }

            if (status.isCappedAtLevel4) {
                Text(
                    text = "⚠ ${MasteryEvaluator.CAPPED_LEVEL_4_LABEL}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.warmOrange
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                status.requiredFacets.forEach { facetKey ->
                    val isDone = facetStates[facetKey]?.isMastered == true
                    val chipColor = if (isDone) colors.primaryGreen else colors.textMuted
                    Surface(
                        color = if (isDone) colors.primaryGreen.copy(alpha = 0.14f) else colors.cardSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isDone) colors.primaryGreen.copy(alpha = 0.4f) else colors.cardBorder
                        )
                    ) {
                        Text(
                            text = "${if (isDone) "✓" else "○"} ${MasteryEvaluator.buildFacetLabel(facetKey)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isDone) FontWeight.Bold else FontWeight.Medium,
                            color = chipColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReEnrichWithPreviewCard(
    existingWord: WordWithDetails,
    expanded: Boolean,
    contextNote: String,
    previewWord: WordWithDetails?,
    errorMessage: String?,
    isLoading: Boolean,
    textFieldColors: androidx.compose.material3.TextFieldColors,
    onToggleExpanded: () -> Unit,
    onContextNoteChange: (String) -> Unit,
    onRequestPreview: () -> Unit,
    onConfirmPreview: () -> Unit,
    onCancelPreview: () -> Unit
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rà soát lại nghĩa bằng AI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                OutlinedButton(
                    onClick = onToggleExpanded,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = if (expanded) "Thu gọn" else "Mở",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (expanded) {
                OutlinedTextField(
                    value = contextNote,
                    onValueChange = onContextNoteChange,
                    singleLine = true,
                    label = { Text("Ghi chú ngữ cảnh (tuỳ chọn)") },
                    placeholder = { Text("VD: nghĩa tài chính, từ lóng, phản thân...") },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.coralRed
                    )
                }

                if (previewWord == null) {
                    OutlinedButton(
                        onClick = onRequestPreview,
                        enabled = !isLoading,
                        border = BorderStroke(1.2.dp, colors.skyBlue.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isLoading) "Đang tạo bản xem trước..." else "Xem trước bản rà soát",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    val oldSenseCount = existingWord.word.senseCount()
                    val newSenseCount = previewWord.word.senseCount()
                    Surface(
                        color = colors.cardSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.primaryGreen.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "So sánh thay đổi (giữ nguyên SRS & lịch sử)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.primaryGreen
                            )
                            Text(
                                text = "EN: ${existingWord.word.englishMeaning.ifBlank { "—" }} → ${previewWord.word.englishMeaning.ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "VI: ${existingWord.word.meaningVi} → ${previewWord.word.meaningVi}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Số trường nghĩa: $oldSenseCount → $newSenseCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCancelPreview,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Hủy", style = MaterialTheme.typography.labelMedium)
                                }
                                ChunkyButton(
                                    onClick = onConfirmPreview,
                                    containerColor = colors.primaryGreen,
                                    depthColor = colors.primaryGreenDepth,
                                    contentColor = OnActionGreen,
                                    minHeight = 40.dp,
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Áp dụng",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
