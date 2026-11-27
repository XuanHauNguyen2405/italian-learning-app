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
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.data.remote.GeminiTensePersonsDto
import com.example.italianlearningapp.data.remote.GeminiTensesDto
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.theme.AmoledElevatedSurface
import com.example.italianlearningapp.ui.theme.AmoledSurface
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme
import com.example.italianlearningapp.ui.theme.OutlineDark
import com.example.italianlearningapp.ui.theme.PrimaryAccent
import com.example.italianlearningapp.ui.theme.SecondaryAccent
import com.example.italianlearningapp.ui.theme.TextMuted
import com.example.italianlearningapp.ui.theme.TextPrimary
import com.example.italianlearningapp.ui.theme.TextSecondary

enum class ConjugationTab(val label: String) {
    BASIC("Cơ bản"),
    ADVANCED("Nâng cao")
}

private data class TenseSection(
    val title: String,
    val persons: GeminiTensePersonsDto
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AmoledSurface,
        contentColor = TextPrimary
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
    var selectedTab by remember { mutableStateOf(ConjugationTab.BASIC) }
    val parsedTenses = remember(conjugation.tensesJson) {
        runCatching {
            GeminiService.defaultJson().decodeFromString<GeminiTensesDto>(conjugation.tensesJson)
        }.getOrNull()
    }

    val sections = remember(parsedTenses, selectedTab) {
        if (parsedTenses == null) {
            emptyList()
        } else {
            when (selectedTab) {
                ConjugationTab.BASIC -> listOf(
                    TenseSection("Presente", parsedTenses.presente),
                    TenseSection("Passato Prossimo", parsedTenses.passatoProssimo),
                    TenseSection("Imperfetto", parsedTenses.imperfetto),
                    TenseSection("Futuro Semplice", parsedTenses.futuroSemplice)
                )
                ConjugationTab.ADVANCED -> listOf(
                    TenseSection("Futuro Anteriore", parsedTenses.futuroAnteriore),
                    TenseSection("Condizionale Presente", parsedTenses.condizionalePresente),
                    TenseSection("Congiuntivo Presente", parsedTenses.congiuntivoPresente),
                    TenseSection("Congiuntivo Imperfetto", parsedTenses.congiuntivoImperfetto)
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
                    color = if (conjugation.isIrregular) SecondaryAccent else TextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = { onSpeak(infinitive) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Nghe động từ nguyên mẫu",
                        tint = SecondaryAccent
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Đóng",
                    tint = TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Metadata badges: group, auxiliary, participio passato, irregular badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetaBadge(
                label = "Nhóm: ${conjugation.verbGroup}",
                accentColor = TextSecondary
            )
            MetaBadge(
                label = "Trợ ĐT: ${conjugation.auxiliaryVerb}",
                accentColor = PrimaryAccent
            )
            if (conjugation.isIrregular) {
                MetaBadge(
                    label = "Bất quy tắc",
                    accentColor = SecondaryAccent,
                    highlighted = true
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            color = AmoledElevatedSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, OutlineDark),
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
                        color = TextMuted
                    )
                    Text(
                        text = conjugation.pastParticiple,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (conjugation.isIrregular) SecondaryAccent else TextPrimary
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Nghe Participio Passato",
                    tint = SecondaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Filter Tabs: Cơ bản / Nâng cao
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AmoledElevatedSurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ConjugationTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Surface(
                    onClick = { selectedTab = tab },
                    color = if (selected) PrimaryAccent else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color(0xFF052E16) else TextSecondary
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
                color = MaterialTheme.colorScheme.error,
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
                items(sections, key = { it.title }) { section ->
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
        color = AmoledElevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isIrregular) SecondaryAccent.copy(alpha = 0.35f) else OutlineDark
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isIrregular) SecondaryAccent else PrimaryAccent
            )
            Spacer(modifier = Modifier.height(8.dp))

            rows.forEachIndexed { index, (pronoun, conjugatedForm) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSpeak(conjugatedForm) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pronoun,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier.width(68.dp)
                    )
                    Text(
                        text = conjugatedForm,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isIrregular) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isIrregular) SecondaryAccent else TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(AmoledSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe $pronoun $conjugatedForm",
                            tint = SecondaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = OutlineDark.copy(alpha = 0.7f))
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
    Surface(
        color = if (highlighted) accentColor.copy(alpha = 0.16f) else AmoledElevatedSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = if (highlighted) 0.6f else 0.25f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121212, widthDp = 412)
@Composable
private fun ConjugationSheetContentPreview() {
    ItalianLearningAppTheme {
        val sampleVerb = SampleData.rendersiWord
        ConjugationSheetContent(
            infinitive = sampleVerb.word.italianWord,
            conjugation = sampleVerb.verbConjugation!!,
            onSpeak = {},
            onClose = {}
        )
    }
}
