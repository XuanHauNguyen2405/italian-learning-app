package com.example.italianlearningapp.ui.audio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.practice.AtomicSense
import com.example.italianlearningapp.domain.practice.AtomicSenseSelection
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.SoftPurple
import kotlin.math.ceil

@Composable
fun AudioReviewScreen(
    viewModel: AudioReviewViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.initializeSession(forceReload = true)
    }

    // Keep screen awake strictly while actively playing; release immediately when paused or exiting.
    DisposableEffect(view, uiState.isPlaying) {
        view.keepScreenOn = uiState.isPlaying
        onDispose {
            view.keepScreenOn = false
        }
    }

    // Cancel coroutines, stop TTS, and abandon audio focus immediately when leaving this screen.
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.stopPlayback()
        }
    }

    AudioReviewScreenContent(
        uiState = uiState,
        onNavigateBack = {
            viewModel.stopPlayback()
            onNavigateBack()
        },
        onSelectDeckSource = viewModel::selectDeckSource,
        onSelectDirection = viewModel::selectDirection,
        onSelectThinkPauseSeconds = viewModel::selectThinkPauseSeconds,
        onSelectSpeechRate = viewModel::selectSpeechRate,
        onToggleIncludeExample = viewModel::toggleIncludeExample,
        onDismissMissingViNotice = viewModel::dismissMissingViTtsNotice,
        onOpenTtsSettings = { openAndroidTtsSettings(context) },
        onTogglePlayPause = viewModel::togglePlayPause,
        onPrevious = viewModel::previousCard,
        onNext = viewModel::nextCard,
        onReplayCurrent = viewModel::replayCurrentCard,
        onMarkRepeatLater = viewModel::markRepeatLater,
        modifier = modifier
    )
}

@Composable
fun AudioReviewScreenContent(
    uiState: AudioReviewUiState,
    onNavigateBack: () -> Unit,
    onSelectDeckSource: (AudioDeckSource) -> Unit,
    onSelectDirection: (AudioReviewDirection) -> Unit,
    onSelectThinkPauseSeconds: (Int) -> Unit,
    onSelectSpeechRate: (Float) -> Unit,
    onToggleIncludeExample: (Boolean) -> Unit,
    onDismissMissingViNotice: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplayCurrent: () -> Unit,
    onMarkRepeatLater: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var showConfigPanel by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!uiState.isLoading) {
                AudioReviewTransportBar(
                    isPlaying = uiState.isPlaying,
                    hasPrevious = uiState.hasPrevious,
                    hasNext = uiState.hasNext,
                    hasCards = uiState.queue.isNotEmpty(),
                    isCurrentMarkedRepeat = uiState.isCurrentCardMarkedRepeat,
                    onPrevious = onPrevious,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onReplayCurrent = onReplayCurrent,
                    onMarkRepeatLater = onMarkRepeatLater
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
        ) {
            // Top bar with Back, Title, Progress pill, and Quick Config toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Quay lại",
                        tint = colors.textPrimary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nghe – Nhẩm rảnh tay",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${uiState.direction.label} • Dừng ${uiState.thinkPauseSeconds}s • Không ảnh hưởng SRS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                if (uiState.totalCount > 0) {
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        val displayIdx = (uiState.currentIndex + 1).coerceAtMost(uiState.totalCount)
                        Text(
                            text = "$displayIdx / ${uiState.totalCount}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primaryGreen,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    onClick = { showConfigPanel = !showConfigPanel },
                    color = if (showConfigPanel) colors.skyBlue.copy(alpha = 0.16f) else colors.elevatedSurface,
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        if (showConfigPanel) colors.skyBlue else colors.cardBorder
                    ),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Tùy chỉnh phiên nghe",
                            tint = if (showConfigPanel) colors.skyBlue else colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (uiState.totalCount > 0) {
                val progress = if (uiState.phase == AudioPhase.COMPLETED) {
                    1f
                } else {
                    ((uiState.currentIndex + 1).toFloat() / uiState.totalCount.toFloat()).coerceIn(0f, 1f)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = colors.primaryGreen,
                    trackColor = colors.elevatedSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Deck Source chips
                AudioDeckSourceStrip(
                    selectedSource = uiState.deckSource,
                    onSelectSource = onSelectDeckSource
                )

                // Expandable inline quick-config panel
                AnimatedVisibility(visible = showConfigPanel) {
                    AudioReviewConfigPanel(
                        direction = uiState.direction,
                        thinkPauseSeconds = uiState.thinkPauseSeconds,
                        speechRate = uiState.speechRate,
                        includeExample = uiState.includeExample,
                        onSelectDirection = onSelectDirection,
                        onSelectThinkPauseSeconds = onSelectThinkPauseSeconds,
                        onSelectSpeechRate = onSelectSpeechRate,
                        onToggleIncludeExample = onToggleIncludeExample
                    )
                }

                // Missing Vietnamese TTS dismissible info pill
                if (uiState.showMissingViTtsNotice) {
                    MissingVietnameseTtsNotice(
                        currentDirection = uiState.direction,
                        onSwitchToItToVi = { onSelectDirection(AudioReviewDirection.IT_TO_VI) },
                        onOpenTtsSettings = onOpenTtsSettings,
                        onDismiss = onDismissMissingViNotice
                    )
                }

                // Feedback toast pill (e.g. Repeat-Later confirmation)
                if (!uiState.feedbackBanner.isNullOrBlank()) {
                    Surface(
                        color = colors.primaryGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.primaryGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.feedbackBanner,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryGreen,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 72.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colors.primaryGreen)
                        }
                    }

                    uiState.queue.isEmpty() -> {
                        AudioEmptyDeckCard(
                            deckSource = uiState.deckSource,
                            onSelectReinforcement = {
                                onSelectDeckSource(AudioDeckSource.NEEDS_REINFORCEMENT)
                            },
                            onNavigateBack = onNavigateBack
                        )
                    }

                    uiState.phase == AudioPhase.COMPLETED -> {
                        AudioCompletedCard(
                            totalReviewed = uiState.totalCount,
                            onRestart = onTogglePlayPause,
                            onNavigateBack = onNavigateBack
                        )
                    }

                    else -> {
                        uiState.currentCard?.let { card ->
                            AudioFocusCard(
                                card = card,
                                phase = uiState.phase,
                                direction = uiState.direction,
                                isAnswerRevealed = uiState.isAnswerRevealed,
                                thinkRemainingMs = uiState.thinkRemainingMs,
                                thinkTotalMs = uiState.thinkTotalMs
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioFocusCard(
    card: AudioReviewCard,
    phase: AudioPhase,
    direction: AudioReviewDirection,
    isAnswerRevealed: Boolean,
    thinkRemainingMs: Long,
    thinkTotalMs: Long
) {
    val colors = AppTheme.colors
    val remainingSec = if (thinkRemainingMs > 0L) {
        ceil(thinkRemainingMs.toDouble() / 1000.0).toInt().coerceAtLeast(1)
    } else {
        0
    }

    val (phaseLabel, phaseColor) = when (phase) {
        AudioPhase.IDLE -> "Sẵn sàng • Bấm ▶ để bắt đầu" to colors.textSecondary
        AudioPhase.SPEAKING_PROMPT -> "Đang đọc gợi ý..." to colors.skyBlue
        AudioPhase.THINKING_PAUSE -> {
            val promptAction = if (direction == AudioReviewDirection.VI_TO_IT) {
                "Hãy tự nói tiếng Ý • ${remainingSec}s"
            } else {
                "Hãy nhẩm nghĩa tiếng Việt • ${remainingSec}s"
            }
            promptAction to colors.warmOrange
        }
        AudioPhase.SPEAKING_ANSWER -> {
            val answerLabel = if (direction == AudioReviewDirection.VI_TO_IT) {
                "Đáp án tiếng Ý"
            } else {
                "Nghĩa tiếng Việt"
            }
            answerLabel to colors.primaryGreen
        }
        AudioPhase.SPEAKING_EXAMPLE -> "Câu ví dụ" to SoftPurple
        AudioPhase.TRANSITION_PAUSE -> "Chuẩn bị thẻ tiếp theo..." to colors.skyBlue
        AudioPhase.PAUSED -> "Đang tạm dừng" to colors.warmOrange
        AudioPhase.COMPLETED -> "Hoàn thành phiên nghe" to colors.primaryGreen
    }

    val atomicBadge = card.senseSelection.buildBadgeLabel()

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(2.dp, phaseColor.copy(alpha = 0.55f)),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Phase pill + optional Repeat / Atomic sense tags
            Surface(
                color = phaseColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, phaseColor.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (phase == AudioPhase.THINKING_PAUSE) {
                            Icons.Rounded.RecordVoiceOver
                        } else {
                            Icons.Rounded.Headphones
                        },
                        contentDescription = null,
                        tint = phaseColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = phaseColor
                    )
                }
            }

            if (atomicBadge != null || card.isRepeatCopy) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (atomicBadge != null) {
                        Surface(
                            color = SoftPurple.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = atomicBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SoftPurple,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (card.isRepeatCopy) {
                        Surface(
                            color = colors.warmOrange.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "🔁 Ôn nhắc lại",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.warmOrange,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Smooth circular countdown ring during THINKING_PAUSE
            if (phase == AudioPhase.THINKING_PAUSE && thinkTotalMs > 0L) {
                val targetProgress = (thinkRemainingMs.toFloat() / thinkTotalMs.toFloat()).coerceIn(0f, 1f)
                val animatedSweep by animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = tween(durationMillis = 95),
                    label = "audio_think_ring"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(92.dp)
                ) {
                    val trackColor = colors.elevatedSurface
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        drawArc(
                            color = phaseColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedSweep,
                            useCenter = false,
                            style = stroke
                        )
                    }
                    Text(
                        text = "${remainingSec}s",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = phaseColor
                    )
                }
            }

            // Prompt & Answer Content
            if (direction == AudioReviewDirection.VI_TO_IT) {
                // Prompt: single focused Vietnamese meaning
                Text(
                    text = card.vietnameseMeaning,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                if (isAnswerRevealed) {
                    Surface(
                        color = colors.primaryGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.2.dp, colors.primaryGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = card.displayItalianWord,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primaryGreen,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                } else {
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "• • •  Tự nói từ tiếng Ý  • • •",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                        )
                    }
                }
            } else {
                // IT_TO_VI listening mode: Italian word shown first; Vietnamese meaning revealed at answer
                Text(
                    text = card.displayItalianWord,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                if (isAnswerRevealed) {
                    Surface(
                        color = colors.primaryGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.2.dp, colors.primaryGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = card.vietnameseMeaning,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primaryGreen,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                } else {
                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "• • •  Nhẩm nghĩa tiếng Việt  • • •",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                        )
                    }
                }
            }

            // Paired example sentence revealed alongside the answer
            if (isAnswerRevealed && card.exampleItalian.isNotBlank()) {
                Surface(
                    color = colors.elevatedSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (phase == AudioPhase.SPEAKING_EXAMPLE) SoftPurple.copy(alpha = 0.6f) else colors.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = card.exampleItalian,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (card.exampleVietnamese.isNotBlank()) {
                            Text(
                                text = card.exampleVietnamese,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioEmptyDeckCard(
    deckSource: AudioDeckSource,
    onSelectReinforcement: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (deckSource == AudioDeckSource.DUE_TODAY) {
                    "Chưa có từ nào đến hạn hôm nay"
                } else {
                    "Sổ từ của bạn đang trống"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (deckSource == AudioDeckSource.DUE_TODAY) {
                    "Chuyển sang 'Từ cần củng cố' hoặc 'Ngẫu nhiên' để tiếp tục nghe rảnh tay."
                } else {
                    "Hãy thêm ít nhất 1 từ vào Sổ từ để bắt đầu phiên Nghe – Nhẩm rảnh tay."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (deckSource == AudioDeckSource.DUE_TODAY) {
                ChunkyButton(
                    onClick = onSelectReinforcement,
                    containerColor = colors.primaryGreen,
                    depthColor = colors.primaryGreenDepth,
                    contentColor = OnActionGreen,
                    minHeight = 50.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Chọn 'Từ cần củng cố'",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                ChunkyButton(
                    onClick = onNavigateBack,
                    containerColor = colors.primaryGreen,
                    depthColor = colors.primaryGreenDepth,
                    contentColor = OnActionGreen,
                    minHeight = 50.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Quay lại Trang chủ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioCompletedCard(
    totalReviewed: Int,
    onRestart: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.mintBannerBg,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.5.dp, colors.mintBannerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.primaryGreen.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colors.primaryGreen,
                    modifier = Modifier.size(40.dp)
                )
            }
            Text(
                text = "Tuyệt vời! Đã nghe xong $totalReviewed thẻ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Phiên luyện nghe rảnh tay giữ nguyên lịch ôn FSRS-6 và giới hạn hằng ngày của bạn.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            ChunkyButton(
                onClick = onRestart,
                containerColor = colors.primaryGreen,
                depthColor = colors.primaryGreenDepth,
                contentColor = OnActionGreen,
                minHeight = 50.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Nghe lại từ đầu",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Surface(
                onClick = onNavigateBack,
                color = colors.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Text(
                    text = "Về Trang chủ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun AudioReviewScreenPreview() {
    val sampleWord = WordWithDetails(
        word = WordEntity(
            id = 1L,
            italianWord = "impasto",
            article = "l'",
            partOfSpeech = "sostantivo",
            meaningVi = "bột nhào"
        ),
        verbConjugation = null,
        srsProgress = SrsProgressEntity(wordId = 1L, nextReviewAt = 0L)
    )
    val sense = AtomicSense(
        meaningVi = "bột nhào",
        partOfSpeech = "sostantivo",
        exampleIt = "Ho preparato l'impasto per la pizza.",
        exampleVi = "Tôi đã chuẩn bị bột nhào cho pizza."
    )
    val card = AudioReviewCard(
        wordWithDetails = sampleWord,
        senseSelection = AtomicSenseSelection(
            targetSense = sense,
            targetIndex = 0,
            totalSenses = 1,
            otherSenses = emptyList(),
            isAtomicActive = false
        ),
        displayItalianWord = "l'impasto",
        spokenItalianWord = "l'impasto",
        vietnameseMeaning = "bột nhào",
        exampleItalian = "Ho preparato l'impasto per la pizza.",
        exampleVietnamese = "Tôi đã chuẩn bị bột nhào cho pizza."
    )
    ItalianLearningAppTheme(darkTheme = false) {
        AudioReviewScreenContent(
            uiState = AudioReviewUiState(
                isLoading = false,
                queue = listOf(card),
                currentIndex = 0,
                phase = AudioPhase.THINKING_PAUSE,
                isPlaying = true,
                thinkRemainingMs = 2800L,
                thinkTotalMs = 4000L
            ),
            onNavigateBack = {},
            onSelectDeckSource = {},
            onSelectDirection = {},
            onSelectThinkPauseSeconds = {},
            onSelectSpeechRate = {},
            onToggleIncludeExample = {},
            onDismissMissingViNotice = {},
            onOpenTtsSettings = {},
            onTogglePlayPause = {},
            onPrevious = {},
            onNext = {},
            onReplayCurrent = {},
            onMarkRepeatLater = {}
        )
    }
}
