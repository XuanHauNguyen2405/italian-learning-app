package com.example.italianlearningapp.data.remote

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiServiceTest {

    private val service = GeminiService(apiKey = "")

    @Test
    fun `parseFlashcardJson parses verb with full 8 tenses`() {
        val raw = """
            {
              "italian_word": "rendersi conto",
              "article": null,
              "part_of_speech": "verbo",
              "cefr_level": "B2",
              "meaning_vi": "nhận ra, ý thức được",
              "nuance_note": "Thường đi với giới từ 'di' (rendersi conto di qualcosa).",
              "examples": [
                {
                  "it": "Mi sono reso conto dell'errore troppo tardi.",
                  "vi": "Tôi nhận ra lỗi sai quá muộn."
                },
                {
                  "it": "Ti rendi conto di quello che hai fatto?",
                  "vi": "Bạn có nhận ra những gì mình đã làm không?"
                }
              ],
              "conjugation": {
                "verb_group": "-ere (riflessivo)",
                "auxiliary_verb": "essere",
                "past_participle": "reso",
                "is_irregular": true,
                "tenses": {
                  "presente": {
                    "io": "mi rendo",
                    "tu": "ti rendi",
                    "lui_lei": "si rende",
                    "noi": "ci rendiamo",
                    "voi": "vi rendete",
                    "loro": "si rendono"
                  },
                  "passato_prossimo": {
                    "io": "mi sono reso/a",
                    "tu": "ti sei reso/a",
                    "lui_lei": "si è reso/a",
                    "noi": "ci siamo resi/e",
                    "voi": "vi siete resi/e",
                    "loro": "si sono resi/e"
                  },
                  "imperfetto": {
                    "io": "mi rendevo",
                    "tu": "ti rendevi",
                    "lui_lei": "si rendeva",
                    "noi": "ci rendevamo",
                    "voi": "vi rendevate",
                    "loro": "si rendevano"
                  },
                  "futuro_semplice": {
                    "io": "mi renderò",
                    "tu": "ti renderai",
                    "lui_lei": "si renderà",
                    "noi": "ci renderemo",
                    "voi": "vi renderete",
                    "loro": "si renderanno"
                  },
                  "futuro_anteriore": {
                    "io": "mi sarò reso/a",
                    "tu": "ti sarai reso/a",
                    "lui_lei": "si sarà reso/a",
                    "noi": "ci saremo resi/e",
                    "voi": "vi sarete resi/e",
                    "loro": "si saranno resi/e"
                  },
                  "condizionale_presente": {
                    "io": "mi renderei",
                    "tu": "ti renderesti",
                    "lui_lei": "si renderebbe",
                    "noi": "ci renderemmo",
                    "voi": "vi rendereste",
                    "loro": "si renderebbero"
                  },
                  "congiuntivo_presente": {
                    "io": "mi renda",
                    "tu": "ti renda",
                    "lui_lei": "si renda",
                    "noi": "ci rendiamo",
                    "voi": "vi rendiate",
                    "loro": "si rendano"
                  },
                  "congiuntivo_imperfetto": {
                    "io": "mi rendessi",
                    "tu": "ti rendessi",
                    "lui_lei": "si rendesse",
                    "noi": "ci rendessimo",
                    "voi": "vi rendeste",
                    "loro": "si rendessero"
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("rendersi conto", parsed.italianWord)
        assertNull(parsed.article)
        assertEquals("verbo", parsed.partOfSpeech)
        assertEquals("B2", parsed.cefrLevel)
        assertEquals(2, parsed.examples.size)
        assertNotNull(parsed.conjugation)
        assertEquals("essere", parsed.conjugation?.auxiliaryVerb)
        assertEquals("si rendono", parsed.conjugation?.tenses?.presente?.loro)
        assertEquals("ci rendessimo", parsed.conjugation?.tenses?.congiuntivoImperfetto?.noi)
    }

    @Test
    fun `parseFlashcardJson parses noun with null conjugation`() {
        val raw = """
            {
              "italian_word": "abitudine",
              "article": "l'",
              "part_of_speech": "sostantivo",
              "cefr_level": "B1",
              "meaning_vi": "thói quen",
              "nuance_note": "Danh từ giống cái (la/l'abitudine, số nhiều: le abitudini).",
              "examples": [
                {
                  "it": "Ho l'abitudine di bere un caffè la mattina.",
                  "vi": "Tôi có thói quen uống cà phê vào buổi sáng."
                },
                {
                  "it": "È difficile cambiare vecchie abitudini.",
                  "vi": "Thật khó để thay đổi những thói quen cũ."
                }
              ],
              "conjugation": null
            }
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("abitudine", parsed.italianWord)
        assertEquals("l'", parsed.article)
        assertEquals("sostantivo", parsed.partOfSpeech)
        assertNull(parsed.conjugation)
        assertEquals(2, parsed.examples.size)
    }

    @Test
    fun `parseFlashcardJson strips think tags and markdown fences`() {
        val raw = """
            <think>
            Analyzing the noun "abitudine" in Italian...
            Checking gender and examples.
            </think>
            ```json
            {
              "italian_word": "abitudine",
              "article": "l'",
              "part_of_speech": "sostantivo",
              "cefr_level": "B1",
              "meaning_vi": "thói quen",
              "nuance_note": "Danh từ giống cái.",
              "examples": [
                {
                  "it": "Ho l'abitudine di leggere.",
                  "vi": "Tôi có thói quen đọc sách."
                }
              ],
              "conjugation": null
            }
            ```
        """.trimIndent()

        val parsed = service.parseFlashcardJson(raw)

        assertEquals("abitudine", parsed.italianWord)
        assertEquals("l'", parsed.article)
        assertEquals("sostantivo", parsed.partOfSpeech)
        assertNull(parsed.conjugation)
        assertEquals(1, parsed.examples.size)
    }

    @Test
    fun `generateFlashcard fails gracefully when API key is missing`() = runTest {
        val result = service.generateFlashcard("andare")
        assertTrue(result.isFailure)
    }

    @Test
    fun `askAiAboutWord fails gracefully when API key is missing`() = runTest {
        val result = service.askAiAboutWord(
            word = "andare",
            contextMeaning = "đi",
            question = "Khi nào dùng essere?"
        )
        assertTrue(result.isFailure)
    }
}
