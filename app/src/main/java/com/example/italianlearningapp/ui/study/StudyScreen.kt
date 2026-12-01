package com.example.italianlearningapp.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SlowMotionVideo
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.data.remote.GenderForms
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.domain.GrammaticalGender
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.SwipeIntervalPreview
import com.example.italianlearningapp.domain.conjugationVerbTitle
import com.example.italianlearningapp.domain.defaultSelectedGender
import com.example.italianlearningapp.domain.formatGenderDisplayWord
import com.example.italianlearningapp.domain.practice.StudyExercise
import com.example.italianlearningapp.domain.practice.StudyMode
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.domain.toMemoryLevel
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.components.ConjugationBottomSheet
import com.example.italianlearningapp.ui.components.GenderTogglePillBar
import com.example.italianlearningapp.ui.components.MissingApiKeyDialog
import com.example.italianlearningapp.ui.components.PrepositionGuideBottomSheet
import com.example.italianlearningapp.ui.components.RelatedWordsChipsSection
import com.example.italianlearningapp.ui.components.WordDetailEditSheet
import com.example.italianlearningapp.ui.components.WordSensesBottomSheet
import com.example.italianlearningapp.ui.components.decodePrepositionGuideOrNull
import com.example.italianlearningapp.ui.components.formatPrepositionPillLabel
import com.example.italianlearningapp.ui.home.formatItalianDisplayWord
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnCoralAgain
import com.example.italianlearningapp.ui.theme.OnSkyBlue
import com.example.italianlearningapp.ui.theme.OnSunnyYellow
import com.example.italianlearningapp.ui.theme.SoftPurple
import com.example.italianlearningapp.ui.viewmodel.StudyCardItem
import com.example.italianlearningapp.ui.viewmodel.StudyUiState
import com.example.italianlearningapp.ui.viewmodel.StudyViewModel
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun StudyScreen(
    viewModel: StudyViewModel,
    isPracticeOnly: Boolean = false,
    onNavigateBack: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakWordSlow: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit,
    existingWordsByNormalizedKey: Map<String, WordWithDetails> = emptyMap(),
    queuedRelatedNormalizedKeys: Set<String> = emptySet(),
    onEnqueueRelatedWord: (RelatedWordSuggestion) -> Unit = {},
    onEnrichWordWithAi: ((WordWithDetails, (Result<WordWithDetails>) -> Unit) -> Unit)? = null,
    onSaveEditedWord: ((WordEntity, VerbConjugationEntity?) -> Unit)? = null,
    onDeleteWord: ((Long) -> Unit)? = null
) {
    LaunchedEffect(isPracticeOnly) {
        viewModel.startSession(isPracticeOnly = isPracticeOnly)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var inspectedRelatedWord by remember { mutableStateOf<WordWithDetails?>(null) }
    var isEnrichingRelatedWord by remember { mutableStateOf(false) }

    StudyScreenContent(
        uiState = uiState,
        existingWordsByNormalizedKey = existingWordsByNormalizedKey,
        queuedRelatedNormalizedKeys = queuedRelatedNormalizedKeys,
        onOpenExistingRelatedWord = { existing -> inspectedRelatedWord = existing },
        onEnqueueRelatedWord = onEnqueueRelatedWord,
        onNavigateBack = onNavigateBack,
        onSelectStudyMode = viewModel::selectStudyMode,
        onFlipCard = viewModel::flipCard,
        onRateCard = viewModel::rateCurrentCard,
        onUndoSwipe = viewModel::undoLastSwipe,
        onSpeakWord = onSpeakWord,
        onSpeakWordSlow = onSpeakWordSlow,
        onSpeakSentence = onSpeakSentence,
        onOpenConjugation = viewModel::openConjugationSheet,
        onOpenAiDialog = viewModel::openAiDialog
    )

    val currentWord = uiState.currentWord
    if (uiState.showConjugationSheet && currentWord?.verbConjugation != null) {
        ConjugationBottomSheet(
            infinitive = currentWord.word.conjugationVerbTitle(),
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

    inspectedRelatedWord?.let { target ->
        WordDetailEditSheet(
            existingWord = target,
            onSpeak = onSpeakWord,
            onSpeakSentence = onSpeakSentence,
            isEnrichingWithAi = isEnrichingRelatedWord,
            existingWordsByNormalizedKey = existingWordsByNormalizedKey,
            queuedRelatedNormalizedKeys = queuedRelatedNormalizedKeys,
            onOpenRelatedWord = { nextExisting -> inspectedRelatedWord = nextExisting },
            onEnqueueRelatedWord = onEnqueueRelatedWord,
            onEnrichWithAi = onEnrichWordWithAi?.let { enricher ->
                {
                    if (!isEnrichingRelatedWord) {
                        isEnrichingRelatedWord = true
                        enricher(target) { result ->
                            isEnrichingRelatedWord = false
                            result.onSuccess { enriched -> inspectedRelatedWord = enriched }
                        }
                    }
                }
            },
            onSave = { updated ->
                onSaveEditedWord?.invoke(updated, target.verbConjugation)
                inspectedRelatedWord = null
            },
            onDelete = onDeleteWord?.let { deleter ->
                { wordId ->
                    deleter(wordId)
                    inspectedRelatedWord = null
                }
            },
            onDismiss = {
                if (!isEnrichingRelatedWord) {
                    inspectedRelatedWord = null
                }
            }
        )
    }

    if (uiState.showMissingApiKeyDialog) {
        MissingApiKeyDialog(
            onGoToAiSettings = {
                viewModel.dismissMissingApiKeyDialog()
                onOpenAiSettings()
            },
            onDismiss = viewModel::dismissMissingApiKeyDialog
        )
    }
}

@Composable
fun StudyScreenContent(
    uiState: StudyUiState,
    onNavigateBack: () -> Unit,
    onFlipCard: () -> Unit,
    onRateCard: (ReviewRating) -> Unit,
    onUndoSwipe: () -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakWordSlow: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit,
    onOpenConjugation: () -> Unit,
    onOpenAiDialog: () -> Unit,
    onSelectStudyMode: (StudyMode) -> Unit = {},
    existingWordsByNormalizedKey: Map<String, WordWithDetails> = emptyMap(),
    queuedRelatedNormalizedKeys: Set<String> = emptySet(),
    onOpenExistingRelatedWord: (WordWithDetails) -> Unit = {},
    onEnqueueRelatedWord: (RelatedWordSuggestion) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var sensesSheetTarget by remember { mutableStateOf<Pair<WordWithDetails, List<WordSense>>?>(null) }
    var prepositionGuideSheetTarget by remember { mutableStateOf<Pair<WordWithDetails, PrepositionGuide>?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            StudyTopBar(
                completedCount = uiState.completedCount,
                totalCount = uiState.initialTotalCount,
                remainingCount = uiState.dueQueue.size,
                onNavigateBack = onNavigateBack
            )

            if (uiState.isPracticeOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PracticeOnlyBanner()
                }
            }

            if (!uiState.isLoading && uiState.currentCard != null) {
                StudyModeSegmentedBar(
                    selectedMode = uiState.studyMode,
                    onSelectMode = onSelectStudyMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.primaryGreen)
                    }
                }

                uiState.currentCard == null -> {
                    StudyCelebrationState(
                        completedCount = uiState.completedCount,
                        currentStreak = uiState.currentStreak,
                        isPracticeOnly = uiState.isPracticeOnly,
                        practiceCorrectCount = uiState.practiceCorrectCount,
                        onBackDashboard = onNavigateBack,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp)
                    )
                }

                uiState.currentExercise !is StudyExercise.Flashcard -> {
                    val cardItem = uiState.currentCard!!
                    val card = cardItem.wordWithDetails
                    val exerciseKey = listOf(
                        card.word.id,
                        cardItem.isRequeuedInSession,
                        uiState.completedCount,
                        uiState.studyMode,
                        uiState.currentExercise::class.simpleName
                    )
                    ActiveRecallExerciseView(
                        item = card,
                        exercise = uiState.currentExercise,
                        exerciseKey = exerciseKey,
                        isPracticeOnly = uiState.isPracticeOnly,
                        swipePreview = uiState.swipePreview,
                        onRateCard = onRateCard,
                        onSpeakWord = onSpeakWord,
                        onSpeakSentence = onSpeakSentence,
                        onOpenWordDetail = { onOpenExistingRelatedWord(card) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                else -> {
                    val cardItem = uiState.currentCard!!
                    val card = cardItem.wordWithDetails
                    val cardKey = Triple(
                        card.word.id,
                        cardItem.isRequeuedInSession,
                        uiState.completedCount
                    )

                    val offsetX = remember(cardKey) { Animatable(0f) }
                    var cardWidthPx by remember { mutableFloatStateOf(900f) }
                    var isCommittingSwipe by remember(cardKey) { mutableStateOf(false) }

                    fun commitSwipeWithAnimation(rating: ReviewRating) {
                        if (isCommittingSwipe) return
                        isCommittingSwipe = true
                        scope.launch {
                            val targetX = if (rating == ReviewRating.GOOD) {
                                cardWidthPx * 1.35f
                            } else {
                                -cardWidthPx * 1.35f
                            }
                            offsetX.animateTo(
                                targetValue = targetX,
                                animationSpec = tween(
                                    durationMillis = 220,
                                    easing = FastOutSlowInEasing
                                )
                            )
                            onRateCard(rating)
                        }
                    }

                    // Brief swipe hint banner for the first card of a session
                    AnimatedVisibility(
                        visible = !uiState.hasSwipedFirstCard,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = colors.elevatedSurface,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, colors.cardBorder)
                            ) {
                                Text(
                                    text = "← Vuốt trái: Quên  |  Vuốt phải: Nhớ →",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Swipeable Flashcard Container
                    key(cardKey) {
                        val density = LocalDensity.current.density
                        val rotationYFlip by animateFloatAsState(
                            targetValue = if (uiState.isFlipped) 180f else 0f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                            label = "flashcard_flip"
                        )

                        val thresholdPx = (cardWidthPx * 0.30f).coerceAtLeast(140f)
                        val currentOffset = offsetX.value
                        val dragProgress = (abs(currentOffset) / thresholdPx).coerceIn(0f, 1f)
                        val isDraggingRight = currentOffset > 0f
                        val isDraggingLeft = currentOffset < 0f
                        val cardTiltDegrees = ((currentOffset / cardWidthPx.coerceAtLeast(1f)) * 12f)
                            .coerceIn(-14f, 14f)

                        val dynamicBorderColor = when {
                            isDraggingRight -> lerp(colors.cardBorder, colors.primaryGreen, dragProgress)
                            isDraggingLeft -> lerp(colors.cardBorder, colors.coralRed, dragProgress)
                            else -> colors.cardBorder
                        }
                        val tintOverlayColor = when {
                            isDraggingRight -> colors.primaryGreen.copy(alpha = 0.14f * dragProgress)
                            isDraggingLeft -> colors.coralRed.copy(alpha = 0.14f * dragProgress)
                            else -> Color.Transparent
                        }

                        var crossedThreshold by remember { mutableStateOf(false) }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .onSizeChanged { size ->
                                    if (size.width > 0) {
                                        cardWidthPx = size.width.toFloat()
                                    }
                                }
                                .graphicsLayer {
                                    translationX = currentOffset
                                    rotationZ = cardTiltDegrees
                                }
                                .pointerInput(cardKey) {
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            crossedThreshold = false
                                        },
                                        onHorizontalDrag = { _, dragAmount ->
                                            if (!isCommittingSwipe) {
                                                scope.launch {
                                                    val nextValue = offsetX.value + dragAmount
                                                    offsetX.snapTo(nextValue)
                                                    val nowCrossed = abs(nextValue) >= thresholdPx
                                                    if (nowCrossed && !crossedThreshold) {
                                                        crossedThreshold = true
                                                        haptic.performHapticFeedback(
                                                            HapticFeedbackType.LongPress
                                                        )
                                                    } else if (!nowCrossed && crossedThreshold) {
                                                        crossedThreshold = false
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            if (!isCommittingSwipe) {
                                                scope.launch {
                                                    offsetX.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            if (!isCommittingSwipe) {
                                                when {
                                                    offsetX.value >= thresholdPx -> {
                                                        commitSwipeWithAnimation(ReviewRating.GOOD)
                                                    }

                                                    offsetX.value <= -thresholdPx -> {
                                                        commitSwipeWithAnimation(ReviewRating.AGAIN)
                                                    }

                                                    else -> {
                                                        scope.launch {
                                                            offsetX.animateTo(
                                                                targetValue = 0f,
                                                                animationSpec = spring(
                                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                                    stiffness = Spring.StiffnessMedium
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                        ) {
                            val cardGenderForms = remember(
                                card.word.id,
                                card.word.genderFormsJson,
                                card.word.italianWord,
                                card.word.partOfSpeech
                            ) {
                                resolveGenderForms(card.word)
                            }
                            var selectedGender by remember(card.word.id, cardGenderForms) {
                                mutableStateOf(
                                    if (cardGenderForms != null) {
                                        defaultSelectedGender(card.word, cardGenderForms)
                                    } else {
                                        GrammaticalGender.MASCULINE
                                    }
                                )
                            }
                            val (displayedWord, displayedArticle) = remember(
                                card.word,
                                cardGenderForms,
                                selectedGender
                            ) {
                                if (cardGenderForms != null) {
                                    formatGenderDisplayWord(card.word, cardGenderForms, selectedGender)
                                } else {
                                    formatItalianDisplayWord(card.word) to null
                                }
                            }

                            // 3D Flip Layer (tap to flip works smoothly without conflicting with horizontal drag)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        rotationY = rotationYFlip
                                        cameraDistance = 12f * density
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onFlipCard
                                    )
                            ) {
                                if (rotationYFlip <= 90f) {
                                    FlashcardFront(
                                        item = card,
                                        displayedWord = displayedWord,
                                        genderForms = cardGenderForms,
                                        selectedGender = selectedGender,
                                        onSelectGender = { selectedGender = it },
                                        isRequeuedInSession = cardItem.isRequeuedInSession,
                                        borderColor = dynamicBorderColor,
                                        onSpeakNormal = {
                                            onSpeakWord(displayedWord, displayedArticle)
                                        },
                                        onSpeakSlow = {
                                            onSpeakWordSlow(displayedWord, displayedArticle)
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
                                            displayedWord = displayedWord,
                                            genderForms = cardGenderForms,
                                            selectedGender = selectedGender,
                                            onSelectGender = { selectedGender = it },
                                            isRequeuedInSession = cardItem.isRequeuedInSession,
                                            borderColor = dynamicBorderColor,
                                            existingWordsByNormalizedKey = existingWordsByNormalizedKey,
                                            queuedRelatedNormalizedKeys = queuedRelatedNormalizedKeys,
                                            onOpenExistingRelatedWord = onOpenExistingRelatedWord,
                                            onEnqueueRelatedWord = onEnqueueRelatedWord,
                                            onSpeakWord = {
                                                onSpeakWord(displayedWord, displayedArticle)
                                            },
                                            onSpeakSlow = {
                                                onSpeakWordSlow(displayedWord, displayedArticle)
                                            },
                                            onSpeakSentence = onSpeakSentence,
                                            onOpenSenses = { senses ->
                                                sensesSheetTarget = card to senses
                                            },
                                            onOpenPrepositionGuide = { guide ->
                                                prepositionGuideSheetTarget = card to guide
                                            },
                                            onOpenConjugation = onOpenConjugation,
                                            onOpenAiDialog = onOpenAiDialog
                                        )
                                    }
                                }
                            }

                            // Soft color tint overlay during swipe
                            if (dragProgress > 0.02f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(tintOverlayColor)
                                )
                            }

                            // Tinder-style rotating stamp badges (drawn outside flip layer so never mirrored)
                            if (isDraggingRight && dragProgress > 0.08f) {
                                SwipeStampBadge(
                                    title = "NHỚ ✓",
                                    subtitle = uiState.swipePreview.rememberedLong,
                                    color = colors.primaryGreen,
                                    rotationDegrees = -12f,
                                    alpha = dragProgress,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(top = 34.dp, start = 24.dp)
                                )
                            }

                            if (isDraggingLeft && dragProgress > 0.08f) {
                                SwipeStampBadge(
                                    title = "QUÊN ✕",
                                    subtitle = uiState.swipePreview.forgotLong,
                                    color = colors.coralRed,
                                    rotationDegrees = 12f,
                                    alpha = dragProgress,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 34.dp, end = 24.dp)
                                )
                            }
                        }
                    }

                    // Bottom One-Handed Swipe Controls: Left Quên | Center Undo | Right Nhớ
                    Surface(
                        color = colors.cardSurface,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(color = colors.cardBorder)
                            SwipeActionBottomBar(
                                swipePreview = uiState.swipePreview,
                                canUndo = uiState.canUndo,
                                onForgot = { commitSwipeWithAnimation(ReviewRating.AGAIN) },
                                onUndo = onUndoSwipe,
                                onRemembered = { commitSwipeWithAnimation(ReviewRating.GOOD) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    sensesSheetTarget?.let { (targetWord, senses) ->
        WordSensesBottomSheet(
            displayWord = formatItalianDisplayWord(targetWord.word),
            lemma = targetWord.word.lemma,
            senses = senses,
            onSpeakSentence = onSpeakSentence,
            onDismiss = { sensesSheetTarget = null }
        )
    }

    prepositionGuideSheetTarget?.let { (targetWord, guide) ->
        PrepositionGuideBottomSheet(
            displayWord = formatItalianDisplayWord(targetWord.word),
            lemma = targetWord.word.lemma,
            guide = guide,
            onSpeakSentence = onSpeakSentence,
            onDismiss = { prepositionGuideSheetTarget = null }
        )
    }
}

@Composable
private fun StudyTopBar(
    completedCount: Int,
    totalCount: Int,
    remainingCount: Int,
    onNavigateBack: () -> Unit
) {
    val colors = AppTheme.colors
    val targetProgress = if (totalCount <= 0) {
        1f
    } else {
        (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "study_progress"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.cardSurface)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Đóng phiên ôn tập",
                tint = colors.textPrimary
            )
        }

        LinearProgressIndicator(
            progress = { animatedProgress },
            color = colors.primaryGreen,
            trackColor = colors.elevatedSurface,
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(RoundedCornerShape(999.dp))
        )

        Surface(
            color = colors.cardSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.5.dp, colors.cardBorder)
        ) {
            Text(
                text = if (remainingCount > 0) "Còn $remainingCount" else "$completedCount/$totalCount",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primaryGreen,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun FlashcardFront(
    item: WordWithDetails,
    displayedWord: String,
    genderForms: GenderForms?,
    selectedGender: GrammaticalGender,
    onSelectGender: (GrammaticalGender) -> Unit,
    isRequeuedInSession: Boolean,
    borderColor: Color,
    onSpeakNormal: () -> Unit,
    onSpeakSlow: () -> Unit
) {
    val colors = AppTheme.colors
    val word = item.word
    val memoryLevel = remember(item.srsProgress) { item.srsProgress.toMemoryLevel() }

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

@Composable
private fun FlashcardBack(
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
    onOpenAiDialog: () -> Unit
) {
    val colors = AppTheme.colors
    val word = item.word
    val memoryLevel = remember(item.srsProgress) { item.srsProgress.toMemoryLevel() }
    val examples = remember(word.examplesJson) {
        runCatching {
            GeminiService.defaultJson().decodeFromString<List<BilingualExample>>(word.examplesJson)
        }.getOrDefault(emptyList())
    }
    val senses = remember(word.sensesJson) {
        runCatching {
            GeminiService.defaultJson().decodeFromString<List<WordSense>>(word.sensesJson)
        }.getOrDefault(emptyList())
    }
    val relatedWords = remember(word.relatedWordsJson) {
        runCatching {
            GeminiService.defaultJson()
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

            // Clear Vietnamese meaning
            Text(
                text = word.meaningVi,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.primaryGreen
            )

            // Expandable multi-sense dictionary pill button when > 1 sense is available
            if (senses.size > 1) {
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

            // Bilingual Examples section
            Text(
                text = "Ví dụ ngữ cảnh",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            if (examples.isEmpty()) {
                Text(
                    text = "Chưa có câu ví dụ cho từ này.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            } else {
                examples.take(2).forEach { example ->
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
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = example.vietnamese,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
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

@Composable
private fun MemoryStatStrip(
    progress: SrsProgressEntity,
    isRequeuedInSession: Boolean
) {
    val colors = AppTheme.colors
    val isStruggling = SrsScheduler.isStruggling(progress)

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

        if (isStruggling) {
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
private fun SwipeStampBadge(
    title: String,
    subtitle: String,
    color: Color,
    rotationDegrees: Float,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AppTheme.colors.cardSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(3.dp, color),
        shadowElevation = 6.dp,
        modifier = modifier
            .alpha(alpha)
            .graphicsLayer { rotationZ = rotationDegrees }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = color
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun SwipeActionBottomBar(
    swipePreview: SwipeIntervalPreview,
    canUndo: Boolean,
    onForgot: () -> Unit,
    onUndo: () -> Unit,
    onRemembered: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left: Red ChunkyButton ("✕ Quên")
        ChunkyButton(
            onClick = onForgot,
            containerColor = colors.coralRed,
            depthColor = colors.coralRedDepth,
            contentColor = OnCoralAgain,
            cornerRadius = 18.dp,
            depth = 4.dp,
            minHeight = 58.dp,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "✕ Quên",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = OnCoralAgain
                )
                Text(
                    text = swipePreview.forgotShort,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = OnCoralAgain.copy(alpha = 0.9f)
                )
            }
        }

        // Center: Undo icon button ("Hoàn tác")
        Surface(
            onClick = onUndo,
            enabled = canUndo,
            color = if (canUndo) colors.elevatedSurface else colors.elevatedSurface.copy(alpha = 0.5f),
            shape = CircleShape,
            border = BorderStroke(
                1.5.dp,
                if (canUndo) colors.skyBlue.copy(alpha = 0.55f) else colors.cardBorder
            ),
            modifier = Modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Hoàn tác",
                    tint = if (canUndo) colors.skyBlue else colors.textMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Right: Green ChunkyButton ("✓ Nhớ")
        ChunkyButton(
            onClick = onRemembered,
            containerColor = colors.primaryGreen,
            depthColor = colors.primaryGreenDepth,
            contentColor = OnActionGreen,
            cornerRadius = 18.dp,
            depth = 4.dp,
            minHeight = 58.dp,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "✓ Nhớ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = OnActionGreen
                )
                Text(
                    text = swipePreview.rememberedShort,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = OnActionGreen.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun StudyCelebrationState(
    completedCount: Int,
    currentStreak: Int,
    isPracticeOnly: Boolean = false,
    practiceCorrectCount: Int = 0,
    onBackDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var animateBadge by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        animateBadge = true
    }

    val badgeScale by animateFloatAsState(
        targetValue = if (animateBadge) 1f else 0.35f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "celebration_badge_scale"
    )

    Column(
        modifier = modifier.navigationBarsPadding(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .scale(badgeScale)
                .size(116.dp)
                .clip(CircleShape)
                .background(colors.sunnyYellow.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(colors.sunnyYellow),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = OnSunnyYellow,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = when {
                isPracticeOnly -> "Hoàn thành luyện nhanh!"
                completedCount > 0 -> "Tuyệt vời! Bạn đã hoàn thành Thời điểm vàng!"
                else -> "Không có từ nào đến hạn ôn tập!"
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = when {
                isPracticeOnly ->
                    "Bạn vừa luyện tập $completedCount từ ($practiceCorrectCount/$completedCount đúng). Lịch ôn tập SRS của bạn vẫn giữ nguyên!"
                completedCount > 0 ->
                    "Bạn vừa ôn xong $completedCount từ tiếng Ý. Hệ thống SRS sẽ nhắc bạn đúng lúc trước khi quên!"
                else ->
                    "Tất cả từ vựng đều đang được ghi nhớ rất tốt. Hẹn gặp lại bạn ở đợt ôn kế tiếp!"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (completedCount > 0) {
                Surface(
                    color = colors.cardSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, colors.primaryGreen.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isPracticeOnly) "$practiceCorrectCount/$completedCount" else "$completedCount từ",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primaryGreen
                        )
                        Text(
                            text = if (isPracticeOnly) "Câu đúng" else "Đã ôn xong",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Surface(
                color = colors.cardSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, colors.warmOrange.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = colors.warmOrange,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "${maxOf(currentStreak, if (completedCount > 0) 1 else 0)} ngày",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.warmOrange
                        )
                    }
                    Text(
                        text = "Chuỗi học tập",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        ChunkyButton(
            onClick = onBackDashboard,
            containerColor = colors.primaryGreen,
            depthColor = colors.primaryGreenDepth,
            contentColor = OnActionGreen,
            minHeight = 56.dp,
            cornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Về màn hình Ôn tập",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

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
    val colors = AppTheme.colors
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
            color = colors.cardSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, colors.cardBorder),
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
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = meaningVi,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPrompts.forEach { preset ->
                        Surface(
                            onClick = { onSubmit(preset) },
                            color = colors.skyBlue.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.skyBlue.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.skyBlue,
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
                        placeholder = {
                            Text("Đặt câu hỏi ngữ pháp...", color = colors.textMuted)
                        },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primaryGreen,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedContainerColor = colors.elevatedSurface,
                            unfocusedContainerColor = colors.elevatedSurface,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        onClick = { if (!isLoading && question.isNotBlank()) onSubmit(null) },
                        color = colors.primaryGreen,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = OnActionGreen,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Gửi câu hỏi",
                                    tint = OnActionGreen
                                )
                            }
                        }
                    }
                }

                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.coralRed
                    )
                }

                if (answer != null) {
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        Text(
                            text = answer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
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
                        border = BorderStroke(1.dp, colors.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Đóng")
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipBadge(label: String, color: Color) {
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

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun StudyScreenFrontPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        val sample = SampleData.rendersiWord.copy(
            srsProgress = SampleData.rendersiWord.srsProgress.copy(
                rememberCount = 1,
                forgetCount = 3
            )
        )
        StudyScreenContent(
            uiState = StudyUiState(
                isLoading = false,
                dueQueue = listOf(StudyCardItem(sample)),
                initialTotalCount = 3,
                completedCount = 1,
                currentStreak = 4,
                isFlipped = false,
                canUndo = true,
                hasSwipedFirstCard = false,
                swipePreview = SrsScheduler.previewSwipeIntervals(
                    sample.srsProgress,
                    SampleData.SAMPLE_NOW
                )
            ),
            onNavigateBack = {},
            onFlipCard = {},
            onRateCard = {},
            onUndoSwipe = {},
            onSpeakWord = { _, _ -> },
            onSpeakWordSlow = { _, _ -> },
            onSpeakSentence = {},
            onOpenConjugation = {},
            onOpenAiDialog = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun StudyScreenBackPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        val sample = SampleData.rendersiWord.copy(
            srsProgress = SampleData.rendersiWord.srsProgress.copy(
                rememberCount = 4,
                forgetCount = 1
            )
        )
        StudyScreenContent(
            uiState = StudyUiState(
                isLoading = false,
                dueQueue = listOf(StudyCardItem(sample, isRequeuedInSession = true)),
                initialTotalCount = 3,
                completedCount = 1,
                currentStreak = 4,
                isFlipped = true,
                canUndo = true,
                hasSwipedFirstCard = true,
                swipePreview = SrsScheduler.previewSwipeIntervals(
                    sample.srsProgress,
                    SampleData.SAMPLE_NOW
                )
            ),
            onNavigateBack = {},
            onFlipCard = {},
            onRateCard = {},
            onUndoSwipe = {},
            onSpeakWord = { _, _ -> },
            onSpeakWordSlow = { _, _ -> },
            onSpeakSentence = {},
            onOpenConjugation = {},
            onOpenAiDialog = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun StudyCelebrationPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        StudyScreenContent(
            uiState = StudyUiState(
                isLoading = false,
                dueQueue = emptyList(),
                initialTotalCount = 5,
                completedCount = 5,
                currentStreak = 7,
                isFlipped = false
            ),
            onNavigateBack = {},
            onFlipCard = {},
            onRateCard = {},
            onUndoSwipe = {},
            onSpeakWord = { _, _ -> },
            onSpeakWordSlow = { _, _ -> },
            onSpeakSentence = {},
            onOpenConjugation = {},
            onOpenAiDialog = {}
        )
    }
}
