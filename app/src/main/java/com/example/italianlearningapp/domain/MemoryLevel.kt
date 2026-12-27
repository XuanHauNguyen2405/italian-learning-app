package com.example.italianlearningapp.domain

import androidx.compose.ui.graphics.Color
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.ui.theme.MemoryLevel1Color
import com.example.italianlearningapp.ui.theme.MemoryLevel2Color
import com.example.italianlearningapp.ui.theme.MemoryLevel3Color
import com.example.italianlearningapp.ui.theme.MemoryLevel4Color
import com.example.italianlearningapp.ui.theme.MemoryLevel5Color

enum class MemoryLevel(
    val levelNumber: Int,
    val shortLabel: String,
    val displayName: String,
    val color: Color
) {
    LEVEL_1(
        levelNumber = 1,
        shortLabel = "Cấp 1",
        displayName = "Chưa nhớ",
        color = MemoryLevel1Color
    ),
    LEVEL_2(
        levelNumber = 2,
        shortLabel = "Cấp 2",
        displayName = "Mới nhớ",
        color = MemoryLevel2Color
    ),
    LEVEL_3(
        levelNumber = 3,
        shortLabel = "Cấp 3",
        displayName = "Nhớ khá",
        color = MemoryLevel3Color
    ),
    LEVEL_4(
        levelNumber = 4,
        shortLabel = "Cấp 4",
        displayName = "Nhớ tốt",
        color = MemoryLevel4Color
    ),
    LEVEL_5(
        levelNumber = 5,
        shortLabel = "Cấp 5",
        displayName = "Nhớ hẳn",
        color = MemoryLevel5Color
    );

    companion object {
        fun fromProgress(progress: SrsProgressEntity): MemoryLevel {
            return when {
                progress.repetitions == 0 || progress.intervalDays < 1 -> LEVEL_1
                progress.intervalDays in 1..2 -> LEVEL_2
                progress.intervalDays in 3..6 -> LEVEL_3
                progress.intervalDays in 7..20 -> LEVEL_4
                else -> LEVEL_5
            }
        }

        fun countByLevel(
            words: List<WordWithDetails>,
            facetsByWordId: Map<Long, Map<String, com.example.italianlearningapp.data.local.WordFacetEntity>>? = null
        ): Map<MemoryLevel, Int> {
            val counts = entries.associateWith { 0 }.toMutableMap()
            words.forEach { item ->
                val level = if (facetsByWordId != null) {
                    MasteryEvaluator.evaluate(
                        item = item,
                        facetStates = facetsByWordId[item.word.id].orEmpty()
                    ).effectiveMemoryLevel
                } else {
                    fromProgress(item.srsProgress)
                }
                counts[level] = (counts[level] ?: 0) + 1
            }
            return counts
        }
    }
}

fun SrsProgressEntity.toMemoryLevel(): MemoryLevel = MemoryLevel.fromProgress(this)
