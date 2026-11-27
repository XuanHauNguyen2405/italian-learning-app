package com.example.italianlearningapp.ui.study

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.ui.components.ConjugationBottomSheet
import com.example.italianlearningapp.ui.home.formatItalianDisplayWord
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AmoledBackground
import com.example.italianlearningapp.ui.theme.AmoledElevatedSurface
import com.example.italianlearningapp.ui.theme.AmoledSurface
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OutlineDark
import com.example.italianlearningapp.ui.theme.PrimaryAccent
import com.example.italianlearningapp.ui.theme.RatingAgainColor
import com.example.italianlearningapp.ui.theme.RatingEasyColor
import com.example.italianlearningapp.ui.theme.RatingGoodColor
import com.example.italianlearningapp.ui.theme.RatingHardColor
import com.example.italianlearningapp.ui.theme.SecondaryAccent
import com.example.italianlearningapp.ui.theme.TextMuted
import com.example.italianlearningapp.ui.theme.TextPrimary
import com.example.italianlearningapp.ui.theme.TextSecondary
import com.example.italianlearningapp.ui.viewmodel.StudyUiState
import com.example.italianlearningapp.ui.viewmodel.StudyViewModel

@Composable
fun StudyScreen(
    viewModel: StudyViewModel,
    onNavigateBack: () -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit
) {
    LaunchedEffect(Unit) {
        viewModel.startSession()
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    StudyScreenContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onFlipCard = viewModel::flipCard,
        onRateCard = viewModel::rateCurrentCard,
        onSpeakWord = onSpeakWord,
        onSpeakSentence = onSpeakSentence,
        onOpenConjugation = viewModel::openConjugationSheet,
        onOpenAiDialog = viewModel::openAiDialog
    )

    val currentWord = uiState.currentWord
    if (uiState.showConjugationSheet && currentWord?.verbConjugation != null) {
        ConjugationBottomSheet(
            infinitive = currentWord.word.italianWord,
            conjugation = currentWord.verbConjugation,
            onSpeak = onSpeakSentence,
            onDismiss = viewModel::closeConjugationSheet
        )
    }

    if (uiState.showAiDialog && currentWord != null) {
        AiGrammarDialog(
            word = currentWord.word.italianWord,
            meaningVi = currentWord.word.meaningVi,
            question = uiState.aiQuestion,
            answer = uiState.aiAnswer,
            error = uiState.aiError,
            isLoading = uiState.isAskingAi,
            onQuestionChange = viewModel::onAiQuestionChange,
            onSubmit = { preset -> viewModel.submitAiQuestion(preset) },
            onDismiss = viewModel::closeAiDialog
        )
    }
}

@Composable
fun StudyScreenContent(
    uiState: StudyUiState,
    onNavigateBack: () -> Unit,
    onFlipCard: () -> Unit,
    onRateCard: (ReviewRating) -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenConjugation: () -> Unit,
    onOpenAiDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AmoledBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            StudyTopBar(
                completedCount = uiState.completedCount,
                totalCount = uiState.initialTotalCount,
                onNavigateBack = onNavigateBack
            )

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryAccent)
                    }
                }

                uiState.currentWord == null -> {
                    StudyCompletedState(
                        completedCount = uiState.completedCount,
                        onBackHome = onNavigateBack,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp)
                    )
                }

                else -> {
                    val card = uiState.currentWord!!
                    val density = LocalDensity.current.density
                    val rotation by animateFloatAsState(
                        targetValue = if (uiState.isFlipped) 180f else 0f,
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                        label = "flashcard_flip"
                    )

                    // Flashcard container (upper ~65%)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .graphicsLayer {
                                rotationY = rotation
                                cameraDistance = 12f * density
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onFlipCard
                            )
                    ) {
                        if (rotation <= 90f) {
                            FlashcardFront(
                                item = card,
                                onSpeakWord = {
                                    onSpeakWord(card.word.italianWord, card.word.article)
                                }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationY = 180f }
                            ) {
                                FlashcardBack(
                                    item = card,
                                    onSpeakWord = {
                                        onSpeakWord(card.word.italianWord, card.word.article)
                                    },
                                    onSpeakSentence = onSpeakSentence,
                                    onOpenConjugation = onOpenConjugation,
                                    onOpenAiDialog = onOpenAiDialog
                                )
                            }
                        }
                    }

                    // Bottom thumb-reachable area (~35% zone)
                    Surface(
                        color = AmoledSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(color = OutlineDark)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                            ) {
                                if (!uiState.isFlipped) {
                                    Button(
                                        onClick = onFlipCard,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = PrimaryAccent,
                                            contentColor = Color(0xFF052E16)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(60.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Flip,
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Lật thẻ để xem nghĩa",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                } else {
                                    SrsRatingBar(
                                        intervalPreviews = uiState.intervalPreviews,
                                        onRate = onRateCard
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

@Composable
private fun StudyTopBar(
    completedCount: Int,
    totalCount: Int,
    onNavigateBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Quay lại",
                    tint = TextPrimary
                )
            }

            Text(
                text = "Phiên ôn tập",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            Surface(
                color = AmoledSurface,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, OutlineDark)
            ) {
                val displayCurrent = if (totalCount == 0) 0 else minOf(completedCount + 1, totalCount)
                Text(
                    text = "$displayCurrent / $totalCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = PrimaryAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        if (totalCount > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) },
                color = PrimaryAccent,
                trackColor = AmoledElevatedSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
private fun FlashcardFront(
    item: WordWithDetails,
    onSpeakWord: () -> Unit
) {
    val word = item.word
    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, OutlineDark),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChipBadge(label = word.partOfSpeech, color = SecondaryAccent)
                ChipBadge(label = word.cefrLevel, color = PrimaryAccent)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    text = formatItalianDisplayWord(word),
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )

                Surface(
                    onClick = onSpeakWord,
                    color = SecondaryAccent.copy(alpha = 0.16f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, SecondaryAccent.copy(alpha = 0.5f)),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Phát âm ${word.italianWord}",
                            tint = SecondaryAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            Text(
                text = "Chạm để lật thẻ",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun FlashcardBack(
    item: WordWithDetails,
    onSpeakWord: () -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenConjugation: () -> Unit,
    onOpenAiDialog: () -> Unit
) {
    val word = item.word
    val examples = remember(word.examplesJson) {
        runCatching {
            GeminiService.defaultJson().decodeFromString<List<BilingualExample>>(word.examplesJson)
        }.getOrDefault(emptyList())
    }
    val canShowConjugation =
        word.partOfSpeech.equals("verbo", ignoreCase = true) && item.verbConjugation != null

    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, OutlineDark),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Italian word + pronunciation
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChipBadge(label = word.partOfSpeech, color = SecondaryAccent)
                        ChipBadge(label = word.cefrLevel, color = PrimaryAccent)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatItalianDisplayWord(word),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                IconButton(
                    onClick = onSpeakWord,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(AmoledElevatedSurface)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Nghe phát âm",
                        tint = SecondaryAccent
                    )
                }
            }

            // Vietnamese meaning
            Text(
                text = word.meaningVi,
                style = MaterialTheme.typography.titleLarge,
                color = PrimaryAccent
            )

            // Usage nuance note
            if (word.nuanceNote.isNotBlank()) {
                Surface(
                    color = AmoledElevatedSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OutlineDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Sắc thái & Cách dùng",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryAccent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = word.nuanceNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Mandatory Examples section
            Text(
                text = "Ví dụ ngữ cảnh",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )

            if (examples.isEmpty()) {
                Text(
                    text = "Chưa có câu ví dụ cho từ này.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )
            } else {
                examples.take(2).forEach { example ->
                    Surface(
                        color = AmoledElevatedSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OutlineDark),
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
                                        targetWord = word.italianWord
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = example.vietnamese,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = { onSpeakSentence(example.italian) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(AmoledSurface)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Nghe câu ví dụ",
                                    tint = SecondaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Action buttons row inside back of card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canShowConjugation) {
                    OutlinedButton(
                        onClick = onOpenConjugation,
                        border = BorderStroke(1.dp, SecondaryAccent.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SecondaryAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chia động từ", style = MaterialTheme.typography.labelLarge)
                    }
                }

                OutlinedButton(
                    onClick = onOpenAiDialog,
                    border = BorderStroke(1.dp, PrimaryAccent.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryAccent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Hỏi AI", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SrsRatingBar(
    intervalPreviews: Map<ReviewRating, String>,
    onRate: (ReviewRating) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RatingButton(
            label = "Quên",
            intervalLabel = intervalPreviews[ReviewRating.AGAIN] ?: "10p",
            accentColor = RatingAgainColor,
            onClick = { onRate(ReviewRating.AGAIN) },
            modifier = Modifier.weight(1f)
        )
        RatingButton(
            label = "Khó",
            intervalLabel = intervalPreviews[ReviewRating.HARD] ?: "1n",
            accentColor = RatingHardColor,
            onClick = { onRate(ReviewRating.HARD) },
            modifier = Modifier.weight(1f)
        )
        RatingButton(
            label = "Nhớ",
            intervalLabel = intervalPreviews[ReviewRating.GOOD] ?: "1n",
            accentColor = RatingGoodColor,
            onClick = { onRate(ReviewRating.GOOD) },
            modifier = Modifier.weight(1f)
        )
        RatingButton(
            label = "Dễ",
            intervalLabel = intervalPreviews[ReviewRating.EASY] ?: "4n",
            accentColor = RatingEasyColor,
            onClick = { onRate(ReviewRating.EASY) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun RatingButton(
    label: String,
    intervalLabel: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier.height(68.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = intervalLabel,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiGrammarDialog(
    word: String,
    meaningVi: String,
    question: String,
    answer: String?,
    error: String?,
    isLoading: Boolean,
    onQuestionChange: (String) -> Unit,
    onSubmit: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val quickPrompts = remember {
        listOf(
            "Giới từ đi kèm?",
            "Dùng essere hay avere?",
            "Từ đồng nghĩa & sắc thái?",
            "Đại từ kết hợp (pronomi)?"
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = AmoledSurface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, OutlineDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Hỏi AI về \"$word\"",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = meaningVi,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPrompts.forEach { preset ->
                        Surface(
                            onClick = { onSubmit(preset) },
                            color = AmoledElevatedSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, SecondaryAccent.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = onQuestionChange,
                        placeholder = { Text("Đặt câu hỏi ngữ pháp...", color = TextMuted) },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryAccent,
                            unfocusedBorderColor = OutlineDark,
                            focusedContainerColor = AmoledElevatedSurface,
                            unfocusedContainerColor = AmoledElevatedSurface,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        onClick = { if (!isLoading && question.isNotBlank()) onSubmit(null) },
                        color = PrimaryAccent,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = Color(0xFF052E16),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Gửi câu hỏi",
                                    tint = Color(0xFF052E16)
                                )
                            }
                        }
                    }
                }

                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RatingAgainColor
                    )
                }

                if (answer != null) {
                    Surface(
                        color = AmoledElevatedSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OutlineDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        Text(
                            text = answer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, OutlineDark),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Đóng")
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyCompletedState(
    completedCount: Int,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircleOutline,
            contentDescription = null,
            tint = PrimaryAccent,
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (completedCount > 0) {
                "Tuyệt vời! Bạn đã ôn xong $completedCount từ."
            } else {
                "Không có từ nào đến hạn ôn tập!"
            },
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Hệ thống SRS sẽ nhắc bạn đúng lúc trước khi bạn quên.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onBackHome,
            colors = ButtonDefaults.buttonColors(
                containerColor = PrimaryAccent,
                contentColor = Color(0xFF052E16)
            ),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Quay về trang chủ",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun ChipBadge(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

internal fun highlightTargetWordInSentence(
    sentence: String,
    targetWord: String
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
                    color = PrimaryAccent,
                    fontWeight = FontWeight.Bold
                ),
                start = match.range.first,
                end = match.range.last + 1
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
private fun StudyScreenFrontPreview() {
    ItalianLearningAppTheme {
        val sample = SampleData.rendersiWord
        StudyScreenContent(
            uiState = StudyUiState(
                isLoading = false,
                dueQueue = listOf(sample),
                initialTotalCount = 3,
                completedCount = 0,
                isFlipped = false,
                intervalPreviews = SrsScheduler.previewIntervals(sample.srsProgress, SampleData.SAMPLE_NOW)
            ),
            onNavigateBack = {},
            onFlipCard = {},
            onRateCard = {},
            onSpeakWord = { _, _ -> },
            onSpeakSentence = {},
            onOpenConjugation = {},
            onOpenAiDialog = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
private fun StudyScreenBackPreview() {
    ItalianLearningAppTheme {
        val sample = SampleData.rendersiWord
        StudyScreenContent(
            uiState = StudyUiState(
                isLoading = false,
                dueQueue = listOf(sample),
                initialTotalCount = 3,
                completedCount = 0,
                isFlipped = true,
                intervalPreviews = SrsScheduler.previewIntervals(sample.srsProgress, SampleData.SAMPLE_NOW)
            ),
            onNavigateBack = {},
            onFlipCard = {},
            onRateCard = {},
            onSpeakWord = { _, _ -> },
            onSpeakSentence = {},
            onOpenConjugation = {},
            onOpenAiDialog = {}
        )
    }
}
