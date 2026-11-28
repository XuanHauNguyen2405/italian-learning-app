package com.example.italianlearningapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.remote.GenderForms
import com.example.italianlearningapp.domain.GrammaticalGender
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.ItalianLearningAppTheme

private val FeminineRose = Color(0xFFE64980)

/**
 * Sleek MochiMochi segmented pill toggle (`♂ Đực` | `♀ Cái`) with an optional compact
 * plural pill underneath (`Số nhiều: frequentati` / `Số nhiều: frequentate`).
 */
@Composable
fun GenderTogglePillBar(
    genderForms: GenderForms,
    selectedGender: GrammaticalGender,
    onSelectGender: (GrammaticalGender) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally
) {
    val colors = AppTheme.colors
    val activePlural = when (selectedGender) {
        GrammaticalGender.MASCULINE -> genderForms.masculinePlural
        GrammaticalGender.FEMININE -> genderForms.femininePlural
    }.trim()

    val isMasculine = selectedGender == GrammaticalGender.MASCULINE
    val mascBg by animateColorAsState(
        targetValue = if (isMasculine) colors.skyBlue else Color.Transparent,
        label = "gender_masc_bg"
    )
    val mascText by animateColorAsState(
        targetValue = if (isMasculine) Color.White else colors.textSecondary,
        label = "gender_masc_text"
    )
    val femBg by animateColorAsState(
        targetValue = if (!isMasculine) FeminineRose else Color.Transparent,
        label = "gender_fem_bg"
    )
    val femText by animateColorAsState(
        targetValue = if (!isMasculine) Color.White else colors.textSecondary,
        label = "gender_fem_text"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
    ) {
        Surface(
            color = colors.elevatedSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(if (compact) 2.dp else 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { onSelectGender(GrammaticalGender.MASCULINE) },
                    color = mascBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "♂ Đực",
                        style = if (compact) {
                            MaterialTheme.typography.labelSmall
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        fontWeight = FontWeight.ExtraBold,
                        color = mascText,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 10.dp else 14.dp,
                            vertical = if (compact) 4.dp else 6.dp
                        )
                    )
                }

                Surface(
                    onClick = { onSelectGender(GrammaticalGender.FEMININE) },
                    color = femBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "♀ Cái",
                        style = if (compact) {
                            MaterialTheme.typography.labelSmall
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        fontWeight = FontWeight.ExtraBold,
                        color = femText,
                        modifier = Modifier.padding(
                            horizontal = if (compact) 10.dp else 14.dp,
                            vertical = if (compact) 4.dp else 6.dp
                        )
                    )
                }
            }
        }

        if (activePlural.isNotEmpty()) {
            val pluralAccent = if (isMasculine) colors.skyBlue else FeminineRose
            Surface(
                color = pluralAccent.copy(alpha = 0.11f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, pluralAccent.copy(alpha = 0.3f))
            ) {
                Text(
                    text = "Số nhiều: $activePlural",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = pluralAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = if (compact) 9.dp else 12.dp,
                        vertical = if (compact) 2.dp else 4.dp
                    )
                )
            }
        }
    }
}

/**
 * Compact rounded card for Detail & Edit screen displaying a 2×2 grid of masculine/feminine
 * singular and plural forms, each with a direct Italian TTS speaker icon.
 */
@Composable
fun GenderFormsDetailCard(
    genderForms: GenderForms,
    onSpeakForm: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, colors.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "♂/♀ Biến thể theo giống & số",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GenderGridCell(
                    label = "♂ Đực số ít",
                    value = genderForms.masculineSingular,
                    accentColor = colors.skyBlue,
                    onSpeak = onSpeakForm,
                    modifier = Modifier.weight(1f)
                )
                GenderGridCell(
                    label = "♀ Cái số ít",
                    value = genderForms.feminineSingular,
                    accentColor = FeminineRose,
                    onSpeak = onSpeakForm,
                    modifier = Modifier.weight(1f)
                )
            }

            if (genderForms.masculinePlural.isNotBlank() || genderForms.femininePlural.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GenderGridCell(
                        label = "♂ Đực số nhiều",
                        value = genderForms.masculinePlural.ifBlank { "—" },
                        accentColor = colors.skyBlue,
                        canSpeak = genderForms.masculinePlural.isNotBlank(),
                        onSpeak = onSpeakForm,
                        modifier = Modifier.weight(1f)
                    )
                    GenderGridCell(
                        label = "♀ Cái số nhiều",
                        value = genderForms.femininePlural.ifBlank { "—" },
                        accentColor = FeminineRose,
                        canSpeak = genderForms.femininePlural.isNotBlank(),
                        onSpeak = onSpeakForm,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (genderForms.note.isNotBlank()) {
                Text(
                    text = genderForms.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun GenderGridCell(
    label: String,
    value: String,
    accentColor: Color,
    onSpeak: (String) -> Unit,
    modifier: Modifier = Modifier,
    canSpeak: Boolean = value.isNotBlank() && value != "—"
) {
    val colors = AppTheme.colors
    Surface(
        color = accentColor.copy(alpha = if (colors.isDark) 0.14f else 0.08f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canSpeak) {
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    onClick = { onSpeak(value) },
                    color = accentColor.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Nghe $value",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GenderComponentsPreview() {
    val sample = GenderForms(
        masculineSingular = "frequentato",
        feminineSingular = "frequentata",
        masculinePlural = "frequentati",
        femininePlural = "frequentate",
        note = "Phân từ quá khứ dùng như tính từ, chia theo giống và số của danh từ đứng trước."
    )
    ItalianLearningAppTheme(darkTheme = false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GenderTogglePillBar(
                genderForms = sample,
                selectedGender = GrammaticalGender.FEMININE,
                onSelectGender = {}
            )
            GenderFormsDetailCard(
                genderForms = sample,
                onSpeakForm = {}
            )
        }
    }
}
