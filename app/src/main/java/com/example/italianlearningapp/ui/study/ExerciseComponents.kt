package com.example.italianlearningapp.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.practice.AnswerGrader
import com.example.italianlearningapp.domain.practice.ExerciseEngine
import com.example.italianlearningapp.domain.practice.GradeResult
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.TypingDiffResult
import com.example.italianlearningapp.domain.toMemoryLevel
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.SoftPurple
import com.example.italianlearningapp.util.ItalianWordFormatter

@Composable
fun ActiveRecallExerciseView(
    item: WordWithDetails,
    exercise: StudyExercise,
    exerciseKey: Any,
    isPracticeOnly: Boolean,
    ratingPreviews: Map<ReviewRating, Long>,
    onRateCard: (ReviewRating) -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenWordDetail: () -> Unit,
    modifier: Modifier = Modifier,
    typingGradeResult: GradeResult? = null,
    typingDiff: TypingDiffResult? = null,
    awaitingCorrection: Boolean = false,
    correctionCompleted: Boolean = false,
    correctionAttemptError: String? = null,
    onSubmitTypingAnswer: (String) -> GradeResult? = { null },
    onSubmitCorrection: (String) -> GradeResult? = { null },
    onSkipCorrection: () -> Unit = {},
    showEnglishGloss: Boolean = true
) {
    val colors = AppTheme.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val word = item.word
    val memoryLevel = remember(item.srsProgress) { item.srsProgress.toMemoryLevel() }

    var inputValue by remember(exerciseKey) { mutableStateOf(TextFieldValue("")) }
    var correctionValue by remember(exerciseKey) { mutableStateOf(TextFieldValue("")) }
    var revealedHintCount by remember(exerciseKey) { mutableIntStateOf(0) }
    var selectedChoiceIndex by remember(exerciseKey) { mutableStateOf<Int?>(null) }
    var selectedArticle by remember(exerciseKey) { mutableStateOf<String?>(null) }
    var selectedPreposition by remember(exerciseKey) { mutableStateOf<String?>(null) }
    var localNonTypingGradeResult by remember(exerciseKey) { mutableStateOf<GradeResult?>(null) }

    val gradeResult = typingGradeResult ?: localNonTypingGradeResult

    val exerciseTypeLabel = when (exercise) {
        is StudyExercise.MultipleChoice ->
            if (exercise.clozeSentence != null) "Điền khuyết (Trắc nghiệm)" else "Trắc nghiệm 4 lựa chọn"
        is StudyExercise.ArticleReflex -> "Phản xạ mạo từ"
        is StudyExercise.GenderReflex -> "Biến đổi giống / số"
        is StudyExercise.ClozeTyping -> "Điền khuyết (Gõ từ)"
        is StudyExercise.DirectTyping -> "Gõ từ tiếng Ý"
        is StudyExercise.ConjugationTyping -> "Chia động từ"
        is StudyExercise.PrepositionFill ->
            if (exercise.isTypingInput) "Điền giới từ (Gõ từ)" else "Phản xạ giới từ"
        StudyExercise.Flashcard -> "Thẻ nhớ"
    }

    fun playReinforcementAudio() {
        when (exercise) {
            is StudyExercise.ClozeTyping -> onSpeakSentence(exercise.fullSentenceAudio)
            is StudyExercise.PrepositionFill -> onSpeakSentence(exercise.fullSentenceAudio)
            is StudyExercise.ConjugationTyping -> onSpeakWord(exercise.spokenAnswer, null)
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

    fun submitTypingAnswer(
        expectedAnswer: String,
        allowWithoutArticle: Boolean = true,
        isConjugation: Boolean = false
    ) {
        if (gradeResult != null || inputValue.text.isBlank()) return
        val vmResult = onSubmitTypingAnswer(inputValue.text)
        if (vmResult == null) {
            localNonTypingGradeResult = if (isConjugation) {
                AnswerGrader.gradeConjugation(
                    userInput = inputValue.text,
                    expected = expectedAnswer
                )
            } else {
                AnswerGrader.grade(
                    userInput = inputValue.text,
                    expected = expectedAnswer,
                    allowWithoutArticle = allowWithoutArticle
                )
            }
            keyboardController?.hide()
        } else if (vmResult.isPass) {
            keyboardController?.hide()
        }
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
                            if (SrsScheduler.isLeech(item.srsProgress)) {
                                LeechPillBadge()
                            }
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

                    val atomicBadgeLabel = exercise.atomicSenseSelection?.buildBadgeLabel()
                    if (atomicBadgeLabel != null) {
                        ExerciseBadge(label = atomicBadgeLabel, color = SoftPurple)
                    }

                    when (exercise) {
                        is StudyExercise.MultipleChoice -> {
                            val fallbackExample = remember(word.examplesJson) {
                                runCatching {
                                    AiDictionaryService.defaultJson()
                                        .decodeFromString<List<BilingualExample>>(word.examplesJson)
                                }.getOrDefault(emptyList()).firstOrNull { it.italian.isNotBlank() }
                            }
                            val mcExampleIt = exercise.senseSelection?.targetSense?.exampleIt
                                ?.trim()
                                ?.ifBlank { fallbackExample?.italian.orEmpty() }
                                ?: fallbackExample?.italian.orEmpty()
                            val mcExampleVi = exercise.senseSelection?.targetSense?.exampleVi
                                ?.trim()
                                ?.ifBlank { fallbackExample?.vietnamese.orEmpty() }
                                ?: fallbackExample?.vietnamese.orEmpty()
                            val mcEnglishGloss = exercise.senseSelection?.targetSense?.englishMeaning
                                ?.trim()
                                ?.ifBlank { word.englishMeaning.trim() }
                                ?: word.englishMeaning.trim()

                            MultipleChoiceExerciseBody(
                                exercise = exercise,
                                targetWord = word.italianWord,
                                exampleIt = mcExampleIt,
                                exampleVi = mcExampleVi,
                                englishGloss = mcEnglishGloss,
                                showEnglishGloss = showEnglishGloss,
                                onSpeakSentence = onSpeakSentence,
                                selectedChoiceIndex = selectedChoiceIndex,
                                onSelectChoice = { idx ->
                                    if (gradeResult != null) return@MultipleChoiceExerciseBody
                                    selectedChoiceIndex = idx
                                    val isCorrect = idx == exercise.correctIndex
                                    localNonTypingGradeResult = if (isCorrect) {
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
                                    localNonTypingGradeResult = if (chosen == exercise.correctArticle) {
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

                        is StudyExercise.ConjugationTyping -> {
                            ConjugationTypingExerciseBody(
                                exercise = exercise,
                                inputValue = inputValue,
                                revealedHintCount = revealedHintCount,
                                isGraded = gradeResult != null,
                                onInputChange = { inputValue = it },
                                onInsertAccent = { ch ->
                                    inputValue = insertItalianAccentAtCursor(inputValue, ch)
                                },
                                onRevealHint = { revealedHintCount += 1 },
                                onSubmit = {
                                    submitTypingAnswer(
                                        expectedAnswer = exercise.expectedAnswer,
                                        allowWithoutArticle = false,
                                        isConjugation = true
                                    )
                                }
                            )
                        }

                        is StudyExercise.PrepositionFill -> {
                            PrepositionFillExerciseBody(
                                exercise = exercise,
                                selectedPreposition = selectedPreposition,
                                inputValue = inputValue,
                                revealedHintCount = revealedHintCount,
                                isGraded = gradeResult != null,
                                onSelectPreposition = { chosen ->
                                    if (gradeResult != null) return@PrepositionFillExerciseBody
                                    selectedPreposition = chosen
                                    localNonTypingGradeResult = if (
                                        AnswerGrader.normalizeForGrading(chosen) ==
                                        AnswerGrader.normalizeForGrading(exercise.expectedPreposition)
                                    ) {
                                        GradeResult.ExactMatch
                                    } else {
                                        GradeResult.Incorrect(exercise.expectedPreposition)
                                    }
                                    playReinforcementAudio()
                                },
                                onInputChange = { inputValue = it },
                                onInsertAccent = { ch ->
                                    inputValue = insertItalianAccentAtCursor(inputValue, ch)
                                },
                                onRevealHint = { revealedHintCount += 1 },
                                onSubmit = {
                                    submitTypingAnswer(
                                        expectedAnswer = exercise.expectedPreposition,
                                        allowWithoutArticle = false,
                                        isConjugation = false
                                    )
                                }
                            )
                        }

                        StudyExercise.Flashcard -> Unit
                    }
                }
            }

            // Result Feedback Banner + Active Error Correction + Grammar Reference + Detail Button
            AnimatedVisibility(
                visible = gradeResult != null,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 })
            ) {
                gradeResult?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val bannerSubtitle = when (exercise) {
                            is StudyExercise.ConjugationTyping ->
                                "${exercise.subjectPronoun} ${exercise.expectedAnswer}"
                            is StudyExercise.PrepositionFill ->
                                "${exercise.targetWordDisplay} • giới từ: ${exercise.expectedPreposition}"
                            else -> ItalianWordFormatter.formatWithArticle(
                                word.article,
                                word.italianWord
                            )
                        }
                        val completedSentence = when (exercise) {
                            is StudyExercise.ClozeTyping -> exercise.fullSentenceAudio
                            is StudyExercise.PrepositionFill -> exercise.fullSentenceAudio
                            else -> null
                        }

                        val postAnswerEnglishGloss = if (showEnglishGloss &&
                            exercise !is StudyExercise.MultipleChoice
                        ) {
                            exercise.atomicSenseSelection?.targetSense?.englishMeaning
                                ?.trim()
                                ?.ifBlank { word.englishMeaning.trim() }
                                ?: word.englishMeaning.trim()
                        } else {
                            null
                        }

                        ExerciseResultBanner(
                            result = result,
                            fullWordDisplay = bannerSubtitle,
                            nuanceNote = word.nuanceNote,
                            completedSentence = completedSentence,
                            onReplayAudio = { playReinforcementAudio() },
                            typingDiff = typingDiff,
                            correctionCompleted = correctionCompleted,
                            correctionAccentNote = if (correctionCompleted) correctionAttemptError else null,
                            englishGlossLine = postAnswerEnglishGloss?.takeIf { it.isNotBlank() }
                        )

                        if (awaitingCorrection) {
                            ActiveErrorCorrectionCard(
                                correctionValue = correctionValue,
                                errorHint = correctionAttemptError,
                                onValueChange = { correctionValue = it },
                                onInsertAccent = { ch ->
                                    correctionValue = insertItalianAccentAtCursor(correctionValue, ch)
                                },
                                onSubmitCorrection = {
                                    val check = onSubmitCorrection(correctionValue.text)
                                    if (check?.isPass == true) {
                                        keyboardController?.hide()
                                        playReinforcementAudio()
                                    }
                                },
                                onSkipCorrection = {
                                    keyboardController?.hide()
                                    onSkipCorrection()
                                }
                            )
                        }

                        if (exercise is StudyExercise.ConjugationTyping) {
                            ConjugationPostAnswerCard(exercise = exercise)
                        }

                        if (exercise is StudyExercise.PrepositionFill && exercise.ruleNote.isNotBlank()) {
                            PrepositionRuleNoteCard(ruleNote = exercise.ruleNote)
                        }

                        val postAnswerSenseSelection = exercise.atomicSenseSelection
                        if (postAnswerSenseSelection?.isAtomicActive == true &&
                            postAnswerSenseSelection.otherSenses.isNotEmpty()
                        ) {
                            CollapsibleOtherSensesSection(
                                otherSenses = postAnswerSenseSelection.otherSenses,
                                targetWord = word.italianWord,
                                resetKey = exerciseKey,
                                onSpeakSentence = onSpeakSentence
                            )
                        }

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

        // Bottom Post-Grading Action Bar (collapsed while awaiting active error correction)
        if (gradeResult != null && !awaitingCorrection) {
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
                        result = gradeResult,
                        isPracticeOnly = isPracticeOnly,
                        ratingPreviews = ratingPreviews,
                        onRate = onRateCard,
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
private fun ActiveErrorCorrectionCard(
    correctionValue: TextFieldValue,
    errorHint: String?,
    onValueChange: (TextFieldValue) -> Unit,
    onInsertAccent: (String) -> Unit,
    onSubmitCorrection: () -> Unit,
    onSkipCorrection: () -> Unit
) {
    val colors = AppTheme.colors
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, colors.warmOrange.copy(alpha = 0.7f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Gõ lại đáp án đúng để chốt trí nhớ:",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = colors.warmOrange
            )

            OutlinedTextField(
                value = correctionValue,
                onValueChange = onValueChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Nhập lại đáp án tiếng Ý...",
                        color = colors.textMuted
                    )
                },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onSubmitCorrection() }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.warmOrange,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedContainerColor = colors.elevatedSurface,
                    unfocusedContainerColor = colors.elevatedSurface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )

            if (!errorHint.isNullOrBlank()) {
                Text(
                    text = errorHint,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.coralRed
                )
            }

            ItalianAccentBar(onInsertAccent = onInsertAccent)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChunkyButton(
                    onClick = onSubmitCorrection,
                    enabled = correctionValue.text.isNotBlank(),
                    containerColor = colors.primaryGreen,
                    depthColor = colors.primaryGreenDepth,
                    contentColor = OnActionGreen,
                    minHeight = 46.dp,
                    cornerRadius = 14.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Xác nhận sửa lỗi",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                TextButton(
                    onClick = onSkipCorrection,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Bỏ qua lần này",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun MultipleChoiceExerciseBody(
    exercise: StudyExercise.MultipleChoice,
    targetWord: String,
    exampleIt: String,
    exampleVi: String,
    englishGloss: String,
    showEnglishGloss: Boolean,
    onSpeakSentence: (String) -> Unit,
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

        // Contextual example + optional EN gloss revealed strictly after selecting an option
        AnimatedVisibility(
            visible = isAnswered && (exampleIt.isNotBlank() || (showEnglishGloss && englishGloss.isNotBlank())),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 })
        ) {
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
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (exampleIt.isNotBlank()) {
                            Text(
                                text = "Ví dụ ngữ cảnh",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textMuted
                            )
                            Text(
                                text = highlightTargetWordInSentence(
                                    sentence = exampleIt,
                                    targetWord = targetWord,
                                    highlightColor = colors.primaryGreen
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                            if (exampleVi.isNotBlank()) {
                                Text(
                                    text = exampleVi,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        if (showEnglishGloss && englishGloss.isNotBlank()) {
                            Text(
                                text = "EN: $englishGloss",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (exampleIt.isNotBlank()) {
                        Surface(
                            onClick = { onSpeakSentence(exampleIt) },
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
        if (exercise.senseSelection?.isAtomicActive == true &&
            exercise.targetMeaningVietnamese.isNotBlank()
        ) {
            Text(
                text = exercise.targetMeaningVietnamese,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = colors.primaryGreen
            )
        }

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
private fun ConjugationTypingExerciseBody(
    exercise: StudyExercise.ConjugationTyping,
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
        // Infinitive + Vietnamese meaning
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = exercise.infinitive,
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
        }

        // Tense + target pronoun chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExerciseBadge(label = exercise.tenseName, color = SoftPurple)
            ExerciseBadge(label = "Ngôi: ${exercise.subjectPronoun}", color = colors.warmOrange)
        }

        Surface(
            color = colors.elevatedSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Chia động từ '${exercise.infinitive}' — ${exercise.tenseName} — ngôi '${exercise.subjectPronoun}'",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        TypingInputSection(
            placeholder = "Gõ dạng đã chia cho ngôi '${exercise.subjectPronoun}'...",
            expectedAnswer = exercise.spokenAnswer,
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
private fun ConjugationPostAnswerCard(
    exercise: StudyExercise.ConjugationTyping
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bảng nhanh • ${exercise.tenseName}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = SoftPurple
                )
                if (exercise.isIrregular) {
                    ExerciseBadge(label = "Bất quy tắc", color = colors.warmOrange)
                }
            }

            if (exercise.auxiliaryNote.isNotBlank()) {
                Text(
                    text = exercise.auxiliaryNote,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }

            if (exercise.tenseMiniForms.isNotEmpty()) {
                val rows = remember(exercise.tenseMiniForms) { exercise.tenseMiniForms.chunked(2) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { pairRow ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pairRow.forEach { (pronoun, form) ->
                                val isTarget = pronoun == exercise.subjectPronoun
                                Surface(
                                    color = if (isTarget) {
                                        colors.primaryGreen.copy(alpha = 0.14f)
                                    } else {
                                        colors.elevatedSurface
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = if (isTarget) {
                                        BorderStroke(1.2.dp, colors.primaryGreen.copy(alpha = 0.6f))
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = pronoun,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isTarget) colors.primaryGreen else colors.textMuted
                                        )
                                        Text(
                                            text = form,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isTarget) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pairRow.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrepositionFillExerciseBody(
    exercise: StudyExercise.PrepositionFill,
    selectedPreposition: String?,
    inputValue: TextFieldValue,
    revealedHintCount: Int,
    isGraded: Boolean,
    onSelectPreposition: (String) -> Unit,
    onInputChange: (TextFieldValue) -> Unit,
    onInsertAccent: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = AppTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (exercise.targetWordDisplay.isNotBlank()) {
            ExerciseBadge(label = "Cụm từ: ${exercise.targetWordDisplay}", color = colors.warmOrange)
        }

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

        if (exercise.isTypingInput) {
            TypingInputSection(
                placeholder = "Gõ giới từ thích hợp (vd: a, in, della, all')...",
                expectedAnswer = exercise.expectedPreposition,
                inputValue = inputValue,
                revealedHintCount = revealedHintCount,
                isGraded = isGraded,
                onInputChange = onInputChange,
                onInsertAccent = onInsertAccent,
                onRevealHint = onRevealHint,
                onSubmit = onSubmit
            )
        } else {
            // 2x2 quick-tap preposition chips
            val rows = remember(exercise.options) { exercise.options.chunked(2) }
            val isAnswered = selectedPreposition != null
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowOptions.forEach { option ->
                            val isSelected = selectedPreposition == option
                            val isCorrect = AnswerGrader.normalizeForGrading(option) ==
                                AnswerGrader.normalizeForGrading(exercise.expectedPreposition)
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
                                onClick = { onSelectPreposition(option) },
                                enabled = !isAnswered,
                                color = bgColor,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(
                                    width = if (isAnswered && (isCorrect || isSelected)) 2.dp else 1.5.dp,
                                    color = borderColor
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(60.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = option,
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
}

@Composable
private fun PrepositionRuleNoteCard(
    ruleNote: String
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.nuanceTintBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.goldenBannerBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "🔀 Quy tắc dùng giới từ",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.warmOrange
            )
            Text(
                text = ruleNote,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )
        }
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
