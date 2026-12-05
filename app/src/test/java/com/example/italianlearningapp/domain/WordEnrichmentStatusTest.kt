package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.PrepositionGuide
import com.example.italianlearningapp.data.remote.PrepositionUsage
import com.example.italianlearningapp.data.remote.WordSense
import com.example.italianlearningapp.ui.preview.SampleData
import com.example.italianlearningapp.ui.viewmodel.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordEnrichmentStatusTest {

    private val json = AiDictionaryService.defaultJson()

    @Test
    fun `isFullyEnriched requires current enrichmentVersion and non-empty senses`() {
        val sensesJson = json.encodeToString(
            listOf(
                WordSense(partOfSpeech = "verbo", meaningVi = "đi, di chuyển"),
                WordSense(partOfSpeech = "verbo", meaningVi = "hoạt động, chạy (máy móc)")
            )
        )

        val legacyWord = WordEntity(
            italianWord = "andare",
            partOfSpeech = "verbo",
            meaningVi = "đi",
            sensesJson = "[]",
            enrichmentVersion = 0
        )
        assertFalse(legacyWord.isFullyEnriched())
        assertEquals(0, legacyWord.senseCount())

        // Has senses but outdated version -> still incomplete
        val oldVersionWithSenses = legacyWord.copy(
            sensesJson = sensesJson,
            enrichmentVersion = 1
        )
        assertFalse(oldVersionWithSenses.isFullyEnriched())
        assertEquals(2, oldVersionWithSenses.senseCount())

        // Version 2 but empty senses -> still incomplete
        val newVersionNoSenses = legacyWord.copy(
            sensesJson = "[]",
            enrichmentVersion = WordEntity.CURRENT_ENRICHMENT_VERSION
        )
        assertFalse(newVersionNoSenses.isFullyEnriched())

        // Version 2 AND non-empty senses -> fully enriched
        val enrichedWord = legacyWord.copy(
            sensesJson = sensesJson,
            enrichmentVersion = WordEntity.CURRENT_ENRICHMENT_VERSION
        )
        assertTrue(enrichedWord.isFullyEnriched())
        assertEquals(2, enrichedWord.senseCount())
    }

    @Test
    fun `hasPrepositionGuide detects populated vs blank preposition guides`() {
        val base = WordEntity(
            italianWord = "andare",
            partOfSpeech = "verbo",
            meaningVi = "đi"
        )
        assertFalse(base.hasPrepositionGuide())

        val emptyGuide = base.copy(
            prepositionGuideJson = json.encodeToString(PrepositionGuide(contrastTip = "tip", usages = emptyList()))
        )
        assertFalse(emptyGuide.hasPrepositionGuide())

        val populatedGuide = base.copy(
            prepositionGuideJson = json.encodeToString(
                PrepositionGuide(
                    contrastTip = "Dùng a trước thành phố, in trước quốc gia.",
                    usages = listOf(
                        PrepositionUsage(
                            preposition = "a",
                            pattern = "andare a + thành phố",
                            meaningVi = "đi đến thành phố"
                        )
                    )
                )
            )
        )
        assertTrue(populatedGuide.hasPrepositionGuide())
    }

    @Test
    fun `formatBatchEnrichmentSummary formats all completion and cancel states`() {
        assertEquals(
            "Đã cập nhật đủ nghĩa cho 4/4 từ!",
            HomeViewModel.formatBatchEnrichmentSummary(succeeded = 4, failed = 0, total = 4, wasCanceled = false)
        )
        assertEquals(
            "Đã cập nhật 3/4 từ (1 từ lỗi, bấm thử lại sau).",
            HomeViewModel.formatBatchEnrichmentSummary(succeeded = 3, failed = 1, total = 4, wasCanceled = false)
        )
        assertEquals(
            "Đã dừng cập nhật: hoàn thành 2/5 từ.",
            HomeViewModel.formatBatchEnrichmentSummary(succeeded = 2, failed = 0, total = 5, wasCanceled = true)
        )
        assertEquals(
            "Đã dừng cập nhật: 2/5 từ (1 từ lỗi).",
            HomeViewModel.formatBatchEnrichmentSummary(succeeded = 2, failed = 1, total = 5, wasCanceled = true)
        )
    }

    @Test
    fun `MIGRATION_5_6 has expected Room version bounds`() {
        assertEquals(5, AppDatabase.MIGRATION_5_6.startVersion)
        assertEquals(6, AppDatabase.MIGRATION_5_6.endVersion)
    }

    @Test
    fun `conjugation helpers resolve lemma title, tense count, and eligibility accurately`() {
        val inflectedParticiple = WordEntity(
            italianWord = "frequentata",
            partOfSpeech = "aggettivo",
            lemma = "frequentare",
            meaningVi = "đông đúc"
        )
        assertEquals("frequentare", inflectedParticiple.conjugationVerbTitle())

        val baseVerb = WordEntity(
            italianWord = "andare",
            partOfSpeech = "verbo",
            lemma = null,
            meaningVi = "đi"
        )
        assertEquals("andare", baseVerb.conjugationVerbTitle())

        // Sample verb with full 8 tenses
        assertTrue(SampleData.rendersiWord.hasConjugation())
        assertTrue(SampleData.rendersiWord.isEligibleForConjugation())
        assertEquals(8, SampleData.rendersiWord.verbConjugation?.availableTenseCount())

        // Manual verb without conjugation -> eligible (so user can tap to load via AI), but hasConjugation = false
        val manualVerb = WordWithDetails(
            word = baseVerb,
            verbConjugation = null,
            srsProgress = SrsProgressEntity(wordId = 99L, nextReviewAt = 0L)
        )
        assertFalse(manualVerb.hasConjugation())
        assertTrue(manualVerb.isEligibleForConjugation())

        // Concrete noun without conjugation -> not eligible
        assertFalse(SampleData.abitudineWord.hasConjugation())
        assertFalse(SampleData.abitudineWord.isEligibleForConjugation())

        // Malformed tenses JSON -> 0 tenses, hasConjugation = false
        val brokenConj = VerbConjugationEntity(
            wordId = 1L,
            verbGroup = "-are",
            auxiliaryVerb = "avere",
            pastParticiple = "parlato",
            isIrregular = false,
            tensesJson = "{}"
        )
        assertEquals(0, brokenConj.availableTenseCount())
    }
}
