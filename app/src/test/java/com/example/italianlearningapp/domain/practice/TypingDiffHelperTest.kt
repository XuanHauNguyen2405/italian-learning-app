package com.example.italianlearningapp.domain.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingDiffHelperTest {

    @Test
    fun `exact match ignoring case and outer whitespace has no differences`() {
        val diff = TypingDiffHelper.computeDiff(
            userInput = "  AbBandonare  ",
            expected = "abbandonare"
        )

        assertFalse(diff.hasDifferences)
        assertEquals(
            listOf(TypingDiffSegment("AbBandonare", DiffSegmentType.MATCH)),
            diff.userSegments
        )
        assertEquals(
            listOf(TypingDiffSegment("abbandonare", DiffSegmentType.MATCH)),
            diff.expectedSegments
        )
    }

    @Test
    fun `single character typo flags only the substituted letter as WRONG`() {
        val diff = TypingDiffHelper.computeDiff(
            userInput = "casso",
            expected = "cassa"
        )

        assertTrue(diff.hasDifferences)
        assertEquals(
            listOf(
                TypingDiffSegment("cass", DiffSegmentType.MATCH),
                TypingDiffSegment("o", DiffSegmentType.WRONG)
            ),
            diff.userSegments
        )
        assertEquals(
            listOf(
                TypingDiffSegment("cass", DiffSegmentType.MATCH),
                TypingDiffSegment("a", DiffSegmentType.WRONG)
            ),
            diff.expectedSegments
        )
    }

    @Test
    fun `missing character is flagged as MISSING in expectedSegments`() {
        val diff = TypingDiffHelper.computeDiff(
            userInput = "casa",
            expected = "cassa"
        )

        assertTrue(diff.hasDifferences)
        assertTrue(diff.userSegments.all { it.type == DiffSegmentType.MATCH })
        assertTrue(diff.expectedSegments.any { it.type == DiffSegmentType.MISSING && it.text == "s" })
        assertEquals("cassa", diff.expectedSegments.joinToString("") { it.text })
    }

    @Test
    fun `extra character is flagged as EXTRA in userSegments`() {
        val diff = TypingDiffHelper.computeDiff(
            userInput = "casssa",
            expected = "cassa"
        )

        assertTrue(diff.hasDifferences)
        assertTrue(diff.userSegments.any { it.type == DiffSegmentType.EXTRA && it.text == "s" })
        assertTrue(diff.expectedSegments.all { it.type == DiffSegmentType.MATCH })
        assertEquals("casssa", diff.userSegments.joinToString("") { it.text })
    }

    @Test
    fun `Italian accent mismatch flags ACCENT_MISMATCH cleanly instead of WRONG`() {
        val diff = TypingDiffHelper.computeDiff(
            userInput = "perche",
            expected = "perché"
        )

        assertTrue(diff.hasDifferences)
        assertEquals(
            listOf(
                TypingDiffSegment("perch", DiffSegmentType.MATCH),
                TypingDiffSegment("e", DiffSegmentType.ACCENT_MISMATCH)
            ),
            diff.userSegments
        )
        assertEquals(
            listOf(
                TypingDiffSegment("perch", DiffSegmentType.MATCH),
                TypingDiffSegment("é", DiffSegmentType.ACCENT_MISMATCH)
            ),
            diff.expectedSegments
        )
    }

    @Test
    fun `gendered conjugation diff picks closest expanded form for clean comparison`() {
        val diff = TypingDiffHelper.computeDiff(
            userInput = "sono andatta",
            expected = "sono andato/a",
            isConjugation = true
        )

        assertEquals("sono andata", diff.normalizedExpected)
        assertTrue(diff.userSegments.any { it.type == DiffSegmentType.EXTRA && it.text == "t" })
        assertTrue(diff.expectedSegments.all { it.type == DiffSegmentType.MATCH })
    }
}
