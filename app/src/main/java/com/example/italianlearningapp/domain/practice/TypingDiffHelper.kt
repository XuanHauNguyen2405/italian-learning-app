package com.example.italianlearningapp.domain.practice

import java.util.Locale

enum class DiffSegmentType {
    MATCH,
    WRONG,
    MISSING,
    EXTRA,
    ACCENT_MISMATCH
}

data class TypingDiffSegment(
    val text: String,
    val type: DiffSegmentType
)

data class TypingDiffResult(
    val userSegments: List<TypingDiffSegment>,
    val expectedSegments: List<TypingDiffSegment>,
    val normalizedUserInput: String,
    val normalizedExpected: String
) {
    val hasDifferences: Boolean
        get() = userSegments.any { it.type != DiffSegmentType.MATCH } ||
            expectedSegments.any { it.type != DiffSegmentType.MATCH }
}

/**
 * Pure, offline character-level diff engine comparing a learner's typed Italian attempt against
 * the expected target answer. Ignores leading/trailing whitespace, collapses duplicate internal
 * spaces, normalizes curly apostrophes, compares letter equality case-insensitively, and
 * distinguishes accent-only mismatches (`ACCENT_MISMATCH`) from wrong, missing, or extra chars.
 */
object TypingDiffHelper {

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val SPACE_AFTER_APOSTROPHE_REGEX = Regex("'\\s+")

    private const val COST_MATCH = 0
    private const val COST_ACCENT = 1
    private const val COST_SUB = 2
    private const val COST_INS_DEL = 2

    fun computeDiff(
        userInput: String,
        expected: String,
        isConjugation: Boolean = false
    ): TypingDiffResult {
        val cleanUser = cleanForDisplay(userInput)
        val targetExpected = selectBestExpectedTarget(
            cleanUser = cleanUser,
            rawExpected = expected,
            isConjugation = isConjugation
        )

        if (cleanUser.isEmpty() && targetExpected.isEmpty()) {
            return TypingDiffResult(
                userSegments = emptyList(),
                expectedSegments = emptyList(),
                normalizedUserInput = "",
                normalizedExpected = ""
            )
        }
        if (cleanUser.isEmpty()) {
            return TypingDiffResult(
                userSegments = emptyList(),
                expectedSegments = listOf(TypingDiffSegment(targetExpected, DiffSegmentType.MISSING)),
                normalizedUserInput = "",
                normalizedExpected = targetExpected
            )
        }
        if (targetExpected.isEmpty()) {
            return TypingDiffResult(
                userSegments = listOf(TypingDiffSegment(cleanUser, DiffSegmentType.EXTRA)),
                expectedSegments = emptyList(),
                normalizedUserInput = cleanUser,
                normalizedExpected = ""
            )
        }

        val uLower = cleanUser.lowercase(Locale.ITALIAN)
        val eLower = targetExpected.lowercase(Locale.ITALIAN)
        val m = cleanUser.length
        val n = targetExpected.length

        // dp[i][j] = minimum weighted edit cost aligning cleanUser[0 until i] to targetExpected[0 until j]
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 1..m) dp[i][0] = i * COST_INS_DEL
        for (j in 1..n) dp[0][j] = j * COST_INS_DEL

        for (i in 1..m) {
            val uCh = uLower[i - 1]
            for (j in 1..n) {
                val eCh = eLower[j - 1]
                val diagCost = dp[i - 1][j - 1] + charPairCost(uCh, eCh)
                val delCost = dp[i - 1][j] + COST_INS_DEL // extra char in user input
                val insCost = dp[i][j - 1] + COST_INS_DEL // missing char from expected
                dp[i][j] = minOf(diagCost, delCost, insCost)
            }
        }

        // Backtrack to emit aligned character-level segments
        val userChars = ArrayList<Pair<Char, DiffSegmentType>>(m)
        val expectedChars = ArrayList<Pair<Char, DiffSegmentType>>(n)

        var i = m
        var j = n
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0) {
                val uCh = uLower[i - 1]
                val eCh = eLower[j - 1]
                val pairCost = charPairCost(uCh, eCh)
                if (dp[i][j] == dp[i - 1][j - 1] + pairCost) {
                    val segType = when (pairCost) {
                        COST_MATCH -> DiffSegmentType.MATCH
                        COST_ACCENT -> DiffSegmentType.ACCENT_MISMATCH
                        else -> DiffSegmentType.WRONG
                    }
                    userChars.add(cleanUser[i - 1] to segType)
                    expectedChars.add(targetExpected[j - 1] to segType)
                    i--
                    j--
                    continue
                }
            }
            if (i > 0 && dp[i][j] == dp[i - 1][j] + COST_INS_DEL) {
                userChars.add(cleanUser[i - 1] to DiffSegmentType.EXTRA)
                i--
            } else {
                expectedChars.add(targetExpected[j - 1] to DiffSegmentType.MISSING)
                j--
            }
        }

        userChars.reverse()
        expectedChars.reverse()

        return TypingDiffResult(
            userSegments = mergeAdjacentSegments(userChars),
            expectedSegments = mergeAdjacentSegments(expectedChars),
            normalizedUserInput = cleanUser,
            normalizedExpected = targetExpected
        )
    }

    private fun selectBestExpectedTarget(
        cleanUser: String,
        rawExpected: String,
        isConjugation: Boolean
    ): String {
        val cleanedRaw = cleanForDisplay(rawExpected)
        if (!isConjugation || cleanedRaw.isEmpty()) return cleanedRaw

        val primarySpoken = cleanForDisplay(AnswerGrader.primaryConjugationSpokenForm(cleanedRaw))
        val expanded = AnswerGrader.expandConjugationAcceptedForms(cleanedRaw)
            .filter { !it.contains('/') && !it.contains('(') && !it.contains(')') }
            .ifEmpty { listOf(primarySpoken.lowercase(Locale.ITALIAN)) }

        if (expanded.size <= 1 || cleanUser.isEmpty()) {
            return primarySpoken.ifEmpty { cleanedRaw }
        }

        val userLower = cleanUser.lowercase(Locale.ITALIAN)
        return expanded.minByOrNull { candidate -> weightedDistance(userLower, candidate) }
            ?: primarySpoken
    }

    private fun weightedDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it * COST_INS_DEL }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i * COST_INS_DEL
            val aCh = a[i - 1]
            for (j in 1..n) {
                val diag = prev[j - 1] + charPairCost(aCh, b[j - 1])
                val del = prev[j] + COST_INS_DEL
                val ins = curr[j - 1] + COST_INS_DEL
                curr[j] = minOf(diag, del, ins)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    private fun charPairCost(uLower: Char, eLower: Char): Int {
        if (uLower == eLower) return COST_MATCH
        val uBase = AnswerGrader.stripItalianAccents(uLower.toString())
        val eBase = AnswerGrader.stripItalianAccents(eLower.toString())
        return if (uBase.isNotEmpty() && uBase == eBase) COST_ACCENT else COST_SUB
    }

    private fun mergeAdjacentSegments(
        chars: List<Pair<Char, DiffSegmentType>>
    ): List<TypingDiffSegment> {
        if (chars.isEmpty()) return emptyList()
        val result = ArrayList<TypingDiffSegment>()
        val currentText = StringBuilder()
        var currentType = chars.first().second

        for ((ch, type) in chars) {
            if (type == currentType) {
                currentText.append(ch)
            } else {
                result.add(TypingDiffSegment(currentText.toString(), currentType))
                currentText.setLength(0)
                currentText.append(ch)
                currentType = type
            }
        }
        if (currentText.isNotEmpty()) {
            result.add(TypingDiffSegment(currentText.toString(), currentType))
        }
        return result
    }

    private fun cleanForDisplay(raw: String): String = raw
        .replace('’', '\'')
        .replace('‘', '\'')
        .replace('`', '\'')
        .trim()
        .replace(WHITESPACE_REGEX, " ")
        .replace(SPACE_AFTER_APOSTROPHE_REGEX, "'")
}
