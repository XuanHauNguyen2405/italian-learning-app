package com.example.italianlearningapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.PrepositionUsage
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.SoftPurple
import com.example.italianlearningapp.util.ItalianWordFormatter
import java.util.Locale

private val PrepositionTeal = Color(0xFF00A896)

/**
 * Decodes [rawJson] into a non-empty [PrepositionGuide], returning `null` if blank,
 * malformed, or containing zero usages.
 */
fun decodePrepositionGuideOrNull(rawJson: String): PrepositionGuide? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null
    val parsed = runCatching {
        AiDictionaryService.defaultJson().decodeFromString<PrepositionGuide>(trimmed)
    }.getOrNull() ?: return null
    return parsed.takeIf { it.usages.isNotEmpty() }
}

/**
 * Formats the dynamic pill button label for StudyScreen's FlashcardBack,
 * e.g., `"🔀 Giới từ: a • in • da"`.
 */
fun formatPrepositionPillLabel(guide: PrepositionGuide): String {
    val distinctPreps = guide.usages
        .map { it.preposition.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .take(5)
    return if (distinctPreps.isEmpty()) {
        "🔀 Giới từ đi kèm"
    } else {
        "🔀 Giới từ: ${distinctPreps.joinToString(" • ")}"
    }
}

@Composable
fun prepositionBadgeColor(preposition: String): Color {
    val colors = AppTheme.colors
    val token = preposition
        .trim()
        .lowercase(Locale.ROOT)
        .substringBefore(" ")
        .substringBefore("/")
        .substringBefore("+")
    return when (token) {
        "a", "ad", "al", "alla", "allo", "ai", "agli", "alle", "all'" -> colors.skyBlue
        "in", "nel", "nella", "nello", "nei", "negli", "nelle", "nell'" -> colors.primaryGreen
        "da", "dal", "dalla", "dallo", "dai", "dagli", "dalle", "dall'" -> colors.warmOrange
        "di", "d'", "del", "della", "dello", "dei", "degli", "delle", "dell'" -> SoftPurple
        "per", "con" -> PrepositionTeal
        else -> colors.coralRed
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrepositionGuideBottomSheet(
    displayWord: String,
    lemma: String?,
    guide: PrepositionGuide,
    onSpeakSentence: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AppTheme.colors
    val formattedDisplayWord = remember(displayWord) {
        ItalianWordFormatter.formatWithArticle(article = null, word = displayWord)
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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🔀 Phân biệt giới từ đi kèm",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formattedDisplayWord,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryGreen
                        )
                        if (!lemma.isNullOrBlank() &&
                            !lemma.equals(formattedDisplayWord, ignoreCase = true)
                        ) {
                            Surface(
                                color = SoftPurple.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "Từ gốc: $lemma",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftPurple,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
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

            PrepositionGuideBody(
                guide = guide,
                onSpeakSentence = onSpeakSentence
            )
        }
    }
}

/**
 * Compact inline section rendered inside WordDetailEditSheet ("Chi tiết & Chỉnh sửa")
 * whenever [guide] is available.
 */
@Composable
fun PrepositionGuideSection(
    guide: PrepositionGuide,
    onSpeakSentence: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "🔀 Phân biệt giới từ đi kèm (${guide.usages.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary
        )

        PrepositionGuideBody(
            guide = guide,
            onSpeakSentence = onSpeakSentence
        )
    }
}

@Composable
private fun PrepositionGuideBody(
    guide: PrepositionGuide,
    onSpeakSentence: (String) -> Unit
) {
    val colors = AppTheme.colors

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (guide.contrastTip.isNotBlank()) {
            Surface(
                color = colors.sunnyYellow.copy(alpha = 0.2f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.2.dp, colors.goldenBannerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "💡 Mẹo phân biệt nhanh",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.warmOrange
                    )
                    Text(
                        text = guide.contrastTip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }

        guide.usages.forEach { usage ->
            PrepositionUsageCard(
                usage = usage,
                onSpeakSentence = onSpeakSentence
            )
        }
    }
}

@Composable
private fun PrepositionUsageCard(
    usage: PrepositionUsage,
    onSpeakSentence: (String) -> Unit
) {
    val colors = AppTheme.colors
    val badgeColor = prepositionBadgeColor(usage.preposition)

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
            // Color-coded preposition badge + bold pattern
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.2.dp, badgeColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = usage.preposition,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = usage.pattern,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Vietnamese meaning
            Text(
                text = usage.meaningVi,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primaryGreen
            )

            // Concise when_to_use guidance
            if (usage.whenToUse.isNotBlank()) {
                Text(
                    text = "Khi dùng: ${usage.whenToUse}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            // Italian + Vietnamese example with circular TTS button
            if (usage.exampleIt.isNotBlank()) {
                Surface(
                    color = colors.cardSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = usage.exampleIt,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            if (usage.exampleVi.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = usage.exampleVi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = { onSpeakSentence(usage.exampleIt) },
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = CircleShape,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Nghe câu ví dụ tiếng Ý",
                                    tint = badgeColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
