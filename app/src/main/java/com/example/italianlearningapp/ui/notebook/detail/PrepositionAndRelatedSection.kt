package com.example.italianlearningapp.ui.notebook.detail

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.ui.components.PrepositionGuideSection
import com.example.italianlearningapp.ui.components.RelatedWordsChipsSection
import com.example.italianlearningapp.ui.theme.AppTheme

@Composable
internal fun PrepositionAndRelatedSection(
    prepositionGuide: PrepositionGuide?,
    relatedWords: List<RelatedWordSuggestion>,
    existingWordsByNormalizedKey: Map<String, WordWithDetails>,
    queuedRelatedNormalizedKeys: Set<String>,
    onSpeakSentence: (String) -> Unit,
    onOpenRelatedWord: ((WordWithDetails) -> Unit)?,
    onEnqueueRelatedWord: ((RelatedWordSuggestion) -> Unit)?
) {
    val colors = AppTheme.colors

    if (prepositionGuide != null) {
        HorizontalDivider(color = colors.cardBorder)
        PrepositionGuideSection(
            guide = prepositionGuide,
            onSpeakSentence = onSpeakSentence
        )
    }

    if (relatedWords.isNotEmpty() &&
        (onOpenRelatedWord != null || onEnqueueRelatedWord != null)
    ) {
        HorizontalDivider(color = colors.cardBorder)
        RelatedWordsChipsSection(
            relatedWords = relatedWords,
            existingWordsByNormalizedKey = existingWordsByNormalizedKey,
            queuedNormalizedKeys = queuedRelatedNormalizedKeys,
            onOpenExistingWord = { existing -> onOpenRelatedWord?.invoke(existing) },
            onEnqueueRelatedWord = { suggestion -> onEnqueueRelatedWord?.invoke(suggestion) }
        )
    }
}
