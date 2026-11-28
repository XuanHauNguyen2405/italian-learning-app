package com.example.italianlearningapp.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ItalianWordFormatterTest {

    @Test
    fun `normalizeWordAndArticle keeps single article and bare word`() {
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("cibo", "il")
        assertEquals("il", article)
        assertEquals("cibo", word)
        assertEquals("il cibo", ItalianWordFormatter.formatWithArticle("il", "cibo"))
    }

    @Test
    fun `normalizeWordAndArticle removes embedded article when rawArticle matches`() {
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("il cibo", "il")
        assertEquals("il", article)
        assertEquals("cibo", word)
        assertEquals("il cibo", ItalianWordFormatter.formatWithArticle("il", "il cibo"))
    }

    @Test
    fun `normalizeWordAndArticle removes repeated duplicate articles`() {
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("il il cibo", "il")
        assertEquals("il", article)
        assertEquals("cibo", word)
        assertEquals("il cibo", ItalianWordFormatter.formatWithArticle("il", "il il cibo"))

        val (laArticle, casaWord) = ItalianWordFormatter.normalizeWordAndArticle("la la casa", "la")
        assertEquals("la", laArticle)
        assertEquals("casa", casaWord)
        assertEquals("la casa", ItalianWordFormatter.formatWithArticle("la", "la la casa"))
    }

    @Test
    fun `normalizeWordAndArticle handles elided apostrophe articles without space`() {
        val (article1, word1) = ItalianWordFormatter.normalizeWordAndArticle("l'abitudine", "l'")
        assertEquals("l'", article1)
        assertEquals("abitudine", word1)
        assertEquals("l'abitudine", ItalianWordFormatter.formatWithArticle("l'", "l'abitudine"))

        val (article2, word2) = ItalianWordFormatter.normalizeWordAndArticle("l' abitudine", "l'")
        assertEquals("l'", article2)
        assertEquals("abitudine", word2)
        assertEquals("l'abitudine", ItalianWordFormatter.formatWithArticle("l'", "l' abitudine"))

        val (article3, word3) = ItalianWordFormatter.normalizeWordAndArticle("un'amica", "un'")
        assertEquals("un'", article3)
        assertEquals("amica", word3)
        assertEquals("un'amica", ItalianWordFormatter.formatWithArticle("un'", "un'amica"))
    }

    @Test
    fun `normalizeWordAndArticle extracts article from rawWord when rawArticle is null or blank`() {
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("la frequenza", "la")
        assertEquals("la", article)
        assertEquals("frequenza", word)
        assertEquals("la frequenza", ItalianWordFormatter.formatWithArticle("la", "la frequenza"))

        val (extractedArticle, extractedWord) =
            ItalianWordFormatter.normalizeWordAndArticle("la frequenza", null)
        assertEquals("la", extractedArticle)
        assertEquals("frequenza", extractedWord)
        assertEquals("la frequenza", ItalianWordFormatter.formatWithArticle(null, "la frequenza"))
    }

    @Test
    fun `normalizeWordAndArticle preserves phrases without leading articles`() {
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("rendersi conto", null)
        assertNull(article)
        assertEquals("rendersi conto", word)
        assertEquals("rendersi conto", ItalianWordFormatter.formatWithArticle(null, "rendersi conto"))
    }

    @Test
    fun `normalizeWordAndArticle handles uppercase and curly apostrophes`() {
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("L’ Abitudine", "L’")
        assertEquals("l'", article)
        assertEquals("Abitudine", word)
        assertEquals("l'Abitudine", ItalianWordFormatter.formatWithArticle("L’", "L’ Abitudine"))
    }
}
