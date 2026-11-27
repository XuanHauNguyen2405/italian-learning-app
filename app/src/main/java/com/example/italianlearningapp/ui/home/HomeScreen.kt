package com.example.italianlearningapp.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.SrsScheduler
import com.example.italianlearningapp.ui.components.WordDetailEditSheet
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AmoledBackground
import com.example.italianlearningapp.ui.theme.AmoledElevatedSurface
import com.example.italianlearningapp.ui.theme.AmoledSurface
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OutlineDark
import com.example.italianlearningapp.ui.theme.PrimaryAccent
import com.example.italianlearningapp.ui.theme.SecondaryAccent
import com.example.italianlearningapp.ui.theme.TextMuted
import com.example.italianlearningapp.ui.theme.TextPrimary
import com.example.italianlearningapp.ui.theme.TextSecondary
import com.example.italianlearningapp.ui.viewmodel.HomeUiState
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onStartStudy: () -> Unit,
    onOpenSettings: () -> Unit,
    onSpeakWord: (String, String?) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedWordForEdit by remember { mutableStateOf<WordWithDetails?>(null) }
    var showManualCreateSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    HomeScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onQuickAddInputChange = viewModel::onQuickAddInputChange,
        onGenerateWithAi = viewModel::generateWordWithAi,
        onOpenManualCreate = { showManualCreateSheet = true },
        onWordClick = { selectedWordForEdit = it },
        onSpeakWord = onSpeakWord,
        onStartStudy = onStartStudy,
        onOpenSettings = onOpenSettings,
        onSeedSampleWords = viewModel::seedSampleWords
    )

    if (selectedWordForEdit != null) {
        WordDetailEditSheet(
            existingWord = selectedWordForEdit,
            onSpeak = onSpeakWord,
            onSave = { updated ->
                viewModel.saveManualWord(updated)
                selectedWordForEdit = null
            },
            onDelete = { wordId ->
                viewModel.deleteWord(wordId)
                selectedWordForEdit = null
            },
            onDismiss = { selectedWordForEdit = null }
        )
    }

    if (showManualCreateSheet) {
        WordDetailEditSheet(
            existingWord = null,
            onSpeak = onSpeakWord,
            onSave = { created ->
                viewModel.saveManualWord(created)
                showManualCreateSheet = false
            },
            onDelete = null,
            onDismiss = { showManualCreateSheet = false }
        )
    }
}

@Composable
fun HomeScreenContent(
    uiState: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onSearchQueryChange: (String) -> Unit,
    onQuickAddInputChange: (String) -> Unit,
    onGenerateWithAi: () -> Unit,
    onOpenManualCreate: () -> Unit,
    onWordClick: (WordWithDetails) -> Unit,
    onSpeakWord: (String, String?) -> Unit,
    onStartStudy: () -> Unit,
    onOpenSettings: () -> Unit,
    onSeedSampleWords: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AmoledBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            // Top Header
            HomeHeader(
                dueCount = uiState.dueCount,
                totalCount = uiState.totalCount,
                onOpenSettings = onOpenSettings
            )

            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Tìm từ tiếng Ý hoặc nghĩa tiếng Việt...",
                        color = TextMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Tìm kiếm",
                        tint = TextMuted
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Xóa tìm kiếm",
                                tint = TextMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SecondaryAccent,
                    unfocusedBorderColor = OutlineDark,
                    focusedContainerColor = AmoledSurface,
                    unfocusedContainerColor = AmoledSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable vocabulary list (upper ~65%)
            if (uiState.words.isEmpty()) {
                EmptyVocabularyState(
                    isSearching = uiState.searchQuery.isNotBlank(),
                    onSeedSampleWords = onSeedSampleWords,
                    onOpenManualCreate = onOpenManualCreate,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.words, key = { it.word.id }) { item ->
                        VocabularyCard(
                            item = item,
                            onClick = { onWordClick(item) },
                            onSpeak = { onSpeakWord(item.word.italianWord, item.word.article) }
                        )
                    }
                }
            }

            // Bottom Ergonomic One-Handed Action Dock (~35% thumb zone)
            Surface(
                color = AmoledSurface,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    HorizontalDivider(color = OutlineDark)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Quick-Add bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = uiState.quickAddInput,
                                onValueChange = onQuickAddInputChange,
                                placeholder = {
                                    Text(
                                        text = "Nhập từ tiếng Ý...",
                                        color = TextMuted
                                    )
                                },
                                singleLine = true,
                                enabled = !uiState.isGeneratingWord,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = { onGenerateWithAi() }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = SecondaryAccent,
                                    unfocusedBorderColor = OutlineDark,
                                    focusedContainerColor = AmoledElevatedSurface,
                                    unfocusedContainerColor = AmoledElevatedSurface,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            )

                            Button(
                                onClick = onGenerateWithAi,
                                enabled = uiState.quickAddInput.isNotBlank() && !uiState.isGeneratingWord,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SecondaryAccent,
                                    contentColor = Color(0xFF082F49),
                                    disabledContainerColor = AmoledElevatedSurface,
                                    disabledContentColor = TextMuted
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier.height(54.dp)
                            ) {
                                if (uiState.isGeneratingWord) {
                                    CircularProgressIndicator(
                                        color = SecondaryAccent,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(20.dp)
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
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            Surface(
                                onClick = onOpenManualCreate,
                                color = AmoledElevatedSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, OutlineDark),
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Thêm thủ công",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        }

                        // Primary CTA: Start Study
                        Button(
                            onClick = onStartStudy,
                            enabled = uiState.dueCount > 0,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryAccent,
                                contentColor = Color(0xFF052E16),
                                disabledContainerColor = AmoledElevatedSurface,
                                disabledContentColor = TextMuted
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.dueCount > 0) {
                                    "Bắt đầu ôn tập (${uiState.dueCount} từ)"
                                } else {
                                    "Đã hoàn thành ôn tập hôm nay"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    dueCount: Int,
    totalCount: Int,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Italiano SRS",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (dueCount > 0) PrimaryAccent.copy(alpha = 0.16f) else AmoledElevatedSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (dueCount > 0) PrimaryAccent.copy(alpha = 0.5f) else OutlineDark
                    )
                ) {
                    Text(
                        text = "Cần ôn: $dueCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (dueCount > 0) PrimaryAccent else TextMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    color = AmoledElevatedSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, OutlineDark)
                ) {
                    Text(
                        text = "Tổng: $totalCount từ",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Surface(
            onClick = onOpenSettings,
            color = AmoledSurface,
            shape = CircleShape,
            border = BorderStroke(1.dp, OutlineDark),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Cài đặt",
                    tint = TextPrimary
                )
            }
        }
    }
}

@Composable
private fun VocabularyCard(
    item: WordWithDetails,
    onClick: () -> Unit,
    onSpeak: () -> Unit
) {
    val word = item.word
    val now = remember(item.srsProgress.nextReviewAt) { System.currentTimeMillis() }
    val isDue = item.srsProgress.nextReviewAt <= now
    val dueLabel = remember(item.srsProgress.nextReviewAt, isDue) {
        if (isDue) {
            "Đến hạn"
        } else {
            val remainingDays = max(
                1,
                ((item.srsProgress.nextReviewAt - now).toDouble() / SrsScheduler.ONE_DAY_MS).roundToInt()
            )
            "Còn ${remainingDays}n"
        }
    }

    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlineDark),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatItalianDisplayWord(word),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = SecondaryAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = word.partOfSpeech,
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = AmoledElevatedSurface,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = word.cefrLevel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = word.meaningVi,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (isDue) PrimaryAccent.copy(alpha = 0.15f) else AmoledElevatedSurface,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = dueLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDue) PrimaryAccent else TextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AmoledElevatedSurface)
                        .clickable(onClick = onSpeak),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Nghe ${word.italianWord}",
                        tint = SecondaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyVocabularyState(
    isSearching: Boolean,
    onSeedSampleWords: () -> Unit,
    onOpenManualCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isSearching) {
                "Không tìm thấy từ nào phù hợp."
            } else {
                "Kho từ vựng đang trống"
            },
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isSearching) {
                "Thử tìm bằng từ gốc tiếng Ý hoặc nghĩa tiếng Việt."
            } else {
                "Nhập một từ tiếng Ý ở bên dưới để Gemini AI tạo flashcard đầy đủ, hoặc thêm bộ từ mẫu B1–B2."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted
        )
        if (!isSearching) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSeedSampleWords,
                    border = BorderStroke(1.dp, SecondaryAccent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SecondaryAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Thêm 3 từ mẫu B1–B2")
                }
                OutlinedButton(
                    onClick = onOpenManualCreate,
                    border = BorderStroke(1.dp, OutlineDark),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Nhập thủ công")
                }
            }
        }
    }
}

internal fun formatItalianDisplayWord(word: WordEntity): String {
    val article = word.article?.trim().orEmpty()
    if (article.isEmpty()) return word.italianWord
    return if (article.endsWith("'")) {
        "$article${word.italianWord}"
    } else {
        "$article ${word.italianWord}"
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, widthDp = 412, heightDp = 915)
@Composable
private fun HomeScreenPreview() {
    ItalianLearningAppTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                searchQuery = "",
                quickAddInput = "magari",
                isGeneratingWord = false,
                words = SampleData.sampleWordList,
                totalCount = SampleData.sampleWordList.size,
                dueCount = 2
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSearchQueryChange = {},
            onQuickAddInputChange = {},
            onGenerateWithAi = {},
            onOpenManualCreate = {},
            onWordClick = {},
            onSpeakWord = { _, _ -> },
            onStartStudy = {},
            onOpenSettings = {},
            onSeedSampleWords = {}
        )
    }
}
