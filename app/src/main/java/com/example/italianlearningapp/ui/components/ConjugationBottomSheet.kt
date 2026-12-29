package com.example.italianlearningapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.GeminiTensePersonsDto
import com.example.italianlearningapp.data.remote.GeminiTensesDto
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.SoftPurple

enum class ConjugationTab(val label: String) {
    BASIC("Cơ bản"),
    ADVANCED("Nâng cao")
}

private data class TenseSection(
    val title: String,
    val persons: GeminiTensePersonsDto,
    val accentColor: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConjugationBottomSheet(
    infinitive: String,
    conjugation: VerbConjugationEntity,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = AppTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        ConjugationSheetContent(
            infinitive = infinitive,
            conjugation = conjugation,
            onSpeak = onSpeak,
            onClose = onDismiss
        )
    }
}

@Composable
fun ConjugationSheetContent(
    infinitive: String,
    conjugation: VerbConjugationEntity,
    onSpeak: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    var selectedTab by remember { mutableStateOf(ConjugationTab.BASIC) }
    val parsedTenses = remember(conjugation.tensesJson) {
        runCatching {
            AiDictionaryService.defaultJson().decodeFromString<GeminiTensesDto>(conjugation.tensesJson)
        }.getOrNull()
    }

    val sections = remember(parsedTenses, selectedTab, colors) {
        if (parsedTenses == null) {
            emptyList()
        } else {
            when (selectedTab) {
                ConjugationTab.BASIC -> listOf(
                    TenseSection("Presente", parsedTenses.presente, colors.primaryGreen),
                    TenseSection("Passato Prossimo", parsedTenses.passatoProssimo, colors.skyBlue),
                    TenseSection("Imperfetto", parsedTenses.imperfetto, colors.warmOrange),
                    TenseSection("Futuro Semplice", parsedTenses.futuroSemplice, SoftPurple)
                )
                ConjugationTab.ADVANCED -> listOf(
                    TenseSection("Futuro Anteriore", parsedTenses.futuroAnteriore, SoftPurple),
                    TenseSection("Condizionale Presente", parsedTenses.condizionalePresente, colors.skyBlue),
                    TenseSection("Congiuntivo Presente", parsedTenses.congiuntivoPresente, colors.warmOrange),
                    TenseSection("Congiuntivo Imperfetto", parsedTenses.congiuntivoImperfetto, colors.coralRed)
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
    ) {
        // Header: verb infinitive + close button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = infinitive,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (conjugation.isIrregular) colors.skyBlue else colors.textPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = { onSpeak(infinitive) },
                    color = colors.skyBlue.copy(alpha = 0.14f),
                    shape = CircleShape,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe động từ nguyên mẫu",
                            tint = colors.skyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Đóng",
                    tint = colors.textMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Metadata badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetaBadge(
                label = "Nhóm: ${conjugation.verbGroup}",
                accentColor = colors.textSecondary
            )
            MetaBadge(
                label = "Trợ ĐT: ${conjugation.auxiliaryVerb}",
                accentColor = colors.primaryGreen,
                highlighted = true
            )
            if (conjugation.isIrregular) {
                MetaBadge(
                    label = "Bất quy tắc",
                    accentColor = colors.warmOrange,
                    highlighted = true
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            color = colors.elevatedSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSpeak(conjugation.pastParticiple) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Participio Passato",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                    Text(
                        text = conjugation.pastParticiple,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (conjugation.isIrregular) colors.skyBlue else colors.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.skyBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Nghe Participio Passato",
                        tint = colors.skyBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Color-coded tense tabs: Cơ bản (Sky Blue) / Nâng cao (Soft Purple)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.elevatedSurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConjugationTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val tabColor = if (tab == ConjugationTab.BASIC) colors.skyBlue else SoftPurple
                Surface(
                    onClick = { selectedTab = tab },
                    color = if (selected) tabColor else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (parsedTenses == null) {
            Text(
                text = "Không thể phân tích dữ liệu chia động từ.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.coralRed,
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(
                    items = sections,
                    key = { it.title },
                    contentType = { "tense_section" }
                ) { section ->
                    TenseTableCard(
                        section = section,
                        isIrregular = conjugation.isIrregular,
                        onSpeak = onSpeak
                    )
                }
            }
        }
    }
}

@Composable
private fun TenseTableCard(
    section: TenseSection,
    isIrregular: Boolean,
    onSpeak: (String) -> Unit
) {
    val colors = AppTheme.colors
    val rows = remember(section) {
        listOf(
            "io" to section.persons.io,
            "tu" to section.persons.tu,
            "lui/lei" to section.persons.luiLei,
            "noi" to section.persons.noi,
            "voi" to section.persons.voi,
            "loro" to section.persons.loro
        )
    }

    Surface(
        color = colors.elevatedSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, section.accentColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(section.accentColor)
                )
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = section.accentColor
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            rows.forEachIndexed { index, (pronoun, conjugatedForm) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSpeak(conjugatedForm) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pronoun,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        modifier = Modifier.width(68.dp)
                    )
                    Text(
                        text = conjugatedForm,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isIrregular) FontWeight.Bold else FontWeight.SemiBold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(colors.cardSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe $pronoun $conjugatedForm",
                            tint = colors.skyBlue,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = colors.cardBorder)
                }
            }
        }
    }
}

@Composable
private fun MetaBadge(
    label: String,
    accentColor: Color,
    highlighted: Boolean = false
) {
    val colors = AppTheme.colors
    Surface(
        color = if (highlighted) accentColor.copy(alpha = 0.14f) else colors.elevatedSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (highlighted) accentColor.copy(alpha = 0.45f) else colors.cardBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun MissingConjugationDialog(
    verbTitle: String,
    isLoading: Boolean,
    onLoadWithAi: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        containerColor = colors.cardSurface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "📖 Chưa có bảng chia động từ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = "Động từ \"$verbTitle\" chưa có bảng chia 8 thì. Bạn có muốn dùng AI tải đầy đủ bảng chia động từ ngay bây giờ (giữ nguyên toàn bộ tiến độ SRS)?",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            ChunkyButton(
                onClick = onLoadWithAi,
                enabled = !isLoading,
                containerColor = colors.skyBlue,
                depthColor = colors.skyBlueDepth,
                contentColor = Color.White,
                minHeight = 44.dp,
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (isLoading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Đang tải...",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "✨ Tải bảng chia động từ (AI)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(
                onClick = onDismiss,
                enabled = !isLoading
            ) {
                Text(
                    text = "Để sau",
                    color = colors.textSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF, widthDp = 412)
@Composable
private fun ConjugationSheetContentPreview() {
    ItalianLearningAppTheme(darkTheme = false) {
        val sampleVerb = SampleData.rendersiWord
        ConjugationSheetContent(
            infinitive = sampleVerb.word.italianWord,
            conjugation = sampleVerb.verbConjugation!!,
            onSpeak = {},
            onClose = {}
        )
    }
}
