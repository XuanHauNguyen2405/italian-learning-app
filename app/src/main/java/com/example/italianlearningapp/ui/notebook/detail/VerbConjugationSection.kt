package com.example.italianlearningapp.ui.notebook.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.domain.availableTenseCount
import com.example.italianlearningapp.domain.hasConjugation
import com.example.italianlearningapp.ui.components.ChunkyButton
import com.example.italianlearningapp.ui.theme.AppTheme

@Composable
internal fun VerbConjugationSection(
    existingWord: WordWithDetails?,
    italianWord: String,
    lemma: String,
    partOfSpeech: String,
    onOpenConjugation: () -> Unit,
    onEnrichWithAi: (() -> Unit)?,
    isEnrichingWithAi: Boolean
) {
    val colors = AppTheme.colors
    val hasValidConjugation = remember(existingWord) {
        existingWord?.hasConjugation() == true
    }
    val showConjugationSection = hasValidConjugation ||
        partOfSpeech.equals("verbo", ignoreCase = true)
    if (!showConjugationSection) return

    val verbTitle = lemma.trim()
        .takeIf { it.isNotEmpty() && !it.equals(italianWord.trim(), ignoreCase = true) }
        ?: italianWord.trim().ifEmpty { "động từ" }
    val tenseCount = remember(existingWord?.verbConjugation) {
        existingWord?.verbConjugation?.availableTenseCount() ?: 0
    }
    val cardBg = if (colors.isDark) {
        colors.skyBlue.copy(alpha = 0.14f)
    } else {
        Color(0xFFE8F7FE)
    }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, colors.skyBlue.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "📖 Bảng chia động từ ($verbTitle)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary
            )
            if (hasValidConjugation) {
                val aux = existingWord?.verbConjugation?.auxiliaryVerb?.trim().orEmpty()
                val summary = if (aux.isNotEmpty()) {
                    "$tenseCount thì • 6 ngôi • trợ ĐT: $aux"
                } else {
                    "$tenseCount thì • 6 ngôi"
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                ChunkyButton(
                    onClick = onOpenConjugation,
                    containerColor = colors.skyBlue,
                    depthColor = colors.skyBlueDepth,
                    contentColor = Color.White,
                    minHeight = 44.dp,
                    cornerRadius = 14.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Xem bảng chia động từ",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                Text(
                    text = "Chưa có bảng chia động từ",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (existingWord?.word != null && onEnrichWithAi != null) {
                    ChunkyButton(
                        onClick = onEnrichWithAi,
                        enabled = !isEnrichingWithAi,
                        containerColor = colors.skyBlue,
                        depthColor = colors.skyBlueDepth,
                        contentColor = Color.White,
                        minHeight = 44.dp,
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isEnrichingWithAi) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Đang tạo bằng AI...",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                text = "✨ Tạo bằng AI",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}
