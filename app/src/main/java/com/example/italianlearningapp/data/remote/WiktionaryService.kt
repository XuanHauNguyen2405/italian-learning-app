package com.example.italianlearningapp.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class WiktionaryDefinitionItem(
    val definition: String,
    val examples: List<String> = emptyList()
)

internal data class WiktionaryPosSection(
    val partOfSpeech: String,
    val definitions: List<WiktionaryDefinitionItem>
)

internal data class WiktionaryLookupResult(
    val headword: String,
    val sections: List<WiktionaryPosSection>
)

class WiktionaryService(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = AiDictionaryService.defaultJson()
) {

    /**
     * Fetches Italian Wiktionary dictionary definitions for [inputWord], automatically performing
     * follow-up lemma lookup if the definitions indicate an inflected form (e.g., `frequentata`
     * -> `frequentato` -> `frequentare`).
     *
     * Gracefully returns `null` for multi-word idioms/phrases, 404 responses, or network timeouts.
     */
    suspend fun fetchItalianDictionaryReference(inputWord: String): String? =
        withContext(Dispatchers.IO) {
            val cleanedWord = normalizeLookupWord(inputWord) ?: return@withContext null

            val collected = mutableListOf<WiktionaryLookupResult>()
            val visited = mutableSetOf<String>()

            var currentWord: String? = cleanedWord
            var hops = 0
            while (currentWord != null && hops <= MAX_LEMMA_HOPS) {
                val normalized = currentWord.lowercase(Locale.ROOT)
                if (!visited.add(normalized)) break

                val sections = fetchSingleItalianEntry(normalized)
                if (sections.isNullOrEmpty()) {
                    break
                }

                val entry = WiktionaryLookupResult(headword = normalized, sections = sections)
                collected += entry

                val nextLemma = extractBaseLemma(sections, currentWord = normalized)
                if (nextLemma == null || visited.contains(nextLemma.lowercase(Locale.ROOT))) {
                    break
                }
                currentWord = nextLemma
                hops++
            }

            if (collected.isEmpty()) {
                return@withContext null
            }

            formatReferenceBlock(collected)
        }

    private fun fetchSingleItalianEntry(word: String): List<WiktionaryPosSection>? {
        val encoded = URLEncoder.encode(word, "UTF-8").replace("+", "%20")
        val url = "$WIKTIONARY_DEFINITION_ENDPOINT/$encoded"
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val rawBody = response.body.string()
                if (rawBody.isBlank()) return@use null
                parseItalianSections(rawBody)
            }
        }.getOrNull()
    }

    internal fun normalizeLookupWord(inputWord: String): String? {
        val trimmed = inputWord.trim()
        if (trimmed.isEmpty()) return null
        // Skip idioms / multi-word expressions gracefully
        if (trimmed.any { it.isWhitespace() }) return null
        return trimmed.lowercase(Locale.ROOT)
    }

    internal fun parseItalianSections(rawJson: String): List<WiktionaryPosSection> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()
        val italianEntries = root["it"] as? JsonArray ?: return emptyList()

        val result = mutableListOf<WiktionaryPosSection>()
        for (entryElement in italianEntries) {
            val entryObj = entryElement as? JsonObject ?: continue
            val pos = entryObj["partOfSpeech"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val rawDefs = entryObj["definitions"] as? JsonArray ?: continue

            val defs = mutableListOf<WiktionaryDefinitionItem>()
            for (defElement in rawDefs) {
                val defObj = defElement as? JsonObject ?: continue
                val rawDefinition = defObj["definition"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val cleanDefinition = stripHtml(rawDefinition)
                if (cleanDefinition.isBlank()) continue

                val examples = extractExamples(defObj)
                defs += WiktionaryDefinitionItem(
                    definition = cleanDefinition,
                    examples = examples
                )
            }

            if (defs.isNotEmpty()) {
                result += WiktionaryPosSection(
                    partOfSpeech = pos.ifBlank { "Other" },
                    definitions = defs
                )
            }
        }
        return result
    }

    private fun extractExamples(defObj: JsonObject): List<String> {
        val examples = mutableListOf<String>()

        // Wikimedia REST v1 may provide parsedExamples (objects with example + translation)
        val parsedExamples = defObj["parsedExamples"] as? JsonArray
        if (parsedExamples != null) {
            for (exElement in parsedExamples) {
                val exObj = exElement as? JsonObject ?: continue
                val itText = stripHtml(exObj["example"]?.jsonPrimitive?.contentOrNull.orEmpty())
                val transText = stripHtml(exObj["translation"]?.jsonPrimitive?.contentOrNull.orEmpty())
                if (itText.isNotBlank()) {
                    val combined = if (transText.isNotBlank()) "$itText ($transText)" else itText
                    examples += combined
                }
                if (examples.size >= MAX_EXAMPLES_PER_DEF) break
            }
        }

        // Fallback to plain HTML string array in "examples"
        if (examples.isEmpty()) {
            val rawExamples = defObj["examples"] as? JsonArray
            if (rawExamples != null) {
                for (exElement in rawExamples) {
                    val clean = stripHtml(exElement.jsonPrimitive.contentOrNull.orEmpty())
                    if (clean.isNotBlank()) {
                        examples += clean
                    }
                    if (examples.size >= MAX_EXAMPLES_PER_DEF) break
                }
            }
        }

        return examples
    }

    /**
     * Extracts the base Italian lemma when definitions indicate an inflected form, e.g.:
     * - "feminine singular of frequentato" -> "frequentato"
     * - "past participle of frequentare" -> "frequentare"
     * - "inflection of andare: ..." -> "andare"
     * - "plural of abitudine" -> "abitudine"
     */
    internal fun extractBaseLemma(
        sections: List<WiktionaryPosSection>,
        currentWord: String
    ): String? {
        val normalizedCurrent = currentWord.trim().lowercase(Locale.ROOT)
        for (section in sections) {
            for (item in section.definitions) {
                val match = INFLECTION_LEMMA_REGEX.find(item.definition) ?: continue
                val candidate = match.groupValues
                    .getOrNull(1)
                    ?.trim()
                    ?.lowercase(Locale.ROOT)
                    .orEmpty()
                if (candidate.isNotBlank() &&
                    candidate != normalizedCurrent &&
                    !candidate.any { it.isWhitespace() }
                ) {
                    return candidate
                }
            }
        }
        return null
    }

    internal fun formatReferenceBlock(entries: List<WiktionaryLookupResult>): String {
        val rawText = buildString {
            entries.forEachIndexed { entryIndex, entry ->
                if (entryIndex > 0) appendLine()
                appendLine("=== Wiktionary (it): ${entry.headword} ===")
                for (section in entry.sections) {
                    if (isIgnoredNoiseSection(section.partOfSpeech)) continue
                    appendLine("[${section.partOfSpeech}]")
                    section.definitions.take(MAX_DEFS_PER_POS).forEachIndexed { idx, def ->
                        val conciseDef = sanitizeDefinitionForPrompt(def.definition)
                        if (conciseDef.isNotBlank()) {
                            appendLine("${idx + 1}. $conciseDef")
                        }
                    }
                }
            }
        }.trim()

        return if (rawText.length <= MAX_REFERENCE_CHARS) {
            rawText
        } else {
            val suffix = "\n..."
            val maxPrefixLen = (MAX_REFERENCE_CHARS - suffix.length).coerceAtLeast(0)
            rawText.take(maxPrefixLen).trimEnd() + suffix
        }
    }

    private fun isIgnoredNoiseSection(partOfSpeech: String): Boolean {
        val lower = partOfSpeech.trim().lowercase(Locale.ROOT)
        return lower == "etymology" || lower == "pronunciation" || lower == "anagrams"
    }

    private fun sanitizeDefinitionForPrompt(definition: String): String {
        val stripped = ETYMOLOGY_PAREN_REGEX.replace(definition, " ")
        val normalized = MULTI_WHITESPACE_REGEX
            .replace(stripped, " ")
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .trim()
        return if (normalized.length <= MAX_SINGLE_DEF_CHARS) {
            normalized
        } else {
            normalized.take(MAX_SINGLE_DEF_CHARS - 1).trimEnd() + "…"
        }
    }

    internal fun stripHtml(html: String): String {
        if (html.isBlank()) return ""
        val withoutTags = HTML_TAG_REGEX.replace(html, " ")
        val decoded = decodeHtmlEntities(withoutTags)
        return MULTI_WHITESPACE_REGEX
            .replace(decoded, " ")
            .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
            .trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        var result = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&hellip;", "...")

        result = NUMERIC_HEX_ENTITY_REGEX.replace(result) { match ->
            val codePoint = match.groupValues[1].toIntOrNull(16)
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        result = NUMERIC_DEC_ENTITY_REGEX.replace(result) { match ->
            val codePoint = match.groupValues[1].toIntOrNull(10)
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        return result
    }

    companion object {
        const val WIKTIONARY_DEFINITION_ENDPOINT =
            "https://en.wiktionary.org/api/rest_v1/page/definition"
        const val USER_AGENT = "ItalianoSRS/1.1 (Android Italian Learning App)"
        private const val TIMEOUT_SECONDS = 3L
        private const val MAX_LEMMA_HOPS = 2
        private const val MAX_DEFS_PER_POS = 5
        private const val MAX_EXAMPLES_PER_DEF = 2
        internal const val MAX_REFERENCE_CHARS = 1_200
        private const val MAX_SINGLE_DEF_CHARS = 160

        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
        private val SPACE_BEFORE_PUNCT_REGEX = Regex("\\s+([,.;:!?])")
        private val ETYMOLOGY_PAREN_REGEX = Regex(
            pattern = "\\((?:from|etymology|literally|lit\\.|cf\\.|compare|borrowed from|ultimately)[^)]{0,160}\\)",
            option = RegexOption.IGNORE_CASE
        )
        private val NUMERIC_HEX_ENTITY_REGEX = Regex("&#x([0-9a-fA-F]+);")
        private val NUMERIC_DEC_ENTITY_REGEX = Regex("&#([0-9]+);")

        private val INFLECTION_LEMMA_REGEX = Regex(
            pattern = "(?:feminine\\s+singular|feminine\\s+plural|masculine\\s+plural|" +
                "past\\s+participle|present\\s+participle|inflection|plural|singular|" +
                "gerund|participle|form)\\s+of\\s+([\\p{L}'’\\-]+)",
            option = RegexOption.IGNORE_CASE
        )

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
