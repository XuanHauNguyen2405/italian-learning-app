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

    @Test
    fun `correctItalianArticle elides singular definite articles before elidable vowels`() {
        // il + impasto -> l'impasto
        assertEquals("l'", ItalianWordFormatter.correctItalianArticle("il", "impasto"))
        assertEquals("l'impasto", ItalianWordFormatter.formatWithArticle("il", "impasto"))
        val (impastoArticle, impastoWord) = ItalianWordFormatter.normalizeWordAndArticle("impasto", "il")
        assertEquals("l'", impastoArticle)
        assertEquals("impasto", impastoWord)

        // la + amica -> l'amica
        assertEquals("l'", ItalianWordFormatter.correctItalianArticle("la", "amica"))
        assertEquals("l'amica", ItalianWordFormatter.formatWithArticle("la", "amica"))

        // il + uomo -> l'uomo
        assertEquals("l'", ItalianWordFormatter.correctItalianArticle("il", "uomo"))
        assertEquals("l'uomo", ItalianWordFormatter.formatWithArticle("il", "uomo"))

        // lo + amico -> l'amico, accented vowel & silent-h loanwords
        assertEquals("l'amico", ItalianWordFormatter.formatWithArticle("lo", "amico"))
        assertEquals("l'età", ItalianWordFormatter.formatWithArticle("la", "età"))
        assertEquals("l'àncora", ItalianWordFormatter.formatWithArticle("la", "àncora"))
        assertEquals("l'hotel", ItalianWordFormatter.formatWithArticle("il", "hotel"))
        assertEquals("l'hobby", ItalianWordFormatter.formatWithArticle("il", "hobby"))
        assertEquals("l'hamburger", ItalianWordFormatter.formatWithArticle("il", "hamburger"))
    }

    @Test
    fun `correctItalianArticle converts il to lo before lo-clusters and lo to il otherwise`() {
        // il + studente -> lo studente
        assertEquals("lo", ItalianWordFormatter.correctItalianArticle("il", "studente"))
        assertEquals("lo studente", ItalianWordFormatter.formatWithArticle("il", "studente"))

        // il + zaino -> lo zaino
        assertEquals("lo", ItalianWordFormatter.correctItalianArticle("il", "zaino"))
        assertEquals("lo zaino", ItalianWordFormatter.formatWithArticle("il", "zaino"))

        // il + yogurt -> lo yogurt
        assertEquals("lo", ItalianWordFormatter.correctItalianArticle("il", "yogurt"))
        assertEquals("lo yogurt", ItalianWordFormatter.formatWithArticle("il", "yogurt"))

        // gn, ps, pn, x, i+vowel (masculine)
        assertEquals("lo gnocco", ItalianWordFormatter.formatWithArticle("il", "gnocco"))
        assertEquals("lo psicologo", ItalianWordFormatter.formatWithArticle("il", "psicologo"))
        assertEquals("lo pneumatico", ItalianWordFormatter.formatWithArticle("il", "pneumatico"))
        assertEquals("lo xilofono", ItalianWordFormatter.formatWithArticle("il", "xilofono"))
        assertEquals("lo iodio", ItalianWordFormatter.formatWithArticle("il", "iodio"))

        // lo before regular consonant -> il
        assertEquals("il", ItalianWordFormatter.correctItalianArticle("lo", "cibo"))
        assertEquals("il cibo", ItalianWordFormatter.formatWithArticle("lo", "cibo"))
        assertEquals("il cibo", ItalianWordFormatter.formatWithArticle("il", "cibo"))
    }

    @Test
    fun `correctItalianArticle does not elide i plus vowel for feminine nouns like iena`() {
        // la + iena -> la iena
        assertEquals("la", ItalianWordFormatter.correctItalianArticle("la", "iena"))
        assertEquals("la iena", ItalianWordFormatter.formatWithArticle("la", "iena"))
        assertEquals("una iena", ItalianWordFormatter.formatWithArticle("una", "iena"))
    }

    @Test
    fun `correctItalianArticle handles plural definite articles i and gli`() {
        // i + impasti -> gli impasti
        assertEquals("gli", ItalianWordFormatter.correctItalianArticle("i", "impasti"))
        assertEquals("gli impasti", ItalianWordFormatter.formatWithArticle("i", "impasti"))

        // i + studenti -> gli studenti
        assertEquals("gli", ItalianWordFormatter.correctItalianArticle("i", "studenti"))
        assertEquals("gli studenti", ItalianWordFormatter.formatWithArticle("i", "studenti"))
        assertEquals("gli zaini", ItalianWordFormatter.formatWithArticle("i", "zaini"))
        assertEquals("gli hotel", ItalianWordFormatter.formatWithArticle("i", "hotel"))

        // Regular consonant plural stays i
        assertEquals("i libri", ItalianWordFormatter.formatWithArticle("i", "libri"))
    }

    @Test
    fun `correctItalianArticle handles indefinite articles una, un, un' and uno`() {
        // una + amica -> un'amica
        assertEquals("un'", ItalianWordFormatter.correctItalianArticle("una", "amica"))
        assertEquals("un'amica", ItalianWordFormatter.formatWithArticle("una", "amica"))
        assertEquals("un'idea", ItalianWordFormatter.formatWithArticle("una", "idea"))

        // Masculine un stays without apostrophe before vowels
        assertEquals("un", ItalianWordFormatter.correctItalianArticle("un", "impasto"))
        assertEquals("un impasto", ItalianWordFormatter.formatWithArticle("un", "impasto"))
        assertEquals("un amico", ItalianWordFormatter.formatWithArticle("un", "amico"))

        // Masculine un before lo-clusters -> uno
        assertEquals("uno", ItalianWordFormatter.correctItalianArticle("un", "studente"))
        assertEquals("uno studente", ItalianWordFormatter.formatWithArticle("un", "studente"))
        assertEquals("uno zaino", ItalianWordFormatter.formatWithArticle("un", "zaino"))
    }

    @Test
    fun `normalizeWordAndArticle and formatWithArticle combine deduplication with phonology correction`() {
        // il + "il impasto" -> l'impasto
        val (article, word) = ItalianWordFormatter.normalizeWordAndArticle("il impasto", "il")
        assertEquals("l'", article)
        assertEquals("impasto", word)
        assertEquals("l'impasto", ItalianWordFormatter.formatWithArticle("il", "il impasto"))
        assertEquals("l'impasto", ItalianWordFormatter.formatWithArticle(null, "il impasto"))
    }
}
