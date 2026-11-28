package com.example.italianlearningapp.data.repository

import com.example.italianlearningapp.data.remote.AiRateLimitStatus
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.data.remote.RelatedWordSuggestion
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelatedWordsLogicTest {

    @Test
    fun `normalizeItalianWordKey strips leading Italian articles and normalizes case`() {
        assertEquals("frequenza", WordRepository.normalizeItalianWordKey("la frequenza"))
        assertEquals("frequenza", WordRepository.normalizeItalianWordKey("La Frequenza"))
        assertEquals("frequenza", WordRepository.normalizeItalianWordKey("frequenza"))
        assertEquals("acqua", WordRepository.normalizeItalianWordKey("l'acqua"))
        assertEquals("acqua", WordRepository.normalizeItalianWordKey("L’acqua"))
        assertEquals("libro", WordRepository.normalizeItalianWordKey("il libro"))
        assertEquals("studente", WordRepository.normalizeItalianWordKey("lo studente"))
        assertEquals("amici", WordRepository.normalizeItalianWordKey("gli amici"))
        assertEquals("ragazzi", WordRepository.normalizeItalianWordKey("i ragazzi"))
        assertEquals("abitudini", WordRepository.normalizeItalianWordKey("le abitudini"))
        assertEquals("corso", WordRepository.normalizeItalianWordKey("un corso"))
        assertEquals("piazza", WordRepository.normalizeItalianWordKey("una piazza"))
        assertEquals("amica", WordRepository.normalizeItalianWordKey("un'amica"))
        // Should NOT strip letters from words that do not have a leading article
        assertEquals("italia", WordRepository.normalizeItalianWordKey("Italia"))
        assertEquals("in bocca al lupo", WordRepository.normalizeItalianWordKey("in bocca al lupo"))
    }

    @Test
    fun `sanitizeRelatedWords removes self-references, deduplicates by article-normalized key, and puts lemma first`() {
        val raw = listOf(
            RelatedWordSuggestion("frequentata", "aggettivo", "family", "bản thân từ gốc"),
            RelatedWordSuggestion("la frequenza", "sostantivo", "family", "tần suất, sự thường xuyên"),
            RelatedWordSuggestion("frequenza", "sostantivo", "family", "trùng lặp không mạo từ"),
            RelatedWordSuggestion("frequentare", "verbo", "lemma", "lui tới, theo học"),
            RelatedWordSuggestion("affollato", "aggettivo", "synonym", "đông đúc")
        )

        val result = WordRepository.sanitizeRelatedWords(
            rawRelated = raw,
            sourceWord = "frequentata",
            explicitLemma = "frequentare"
        )

        assertEquals(3, result.size)
        // Lemma must always be first
        assertEquals("frequentare", result[0].word)
        assertEquals("lemma", result[0].relationType)
        // Article-normalized duplicate "frequenza" removed, keeping first ("la frequenza")
        assertEquals("la frequenza", result[1].word)
        assertEquals("affollato", result[2].word)
        // Self-reference excluded
        assertFalse(result.any { it.word.equals("frequentata", ignoreCase = true) })
    }

    @Test
    fun `sanitizeRelatedWords injects explicit lemma when omitted from related_words`() {
        val raw = listOf(
            RelatedWordSuggestion("la frequenza", "sostantivo", "family", "tần suất")
        )

        val result = WordRepository.sanitizeRelatedWords(
            rawRelated = raw,
            sourceWord = "frequentata",
            explicitLemma = "frequentare"
        )

        assertEquals(2, result.size)
        assertEquals("frequentare", result[0].word)
        assertEquals("lemma", result[0].relationType)
        assertEquals("la frequenza", result[1].word)
    }

    @Test
    fun `parseFlashcardJson parses related_words array cleanly`() {
        val service = GeminiService(apiKey = "")
        val raw = """
            {
              "italian_word": "frequentata",
              "article": null,
              "part_of_speech": "aggettivo",
              "cefr_level": "B1",
              "lemma": "frequentare",
              "meaning_vi": "đông đúc, nhiều người lui tới",
              "nuance_note": "Phân từ quá khứ giống cái của frequentare.",
              "senses": [],
              "related_words": [
                {
                  "word": "frequentare",
                  "part_of_speech": "verbo",
                  "relation_type": "lemma",
                  "short_meaning_vi": "lui tới, theo học"
                },
                {
                  "word": "la frequenza",
                  "part_of_speech": "sostantivo",
                  "relation_type": "family",
                  "short_meaning_vi": "tần suất, sự đều đặn"
                },
                {
                  "word": "frequente",
                  "part_of_speech": "aggettivo",
                  "relation_type": "family",
                  "short_meaning_vi": "thường xuyên"
                }
              ],
              "examples": [],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals(3, parsed.relatedWords.size)
        assertEquals("frequentare", parsed.relatedWords[0].word)
        assertEquals("lemma", parsed.relatedWords[0].relationType)
        assertEquals("la frequenza", parsed.relatedWords[1].word)
        assertTrue(parsed.relatedWords[1].shortMeaningVi.contains("tần suất"))
    }

    @Test
    fun `computeCooldownSeconds pauses queue only when remaining tokens below 2500`() {
        val now = 1_000_000L

        // Plenty of remaining tokens -> no pause
        assertEquals(
            0,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 3_200, resetAfterSeconds = 20, recordedAtMillis = now),
                nowMillis = now
            )
        )

        // Remaining tokens < 2500 with reset header -> pause for reset - elapsed + 1s buffer
        assertEquals(
            13,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 1_100, resetAfterSeconds = 15, recordedAtMillis = now - 3_000L),
                nowMillis = now
            )
        )

        // Remaining tokens < 2500 without reset header -> default 15s + 1s buffer = 16s
        assertEquals(
            16,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 900, resetAfterSeconds = null, recordedAtMillis = now),
                nowMillis = now
            )
        )

        // Stale rate-limit header (> 60s old) -> no pause
        assertEquals(
            0,
            HomeViewModel.computeCooldownSeconds(
                AiRateLimitStatus(remainingTokens = 500, resetAfterSeconds = 20, recordedAtMillis = now - 65_000L),
                nowMillis = now
            )
        )
    }
}
