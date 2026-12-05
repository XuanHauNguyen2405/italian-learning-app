package com.example.italianlearningapp.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.ui.theme.AppTheme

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
