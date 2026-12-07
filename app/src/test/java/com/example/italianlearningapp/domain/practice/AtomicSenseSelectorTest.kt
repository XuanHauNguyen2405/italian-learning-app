package com.example.italianlearningapp.domain.practice

import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtomicSenseSelectorTest {

    private fun polysemousPianoWord(id: Long = 10L): WordEntity = WordEntity(
        id = id,
        italianWord = "piano",
        article = "il",
        partOfSpeech = "sostantivo",
        meaningVi = "tầng lầu, kế hoạch, chậm rãi",
        examplesJson = """[{"italian":"Abito al terzo piano.","vietnamese":"Tôi sống ở tầng ba."}]""",
        sensesJson = """
            [
              {
                "part_of_speech": "sostantivo",
                "meaning_vi": "tầng lầu",
                "usage_context": "Kiến trúc",
                "example_it": "Abito al terzo piano.",
                "example_vi": "Tôi sống ở tầng ba."
              },
              {
                "part_of_speech": "sostantivo",
                "meaning_vi": "kế hoạch",
                "usage_context": "Công việc",
                "example_it": "Abbiamo un buon piano per domani.",
                "example_vi": "Chúng tôi có một kế hoạch tốt cho ngày mai."
              },
              {
                "part_of_speech": "avverbio",
                "meaning_vi": "chậm rãi, nhẹ nhàng",
                "usage_context": "Cách thức",
                "example_it": "Parla piano, per favore.",
                "example_vi": "Làm ơn nói chậm thôi."
              }
            ]
        """.trimIndent()
    )

    @Test
    fun `polysemous word rotates cleanly across all distinct senses as reviewSeed advances`() {
        val word = polysemousPianoWord()

        val selections = (0..2).map { seed ->
            AtomicSenseSelector.selectSense(
                word = word,
                reviewSeed = seed,
                preferWithExample = false,
                atomicEnabled = true
            )
        }

        // All 3 senses should be visited exactly once across 3 consecutive review seeds
        assertEquals(setOf(0, 1, 2), selections.map { it.targetIndex }.toSet())
        assertEquals(
            setOf("tầng lầu", "kế hoạch", "chậm rãi, nhẹ nhàng"),
            selections.map { it.targetSense.meaningVi }.toSet()
        )
        selections.forEach { selection ->
            assertTrue(selection.isAtomicActive)
            assertEquals(3, selection.totalSenses)
            assertEquals(2, selection.otherSenses.size)
            assertFalse(selection.otherSenses.any { it.meaningVi == selection.targetSense.meaningVi })
            val badge = selection.buildBadgeLabel()
            assertTrue(badge != null && badge.startsWith("Nghĩa ${selection.targetIndex + 1}/3"))
        }
    }

    @Test
    fun `preferWithExample restricts selection to senses matching exampleMatcher`() {
        val mixedExamplesWord = WordEntity(
            id = 11L,
            italianWord = "tempo",
            article = "il",
            partOfSpeech = "sostantivo",
            meaningVi = "thời gian, thời tiết, nhịp điệu",
            sensesJson = """
                [
                  {
                    "part_of_speech": "sostantivo",
                    "meaning_vi": "thời gian",
                    "example_it": "Non ho tempo oggi.",
                    "example_vi": "Hôm nay tôi không có thời gian."
                  },
                  {
                    "part_of_speech": "sostantivo",
                    "meaning_vi": "thời tiết",
                    "example_it": "",
                    "example_vi": ""
                  },
                  {
                    "part_of_speech": "sostantivo",
                    "meaning_vi": "nhịp điệu",
                    "example_it": "Segui il tempo della musica.",
                    "example_vi": "Hãy theo nhịp điệu của bản nhạc."
                  }
                ]
            """.trimIndent()
        )

        val pickedMeanings = (0..5).map { seed ->
            AtomicSenseSelector.selectSense(
                word = mixedExamplesWord,
                reviewSeed = seed,
                preferWithExample = true,
                atomicEnabled = true,
                exampleMatcher = { ex -> ex.contains("tempo", ignoreCase = true) }
            )
        }

        // Sense without example ("thời tiết") must never be picked when preferWithExample = true
        assertTrue(pickedMeanings.none { it.targetSense.meaningVi == "thời tiết" })
        assertEquals(setOf("thời gian", "nhịp điệu"), pickedMeanings.map { it.targetSense.meaningVi }.toSet())
        assertTrue(pickedMeanings.all { it.isAtomicActive && it.totalSenses == 3 && it.otherSenses.size == 2 })
    }

    @Test
    fun `single-sense and legacy empty-senses words fall back cleanly with no badge clutter`() {
        val legacyWord = WordEntity(
            id = 20L,
            italianWord = "caffè",
            article = "il",
            partOfSpeech = "sostantivo",
            meaningVi = "cà phê",
            examplesJson = """[{"italian":"Prendo un caffè.","vietnamese":"Tôi uống một tách cà phê."}]""",
            sensesJson = "[]"
        )

        val legacySelection = AtomicSenseSelector.selectSense(
            word = legacyWord,
            reviewSeed = 3,
            atomicEnabled = true
        )
        assertFalse(legacySelection.isAtomicActive)
        assertEquals(1, legacySelection.totalSenses)
        assertEquals(0, legacySelection.targetIndex)
        assertTrue(legacySelection.otherSenses.isEmpty())
        assertEquals("cà phê", legacySelection.targetSense.meaningVi)
        assertEquals("Prendo un caffè.", legacySelection.targetSense.exampleIt)
        assertNull(legacySelection.buildBadgeLabel())

        val singleSenseWord = legacyWord.copy(
            id = 21L,
            sensesJson = """[{"part_of_speech":"sostantivo","meaning_vi":"cà phê","example_it":"","example_vi":""}]"""
        )
        val singleSelection = AtomicSenseSelector.selectSense(
            word = singleSenseWord,
            reviewSeed = 1,
            atomicEnabled = true
        )
        assertFalse(singleSelection.isAtomicActive)
        assertEquals(1, singleSelection.totalSenses)
        assertTrue(singleSelection.otherSenses.isEmpty())
        assertNull(singleSelection.buildBadgeLabel())
        // Single-sense word with blank sense example inherits primary fallback example
        assertEquals("Prendo un caffè.", singleSelection.targetSense.exampleIt)
    }

    @Test
    fun `disabling atomicEnabled falls back to combined word meaningVi with inactive flag`() {
        val word = polysemousPianoWord()

        val disabled = AtomicSenseSelector.selectSense(
            word = word,
            reviewSeed = 2,
            atomicEnabled = false
        )
        assertFalse(disabled.isAtomicActive)
        assertEquals(1, disabled.totalSenses)
        assertTrue(disabled.otherSenses.isEmpty())
        assertEquals("tầng lầu, kế hoạch, chậm rãi", disabled.targetSense.meaningVi)
        assertNull(disabled.buildBadgeLabel())
    }

    @Test
    fun `hasMeaningOverlap detects overlapping primary or secondary senses and ignores unrelated words`() {
        val pianoSenses = AtomicSenseSelector.extractSenses(polysemousPianoWord())

        val overlappingPrimary = WordEntity(
            id = 30L,
            italianWord = "progetto",
            partOfSpeech = "sostantivo",
            meaningVi = "kế hoạch, dự án"
        )
        val overlappingSecondary = WordEntity(
            id = 31L,
            italianWord = "lentamente",
            partOfSpeech = "avverbio",
            meaningVi = "từ tốn",
            sensesJson = """[{"part_of_speech":"avverbio","meaning_vi":"chậm rãi"}]"""
        )
        val unrelated = WordEntity(
            id = 32L,
            italianWord = "mela",
            partOfSpeech = "sostantivo",
            meaningVi = "quả táo"
        )

        assertTrue(AtomicSenseSelector.hasMeaningOverlap(pianoSenses, overlappingPrimary))
        assertTrue(AtomicSenseSelector.hasMeaningOverlap(pianoSenses, overlappingSecondary))
        assertFalse(AtomicSenseSelector.hasMeaningOverlap(pianoSenses, unrelated))
    }

    @Test
    fun `computeReviewSeed combines review counts and cardIndex deterministically`() {
        val target = WordWithDetails(
            word = polysemousPianoWord(),
            verbConjugation = null,
            srsProgress = SrsProgressEntity(
                wordId = 10L,
                repetitions = 2,
                nextReviewAt = 1000L,
                rememberCount = 3,
                forgetCount = 1
            )
        )
        assertEquals(6, AtomicSenseSelector.computeReviewSeed(target, cardIndex = 0))
        assertEquals(7, AtomicSenseSelector.computeReviewSeed(target, cardIndex = 1))
    }
}
