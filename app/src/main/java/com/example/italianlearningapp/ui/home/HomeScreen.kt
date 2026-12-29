package com.example.italianlearningapp.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.MasteryEvaluator
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.domain.conjugationVerbTitle
import com.example.italianlearningapp.domain.defaultSelectedGender
import com.example.italianlearningapp.domain.formatGenderDisplayWord
import com.example.italianlearningapp.domain.hasConjugation
import com.example.italianlearningapp.domain.hasPrepositionGuide
import com.example.italianlearningapp.domain.isEligibleForConjugation
import com.example.italianlearningapp.domain.isFullyEnriched
import com.example.italianlearningapp.domain.resolveGenderForms
import com.example.italianlearningapp.domain.senseCount
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.components.ConjugationBottomSheet
import com.example.italianlearningapp.ui.components.GenderTogglePillBar
import com.example.italianlearningapp.ui.components.MissingApiKeyDialog
import com.example.italianlearningapp.ui.components.MissingConjugationDialog
import com.example.italianlearningapp.ui.components.RelatedQueueProgressBanner
import com.example.italianlearningapp.ui.components.RelatedWordsSuggestionSheet
import com.example.italianlearningapp.ui.notebook.detail.WordDetailEditSheet
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen
import com.example.italianlearningapp.ui.theme.OnSunnyYellow
import com.example.italianlearningapp.ui.viewmodel.BatchEnrichmentState
import com.example.italianlearningapp.ui.viewmodel.HomeUiState
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import com.example.italianlearningapp.ui.viewmodel.NotebookFilter
import com.example.italianlearningapp.ui.viewmodel.NotebookWordUiModel
import com.example.italianlearningapp.util.ItalianWordFormatter
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSpeakSentence: (String) -> Unit = { onSpeakWord(it, null) },
    onStartNewWordPrimer: (List<Long>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentlyAddedWordIds by viewModel.recentlyAddedWordIds.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedWordForEdit by remember { mutableStateOf<WordWithDetails?>(null) }
    var isEnrichingSelectedWord by remember { mutableStateOf(false) }
    var showManualCreateSheet by remember { mutableStateOf(false) }
    var conjugationTarget by remember { mutableStateOf<WordWithDetails?>(null) }
    var missingConjugationTarget by remember { mutableStateOf<WordWithDetails?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    HomeScreenContent(
        uiState = uiState,
        recentlyAddedCount = recentlyAddedWordIds.size,
        snackbarHostState = snackbarHostState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onFilterChange = viewModel::onFilterChange,
        onQuickAddInputChange = viewModel::onQuickAddInputChange,
        onGenerateWithAi = viewModel::generateWordWithAi,
        onOpenManualCreate = { showManualCreateSheet = true },
        onWordClick = { selectedWordForEdit = it },
        onSpeakWord = onSpeakWord,
        onSeedSampleWords = viewModel::seedSampleWords,
        onEnrichAllIncomplete = viewModel::enrichAllIncompleteWords,
        onCancelBatchEnrichment = viewModel::cancelBatchEnrichment,
        onEnrichSingleWord = { wordId -> viewModel.enrichSingleWord(wordId) },
        onOpenConjugation = { item ->
            if (item.hasConjugation()) {
                conjugationTarget = item
            } else {
                missingConjugationTarget = item
            }
        },
        onStartNewWordPrimer = {
            if (recentlyAddedWordIds.isNotEmpty()) {
                onStartNewWordPrimer(recentlyAddedWordIds)
            }
        },
        onDismissNewWordPrimer = viewModel::dismissRecentlyAddedPrimer,
        modifier = modifier
    )

    if (selectedWordForEdit != null) {
        val currentSelected = selectedWordForEdit
        WordDetailEditSheet(
            existingWord = currentSelected,
            onSpeak = onSpeakWord,
            onSpeakSentence = onSpeakSentence,
            isEnrichingWithAi = isEnrichingSelectedWord,
            facetStates = currentSelected?.word?.id?.let { uiState.facetsByWordId[it] }.orEmpty(),
            showEnglishGloss = uiState.showEnglishGloss,
            existingWordsByNormalizedKey = uiState.wordsByNormalizedKey,
            queuedRelatedNormalizedKeys = uiState.queuedRelatedNormalizedKeys,
            onOpenRelatedWord = { targetExisting ->
                selectedWordForEdit = targetExisting
            },
            onEnqueueRelatedWord = { suggestion ->
                viewModel.enqueueRelatedWord(suggestion)
            },
            onEnrichWithAi = {
                if (currentSelected != null && !isEnrichingSelectedWord) {
                    isEnrichingSelectedWord = true
                    viewModel.enrichSingleWord(currentSelected.word.id) { result ->
                        isEnrichingSelectedWord = false
                        result.onSuccess { enriched ->
                            selectedWordForEdit = enriched
                        }
                    }
                }
            },
            onPreviewReEnrichWithAi = { contextNote, onComplete ->
                if (currentSelected != null && !isEnrichingSelectedWord) {
                    isEnrichingSelectedWord = true
                    viewModel.previewReEnrichWordWithAi(currentSelected, contextNote) { result ->
                        isEnrichingSelectedWord = false
                        onComplete(result)
                    }
                }
            },
            onApplyReEnrichPreview = { preview ->
                if (currentSelected != null) {
                    viewModel.applyReEnrichPreview(currentSelected, preview) { saved ->
                        selectedWordForEdit = saved
                    }
                }
            },
            onSave = { updated ->
                viewModel.saveManualWord(
                    word = updated,
                    existingConjugation = currentSelected?.verbConjugation
                )
                selectedWordForEdit = null
            },
            onDelete = { wordId ->
                viewModel.deleteWord(wordId)
                selectedWordForEdit = null
            },
            onDismiss = {
                if (!isEnrichingSelectedWord) {
                    selectedWordForEdit = null
                }
            }
        )
    }

    if (showManualCreateSheet) {
        WordDetailEditSheet(
            existingWord = null,
            onSpeak = onSpeakWord,
            onSpeakSentence = onSpeakSentence,
            onSave = { created ->
                viewModel.saveManualWord(created)
                showManualCreateSheet = false
            },
            onDelete = null,
            onDismiss = { showManualCreateSheet = false }
        )
    }

    conjugationTarget?.let { target ->
        val verbConjugation = target.verbConjugation
        if (verbConjugation != null) {
            ConjugationBottomSheet(
                infinitive = target.word.conjugationVerbTitle(),
                conjugation = verbConjugation,
                onSpeak = onSpeakSentence,
                onDismiss = { conjugationTarget = null }
            )
        }
    }

    missingConjugationTarget?.let { target ->
        val isLoadingTarget = uiState.enrichingWordIds.contains(target.word.id)
        MissingConjugationDialog(
            verbTitle = target.word.conjugationVerbTitle(),
            isLoading = isLoadingTarget,
            onLoadWithAi = {
                viewModel.enrichSingleWord(target.word.id) { result ->
                    result.onSuccess { enriched ->
                        missingConjugationTarget = null
                        if (enriched.hasConjugation()) {
                            conjugationTarget = enriched
                        }
                    }.onFailure {
                        missingConjugationTarget = null
                    }
                }
            },
            onDismiss = { missingConjugationTarget = null }
        )
    }

    uiState.relatedSuggestionsPrompt?.let { prompt ->
        RelatedWordsSuggestionSheet(
            prompt = prompt,
            onConfirmSelected = viewModel::confirmRelatedSuggestions,
            onDismiss = viewModel::dismissRelatedSuggestionsPrompt
        )
    }

    if (uiState.showMissingApiKeyDialog) {
        MissingApiKeyDialog(
            onGoToAiSettings = {
                viewModel.dismissMissingApiKeyDialog()
                onOpenSettings()
            },
            onDismiss = viewModel::dismissMissingApiKeyDialog
        )
    }
}

@Composable
fun HomeScreenContent(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (NotebookFilter) -> Unit,
    onQuickAddInputChange: (String) -> Unit,
    onGenerateWithAi: () -> Unit,
    onOpenManualCreate: () -> Unit,
    onWordClick: (WordWithDetails) -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onSeedSampleWords: () -> Unit,
    onEnrichAllIncomplete: () -> Unit = {},
    onCancelBatchEnrichment: () -> Unit = {},
    onEnrichSingleWord: (Long) -> Unit = {},
    onOpenConjugation: (WordWithDetails) -> Unit = {},
    recentlyAddedCount: Int = 0,
    onStartNewWordPrimer: () -> Unit = {},
    onDismissNewWordPrimer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val batchState = uiState.batchEnrichmentState
    val showBatchBanner = uiState.incompleteCount > 0 || batchState.isRunning

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Sổ từ vựng",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${uiState.totalCount} từ • ${uiState.dueCount} đến hạn ôn",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }

            // Non-intrusive Early Retrieval Primer banner for newly added words in this session
            if (recentlyAddedCount > 0) {
                NewWordPrimerPromptBanner(
                    count = recentlyAddedCount,
                    onStartPrimer = onStartNewWordPrimer,
                    onDismiss = onDismissNewWordPrimer,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp)
                )
            }

            // Compact non-blocking progress banner for background related-word importer
            uiState.relatedQueueProgress?.let { progress ->
                RelatedQueueProgressBanner(
                    progress = progress,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp)
                )
            }

            // Pin live batch enrichment progress card when running so "Dừng" stays accessible
            if (batchState.isRunning) {
                BatchEnrichmentBannerCard(
                    incompleteCount = uiState.incompleteCount,
                    batchState = batchState,
                    onStartBatch = onEnrichAllIncomplete,
                    onCancelBatch = onCancelBatchEnrichment,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp)
                )
            }

            // Top Quick-Add Card
            Surface(
                color = colors.cardSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.5.dp, colors.cardBorder),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.quickAddInput,
                        onValueChange = onQuickAddInputChange,
                        placeholder = {
                            Text(
                                text = "Nhập từ tiếng Ý mới...",
                                color = colors.textMuted
                            )
                        },
                        singleLine = true,
                        enabled = !uiState.isGeneratingWord,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onGenerateWithAi() }),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.sunnyYellowDepth,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedContainerColor = colors.elevatedSurface,
                            unfocusedContainerColor = colors.elevatedSurface,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChunkyButton(
                            onClick = onGenerateWithAi,
                            enabled = uiState.quickAddInput.isNotBlank() && !uiState.isGeneratingWord,
                            containerColor = colors.sunnyYellow,
                            depthColor = colors.sunnyYellowDepth,
                            contentColor = OnSunnyYellow,
                            minHeight = 48.dp,
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (uiState.isGeneratingWord) {
                                CircularProgressIndicator(
                                    color = OnSunnyYellow,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Đang tạo flashcard...",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Tạo bằng AI",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenManualCreate,
                            color = colors.elevatedSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, colors.cardBorder),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Thêm thủ công",
                                    tint = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Tìm từ tiếng Ý hoặc nghĩa tiếng Việt...",
                        color = colors.textMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Tìm kiếm",
                        tint = colors.textMuted
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Xóa tìm kiếm",
                                tint = colors.textMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.skyBlue,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedContainerColor = colors.cardSurface,
                    unfocusedContainerColor = colors.cardSurface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Horizontal filter chips (static 10 items — scrollable Row avoids LazyRow overhead)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NotebookFilter.entries.forEach { filter ->
                    val selected = uiState.selectedFilter == filter
                    val levelColor = filter.toMemoryLevelOrNull()?.color
                    val chipAccent = levelColor ?: when (filter) {
                        NotebookFilter.DUE -> colors.primaryGreen
                        NotebookFilter.INCOMPLETE -> colors.warmOrange
                        NotebookFilter.COMPLETE -> colors.primaryGreen
                        NotebookFilter.VERBS -> colors.skyBlue
                        else -> colors.textPrimary
                    }
                    val chipLabel = when (filter) {
                        NotebookFilter.INCOMPLETE -> "Chưa đủ nghĩa (${uiState.incompleteCount})"
                        NotebookFilter.COMPLETE -> "Đủ nghĩa (${uiState.completeCount})"
                        else -> filter.label
                    }

                    FilterChip(
                        selected = selected,
                        onClick = { onFilterChange(filter) },
                        leadingIcon = if (levelColor != null) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(levelColor)
                                )
                            }
                        } else {
                            null
                        },
                        label = {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = colors.cardSurface,
                            labelColor = colors.textSecondary,
                            selectedContainerColor = chipAccent.copy(alpha = 0.16f),
                            selectedLabelColor = if (filter == NotebookFilter.ALL) {
                                colors.textPrimary
                            } else {
                                chipAccent
                            }
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.cardBorder,
                            selectedBorderColor = chipAccent.copy(alpha = 0.65f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Vocabulary list
            if (uiState.words.isEmpty()) {
                if (showBatchBanner && !batchState.isRunning) {
                    BatchEnrichmentBannerCard(
                        incompleteCount = uiState.incompleteCount,
                        batchState = batchState,
                        onStartBatch = onEnrichAllIncomplete,
                        onCancelBatch = onCancelBatchEnrichment,
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp)
                    )
                }
                EmptyNotebookState(
                    isFiltered = uiState.searchQuery.isNotBlank() ||
                        uiState.selectedFilter != NotebookFilter.ALL,
                    onResetFilter = {
                        onSearchQueryChange("")
                        onFilterChange(NotebookFilter.ALL)
                    },
                    onSeedSampleWords = onSeedSampleWords,
                    onOpenManualCreate = onOpenManualCreate,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showBatchBanner && !batchState.isRunning) {
                        item(
                            key = "batch_enrichment_banner",
                            contentType = "batch_banner"
                        ) {
                            BatchEnrichmentBannerCard(
                                incompleteCount = uiState.incompleteCount,
                                batchState = batchState,
                                onStartBatch = onEnrichAllIncomplete,
                                onCancelBatch = onCancelBatchEnrichment
                            )
                        }
                    }

                    val rows = uiState.notebookItems
                    items(
                        items = rows,
                        key = { it.wordId },
                        contentType = { "vocabulary_card" }
                    ) { rowModel ->
                        val isWordEnriching = uiState.enrichingWordIds.contains(rowModel.wordId) ||
                            (batchState.isRunning && batchState.currentWordId == rowModel.wordId)
                        VocabularyCard(
                            model = rowModel,
                            showEnglishGloss = uiState.showEnglishGloss,
                            isEnriching = isWordEnriching,
                            onClick = { onWordClick(rowModel.wordWithDetails) },
                            onSpeak = onSpeakWord,
                            onEnrichWord = { onEnrichSingleWord(rowModel.wordId) },
                            onOpenConjugation = { onOpenConjugation(rowModel.wordWithDetails) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewWordPrimerPromptBanner(
    count: Int,
    onStartPrimer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.sunnyYellow.copy(alpha = 0.16f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.3.dp, colors.sunnyYellowDepth.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = colors.warmOrange,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "⚡ Chốt nhanh $count từ vừa thêm",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = onStartPrimer,
                color = colors.primaryGreen,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Kiểm tra ngay",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = OnActionGreen,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Ẩn gợi ý kiểm tra nhanh",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun BatchEnrichmentBannerCard(
    incompleteCount: Int,
    batchState: BatchEnrichmentState,
    onStartBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    if (batchState.isRunning) {
        val rawProgress = if (batchState.totalCount <= 0) {
            0f
        } else {
            ((batchState.succeededCount + batchState.failedCount).toFloat() /
                batchState.totalCount.toFloat()).coerceIn(0f, 1f)
        }
        val animatedProgress by animateFloatAsState(
            targetValue = rawProgress,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "batch_enrichment_progress"
        )
        val isRateLimitWait = batchState.rateLimitWaitSeconds > 0
        val accentColor = if (isRateLimitWait) colors.warmOrange else colors.primaryGreen
        val statusText = if (isRateLimitWait) {
            "⏳ Chờ nạp hạn mức AI (còn ${batchState.rateLimitWaitSeconds}s)..."
        } else {
            "✨ Đang cập nhật (${batchState.currentIndex}/${batchState.totalCount}): ${batchState.currentWord}..."
        }

        Surface(
            color = accentColor.copy(alpha = 0.11f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.4f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = onCancelBatch,
                        color = colors.coralRed.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, colors.coralRed.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "Dừng",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.coralRed,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = accentColor,
                    trackColor = colors.cardBorder,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
        }
    } else {
        Surface(
            color = colors.nuanceTintBg,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.2.dp, colors.goldenBannerBorder),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "📚 $incompleteCount từ chưa cập nhật đủ trường nghĩa",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                ChunkyButton(
                    onClick = onStartBatch,
                    containerColor = colors.primaryGreen,
                    depthColor = colors.primaryGreenDepth,
                    contentColor = OnActionGreen,
                    minHeight = 44.dp,
                    cornerRadius = 14.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "✨ Cập nhật tất cả ($incompleteCount từ)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VocabularyCard(
    model: NotebookWordUiModel,
    showEnglishGloss: Boolean = true,
    isEnriching: Boolean,
    onClick: () -> Unit,
    onSpeak: (String, String?) -> Unit,
    onEnrichWord: () -> Unit,
    onOpenConjugation: () -> Unit
) {
    val colors = AppTheme.colors
    val word = model.wordWithDetails.word
    val memoryLevel = model.memoryLevel
    val isEnriched = model.isEnriched
    val senseCount = model.senseCount
    val hasPreps = model.hasPrepositionGuide
    val isConjugationEligible = model.isConjugationEligible
    val genderForms = model.genderForms
    var selectedGender by remember(model.wordId, genderForms) {
        mutableStateOf(
            if (genderForms != null) defaultSelectedGender(word, genderForms)
            else com.example.italianlearningapp.domain.GrammaticalGender.MASCULINE
        )
    }
    val (displayedWord, displayedArticle) = remember(model.wordId, genderForms, selectedGender, model.displayWord) {
        if (genderForms != null) {
            formatGenderDisplayWord(word, genderForms, selectedGender)
        } else {
            model.displayWord to null
        }
    }
    val isDue = model.isDue
    val dueLabel = model.dueLabel

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = displayedWord,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    // Colored Memory Level badge
                    Surface(
                        color = memoryLevel.color.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, memoryLevel.color.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(memoryLevel.color)
                            )
                            Text(
                                text = memoryLevel.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = memoryLevel.color
                            )
                        }
                    }
                }

                if (genderForms != null) {
                    GenderTogglePillBar(
                        genderForms = genderForms,
                        selectedGender = selectedGender,
                        onSelectGender = { selectedGender = it },
                        compact = true,
                        horizontalAlignment = Alignment.Start
                    )
                }

                Text(
                    text = word.meaningVi,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (showEnglishGloss && word.englishMeaning.isNotBlank()) {
                    Text(
                        text = "EN: ${word.englishMeaning}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val fractionAccent = when {
                        model.isFullyMastered -> colors.primaryGreen
                        model.isCappedAtLevel4 -> colors.warmOrange
                        else -> colors.textSecondary
                    }
                    Surface(
                        color = fractionAccent.copy(alpha = if (model.isFullyMastered || model.isCappedAtLevel4) 0.14f else 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            fractionAccent.copy(alpha = if (model.isFullyMastered || model.isCappedAtLevel4) 0.45f else 0.2f)
                        )
                    ) {
                        val prefix = when {
                            model.isFullyMastered -> "✓ "
                            model.isCappedAtLevel4 -> "⚠ "
                            else -> ""
                        }
                        Text(
                            text = "$prefix${model.progressLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = fractionAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = colors.skyBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = word.partOfSpeech,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.skyBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        color = colors.elevatedSurface,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = word.cefrLevel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        color = if (isDue) {
                            colors.primaryGreen.copy(alpha = 0.15f)
                        } else {
                            colors.elevatedSurface
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = dueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDue) colors.primaryGreen else colors.textMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    // Enrichment status indicator pill
                    if (isEnriched) {
                        Surface(
                            color = colors.primaryGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.primaryGreen.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = if (hasPreps) {
                                    "✓ Đủ nghĩa ($senseCount) 🔀"
                                } else {
                                    "✓ Đủ nghĩa ($senseCount)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        Surface(
                            color = colors.warmOrange.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, colors.warmOrange.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "⚠ Chưa đủ nghĩa",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.warmOrange,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (isConjugationEligible) {
                        val pillBg = if (colors.isDark) {
                            colors.skyBlue.copy(alpha = 0.16f)
                        } else {
                            Color(0xFFE8F7FE)
                        }
                        Surface(
                            onClick = onOpenConjugation,
                            color = pillBg,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.skyBlue.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = "📖 Chia động từ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.skyBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isEnriched) {
                    Surface(
                        onClick = onEnrichWord,
                        enabled = !isEnriching,
                        color = colors.sunnyYellow.copy(alpha = 0.24f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.warmOrange.copy(alpha = 0.5f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isEnriching) {
                                CircularProgressIndicator(
                                    color = colors.warmOrange,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Cập nhật đủ trường nghĩa cho ${word.italianWord}",
                                    tint = colors.warmOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Circular speaker button
                Surface(
                    onClick = { onSpeak(displayedWord, displayedArticle) },
                    color = colors.skyBlue.copy(alpha = 0.14f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.skyBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe $displayedWord",
                            tint = colors.skyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotebookState(
    isFiltered: Boolean,
    onResetFilter: () -> Unit,
    onSeedSampleWords: () -> Unit,
    onOpenManualCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isFiltered) {
                "Không có từ nào khớp bộ lọc"
            } else {
                "Sổ từ vựng đang trống"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isFiltered) {
                "Thử đổi bộ lọc cấp độ hoặc xóa từ khóa tìm kiếm."
            } else {
                "Nhập một từ tiếng Ý ở trên để AI tạo flashcard đầy đủ, hoặc thêm nhanh bộ từ mẫu B1–B2."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        if (isFiltered) {
            OutlinedButton(
                onClick = onResetFilter,
                border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Xem tất cả từ")
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSeedSampleWords,
                    border = BorderStroke(1.5.dp, colors.skyBlue.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.skyBlue),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Thêm 3 từ mẫu")
                }
                OutlinedButton(
                    onClick = onOpenManualCreate,
                    border = BorderStroke(1.5.dp, colors.cardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Nhập thủ công")
                }
            }
        }
    }
}

internal fun formatItalianDisplayWord(word: WordEntity): String =
    ItalianWordFormatter.formatWithArticle(article = word.article, word = word.italianWord)

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun NotebookScreenPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        HomeScreenContent(
            uiState = HomeUiState(
                searchQuery = "",
                selectedFilter = NotebookFilter.ALL,
                quickAddInput = "magari",
                isGeneratingWord = false,
                words = SampleData.sampleWordList,
                notebookItems = SampleData.sampleWordList.map { item ->
                    val mastery = MasteryEvaluator.evaluate(item, emptyMap())
                    NotebookWordUiModel(
                        wordId = item.word.id,
                        wordWithDetails = item,
                        displayWord = formatItalianDisplayWord(item.word),
                        meaningVi = item.word.meaningVi,
                        englishMeaning = item.word.englishMeaning,
                        partOfSpeech = item.word.partOfSpeech,
                        cefrLevel = item.word.cefrLevel,
                        memoryLevel = mastery.effectiveMemoryLevel,
                        progressLabel = mastery.progressLabel,
                        isFullyMastered = mastery.isFullyMastered,
                        isCappedAtLevel4 = mastery.isCappedAtLevel4,
                        isDue = true,
                        dueLabel = "Đến hạn",
                        isEnriched = item.word.isFullyEnriched(),
                        senseCount = item.word.senseCount(),
                        hasPrepositionGuide = item.word.hasPrepositionGuide(),
                        isConjugationEligible = item.isEligibleForConjugation(),
                        genderForms = resolveGenderForms(item.word)
                    )
                },
                totalCount = SampleData.sampleWordList.size,
                dueCount = 2,
                incompleteCount = 3,
                completeCount = 0
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSearchQueryChange = {},
            onFilterChange = {},
            onQuickAddInputChange = {},
            onGenerateWithAi = {},
            onOpenManualCreate = {},
            onWordClick = {},
            onSpeakWord = { _, _ -> },
            onSeedSampleWords = {}
        )
    }
}
