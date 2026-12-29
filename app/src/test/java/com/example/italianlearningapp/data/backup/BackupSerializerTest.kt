package com.example.italianlearningapp.data.backup

import com.example.italianlearningapp.data.local.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupSerializerTest {

    @Test
    fun `encode and parseAndValidate round trip preserves all fields`() {
        val original = BackupPayload(
            format = BackupConstants.FORMAT,
            backupVersion = BackupConstants.BACKUP_VERSION,
            dbSchemaVersion = AppDatabase.CURRENT_VERSION,
            appVersion = "1.4.2",
            exportedAtMillis = 1_760_000_000_000L,
            words = listOf(
                BackupWordRecord(
                    id = 42L,
                    italianWord = "tempo",
                    article = "il",
                    partOfSpeech = "sostantivo",
                    cefrLevel = "A2",
                    meaningVi = "thời gian; thời tiết",
                    englishMeaning = "time; weather",
                    nuanceNote = "Đa nghĩa phổ biến",
                    examplesJson = """[{"italian":"Che bel tempo!","vietnamese":"Thời tiết đẹp quá!"}]""",
                    sensesJson = """[{"meaningVi":"thời gian"}]""",
                    prepositionGuideJson = """{"contrastTip":"in tempo vs a tempo","usages":[]}""",
                    enrichmentVersion = 2,
                    createdAt = 1_750_000_000_000L
                )
            ),
            srsProgress = listOf(
                BackupSrsProgressRecord(
                    wordId = 42L,
                    repetitions = 4,
                    easeFactor = 2.6f,
                    intervalDays = 14,
                    nextReviewAt = 1_761_000_000_000L,
                    lastReviewedAt = 1_759_900_000_000L,
                    rememberCount = 5,
                    forgetCount = 1,
                    fsrsStability = 14.5,
                    fsrsDifficulty = 4.2,
                    fsrsState = 2,
                    lapses = 1
                )
            ),
            verbConjugations = emptyList(),
            reviewLogs = listOf(
                BackupReviewLogRecord(
                    id = 7L,
                    wordId = 42L,
                    reviewedAt = 1_759_900_000_000L,
                    rating = 3,
                    previousState = 2,
                    newState = 2,
                    elapsedDays = 7.0,
                    scheduledDays = 14.0,
                    stabilityAfter = 14.5,
                    difficultyAfter = 4.2,
                    exerciseType = "CLOZE_TYPING"
                )
            ),
            wordFacets = listOf(
                BackupWordFacetRecord(
                    wordId = 42L,
                    facetKey = "MEANING",
                    passCount = 3,
                    failCount = 0,
                    isMastered = true,
                    lastTestedAt = 1_759_900_000_000L
                )
            ),
            preferences = BackupPreferences(
                dailyReviewLimit = 25,
                dailyNewWordLimit = 15,
                studySessionOrder = "MIXED",
                desiredRetention = 0.88,
                rescueDelayMinutes = 45,
                showEnglishGloss = true,
                requireCorrectionOnTypingError = true,
                atomicSensePrompts = true,
                audioReviewDirection = "VI_TO_IT",
                audioThinkPauseSeconds = 4,
                audioSpeechRate = 0.90f,
                audioIncludeExample = true
            )
        )

        val encoded = BackupSerializer.encode(original)
        val parsed = BackupSerializer.parseAndValidate(encoded).getOrThrow()

        assertEquals(original, parsed)
        assertFalse(encoded.contains("apiKey", ignoreCase = true))
        assertFalse(encoded.contains("lastAlertedCardIds", ignoreCase = true))
        assertFalse(encoded.contains("lastBackupAtMillis", ignoreCase = true))
    }

    @Test
    fun `rejects corrupt JSON, wrong format, future schema version, blank required word fields, and oversized stream`() {
        // Corrupt JSON
        val corrupt = BackupSerializer.parseAndValidate("{not valid json")
        assertTrue(corrupt.isFailure)

        // Empty JSON
        val empty = BackupSerializer.parseAndValidate("   ")
        assertTrue(empty.isFailure)

        // Wrong format
        val wrongFormat = BackupSerializer.parseAndValidate(
            """{"format":"other_app","backupVersion":1,"dbSchemaVersion":10,"words":[]}"""
        )
        assertTrue(wrongFormat.isFailure)

        // Newer schema version (99)
        val futureSchema = BackupSerializer.parseAndValidate(
            """{"format":"italian_srs_backup","backupVersion":1,"dbSchemaVersion":99,"words":[]}"""
        )
        assertTrue(futureSchema.isFailure)
        assertTrue(
            futureSchema.exceptionOrNull()?.message.orEmpty().contains("99")
        )

        // Blank italianWord
        val blankWord = BackupSerializer.parseAndValidate(
            """{"format":"italian_srs_backup","backupVersion":1,"dbSchemaVersion":10,"words":[{"id":1,"italianWord":"  ","meaningVi":"xin chào"}]}"""
        )
        assertTrue(blankWord.isFailure)

        // Blank meaningVi
        val blankMeaning = BackupSerializer.parseAndValidate(
            """{"format":"italian_srs_backup","backupVersion":1,"dbSchemaVersion":10,"words":[{"id":1,"italianWord":"ciao","meaningVi":""}]}"""
        )
        assertTrue(blankMeaning.isFailure)

        // Blank facetKey
        val blankFacet = BackupSerializer.parseAndValidate(
            """{"format":"italian_srs_backup","backupVersion":1,"dbSchemaVersion":10,"words":[],"wordFacets":[{"wordId":1,"facetKey":"  "}]}"""
        )
        assertTrue(blankFacet.isFailure)

        // Oversized input stream aborted before loading full content into memory
        val smallLimit = 1024
        val oversizedBytes = ByteArray(smallLimit + 50) { 'a'.code.toByte() }
        val oversized = BackupSerializer.parseAndValidate(
            inputStream = ByteArrayInputStream(oversizedBytes),
            maxBytes = smallLimit
        )
        assertTrue(oversized.isFailure)
        assertTrue(
            oversized.exceptionOrNull()?.message.orEmpty().contains("dung lượng", ignoreCase = true)
        )
    }

    @Test
    fun `backward compatible parsing handles omitted optional fields and vietnameseMeaning alias`() {
        val legacyJson = """
            {
              "format": "italiano_srs_backup",
              "backupVersion": 1,
              "dbSchemaVersion": 9,
              "words": [
                {
                  "id": 10,
                  "italianWord": "grazie",
                  "partOfSpeech": "espressione",
                  "vietnameseMeaning": "cảm ơn"
                }
              ],
              "apiKey": "gsk_should_be_ignored",
              "lastAlertedCardIds": "1,2,3"
            }
        """.trimIndent()

        val result = BackupSerializer.parseAndValidate(legacyJson)
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow()

        assertEquals(9, payload.dbSchemaVersion)
        assertEquals(1, payload.words.size)
        assertEquals("grazie", payload.words[0].italianWord)
        assertEquals("cảm ơn", payload.words[0].meaningVi)
        assertEquals("", payload.words[0].englishMeaning)
        assertTrue(payload.reviewLogs.isEmpty())
        assertTrue(payload.wordFacets.isEmpty())
        assertNull(payload.preferences)

        val reEncoded = BackupSerializer.encode(payload)
        assertFalse(reEncoded.contains("gsk_should_be_ignored"))
        assertFalse(reEncoded.contains("lastAlertedCardIds"))
        assertNotNull(BackupSerializer.parseAndValidate(reEncoded).getOrNull())
    }

    @Test
    fun `accepts both italian_srs_backup and legacy italiano_srs_backup formats and exports new filename prefix`() {
        val currentJson = """
            {"format":"italian_srs_backup","backupVersion":1,"dbSchemaVersion":10,"words":[{"id":1,"italianWord":"ciao","meaningVi":"chào"}]}
        """.trimIndent()
        val legacyJson = """
            {"format":"italiano_srs_backup","backupVersion":1,"dbSchemaVersion":10,"words":[{"id":1,"italianWord":"ciao","meaningVi":"chào"}]}
        """.trimIndent()

        val currentParsed = BackupSerializer.parseAndValidate(currentJson)
        val legacyParsed = BackupSerializer.parseAndValidate(legacyJson)

        assertTrue(currentParsed.isSuccess)
        assertTrue(legacyParsed.isSuccess)
        assertEquals("italian_srs_backup", currentParsed.getOrThrow().format)
        assertEquals("italiano_srs_backup", legacyParsed.getOrThrow().format)
        assertEquals("ciao", legacyParsed.getOrThrow().words.single().italianWord)

        val defaultName = BackupManager.defaultBackupFileName(1_760_000_000_000L)
        assertTrue(defaultName.startsWith("italian-srs-backup-"))
        assertTrue(defaultName.endsWith(".json"))
    }
}
