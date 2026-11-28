package com.example.italianlearningapp.data.remote

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WiktionaryServiceTest {

    private val service = WiktionaryService()

    @Test
    fun `normalizeLookupWord skips blank and multi-word idioms`() = runTest {
        assertNull(service.normalizeLookupWord(""))
        assertNull(service.normalizeLookupWord("   "))
        assertNull(service.normalizeLookupWord("rendersi conto"))
        assertNull(service.fetchItalianDictionaryReference("in bocca al lupo"))
        assertEquals("frequentata", service.normalizeLookupWord("  Frequentata "))
    }

    @Test
    fun `parseItalianSections reads only Italian array and strips HTML cleanly`() {
        val raw = """
            {
              "en": [
                {
                  "partOfSpeech": "Noun",
                  "language": "English",
                  "definitions": [
                    { "definition": "Should be ignored completely" }
                  ]
                }
              ],
              "it": [
                {
                  "partOfSpeech": "Adjective",
                  "language": "Italian",
                  "definitions": [
                    {
                      "definition": "<a href=\"/wiki/busy\">busy</a>, <a href=\"/wiki/crowded\">crowded</a>, well-attended",
                      "parsedExamples": [
                        {
                          "example": "<i>una piazza molto <b>frequentata</b></i>",
                          "translation": "a very busy square"
                        }
                      ]
                    }
                  ]
                },
                {
                  "partOfSpeech": "Participle",
                  "language": "Italian",
                  "definitions": [
                    {
                      "definition": "<span class=\"form-of-definition\">past participle of <a href=\"/wiki/frequentare\">frequentare</a></span>"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val sections = service.parseItalianSections(raw)

        assertEquals(2, sections.size)
        assertEquals("Adjective", sections[0].partOfSpeech)
        assertEquals("busy, crowded, well-attended", sections[0].definitions[0].definition)
        assertEquals(
            "una piazza molto frequentata (a very busy square)",
            sections[0].definitions[0].examples[0]
        )
        assertEquals("Participle", sections[1].partOfSpeech)
        assertEquals("past participle of frequentare", sections[1].definitions[0].definition)
    }

    @Test
    fun `extractBaseLemma detects feminine singular, past participle, plural, and inflection cues`() {
        val feminineParticiple = listOf(
            WiktionaryPosSection(
                partOfSpeech = "Participle",
                definitions = listOf(
                    WiktionaryDefinitionItem("feminine singular of frequentato")
                )
            )
        )
        assertEquals("frequentato", service.extractBaseLemma(feminineParticiple, "frequentata"))

        val pastParticiple = listOf(
            WiktionaryPosSection(
                partOfSpeech = "Participle",
                definitions = listOf(
                    WiktionaryDefinitionItem("past participle of frequentare")
                )
            )
        )
        assertEquals("frequentare", service.extractBaseLemma(pastParticiple, "frequentato"))

        val pluralNoun = listOf(
            WiktionaryPosSection(
                partOfSpeech = "Noun",
                definitions = listOf(
                    WiktionaryDefinitionItem("plural of abitudine")
                )
            )
        )
        assertEquals("abitudine", service.extractBaseLemma(pluralNoun, "abitudini"))

        val verbInflection = listOf(
            WiktionaryPosSection(
                partOfSpeech = "Verb",
                definitions = listOf(
                    WiktionaryDefinitionItem("inflection of andare: first-person singular present indicative")
                )
            )
        )
        assertEquals("andare", service.extractBaseLemma(verbInflection, "vado"))
    }

    @Test
    fun `formatReferenceBlock combines inflected form and base lemma concisely without verbose examples`() {
        val formatted = service.formatReferenceBlock(
            listOf(
                WiktionaryLookupResult(
                    headword = "frequentata",
                    sections = listOf(
                        WiktionaryPosSection(
                            partOfSpeech = "Participle",
                            definitions = listOf(
                                WiktionaryDefinitionItem("feminine singular of frequentato")
                            )
                        )
                    )
                ),
                WiktionaryLookupResult(
                    headword = "frequentare",
                    sections = listOf(
                        WiktionaryPosSection(
                            partOfSpeech = "Verb",
                            definitions = listOf(
                                WiktionaryDefinitionItem(
                                    definition = "to attend (a school, course)",
                                    examples = listOf("frequentare l'università")
                                ),
                                WiktionaryDefinitionItem(
                                    definition = "to frequent, visit often (from Latin frequentare)"
                                )
                            )
                        ),
                        WiktionaryPosSection(
                            partOfSpeech = "Etymology",
                            definitions = listOf(
                                WiktionaryDefinitionItem("Borrowed from Latin frequentare.")
                            )
                        )
                    )
                )
            )
        )

        assertTrue(formatted.contains("=== Wiktionary (it): frequentata ==="))
        assertTrue(formatted.contains("=== Wiktionary (it): frequentare ==="))
        assertTrue(formatted.contains("[Verb]"))
        assertTrue(formatted.contains("1. to attend (a school, course)"))
        assertFalse(formatted.contains("frequentare l'università"))
        assertFalse(formatted.contains("[Etymology]"))
        assertFalse(formatted.contains("from Latin frequentare"))
        assertFalse(formatted.contains("<"))
        assertTrue(formatted.length <= WiktionaryService.MAX_REFERENCE_CHARS)
    }

    @Test
    fun `formatReferenceBlock strictly caps output to 1200 characters`() {
        val hugeDefs = (1..12).map { idx ->
            WiktionaryDefinitionItem(
                definition = "Definition $idx " + "very detailed Italian dictionary gloss ".repeat(8),
                examples = listOf("Example $idx that should be dropped completely")
            )
        }
        val formatted = service.formatReferenceBlock(
            listOf(
                WiktionaryLookupResult(
                    headword = "fare",
                    sections = listOf(
                        WiktionaryPosSection(partOfSpeech = "Verb", definitions = hugeDefs),
                        WiktionaryPosSection(partOfSpeech = "Noun", definitions = hugeDefs),
                        WiktionaryPosSection(partOfSpeech = "Adjective", definitions = hugeDefs)
                    )
                )
            )
        )

        assertTrue(
            "Expected formatted length <= 1200, got ${formatted.length}",
            formatted.length <= WiktionaryService.MAX_REFERENCE_CHARS
        )
        assertTrue(formatted.endsWith("..."))
        assertFalse(formatted.contains("Example 1 that should be dropped"))
    }
}
