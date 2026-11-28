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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.SoftPurple
import com.example.italianlearningapp.ui.viewmodel.RelatedQueueProgress
import com.example.italianlearningapp.ui.viewmodel.RelatedSuggestionsPrompt

@Composable
fun relationTypeDisplayLabel(relationType: String): String = when (relationType.lowercase()) {
    "lemma" -> "Từ gốc"
    "family" -> "Cùng gốc"
    "synonym" -> "Đồng nghĩa"
    "antonym" -> "Trái nghĩa"
    "phrase" -> "Cụm từ"
    else -> "Liên quan"
}

@Composable
fun relationTypeAccentColor(relationType: String): Color {
    val colors = AppTheme.colors
    return when (relationType.lowercase()) {
        "lemma" -> SoftPurple
        "family" -> colors.skyBlue
        "synonym" -> colors.primaryGreen
        "antonym" -> colors.coralRed
        "phrase" -> colors.warmOrange
        else -> colors.textSecondary
    }
}

/**
 * Compact non-blocking progress banner shown at the top of the Notebook screen while the
 * sequential background importer generates queued related words.
 */
@Composable
fun RelatedQueueProgressBanner(
    progress: RelatedQueueProgress,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val cooldownSeconds = progress.cooldownRemainingSeconds
    val isCooldown = cooldownSeconds != null && cooldownSeconds > 0
    val accentColor = if (isCooldown) colors.warmOrange else colors.skyBlue
    val bannerText = if (isCooldown) {
        "⏳ Chờ nạp hạn mức AI (còn ${cooldownSeconds}s)..."
    } else {
        "✨ Đang thêm từ liên quan (${progress.processedCount}/${progress.totalCount}): ${progress.currentWord}..."
    }

    Surface(
        color = accentColor.copy(alpha = 0.12f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                color = accentColor,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = bannerText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * MochiMochi-style BottomSheet displaying suggested related words right after an AI flashcard
 * is created. Pre-selects unsaved "lemma" (if not auto-added) and leaves other derivatives
 * unchecked for effortless 1-tap selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelatedWordsSuggestionSheet(
    prompt: RelatedSuggestionsPrompt,
    onConfirmSelected: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AppTheme.colors

    var selectedWords by remember(prompt) {
        mutableStateOf(
            prompt.items
                .filter { !it.alreadyExists && it.suggestion.relationType.equals("lemma", ignoreCase = true) }
                .map { it.suggestion.word }
                .toSet()
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🔗 Từ liên quan gợi ý",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Chọn các từ liên quan của \"${prompt.sourceWord}\" để thêm nhanh ở chế độ nền",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng",
                        tint = colors.textMuted
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                prompt.items.forEach { item ->
                    val suggestion = item.suggestion
                    val isSelected = selectedWords.contains(suggestion.word)
                    val badgeColor = relationTypeAccentColor(suggestion.relationType)
                    val badgeLabel = relationTypeDisplayLabel(suggestion.relationType)

                    val cardBorderColor = when {
                        item.alreadyExists -> colors.cardBorder
                        isSelected -> colors.primaryGreen
                        else -> colors.cardBorder
                    }
                    val cardBgColor = when {
                        item.alreadyExists -> colors.elevatedSurface.copy(alpha = 0.65f)
                        isSelected -> colors.primaryGreen.copy(alpha = 0.1f)
                        else -> colors.elevatedSurface
                    }

                    Surface(
                        onClick = {
                            if (!item.alreadyExists) {
                                selectedWords = if (isSelected) {
                                    selectedWords - suggestion.word
                                } else {
                                    selectedWords + suggestion.word
                                }
                            }
                        },
                        enabled = !item.alreadyExists,
                        color = cardBgColor,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(
                            width = if (isSelected && !item.alreadyExists) 1.8.dp else 1.dp,
                            color = cardBorderColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (item.alreadyExists) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Đã có",
                                    tint = colors.primaryGreen.copy(alpha = 0.7f),
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isSelected) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = if (isSelected) "Đã chọn" else "Chưa chọn",
                                    tint = if (isSelected) colors.primaryGreen else colors.textMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = badgeColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = suggestion.partOfSpeech,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }

                                Text(
                                    text = suggestion.word,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (item.alreadyExists) {
                                        colors.textMuted
                                    } else {
                                        colors.textPrimary
                                    }
                                )

                                if (suggestion.shortMeaningVi.isNotBlank()) {
                                    Text(
                                        text = suggestion.shortMeaningVi,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            if (item.alreadyExists) {
                                Surface(
                                    color = colors.primaryGreen.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "✓ Đã có",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryGreen,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val selectedCount = selectedWords.size
            ChunkyButton(
                onClick = {
                    val ordered = prompt.items
                        .map { it.suggestion.word }
                        .filter { selectedWords.contains(it) }
                    onConfirmSelected(ordered)
                },
                enabled = selectedCount > 0,
                containerColor = colors.primaryGreen,
                depthColor = colors.primaryGreenDepth,
                contentColor = OnActionGreen,
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (selectedCount > 0) {
                        "✨ Thêm $selectedCount từ đã chọn"
                    } else {
                        "Chọn ít nhất 1 từ để thêm"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, colors.cardBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text(
                    text = "Để sau",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Compact persistent "🔗 Từ liên quan" section rendered on both WordDetailEditSheet and
 * StudyScreen FlashcardBack. Existing words show a green checkmark and open directly;
 * unsaved words show a `+` icon and enqueue immediately into the background AI generator.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RelatedWordsChipsSection(
    relatedWords: List<RelatedWordSuggestion>,
    existingWordsByNormalizedKey: Map<String, WordWithDetails>,
    queuedNormalizedKeys: Set<String>,
    onOpenExistingWord: (WordWithDetails) -> Unit,
    onEnqueueRelatedWord: (RelatedWordSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    if (relatedWords.isEmpty()) return
    val colors = AppTheme.colors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "🔗 Từ liên quan",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            relatedWords.forEach { suggestion ->
                val key = WordRepository.normalizeItalianWordKey(suggestion.word)
                val existingWord = existingWordsByNormalizedKey[key]
                val isQueued = existingWord == null && queuedNormalizedKeys.contains(key)
                val accentColor = relationTypeAccentColor(suggestion.relationType)

                val bgColor = when {
                    existingWord != null -> colors.primaryGreen.copy(alpha = 0.12f)
                    isQueued -> colors.skyBlue.copy(alpha = 0.14f)
                    else -> colors.elevatedSurface
                }
                val borderColor = when {
                    existingWord != null -> colors.primaryGreen.copy(alpha = 0.45f)
                    isQueued -> colors.skyBlue.copy(alpha = 0.5f)
                    else -> accentColor.copy(alpha = 0.45f)
                }

                Surface(
                    onClick = {
                        when {
                            existingWord != null -> onOpenExistingWord(existingWord)
                            !isQueued -> onEnqueueRelatedWord(suggestion)
                        }
                    },
                    enabled = !isQueued,
                    color = bgColor,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        when {
                            existingWord != null -> {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Đã có trong sổ từ",
                                    tint = colors.primaryGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            isQueued -> {
                                CircularProgressIndicator(
                                    color = colors.skyBlue,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Thêm nhanh bằng AI",
                                    tint = accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        Text(
                            text = suggestion.word,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (existingWord != null) {
                                colors.primaryGreen
                            } else {
                                colors.textPrimary
                            }
                        )

                        if (suggestion.shortMeaningVi.isNotBlank()) {
                            Text(
                                text = "• ${suggestion.shortMeaningVi}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
