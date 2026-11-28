package com.example.italianlearningapp.domain

import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.remote.GeminiService
import com.example.italianlearningapp.data.remote.GenderForms
import com.example.italianlearningapp.util.ItalianWordFormatter
import java.util.Locale

enum class GrammaticalGender {
    MASCULINE,
    FEMININE
}

private val genderJson = GeminiService.defaultJson()

/**
 * Safely decodes [WordEntity.genderFormsJson] into [GenderForms] when both
 * masculine and feminine singular forms are non-blank.
 */
fun decodeGenderFormsOrNull(rawJson: String): GenderForms? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty() || trimmed == "{}" || trimmed == "null") return null
    val parsed = runCatching {
        genderJson.decodeFromString<GenderForms>(trimmed)
    }.getOrNull() ?: return null
    val mascSg = parsed.masculineSingular.trim()
    val femSg = parsed.feminineSingular.trim()
    if (mascSg.isEmpty() || femSg.isEmpty()) return null
    return parsed.copy(
        masculineSingular = mascSg,
        feminineSingular = femSg,
        masculinePlural = parsed.masculinePlural.trim(),
        femininePlural = parsed.femininePlural.trim(),
        note = parsed.note.trim()
    )
}

/**
 * Lightweight local fallback for older saved adjectives before AI re-enrichment.
 * Infers standard Italian regular adjective inflections (`-o/-a/-i/-e`, `-co/-ca/-chi/-che`,
 * `-go/-ga/-ghi/-ghe`, `-ista/-ista/-isti/-iste`, or invariable `-e/-e/-i/-i`) ONLY when
 * [WordEntity.genderFormsJson] is empty and [WordEntity.partOfSpeech] is `"aggettivo"`.
 */
fun inferBasicGenderForms(word: WordEntity): GenderForms? {
    if (word.genderFormsJson.isNotBlank()) return null
    if (!word.partOfSpeech.trim().equals("aggettivo", ignoreCase = true)) return null

    val base = ItalianWordFormatter.stripLeadingArticles(word.italianWord).trim()
    if (base.length < 3 || base.any { it.isWhitespace() }) return null

    val lower = base.lowercase(Locale.ROOT)
    val stem = base.dropLast(1)

    return when {
        // -ista adjectives (ottimista, realista, altruista): same singular, -isti / -iste plural
        lower.endsWith("ista") && base.length >= 5 -> GenderForms(
            masculineSingular = base,
            feminineSingular = base,
            masculinePlural = "${stem}i",
            femininePlural = "${stem}e",
            note = "Tính từ đuôi -ista dùng chung dạng số ít; số nhiều đổi sang -isti (đực) / -iste (cái)."
        )

        // -co / -go adjectives
        lower.endsWith("co") -> {
            val mascPl = if (lower.endsWith("ico") && base.length >= 6) "${stem}i" else "${stem}hi"
            GenderForms(
                masculineSingular = base,
                feminineSingular = "${stem}a",
                masculinePlural = mascPl,
                femininePlural = "${stem}he"
            )
        }

        lower.endsWith("go") -> GenderForms(
            masculineSingular = base,
            feminineSingular = "${stem}a",
            masculinePlural = "${stem}hi",
            femininePlural = "${stem}he"
        )

        lower.endsWith("ca") -> GenderForms(
            masculineSingular = "${stem}o",
            feminineSingular = base,
            masculinePlural = "${stem}hi",
            femininePlural = "${stem}he"
        )

        lower.endsWith("ga") -> GenderForms(
            masculineSingular = "${stem}o",
            feminineSingular = base,
            masculinePlural = "${stem}hi",
            femininePlural = "${stem}he"
        )

        // -io adjectives (serio -> seria / seri / serie, vecchio -> vecchia / vecchi / vecchie)
        lower.endsWith("io") && base.length >= 4 -> GenderForms(
            masculineSingular = base,
            feminineSingular = "${stem}a",
            masculinePlural = stem,
            femininePlural = "${stem}e"
        )

        // Regular 4-form adjectives saved in masculine singular (-o)
        lower.endsWith("o") -> GenderForms(
            masculineSingular = base,
            feminineSingular = "${stem}a",
            masculinePlural = "${stem}i",
            femininePlural = "${stem}e"
        )

        // Regular 4-form adjectives saved in feminine singular (-a), e.g., frequentata, pronta
        lower.endsWith("a") -> GenderForms(
            masculineSingular = "${stem}o",
            feminineSingular = base,
            masculinePlural = "${stem}i",
            femininePlural = "${stem}e"
        )

        // Regular 2-form invariable singular adjectives (-e/-e/-i/-i), e.g., grande, facile
        lower.endsWith("e") -> GenderForms(
            masculineSingular = base,
            feminineSingular = base,
            masculinePlural = "${stem}i",
            femininePlural = "${stem}i",
            note = "Tính từ đuôi -e dùng chung dạng số ít cho cả giống đực và giống cái."
        )

        else -> null
    }
}

/**
 * Resolves AI-provided [GenderForms] first, falling back to [inferBasicGenderForms] for older adjectives.
 */
fun resolveGenderForms(word: WordEntity): GenderForms? =
    decodeGenderFormsOrNull(word.genderFormsJson) ?: inferBasicGenderForms(word)

/**
 * Selects the default active gender toggle matching the saved word
 * (e.g., `FEMININE` if saved as `frequentata` or `la ragazza`, `MASCULINE` otherwise).
 */
fun defaultSelectedGender(word: WordEntity, forms: GenderForms): GrammaticalGender {
    val savedKey = ItalianWordFormatter.normalizeComparisonKey(word.italianWord)
    val mascKey = ItalianWordFormatter.normalizeComparisonKey(forms.masculineSingular)
    val femKey = ItalianWordFormatter.normalizeComparisonKey(forms.feminineSingular)

    if (femKey.isNotEmpty() && femKey != mascKey && savedKey == femKey) {
        return GrammaticalGender.FEMININE
    }

    val cleanArticle = ItalianWordFormatter.cleanArticle(word.article)
    if (cleanArticle in setOf("la", "una", "le")) {
        return GrammaticalGender.FEMININE
    }

    return GrammaticalGender.MASCULINE
}

/**
 * Formats the display string and speakable article for the currently toggled [gender] form.
 * Preserves or adapts definite articles for gendered nouns (e.g. `il ragazzo` <-> `la ragazza`,
 * `l'amico` <-> `l'amica`) without ever duplicating or mismatching articles.
 */
fun formatGenderDisplayWord(
    word: WordEntity,
    forms: GenderForms,
    gender: GrammaticalGender
): Pair<String, String?> {
    val selectedRaw = when (gender) {
        GrammaticalGender.MASCULINE -> forms.masculineSingular
        GrammaticalGender.FEMININE -> forms.feminineSingular
    }.trim()

    val (embeddedArticle, bareSelected) = ItalianWordFormatter.normalizeWordAndArticle(
        rawWord = selectedRaw,
        rawArticle = null
    )
    if (bareSelected.isEmpty()) {
        val fallback = ItalianWordFormatter.formatWithArticle(word.article, word.italianWord)
        return fallback to null
    }

    // If AI already embedded an article in the gender form, format cleanly without duplicating.
    if (!embeddedArticle.isNullOrBlank()) {
        val display = ItalianWordFormatter.formatWithArticle(embeddedArticle, bareSelected)
        return display to null
    }

    val isNoun = word.partOfSpeech.trim().equals("sostantivo", ignoreCase = true)
    val savedArticle = ItalianWordFormatter.cleanArticle(word.article)

    if (isNoun && !savedArticle.isNullOrBlank()) {
        val adaptedArticle = inferMatchingArticle(
            originalArticle = savedArticle,
            bareWord = bareSelected,
            gender = gender
        )
        val display = ItalianWordFormatter.formatWithArticle(adaptedArticle, bareSelected)
        return display to null
    }

    return bareSelected to null
}

private fun inferMatchingArticle(
    originalArticle: String,
    bareWord: String,
    gender: GrammaticalGender
): String {
    val lower = bareWord.lowercase(Locale.ROOT)
    val startsWithVowel = lower.firstOrNull()?.let { it in "aeiouàèéìòùh" } == true
    val isIndefinite = originalArticle in setOf("un", "uno", "una", "un'")

    if (isIndefinite) {
        return when (gender) {
            GrammaticalGender.FEMININE -> if (startsWithVowel) "un'" else "una"
            GrammaticalGender.MASCULINE -> if (takesLoArticle(lower)) "uno" else "un"
        }
    }

    return when (gender) {
        GrammaticalGender.FEMININE -> if (startsWithVowel) "l'" else "la"
        GrammaticalGender.MASCULINE -> when {
            startsWithVowel -> "l'"
            takesLoArticle(lower) -> "lo"
            else -> "il"
        }
    }
}

private fun takesLoArticle(lowerWord: String): Boolean {
    if (lowerWord.startsWith("z") || lowerWord.startsWith("x") || lowerWord.startsWith("y")) {
        return true
    }
    if (lowerWord.startsWith("ps") || lowerWord.startsWith("pn") || lowerWord.startsWith("gn")) {
        return true
    }
    // s + consonant (studente, scrittore, sportivo)
    if (lowerWord.length >= 2 && lowerWord[0] == 's' && lowerWord[1] !in "aeiouàèéìòù") {
        return true
    }
    return false
}
