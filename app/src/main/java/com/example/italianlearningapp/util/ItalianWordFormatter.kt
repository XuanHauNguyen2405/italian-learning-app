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

    private val NON_I_VOWELS = setOf(
        'a', 'e', 'o', 'u',
        'à', 'è', 'é', 'ò', 'ù',
        'á', 'ó', 'ú'
    )

    private val I_VOWELS = setOf('i', 'ì', 'í')

    private val ALL_VOWELS = NON_I_VOWELS + I_VOWELS

    private val SILENT_H_LOANWORDS = setOf(
        "hotel", "hotels",
        "hobby", "hobbies",
        "hamburger", "hamburgers",
        "hostel", "hostels",
        "hall", "halls",
        "horror", "horrors"
    )

    /**
     * Enforces deterministic Italian definite/indefinite article phonology rules on [article]
     * given the bare [cleanWord].
     *
     * Examples:
     * - `correctItalianArticle("il", "impasto")` -> `"l'"`
     * - `correctItalianArticle("la", "amica")` -> `"l'"`
     * - `correctItalianArticle("il", "studente")` -> `"lo"`
     * - `correctItalianArticle("lo", "cibo")` -> `"il"`
     * - `correctItalianArticle("la", "iena")` -> `"la"`
     * - `correctItalianArticle("i", "impasti")` -> `"gli"`
     * - `correctItalianArticle("una", "amica")` -> `"un'"`
     * - `correctItalianArticle("un", "studente")` -> `"uno"`
     */
    fun correctItalianArticle(article: String?, cleanWord: String): String? {
        val normalizedArticle = cleanArticle(article) ?: return null
        val normalizedWord = cleanWord
            .replace('’', '\'')
            .trim()
            .replace(WHITESPACE_REGEX, " ")
        if (normalizedWord.isEmpty()) return normalizedArticle

        val lowerWord = normalizedWord.lowercase(Locale.ITALIAN)
        val elidableVowel = startsWithElidableVowel(lowerWord)
        val loCluster = startsWithLoCluster(lowerWord)

        return when (normalizedArticle) {
            "il", "lo", "la" -> when {
                elidableVowel -> "l'"
                normalizedArticle == "il" && loCluster -> "lo"
                normalizedArticle == "lo" && !loCluster -> "il"
                else -> normalizedArticle
            }

            "i" -> if (elidableVowel || loCluster) "gli" else "i"
            "una" -> if (elidableVowel) "un'" else "una"
            "un" -> if (loCluster) "uno" else "un"
            else -> normalizedArticle
        }
    }

    private fun startsWithElidableVowel(lowerWord: String): Boolean {
        val first = lowerWord.firstOrNull() ?: return false
        if (first in NON_I_VOWELS) return true
        if (first in I_VOWELS) {
            // Elide 'i' + consonant (e.g. impasto, idea), NOT 'i' + vowel (e.g. iena, iodio)
            return lowerWord.length == 1 || (lowerWord[1].isLetter() && lowerWord[1] !in ALL_VOWELS)
        }
        if (first == 'h') {
            val firstToken = lowerWord.takeWhile { it.isLetter() }
            return firstToken in SILENT_H_LOANWORDS
        }
        return false
    }

    private fun startsWithLoCluster(lowerWord: String): Boolean {
        val first = lowerWord.firstOrNull() ?: return false
        if (first == 'z' || first == 'x' || first == 'y') return true
        if (lowerWord.startsWith("gn") || lowerWord.startsWith("ps") || lowerWord.startsWith("pn")) {
            return true
        }
        // s + consonant (sp, st, sc, sb, sd, sf, sg, sl, sm, sn, sq, sr, sv, etc.)
        if (first == 's' && lowerWord.length >= 2 && lowerWord[1].isLetter() && lowerWord[1] !in ALL_VOWELS) {
            return true
        }
        // i + vowel (iodio, iato, iena, etc.)
        if (first in I_VOWELS && lowerWord.length >= 2 && lowerWord[1] in ALL_VOWELS) {
            return true
        }
        return false
    }

    /**
     * Trims and repeatedly strips any leading Italian article(s) from [rawWord]
     * (handling doubled/malformed values such as `"il il cibo"`, `"la la casa"`, `"l' abitudine"`),
     * then validates and corrects the resulting article according to Italian phonology rules.
     *
     * Returns `Pair(cleanArticle, cleanWord)`:
     * - `cleanArticle` is a single lowercase phonologically valid Italian article (e.g. `"il"`, `"lo"`, `"la"`, `"l'"`) or `null`.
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
        val finalArticle = correctItalianArticle(
            article = cleanedRawArticle ?: extractedArticle,
            cleanWord = remaining
        )
        return finalArticle to remaining
    }

    /**
     * Defensively formats an Italian word with its optional article so duplicate or
     * phonologically inconsistent articles can never render in UI or be spoken by TTS.
     *
     * Examples:
     * - `formatWithArticle("il", "cibo")` -> `"il cibo"`
     * - `formatWithArticle("il", "impasto")` -> `"l'impasto"`
     * - `formatWithArticle("il", "il cibo")` -> `"il cibo"`
     * - `formatWithArticle("il", "il impasto")` -> `"l'impasto"`
     * - `formatWithArticle("il", "studente")` -> `"lo studente"`
     * - `formatWithArticle("l'", "abitudine")` -> `"l'abitudine"`
     * - `formatWithArticle("l'", "l' abitudine")` -> `"l'abitudine"`
     */
    fun formatWithArticle(article: String?, word: String): String {
        val (normalizedArticle, cleanWord) = normalizeWordAndArticle(
            rawWord = word,
            rawArticle = article
        )
        val cleanArticle = correctItalianArticle(normalizedArticle, cleanWord)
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
