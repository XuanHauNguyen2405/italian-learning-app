package com.example.italianlearningapp.util

import java.util.Locale

/**
 * Single shared Italian article & word normalization / display utility used across
 * AI parsing, manual save, related-word import, Room DB cleanup, TTS, and UI rendering.
 */
object ItalianWordFormatter {

    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Ordered longest-first so "una " matches before "un ", "gli " before "i ", etc.
     * Supports both spaced articles ("il ", "la ") and elided apostrophe articles ("l'", "un'").
     */
    private val VALID_ARTICLES = setOf(
        "il", "lo", "la", "l'", "i", "gli", "le", "un", "uno", "una", "un'"
    )

    private val LEADING_ARTICLE_REGEX = Regex(
        pattern = "^(gli\\s+|una\\s+|uno\\s+|un'\\s*|un\\s+|il\\s+|lo\\s+|la\\s+|l'\\s*|le\\s+|i\\s+)(.+)$",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Trims and repeatedly strips any leading Italian article(s) from [rawWord]
     * (handling doubled/malformed values such as `"il il cibo"`, `"la la casa"`, `"l' abitudine"`).
     *
     * Returns `Pair(cleanArticle, cleanWord)`:
     * - `cleanArticle` is a single lowercase Italian article (e.g. `"il"`, `"la"`, `"l'"`) or `null`.
     * - `cleanWord` is the bare Italian word without leading article(s).
     */
    fun normalizeWordAndArticle(
        rawWord: String,
        rawArticle: String? = null
    ): Pair<String?, String> {
        var remaining = rawWord
            .replace('’', '\'')
            .trim()
            .replace(WHITESPACE_REGEX, " ")

        var extractedArticle: String? = null

        while (remaining.isNotEmpty()) {
            val match = LEADING_ARTICLE_REGEX.matchEntire(remaining) ?: break
            val matchedPrefix = match.groupValues[1]
            val rest = match.groupValues[2].trim()
            if (rest.isEmpty()) break

            val normalizedPrefix = normalizeSingleArticleToken(matchedPrefix)
            if (normalizedPrefix != null) {
                extractedArticle = normalizedPrefix
            }
            remaining = rest
        }

        val cleanedRawArticle = cleanArticle(rawArticle)
        val finalArticle = cleanedRawArticle ?: extractedArticle
        return finalArticle to remaining
    }

    /**
     * Defensively formats an Italian word with its optional article so duplicate articles
     * can never render in UI or be spoken twice by TTS.
     *
     * Examples:
     * - `formatWithArticle("il", "cibo")` -> `"il cibo"`
     * - `formatWithArticle("il", "il cibo")` -> `"il cibo"`
     * - `formatWithArticle("il", "il il cibo")` -> `"il cibo"`
     * - `formatWithArticle("l'", "abitudine")` -> `"l'abitudine"`
     * - `formatWithArticle("l'", "l' abitudine")` -> `"l'abitudine"`
     */
    fun formatWithArticle(article: String?, word: String): String {
        val (cleanArticle, cleanWord) = normalizeWordAndArticle(
            rawWord = word,
            rawArticle = article
        )
        if (cleanWord.isEmpty()) return cleanArticle.orEmpty()
        if (cleanArticle.isNullOrBlank()) return cleanWord
        return if (cleanArticle.endsWith("'")) {
            "$cleanArticle$cleanWord"
        } else {
            "$cleanArticle $cleanWord"
        }
    }

    /**
     * Strips all leading Italian articles from [rawWord] while preserving original casing of the base word.
     */
    fun stripLeadingArticles(rawWord: String): String =
        normalizeWordAndArticle(rawWord = rawWord, rawArticle = null).second

    /**
     * Produces a canonical lowercase article-stripped key for duplicate checks.
     */
    fun normalizeComparisonKey(rawWord: String): String =
        stripLeadingArticles(rawWord).lowercase(Locale.ROOT)

    /**
     * Cleans a raw article string down to a single valid article (or `null` if blank).
     * Handles accidentally doubled articles (e.g. `"il il"` -> `"il"`, `"L' "` -> `"l'"`).
     */
    fun cleanArticle(rawArticle: String?): String? {
        val normalized = rawArticle
            ?.replace('’', '\'')
            ?.trim()
            ?.replace(WHITESPACE_REGEX, " ")
            .orEmpty()
        if (normalized.isEmpty()) return null

        // Check direct match first (e.g., "l'", "il", "un'")
        normalizeSingleArticleToken(normalized)?.let { return it }

        // If rawArticle contains repeated tokens like "il il" or "la la", extract the valid article
        val tokens = normalized.split(' ').mapNotNull { normalizeSingleArticleToken(it) }
        if (tokens.isNotEmpty()) {
            return tokens.last()
        }

        // Preserve any non-empty custom article cleaned of duplicate spaces
        return normalized
    }

    private fun normalizeSingleArticleToken(token: String): String? {
        val compact = token
            .replace('’', '\'')
            .trim()
            .lowercase(Locale.ROOT)
            .let { if (it.endsWith("'")) it else it.trimEnd() }
        return compact.takeIf { it in VALID_ARTICLES }
    }
}
