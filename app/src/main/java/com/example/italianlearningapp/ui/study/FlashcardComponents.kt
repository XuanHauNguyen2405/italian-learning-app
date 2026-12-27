package com.example.italianlearningapp.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GenderForms
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.GrammaticalGender
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.practice.AtomicSense
import com.example.italianlearningapp.domain.practice.AtomicSenseSelection
import com.example.italianlearningapp.domain.toMemoryLevel
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.components.GenderTogglePillBar
import com.example.italianlearningapp.ui.components.RelatedWordsChipsSection
import com.example.italianlearningapp.ui.components.decodePrepositionGuideOrNull
import com.example.italianlearningapp.ui.components.formatPrepositionPillLabel
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnCoralAgain
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.OnSunnyYellow
import com.example.italianlearningapp.ui.theme.OnWarmOrangeHard
import com.example.italianlearningapp.ui.theme.SoftPurple

@Composable
internal fun FlashcardFront(
    item: WordWithDetails,
    displayedWord: String,
    genderForms: GenderForms?,
    selectedGender: GrammaticalGender,
    onSelectGender: (GrammaticalGender) -> Unit,
    isRequeuedInSession: Boolean,
    borderColor: Color,
    onSpeakNormal: () -> Unit,
    onSpeakSlow: () -> Unit,
    senseSelection: AtomicSenseSelection? = null
) {
    val colors = AppTheme.colors
    val word = item.word
    val memoryLevel = remember(item.srsProgress) { item.srsProgress.toMemoryLevel() }
    val atomicBadge = senseSelection?.buildBadgeLabel()

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, borderColor),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChipBadge(label = word.partOfSpeech, color = colors.skyBlue)
                    ChipBadge(label = word.cefrLevel, color = SoftPurple)
                    ChipBadge(label = memoryLevel.shortLabel, color = memoryLevel.color)
                }

                MemoryStatStrip(
                    progress = item.srsProgress,
                    isRequeuedInSession = isRequeuedInSession
                )

                if (atomicBadge != null) {
                    ChipBadge(label = atomicBadge, color = SoftPurple)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = displayedWord,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                if (genderForms != null) {
                    GenderTogglePillBar(
                        genderForms = genderForms,
                        selectedGender = selectedGender,
                        onSelectGender = onSelectGender
                    )
                }

                // Two circular audio buttons side-by-side: Normal (1.0x) and Slow (0.75x)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = onSpeakNormal,
                            color = colors.skyBlue,
                            shape = CircleShape,
                            shadowElevation = 4.dp,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Nghe tốc độ thường",
                                    tint = OnSkyBlue,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Text(
                            text = "Chuẩn 1.0x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = onSpeakSlow,
                            color = colors.sunnyYellow,
                            shape = CircleShape,
                            shadowElevation = 4.dp,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SlowMotionVideo,
                                    contentDescription = "Nghe tốc độ chậm",
                                    tint = OnSunnyYellow,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Text(
                            text = "Chậm 0.75x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Surface(
                color = colors.elevatedSurface,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = "Chạm vào thẻ để lật",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlashcardBack(
    item: WordWithDetails,
    displayedWord: String,
    genderForms: GenderForms?,
    selectedGender: GrammaticalGender,
    onSelectGender: (GrammaticalGender) -> Unit,
    isRequeuedInSession: Boolean,
    borderColor: Color,
    existingWordsByNormalizedKey: Map<String, WordWithDetails>,
    queuedRelatedNormalizedKeys: Set<String>,
    onOpenExistingRelatedWord: (WordWithDetails) -> Unit,
    onEnqueueRelatedWord: (RelatedWordSuggestion) -> Unit,
    onSpeakWord: () -> Unit,
    onSpeakSlow: () -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenSenses: (List<WordSense>) -> Unit,
    onOpenPrepositionGuide: (PrepositionGuide) -> Unit,
    onOpenConjugation: () -> Unit,
    onOpenAiDialog: () -> Unit,
    senseSelection: AtomicSenseSelection? = null,
    showEnglishGloss: Boolean = true
) {
    val colors = AppTheme.colors
    val word = item.word
    val memoryLevel = remember(item.srsProgress) { item.srsProgress.toMemoryLevel() }
    val isAtomicFocused = senseSelection?.isAtomicActive == true
    val atomicBadge = senseSelection?.buildBadgeLabel()
    val examples = remember(word.examplesJson) {
        runCatching {
            AiDictionaryService.defaultJson().decodeFromString<List<BilingualExample>>(word.examplesJson)
        }.getOrDefault(emptyList())
    }
    val senses = remember(word.sensesJson) {
        runCatching {
            AiDictionaryService.defaultJson().decodeFromString<List<WordSense>>(word.sensesJson)
        }.getOrDefault(emptyList())
    }
    val relatedWords = remember(word.relatedWordsJson) {
        runCatching {
            AiDictionaryService.defaultJson()
                .decodeFromString<List<RelatedWordSuggestion>>(word.relatedWordsJson)
        }.getOrDefault(emptyList())
    }
    val prepositionGuide = remember(word.prepositionGuideJson) {
        decodePrepositionGuideOrNull(word.prepositionGuideJson)
    }
    val showLemmaBadge = !word.lemma.isNullOrBlank() &&
        !word.lemma.equals(word.italianWord, ignoreCase = true)
    val canShowConjugation = item.verbConjugation != null

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, borderColor),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MemoryStatStrip(
                progress = item.srsProgress,
                isRequeuedInSession = isRequeuedInSession
            )

            // Header with Italian word + audio controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChipBadge(label = word.partOfSpeech, color = colors.skyBlue)
                        ChipBadge(label = word.cefrLevel, color = SoftPurple)
                        ChipBadge(label = memoryLevel.shortLabel, color = memoryLevel.color)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = displayedWord,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    if (showLemmaBadge) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = SoftPurple.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Từ gốc: ${word.lemma}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SoftPurple,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = onSpeakWord,
                        color = colors.skyBlue.copy(alpha = 0.14f),
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Nghe phát âm chuẩn",
                                tint = colors.skyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = onSpeakSlow,
                        color = colors.sunnyYellow.copy(alpha = 0.25f),
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SlowMotionVideo,
                                contentDescription = "Nghe phát âm chậm",
                                tint = colors.sunnyYellowDepth,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (genderForms != null) {
                GenderTogglePillBar(
                    genderForms = genderForms,
                    selectedGender = selectedGender,
                    onSelectGender = onSelectGender,
                    horizontalAlignment = Alignment.Start
                )
            }

            if (atomicBadge != null) {
                ChipBadge(label = atomicBadge, color = SoftPurple)
            }

            // Clear Vietnamese meaning (single focused target sense when atomic mode is active)
            Text(
                text = if (isAtomicFocused) {
                    senseSelection.targetSense.meaningVi.ifBlank { word.meaningVi }
                } else {
                    word.meaningVi
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.primaryGreen
            )

            // Optional L3 English gloss line (revealed strictly on Flashcard Back)
            val resolvedEnglishGloss = if (isAtomicFocused) {
                senseSelection.targetSense.englishMeaning.trim().ifBlank { word.englishMeaning.trim() }
            } else {
                word.englishMeaning.trim()
            }
            if (showEnglishGloss && resolvedEnglishGloss.isNotBlank()) {
                Text(
                    text = "EN: $resolvedEnglishGloss",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Expandable multi-sense dictionary pill button when NOT in atomic mode and > 1 sense exists
            if (!isAtomicFocused && senses.size > 1) {
                Surface(
                    onClick = { onOpenSenses(senses) },
                    color = SoftPurple.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "📚 Xem đủ ${senses.size} trường nghĩa",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SoftPurple,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Soft tinted nuance note box
            if (word.nuanceNote.isNotBlank()) {
                Surface(
                    color = colors.nuanceTintBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.goldenBannerBorder.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Sắc thái & Cách dùng",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.warmOrange
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = word.nuanceNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // Bilingual Examples section (paired sense example when atomic mode is active)
            val displayedExamples = remember(isAtomicFocused, senseSelection, examples) {
                if (isAtomicFocused) {
                    val targetExIt = senseSelection.targetSense.exampleIt.trim()
                    if (targetExIt.isNotBlank()) {
                        listOf(
                            BilingualExample(
                                italian = targetExIt,
                                vietnamese = senseSelection.targetSense.exampleVi.trim()
                            )
                        )
                    } else {
                        examples.take(1)
                    }
                } else {
                    examples.take(2)
                }
            }

            Text(
                text = if (isAtomicFocused) "Ví dụ cho nghĩa này" else "Ví dụ ngữ cảnh",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            if (displayedExamples.isEmpty()) {
                Text(
                    text = "Chưa có câu ví dụ cho từ này.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            } else {
                displayedExamples.forEach { example ->
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = highlightTargetWordInSentence(
                                        sentence = example.italian,
                                        targetWord = word.italianWord,
                                        highlightColor = colors.primaryGreen
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary
                                )
                                if (example.vietnamese.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = example.vietnamese,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                onClick = { onSpeakSentence(example.italian) },
                                color = colors.cardSurface,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = "Nghe câu ví dụ",
                                        tint = colors.skyBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible secondary senses section (collapsed by default) when atomic mode is active
            if (isAtomicFocused && senseSelection.otherSenses.isNotEmpty()) {
                CollapsibleOtherSensesSection(
                    otherSenses = senseSelection.otherSenses,
                    targetWord = word.italianWord,
                    resetKey = "${word.id}_${senseSelection.targetIndex}",
                    onSpeakSentence = onSpeakSentence,
                    onOpenAllSenses = if (senses.size > 1) {
                        { onOpenSenses(senses) }
                    } else {
                        null
                    }
                )
            }

            if (relatedWords.isNotEmpty()) {
                RelatedWordsChipsSection(
                    relatedWords = relatedWords,
                    existingWordsByNormalizedKey = existingWordsByNormalizedKey,
                    queuedNormalizedKeys = queuedRelatedNormalizedKeys,
                    onOpenExistingWord = onOpenExistingRelatedWord,
                    onEnqueueRelatedWord = onEnqueueRelatedWord
                )
            }

            // Sleek pill buttons: Giới từ đi kèm, Chia động từ (verbo) & Hỏi AI
            if (prepositionGuide != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenPrepositionGuide(prepositionGuide) },
                        border = BorderStroke(1.5.dp, colors.warmOrange.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.warmOrange.copy(alpha = 0.13f),
                            contentColor = colors.warmOrange
                        ),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            text = formatPrepositionPillLabel(prepositionGuide),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (canShowConjugation) {
                        OutlinedButton(
                            onClick = onOpenConjugation,
                            border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.skyBlue.copy(alpha = 0.1f),
                                contentColor = colors.skyBlue
                            ),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Chia động từ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenAiDialog,
                        border = BorderStroke(1.5.dp, colors.primaryGreen.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.primaryGreen.copy(alpha = 0.1f),
                            contentColor = colors.primaryGreen
                        ),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Hỏi AI",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canShowConjugation) {
                        OutlinedButton(
                            onClick = onOpenConjugation,
                            border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.skyBlue.copy(alpha = 0.1f),
                                contentColor = colors.skyBlue
                            ),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Chia động từ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenAiDialog,
                        border = BorderStroke(1.5.dp, colors.primaryGreen.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.primaryGreen.copy(alpha = 0.1f),
                            contentColor = colors.primaryGreen
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Hỏi AI",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoryStatStrip(
    progress: SrsProgressEntity,
    isRequeuedInSession: Boolean
) {
    val colors = AppTheme.colors
    val isLeech = SrsScheduler.isLeech(progress)
    val isStruggling = !isLeech && SrsScheduler.isStruggling(progress)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = colors.elevatedSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "✓ ${progress.rememberCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryGreen
                )
                Text(
                    text = "✕ ${progress.forgetCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.coralRed
                )
            }
        }

        if (isLeech) {
            LeechPillBadge()
        } else if (isStruggling) {
            Surface(
                color = colors.coralRed.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.coralRed.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "Hay quên",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.coralRed,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        if (isRequeuedInSession) {
            Surface(
                color = colors.warmOrange.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, colors.warmOrange.copy(alpha = 0.45f))
            ) {
                Text(
                    text = "Ôn lại trong phiên",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.warmOrange,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
internal fun LeechPillBadge(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Surface(
        color = colors.goldenBannerBg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.warmOrange.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Text(
            text = "Từ khó nhớ",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = colors.warmOrange,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

private data class FsrsRatingButtonSpec(
    val rating: ReviewRating,
    val label: String,
    val containerColor: Color,
    val depthColor: Color,
    val contentColor: Color
)

@Composable
internal fun FsrsRatingBottomBar(
    ratingPreviews: Map<ReviewRating, Long>,
    onRate: (ReviewRating) -> Unit,
    modifier: Modifier = Modifier,
    recommendedRating: ReviewRating? = null
) {
    val colors = AppTheme.colors
    val buttons = listOf(
        FsrsRatingButtonSpec(
            rating = ReviewRating.AGAIN,
            label = "Quên",
            containerColor = colors.coralRed,
            depthColor = colors.coralRedDepth,
            contentColor = OnCoralAgain
        ),
        FsrsRatingButtonSpec(
            rating = ReviewRating.HARD,
            label = "Khó",
            containerColor = colors.warmOrange,
            depthColor = colors.warmOrangeDepth,
            contentColor = OnWarmOrangeHard
        ),
        FsrsRatingButtonSpec(
            rating = ReviewRating.GOOD,
            label = "Tốt",
            containerColor = colors.primaryGreen,
            depthColor = colors.primaryGreenDepth,
            contentColor = OnActionGreen
        ),
        FsrsRatingButtonSpec(
            rating = ReviewRating.EASY,
            label = "Dễ",
            containerColor = colors.skyBlue,
            depthColor = colors.skyBlueDepth,
            contentColor = OnSkyBlue
        )
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        buttons.forEach { spec ->
            val durationMs = ratingPreviews[spec.rating] ?: when (spec.rating) {
                ReviewRating.AGAIN -> SrsScheduler.TEN_MINUTES_MS
                ReviewRating.HARD -> SrsScheduler.ONE_DAY_MS
                ReviewRating.GOOD -> 2L * SrsScheduler.ONE_DAY_MS
                ReviewRating.EASY -> 8L * SrsScheduler.ONE_DAY_MS
            }
            val intervalLabel = SrsScheduler.formatRatingIntervalLabel(durationMs)
            val isPrimary = recommendedRating == null || recommendedRating == spec.rating
            val accessibilityLabel = "${spec.label} • $intervalLabel"

            if (isPrimary) {
                ChunkyButton(
                    onClick = { onRate(spec.rating) },
                    containerColor = spec.containerColor,
                    depthColor = spec.depthColor,
                    contentColor = spec.contentColor,
                    cornerRadius = 16.dp,
                    depth = 4.dp,
                    minHeight = 58.dp,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = accessibilityLabel }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = spec.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = spec.contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = intervalLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = spec.contentColor.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { onRate(spec.rating) },
                    border = BorderStroke(1.5.dp, spec.containerColor.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = spec.containerColor.copy(alpha = 0.08f),
                        contentColor = spec.containerColor
                    ),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .semantics { contentDescription = accessibilityLabel }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = spec.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = spec.containerColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = intervalLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = spec.containerColor.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CollapsibleOtherSensesSection(
    otherSenses: List<AtomicSense>,
    targetWord: String,
    resetKey: Any,
    onSpeakSentence: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAllSenses: (() -> Unit)? = null
) {
    if (otherSenses.isEmpty()) return
    val colors = AppTheme.colors
    var expanded by remember(resetKey) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = { expanded = !expanded },
            color = SoftPurple.copy(alpha = 0.11f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Xem thêm ${otherSenses.size} nghĩa khác",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SoftPurple
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Thu gọn nghĩa khác" else "Mở rộng nghĩa khác",
                    tint = SoftPurple,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                otherSenses.forEach { sense ->
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (sense.contextTag.isNotBlank()) {
                                Text(
                                    text = sense.contextTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SoftPurple
                                )
                            }
                            Text(
                                text = sense.meaningVi,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            if (sense.exampleIt.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = highlightTargetWordInSentence(
                                                sentence = sense.exampleIt,
                                                targetWord = targetWord,
                                                highlightColor = colors.primaryGreen
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary
                                        )
                                        if (sense.exampleVi.isNotBlank()) {
                                            Text(
                                                text = sense.exampleVi,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { onSpeakSentence(sense.exampleIt) },
                                        color = colors.cardSurface,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, colors.cardBorder),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                contentDescription = "Nghe câu ví dụ",
                                                tint = colors.skyBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (onOpenAllSenses != null) {
                    Surface(
                        onClick = onOpenAllSenses,
                        color = colors.cardSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "📚 Mở bảng chi tiết tất cả nghĩa",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SoftPurple,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChipBadge(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

internal fun highlightTargetWordInSentence(
    sentence: String,
    targetWord: String,
    highlightColor: Color = Color(0xFF58CC02)
): AnnotatedString {
    val tokens = targetWord
        .trim()
        .split(Regex("\\s+"))
        .filter { it.length >= 3 }
    if (tokens.isEmpty()) return AnnotatedString(sentence)

    val stems = tokens.map { token ->
        when {
            token.endsWith("rsi") && token.length > 5 -> token.dropLast(3)
            token.endsWith("are") || token.endsWith("ere") || token.endsWith("ire") ->
                token.dropLast(3).takeIf { it.length >= 3 } ?: token
            else -> token
        }
    }

    val pattern = stems.joinToString("|") { stem ->
        "\\b${Regex.escape(stem)}[\\p{L}]*"
    }
    val regex = Regex(pattern, RegexOption.IGNORE_CASE)

    return buildAnnotatedString {
        append(sentence)
        regex.findAll(sentence).forEach { match ->
            addStyle(
                style = SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.Bold
                ),
                start = match.range.first,
                end = match.range.last + 1
            )
        }
    }
}
