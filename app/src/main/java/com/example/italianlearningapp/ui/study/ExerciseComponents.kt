package com.example.italianlearningapp.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SwipeIntervalPreview
import com.example.italianlearningapp.domain.practice.AnswerGrader
import com.example.italianlearningapp.domain.practice.ExerciseEngine
import com.example.italianlearningapp.domain.practice.GradeResult
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.domain.toMemoryLevel
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnCoralAgain
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.SoftPurple
import com.example.italianlearningapp.util.ItalianWordFormatter

private val ITALIAN_ACCENT_CHARS = listOf("à", "è", "é", "ì", "ò", "ù", "'")

/**
 * Pure helper inserting [accent] at the current selection/cursor inside [current].
 */
internal fun insertItalianAccentAtCursor(
    current: TextFieldValue,
    accent: String
): TextFieldValue {
    val start = minOf(current.selection.start, current.selection.end).coerceIn(0, current.text.length)
    val end = maxOf(current.selection.start, current.selection.end).coerceIn(0, current.text.length)
    val updatedText = buildString {
        append(current.text.substring(0, start))
        append(accent)
        append(current.text.substring(end))
    }
    val nextCursor = start + accent.length
    return TextFieldValue(
        text = updatedText,
        selection = TextRange(nextCursor)
    )
}

@Composable
fun StudyModeSegmentedBar(
    selectedMode: StudyMode,
    onSelectMode: (StudyMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudyMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                Surface(
                    color = if (isSelected) colors.primaryGreen else Color.Transparent,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelectMode(mode) }
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (isSelected) OnActionGreen else colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PracticeOnlyBanner(modifier: Modifier = Modifier) {
    Surface(
        color = SoftPurple.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Text(
            text = "🎯 Chế độ luyện tập • Không đổi lịch SRS",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SoftPurple,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun ItalianAccentBar(
    onInsertAccent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ITALIAN_ACCENT_CHARS.forEach { accent ->
            Surface(
                onClick = { onInsertAccent(accent) },
                color = colors.cardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.2.dp, colors.cardBorder),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = accent,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveRecallExerciseView(
    item: WordWithDetails,
    exercise: StudyExercise,
    exerciseKey: Any,
    isPracticeOnly: Boolean,
    swipePreview: SwipeIntervalPreview,
    onRateCard: (ReviewRating) -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenWordDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val word = item.word
    val memoryLevel = remember(item.srsProgress) { item.srsProgress.toMemoryLevel() }

    var inputValue by remember(exerciseKey) { mutableStateOf(TextFieldValue("")) }
    var revealedHintCount by remember(exerciseKey) { mutableIntStateOf(0) }
    var selectedChoiceIndex by remember(exerciseKey) { mutableStateOf<Int?>(null) }
    var selectedArticle by remember(exerciseKey) { mutableStateOf<String?>(null) }
    var gradeResult by remember(exerciseKey) { mutableStateOf<GradeResult?>(null) }

    val exerciseTypeLabel = when (exercise) {
        is StudyExercise.MultipleChoice ->
            if (exercise.clozeSentence != null) "Điền khuyết (Trắc nghiệm)" else "Trắc nghiệm 4 lựa chọn"
        is StudyExercise.ArticleReflex -> "Phản xạ mạo từ"
        is StudyExercise.GenderReflex -> "Biến đổi giống / số"
        is StudyExercise.ClozeTyping -> "Điền khuyết (Gõ từ)"
        is StudyExercise.DirectTyping -> "Gõ từ tiếng Ý"
        StudyExercise.Flashcard -> "Thẻ nhớ"
    }

    fun playReinforcementAudio() {
        when (exercise) {
            is StudyExercise.ClozeTyping -> onSpeakSentence(exercise.fullSentenceAudio)
            is StudyExercise.MultipleChoice -> {
                if (exercise.clozeSentence != null) {
                    onSpeakSentence(exercise.audioText)
                } else {
                    onSpeakWord(exercise.audioText, null)
                }
            }
            is StudyExercise.ArticleReflex -> onSpeakWord(exercise.fullWordAudio, null)
            is StudyExercise.GenderReflex -> onSpeakWord(exercise.expectedAnswer, null)
            is StudyExercise.DirectTyping -> onSpeakWord(exercise.audioText, null)
            StudyExercise.Flashcard -> onSpeakWord(word.italianWord, word.article)
        }
    }

    fun submitTypingAnswer(expectedAnswer: String) {
        if (gradeResult != null || inputValue.text.isBlank()) return
        keyboardController?.hide()
        val result = AnswerGrader.grade(
            userInput = inputValue.text,
            expected = expectedAnswer,
            allowWithoutArticle = true
        )
        gradeResult = result
        playReinforcementAudio()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Main Exercise Card
            Surface(
                color = colors.cardSurface,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.8.dp, colors.cardBorder),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Metadata pill header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExerciseBadge(label = exerciseTypeLabel, color = colors.skyBlue)
                            ExerciseBadge(label = memoryLevel.shortLabel, color = memoryLevel.color)
                        }
                        if (exercise is StudyExercise.DirectTyping) {
                            Surface(
                                onClick = { onSpeakWord(exercise.audioText, null) },
                                color = colors.skyBlue.copy(alpha = 0.14f),
                                shape = CircleShape,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = "Nghe gợi ý phát âm",
                                        tint = colors.skyBlue,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }

                    when (exercise) {
                        is StudyExercise.MultipleChoice -> {
                            MultipleChoiceExerciseBody(
                                exercise = exercise,
                                selectedChoiceIndex = selectedChoiceIndex,
                                onSelectChoice = { idx ->
                                    if (gradeResult != null) return@MultipleChoiceExerciseBody
                                    selectedChoiceIndex = idx
                                    val isCorrect = idx == exercise.correctIndex
                                    gradeResult = if (isCorrect) {
                                        GradeResult.ExactMatch
                                    } else {
                                        GradeResult.Incorrect(exercise.options[exercise.correctIndex])
                                    }
                                    playReinforcementAudio()
                                }
                            )
                        }

                        is StudyExercise.ArticleReflex -> {
                            ArticleReflexExerciseBody(
                                exercise = exercise,
                                selectedArticle = selectedArticle,
                                onSelectArticle = { chosen ->
                                    if (gradeResult != null) return@ArticleReflexExerciseBody
                                    selectedArticle = chosen
                                    gradeResult = if (chosen == exercise.correctArticle) {
                                        GradeResult.ExactMatch
                                    } else {
                                        GradeResult.Incorrect(exercise.fullWordAudio)
                                    }
                                    playReinforcementAudio()
                                }
                            )
                        }

                        is StudyExercise.GenderReflex -> {
                            GenderReflexExerciseBody(
                                exercise = exercise,
                                inputValue = inputValue,
                                revealedHintCount = revealedHintCount,
                                isGraded = gradeResult != null,
                                onInputChange = { inputValue = it },
                                onInsertAccent = { ch ->
                                    inputValue = insertItalianAccentAtCursor(inputValue, ch)
                                },
                                onRevealHint = { revealedHintCount += 1 },
                                onSubmit = { submitTypingAnswer(exercise.expectedAnswer) }
                            )
                        }

                        is StudyExercise.ClozeTyping -> {
                            ClozeTypingExerciseBody(
                                exercise = exercise,
                                inputValue = inputValue,
                                revealedHintCount = revealedHintCount,
                                isGraded = gradeResult != null,
                                onInputChange = { inputValue = it },
                                onInsertAccent = { ch ->
                                    inputValue = insertItalianAccentAtCursor(inputValue, ch)
                                },
                                onRevealHint = { revealedHintCount += 1 },
                                onSubmit = { submitTypingAnswer(exercise.expectedAnswer) }
                            )
                        }

                        is StudyExercise.DirectTyping -> {
                            DirectTypingExerciseBody(
                                exercise = exercise,
                                inputValue = inputValue,
                                revealedHintCount = revealedHintCount,
                                isGraded = gradeResult != null,
                                onInputChange = { inputValue = it },
                                onInsertAccent = { ch ->
                                    inputValue = insertItalianAccentAtCursor(inputValue, ch)
                                },
                                onRevealHint = { revealedHintCount += 1 },
                                onSubmit = { submitTypingAnswer(exercise.expectedAnswer) }
                            )
                        }

                        StudyExercise.Flashcard -> Unit
                    }
                }
            }

            // Result Feedback Banner + Inspect Detail Button
            AnimatedVisibility(
                visible = gradeResult != null,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 })
            ) {
                gradeResult?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExerciseResultBanner(
                            result = result,
                            fullWordDisplay = ItalianWordFormatter.formatWithArticle(
                                word.article,
                                word.italianWord
                            ),
                            nuanceNote = word.nuanceNote,
                            completedSentence = (exercise as? StudyExercise.ClozeTyping)?.fullSentenceAudio,
                            onReplayAudio = { playReinforcementAudio() }
                        )

                        OutlinedButton(
                            onClick = onOpenWordDetail,
                            border = BorderStroke(1.3.dp, colors.skyBlue.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.skyBlue.copy(alpha = 0.08f),
                                contentColor = colors.skyBlue
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Xem chi tiết từ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Bottom Post-Grading Action Bar
        gradeResult?.let { result ->
            Surface(
                color = colors.cardSurface,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column {
                    HorizontalDivider(color = colors.cardBorder)
                    ExercisePostGradeBottomBar(
                        result = result,
                        isPracticeOnly = isPracticeOnly,
                        swipePreview = swipePreview,
                        onForgot = { onRateCard(ReviewRating.AGAIN) },
                        onRemembered = { onRateCard(ReviewRating.GOOD) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MultipleChoiceExerciseBody(
    exercise: StudyExercise.MultipleChoice,
    selectedChoiceIndex: Int?,
    onSelectChoice: (Int) -> Unit
) {
    val colors = AppTheme.colors
    val isAnswered = selectedChoiceIndex != null

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!exercise.clozeSentence.isNullOrBlank()) {
            Surface(
                color = colors.elevatedSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formatClozeSentenceText(exercise.clozeSentence, colors.skyBlue),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Text(
            text = exercise.promptVietnamese,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = colors.primaryGreen
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            exercise.options.forEachIndexed { index, option ->
                val isSelected = selectedChoiceIndex == index
                val isCorrectOption = index == exercise.correctIndex
                val bgColor = when {
                    !isAnswered -> colors.elevatedSurface
                    isCorrectOption -> colors.primaryGreen.copy(alpha = 0.16f)
                    isSelected -> colors.coralRed.copy(alpha = 0.16f)
                    else -> colors.elevatedSurface.copy(alpha = 0.6f)
                }
                val borderColor = when {
                    !isAnswered -> colors.cardBorder
                    isCorrectOption -> colors.primaryGreen
                    isSelected -> colors.coralRed
                    else -> colors.cardBorder
                }
                val textColor = when {
                    !isAnswered -> colors.textPrimary
                    isCorrectOption -> colors.primaryGreen
                    isSelected -> colors.coralRed
                    else -> colors.textMuted
                }

                Surface(
                    onClick = { onSelectChoice(index) },
                    enabled = !isAnswered,
                    color = bgColor,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(if (isAnswered && (isCorrectOption || isSelected)) 2.dp else 1.2.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = borderColor.copy(alpha = 0.18f),
                            shape = CircleShape,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = ('A' + index).toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = textColor
                                )
                            }
                        }
                        Text(
                            text = option,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArticleReflexExerciseBody(
    exercise: StudyExercise.ArticleReflex,
    selectedArticle: String?,
    onSelectArticle: (String) -> Unit
) {
    val colors = AppTheme.colors
    val isAnswered = selectedArticle != null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Chọn mạo từ xác định đúng:",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textSecondary
        )

        val previewText = if (isAnswered) {
            exercise.fullWordAudio
        } else {
            "___  ${exercise.cleanWord}"
        }
        Text(
            text = previewText,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Text(
            text = exercise.meaningVietnamese,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.primaryGreen,
            textAlign = TextAlign.Center
        )

        // 2x2 grid for il / lo / la / l'
        val rows = remember(exercise.options) { exercise.options.chunked(2) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowOptions.forEach { articleOption ->
                        val isSelected = selectedArticle == articleOption
                        val isCorrect = articleOption == exercise.correctArticle
                        val bgColor = when {
                            !isAnswered -> colors.elevatedSurface
                            isCorrect -> colors.primaryGreen.copy(alpha = 0.16f)
                            isSelected -> colors.coralRed.copy(alpha = 0.16f)
                            else -> colors.elevatedSurface.copy(alpha = 0.55f)
                        }
                        val borderColor = when {
                            !isAnswered -> colors.skyBlue.copy(alpha = 0.45f)
                            isCorrect -> colors.primaryGreen
                            isSelected -> colors.coralRed
                            else -> colors.cardBorder
                        }
                        val contentColor = when {
                            !isAnswered -> colors.textPrimary
                            isCorrect -> colors.primaryGreen
                            isSelected -> colors.coralRed
                            else -> colors.textMuted
                        }

                        Surface(
                            onClick = { onSelectArticle(articleOption) },
                            enabled = !isAnswered,
                            color = bgColor,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                width = if (isAnswered && (isCorrect || isSelected)) 2.dp else 1.5.dp,
                                color = borderColor
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = articleOption,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = contentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenderReflexExerciseBody(
    exercise: StudyExercise.GenderReflex,
    inputValue: TextFieldValue,
    revealedHintCount: Int,
    isGraded: Boolean,
    onInputChange: (TextFieldValue) -> Unit,
    onInsertAccent: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = SoftPurple.copy(alpha = 0.14f),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = "Đổi sang: ${exercise.targetLabel}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = SoftPurple,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        Text(
            text = exercise.baseWord,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary
        )

        if (exercise.meaningVietnamese.isNotBlank()) {
            Text(
                text = exercise.meaningVietnamese,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primaryGreen
            )
        }

        TypingInputSection(
            placeholder = "Gõ dạng ${exercise.targetLabel.lowercase()}...",
            expectedAnswer = exercise.expectedAnswer,
            inputValue = inputValue,
            revealedHintCount = revealedHintCount,
            isGraded = isGraded,
            onInputChange = onInputChange,
            onInsertAccent = onInsertAccent,
            onRevealHint = onRevealHint,
            onSubmit = onSubmit
        )
    }
}

@Composable
private fun ClozeTypingExerciseBody(
    exercise: StudyExercise.ClozeTyping,
    inputValue: TextFieldValue,
    revealedHintCount: Int,
    isGraded: Boolean,
    onInputChange: (TextFieldValue) -> Unit,
    onInsertAccent: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = colors.elevatedSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatClozeSentenceText(exercise.sentenceWithBlank, colors.skyBlue),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (exercise.sentenceVietnamese.isNotBlank()) {
                    Text(
                        text = exercise.sentenceVietnamese,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }

        TypingInputSection(
            placeholder = "Điền từ tiếng Ý vào chỗ trống...",
            expectedAnswer = exercise.expectedAnswer,
            inputValue = inputValue,
            revealedHintCount = revealedHintCount,
            isGraded = isGraded,
            onInputChange = onInputChange,
            onInsertAccent = onInsertAccent,
            onRevealHint = onRevealHint,
            onSubmit = onSubmit
        )
    }
}

@Composable
private fun DirectTypingExerciseBody(
    exercise: StudyExercise.DirectTyping,
    inputValue: TextFieldValue,
    revealedHintCount: Int,
    isGraded: Boolean,
    onInputChange: (TextFieldValue) -> Unit,
    onInsertAccent: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (exercise.partOfSpeech.isNotBlank()) {
                ExerciseBadge(label = exercise.partOfSpeech, color = SoftPurple)
            }
            if (!exercise.articleHint.isNullOrBlank()) {
                ExerciseBadge(label = "Mạo từ: ${exercise.articleHint}", color = colors.warmOrange)
            }
        }

        Text(
            text = exercise.promptVietnamese,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = colors.primaryGreen
        )

        TypingInputSection(
            placeholder = "Gõ từ tiếng Ý...",
            expectedAnswer = exercise.expectedAnswer,
            inputValue = inputValue,
            revealedHintCount = revealedHintCount,
            isGraded = isGraded,
            onInputChange = onInputChange,
            onInsertAccent = onInsertAccent,
            onRevealHint = onRevealHint,
            onSubmit = onSubmit
        )
    }
}

@Composable
private fun TypingInputSection(
    placeholder: String,
    expectedAnswer: String,
    inputValue: TextFieldValue,
    revealedHintCount: Int,
    isGraded: Boolean,
    onInputChange: (TextFieldValue) -> Unit,
    onInsertAccent: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors
    val letterCount = remember(expectedAnswer) { expectedAnswer.count { it.isLetter() } }
    val canRevealMore = revealedHintCount < (letterCount - 1).coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (revealedHintCount > 0 && !isGraded) {
            val hintPreview = remember(expectedAnswer, revealedHintCount) {
                ExerciseEngine.buildProgressiveHint(expectedAnswer, revealedHintCount)
            }
            Surface(
                color = colors.nuanceTintBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.goldenBannerBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "💡 Gợi ý: $hintPreview",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.warmOrange,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        OutlinedTextField(
            value = inputValue,
            onValueChange = { if (!isGraded) onInputChange(it) },
            enabled = !isGraded,
            singleLine = true,
            placeholder = { Text(placeholder, color = colors.textMuted) },
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { onSubmit() }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primaryGreen,
                unfocusedBorderColor = colors.cardBorder,
                focusedContainerColor = colors.elevatedSurface,
                unfocusedContainerColor = colors.elevatedSurface,
                disabledContainerColor = colors.elevatedSurface.copy(alpha = 0.7f),
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                disabledTextColor = colors.textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (!isGraded) {
            ItalianAccentBar(onInsertAccent = onInsertAccent)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRevealHint,
                    enabled = canRevealMore,
                    border = BorderStroke(
                        1.4.dp,
                        if (canRevealMore) colors.warmOrange.copy(alpha = 0.65f) else colors.cardBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.warmOrange.copy(alpha = 0.08f),
                        contentColor = colors.warmOrange
                    ),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lightbulb,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "💡 Gợi ý",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                ChunkyButton(
                    onClick = onSubmit,
                    enabled = inputValue.text.isNotBlank(),
                    containerColor = colors.primaryGreen,
                    depthColor = colors.primaryGreenDepth,
                    contentColor = OnActionGreen,
                    minHeight = 50.dp,
                    cornerRadius = 16.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Kiểm tra",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseResultBanner(
    result: GradeResult,
    fullWordDisplay: String,
    nuanceNote: String,
    completedSentence: String?,
    onReplayAudio: () -> Unit
) {
    val colors = AppTheme.colors
    val (bgColor, borderColor, accentColor, icon, headline, subtitle) = when (result) {
        GradeResult.ExactMatch -> ResultBannerStyle(
            bgColor = colors.mintBannerBg,
            borderColor = colors.primaryGreen.copy(alpha = 0.55f),
            accentColor = colors.primaryGreen,
            icon = Icons.Rounded.CheckCircle,
            headline = "Chính xác!",
            subtitle = fullWordDisplay
        )

        is GradeResult.AccentWarning -> ResultBannerStyle(
            bgColor = colors.nuanceTintBg,
            borderColor = colors.warmOrange.copy(alpha = 0.65f),
            accentColor = colors.warmOrange,
            icon = Icons.Rounded.WarningAmber,
            headline = "Chuẩn rồi! Chú ý dấu trọng âm: ${result.correctForm}",
            subtitle = fullWordDisplay
        )

        is GradeResult.Incorrect -> ResultBannerStyle(
            bgColor = colors.coralRed.copy(alpha = 0.12f),
            borderColor = colors.coralRed.copy(alpha = 0.55f),
            accentColor = colors.coralRed,
            icon = Icons.Rounded.ErrorOutline,
            headline = "Chưa chính xác",
            subtitle = "Đáp án đúng: ${result.correctForm}"
        )
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                }
                Surface(
                    onClick = onReplayAudio,
                    color = colors.cardSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe lại phát âm",
                            tint = colors.skyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (!completedSentence.isNullOrBlank()) {
                Text(
                    text = completedSentence,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }

            if (result is GradeResult.Incorrect && nuanceNote.isNotBlank()) {
                Text(
                    text = "💡 $nuanceNote",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

private data class ResultBannerStyle(
    val bgColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val headline: String,
    val subtitle: String
)

@Composable
private fun ExercisePostGradeBottomBar(
    result: GradeResult,
    isPracticeOnly: Boolean,
    swipePreview: SwipeIntervalPreview,
    onForgot: () -> Unit,
    onRemembered: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    if (isPracticeOnly) {
        val isPass = result.isPass
        ChunkyButton(
            onClick = { if (isPass) onRemembered() else onForgot() },
            containerColor = if (isPass) colors.primaryGreen else colors.skyBlue,
            depthColor = if (isPass) colors.primaryGreenDepth else colors.skyBlueDepth,
            contentColor = if (isPass) OnActionGreen else OnSkyBlue,
            minHeight = 52.dp,
            cornerRadius = 16.dp,
            modifier = modifier
        ) {
            Text(
                text = "Tiếp tục →",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }
        return
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (result.isPass) {
            // Secondary override button ("Quên / Ôn lại") + Primary highlighted ("Đã nhớ • Tiếp tục")
            OutlinedButton(
                onClick = onForgot,
                border = BorderStroke(1.5.dp, colors.coralRed.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.coralRed),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(0.95f)
                    .height(54.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Quên / Ôn lại",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = swipePreview.forgotShort,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            ChunkyButton(
                onClick = onRemembered,
                containerColor = colors.primaryGreen,
                depthColor = colors.primaryGreenDepth,
                contentColor = OnActionGreen,
                cornerRadius = 16.dp,
                minHeight = 54.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(1.25f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Đã nhớ • Tiếp tục",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Text(
                        text = swipePreview.rememberedShort,
                        style = MaterialTheme.typography.labelSmall,
                        color = OnActionGreen.copy(alpha = 0.9f)
                    )
                }
            }
        } else {
            // Primary highlighted ("Quên / Ôn lại") + Secondary override ("Đã nhớ • Tiếp tục")
            ChunkyButton(
                onClick = onForgot,
                containerColor = colors.coralRed,
                depthColor = colors.coralRedDepth,
                contentColor = OnCoralAgain,
                cornerRadius = 16.dp,
                minHeight = 54.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(1.25f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Quên / Ôn lại",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Text(
                        text = swipePreview.forgotShort,
                        style = MaterialTheme.typography.labelSmall,
                        color = OnCoralAgain.copy(alpha = 0.9f)
                    )
                }
            }

            OutlinedButton(
                onClick = onRemembered,
                border = BorderStroke(1.5.dp, colors.primaryGreen.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryGreen),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(0.95f)
                    .height(54.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Đã nhớ • Tiếp tục",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = swipePreview.rememberedShort,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseBadge(
    label: String,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private fun formatClozeSentenceText(sentence: String, blankColor: Color) = buildAnnotatedString {
    val blankToken = "______"
    var cursor = 0
    while (cursor < sentence.length) {
        val idx = sentence.indexOf(blankToken, cursor)
        if (idx < 0) {
            append(sentence.substring(cursor))
            break
        }
        if (idx > cursor) {
            append(sentence.substring(cursor, idx))
        }
        withStyle(
            SpanStyle(
                color = blankColor,
                fontWeight = FontWeight.Black,
                background = blankColor.copy(alpha = 0.14f)
            )
        ) {
            append("  ______  ")
        }
        cursor = idx + blankToken.length
    }
}
