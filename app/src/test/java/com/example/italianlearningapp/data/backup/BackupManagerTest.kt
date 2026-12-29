package com.example.italianlearningapp.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.ReviewLogEntity
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.notification.ReminderPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupManagerTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var reminderPrefs: ReminderPreferences
    private lateinit var streakPrefs: StudyStreakPreferences
    private var restoredCallbackCount = 0
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("italian_srs_reminder_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("italian_study_streak_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("italian_ai_config_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()

        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        reminderPrefs = ReminderPreferences(context)
        streakPrefs = StudyStreakPreferences(context)
        restoredCallbackCount = 0
        backupManager = BackupManager(
            database = database,
            reminderPreferences = reminderPrefs,
            streakPreferences = streakPrefs,
            appVersion = "1.4.2",
            onDataRestored = { restoredCallbackCount++ }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `round trip export and REPLACE_ALL restores all tables and allowlisted preferences`() = runBlocking {
        val wordDao = database.wordDao()
        val logDao = database.reviewLogDao()
        val facetDao = database.wordFacetDao()

        val wordId = wordDao.insertWord(
            WordEntity(
                italianWord = "prendere",
                partOfSpeech = "verbo",
                cefrLevel = "A2",
                meaningVi = "lấy; bắt (xe); uống",
                englishMeaning = "to take; to catch",
                nuanceNote = "Động từ đa nghĩa",
                examplesJson = """[{"italian":"Prendo un caffè.","vietnamese":"Tôi uống một ly cà phê."}]""",
                sensesJson = """[{"meaningVi":"lấy"},{"meaningVi":"uống"}]""",
                prepositionGuideJson = """{"contrastTip":"prendere da/per","usages":[]}""",
                enrichmentVersion = 2,
                createdAt = 1_700_000_000_000L
            )
        )
        wordDao.insertSrsProgress(
            SrsProgressEntity(
                wordId = wordId,
                repetitions = 5,
                easeFactor = 2.6f,
                intervalDays = 18,
                nextReviewAt = 1_701_500_000_000L,
                lastReviewedAt = 1_700_100_000_000L,
                rememberCount = 6,
                forgetCount = 1,
                fsrsStability = 18.25,
                fsrsDifficulty = 4.1,
                fsrsState = 2,
                lapses = 1
            )
        )
        wordDao.insertVerbConjugation(
            VerbConjugationEntity(
                wordId = wordId,
                verbGroup = "-ere",
                auxiliaryVerb = "avere",
                pastParticiple = "preso",
                isIrregular = true,
                tensesJson = """{"presente":["prendo","prendi","prende","prendiamo","prendete","prendono"]}"""
            )
        )
        logDao.insert(
            ReviewLogEntity(
                wordId = wordId,
                reviewedAt = 1_700_100_000_000L,
                rating = 3,
                previousState = 2,
                newState = 2,
                elapsedDays = 9.0,
                scheduledDays = 18.0,
                stabilityAfter = 18.25,
                difficultyAfter = 4.1,
                exerciseType = "CONJUGATION_TYPING"
            )
        )
        facetDao.upsert(
            WordFacetEntity(
                wordId = wordId,
                facetKey = "CONJ_presente",
                passCount = 2,
                failCount = 0,
                isMastered = true,
                lastTestedAt = 1_700_100_000_000L
            )
        )

        reminderPrefs.setDailyReviewLimit(30)
        reminderPrefs.setDailyNewWordLimit(15)
        reminderPrefs.setStudySessionOrder(com.example.italianlearningapp.notification.StudySessionOrder.MIXED)
        reminderPrefs.setDesiredRetention(0.92)
        reminderPrefs.setRescueDelayMinutes(30)
        reminderPrefs.setShowEnglishGlossEnabled(false)
        reminderPrefs.setAudioThinkPauseSeconds(5)
        reminderPrefs.setQuietHoursEnabled(true)
        reminderPrefs.setQuietHoursStart(22, 30)
        reminderPrefs.setQuietHoursEnd(6, 45)
        reminderPrefs.recordAlertFiredState(
            timestampMillis = 123456L,
            minRetrievability = 0.72,
            alertedCardIds = setOf(wordId)
        )
        val exportedAt = 1_760_000_000_000L
        val output = ByteArrayOutputStream()
        val exportSummary = backupManager.exportBackup(output, nowMillis = exportedAt).getOrThrow()

        assertEquals(1, exportSummary.wordsCount)
        assertEquals(1, exportSummary.verbConjugationsCount)
        assertEquals(1, exportSummary.reviewLogsCount)
        assertEquals(1, exportSummary.wordFacetsCount)
        assertEquals(exportedAt, reminderPrefs.getLastBackupAtMillis())

        val jsonBytes = output.toByteArray()
        val jsonText = jsonBytes.toString(Charsets.UTF_8)
        assertFalse(jsonText.contains("gsk_"))
        assertFalse(jsonText.contains("lastAlertedCardIds"))
        assertFalse(jsonText.contains("lastBackupAtMillis"))

        // Mutate DB & prefs heavily to simulate a fresh device
        facetDao.deleteAllFacets()
        logDao.deleteAllLogs()
        wordDao.deleteAllVerbConjugations()
        wordDao.deleteAllSrsProgress()
        wordDao.deleteAllWords()
        reminderPrefs.setDailyReviewLimit(10)
        reminderPrefs.setDailyNewWordLimit(5)
        reminderPrefs.setStudySessionOrder(com.example.italianlearningapp.notification.StudySessionOrder.NEW_FIRST)
        reminderPrefs.setDesiredRetention(0.85)
        reminderPrefs.setShowEnglishGlossEnabled(true)
        reminderPrefs.setQuietHoursEnabled(false)

        val preview = backupManager.inspectBackup(ByteArrayInputStream(jsonBytes)).getOrThrow()
        assertEquals(1, preview.wordsCount)
        assertEquals(1, preview.verbConjugationsCount)
        assertEquals(1, preview.reviewLogsCount)
        assertEquals(1, preview.wordFacetsCount)
        assertTrue(preview.hasPreferences)

        val importSummary = backupManager.importBackup(
            payload = preview.payload,
            mode = RestoreMode.REPLACE_ALL,
            restorePreferences = true
        ).getOrThrow()

        assertEquals(RestoreMode.REPLACE_ALL, importSummary.mode)
        assertEquals(1, importSummary.insertedWordsCount)
        assertEquals(1, importSummary.importedConjugationsCount)
        assertEquals(1, importSummary.importedReviewLogsCount)
        assertEquals(1, importSummary.mergedFacetsCount)
        assertTrue(importSummary.preferencesRestored)
        assertEquals(1, restoredCallbackCount)

        // Verify reactive Flows emit restored data
        val restoredWords = wordDao.getAllWords().first()
        assertEquals(1, restoredWords.size)
        val restored = restoredWords[0]
        assertEquals("prendere", restored.word.italianWord)
        assertEquals("to take; to catch", restored.word.englishMeaning)
        assertNotNull(restored.verbConjugation)
        assertEquals("preso", restored.verbConjugation?.pastParticiple)
        assertEquals(18.25, restored.srsProgress.fsrsStability, 0.001)
        assertEquals(1, logDao.observeAllLogs().first().size)
        assertEquals(1, facetDao.observeAllFacets().first().size)

        assertEquals(30, reminderPrefs.getDailyReviewLimit())
        assertEquals(15, reminderPrefs.getDailyNewWordLimit())
        assertEquals(
            com.example.italianlearningapp.notification.StudySessionOrder.MIXED,
            reminderPrefs.getStudySessionOrder()
        )
        assertEquals(0.92, reminderPrefs.getDesiredRetention(), 0.001)
        assertEquals(30, reminderPrefs.getRescueDelayMinutes())
        assertFalse(reminderPrefs.isShowEnglishGlossEnabled())
        assertEquals(5, reminderPrefs.getAudioThinkPauseSeconds())
        assertTrue(reminderPrefs.settings.value.quietHoursEnabled)
        assertEquals(22, reminderPrefs.settings.value.quietHoursStart.hour)
        assertEquals(30, reminderPrefs.settings.value.quietHoursStart.minute)
    }

    @Test
    fun `security exclusion ignores malicious API key fields and preserves local AI prefs and alert state`() = runBlocking {
        val aiPrefs = context.getSharedPreferences("italian_ai_config_prefs", Context.MODE_PRIVATE)
        aiPrefs.edit().putString("encrypted_api_key", "local-secret-blob").commit()
        reminderPrefs.setLastAlertedCardIds(setOf(99L, 100L))
        reminderPrefs.setLastBackupAtMillis(555_555L)

        val craftedJson = """
            {
              "format": "italian_srs_backup",
              "backupVersion": 1,
              "dbSchemaVersion": 10,
              "words": [
                {"id": 1, "italianWord": "ciao", "partOfSpeech": "espressione", "meaningVi": "chào"}
              ],
              "preferences": {
                "dailyReviewLimit": 40,
                "apiKey": "gsk_attacker_key",
                "encrypted_api_key": "evil-overwrite",
                "lastAlertedCardIds": "1,2",
                "lastBackupAtMillis": 999999
              }
            }
        """.trimIndent()

        val preview = backupManager.inspectBackup(
            ByteArrayInputStream(craftedJson.toByteArray(Charsets.UTF_8))
        ).getOrThrow()

        backupManager.importBackup(
            payload = preview.payload,
            mode = RestoreMode.MERGE,
            restorePreferences = true
        ).getOrThrow()

        assertEquals(40, reminderPrefs.getDailyReviewLimit())
        assertEquals("local-secret-blob", aiPrefs.getString("encrypted_api_key", null))
        assertEquals(setOf(99L, 100L), reminderPrefs.getLastAlertedCardIds())
        assertEquals(555_555L, reminderPrefs.getLastBackupAtMillis())
    }

    @Test
    fun `MERGE remaps ID collisions so ciao id=1 and grazie id=1 keep their own child rows`() = runBlocking {
        val wordDao = database.wordDao()
        val logDao = database.reviewLogDao()
        val facetDao = database.wordFacetDao()

        val localCiaoId = wordDao.insertWord(
            WordEntity(
                id = 1L,
                italianWord = "ciao",
                partOfSpeech = "espressione",
                meaningVi = "chào bạn"
            )
        )
        wordDao.insertSrsProgress(
            SrsProgressEntity(
                wordId = localCiaoId,
                repetitions = 2,
                intervalDays = 5,
                nextReviewAt = 1000L,
                lastReviewedAt = 500L
            )
        )
        logDao.insert(
            ReviewLogEntity(
                wordId = localCiaoId,
                reviewedAt = 500L,
                rating = 3,
                previousState = 1,
                newState = 2,
                elapsedDays = 1.0,
                scheduledDays = 5.0,
                stabilityAfter = 5.0,
                difficultyAfter = 5.0,
                exerciseType = "FLASHCARD"
            )
        )
        facetDao.upsert(
            WordFacetEntity(wordId = localCiaoId, facetKey = "MEANING", passCount = 1, isMastered = false, lastTestedAt = 500L)
        )

        val backup = BackupPayload(
            dbSchemaVersion = AppDatabase.CURRENT_VERSION,
            words = listOf(
                BackupWordRecord(
                    id = 1L, // collides with local "ciao" id=1!
                    italianWord = "grazie",
                    partOfSpeech = "espressione",
                    meaningVi = "cảm ơn"
                )
            ),
            srsProgress = listOf(
                BackupSrsProgressRecord(
                    wordId = 1L,
                    repetitions = 7,
                    intervalDays = 30,
                    nextReviewAt = 9000L,
                    lastReviewedAt = 8000L,
                    rememberCount = 7
                )
            ),
            reviewLogs = listOf(
                BackupReviewLogRecord(
                    id = 1L,
                    wordId = 1L,
                    reviewedAt = 8000L,
                    rating = 4,
                    exerciseType = "DIRECT_TYPING"
                ),
                BackupReviewLogRecord(
                    id = 2L,
                    wordId = 999L, // orphan log -> must be skipped
                    reviewedAt = 8100L,
                    rating = 3,
                    exerciseType = "FLASHCARD"
                )
            ),
            wordFacets = listOf(
                BackupWordFacetRecord(
                    wordId = 1L,
                    facetKey = "MEANING",
                    passCount = 4,
                    isMastered = true,
                    lastTestedAt = 8000L
                )
            )
        )

        val summary = backupManager.importBackup(backup, mode = RestoreMode.MERGE).getOrThrow()
        assertEquals(1, summary.insertedWordsCount)
        assertEquals(1, summary.importedReviewLogsCount)
        assertEquals(1, summary.skippedOrphanCount)

        val allWords = wordDao.getAllWordsOnce()
        assertEquals(2, allWords.size)
        val ciao = allWords.first { it.word.italianWord == "ciao" }
        val grazie = allWords.first { it.word.italianWord == "grazie" }
        assertNotEquals(ciao.word.id, grazie.word.id)

        // Verify SRS rows stayed cleanly attached to their respective words
        assertEquals(5, ciao.srsProgress.intervalDays)
        assertEquals(30, grazie.srsProgress.intervalDays)

        // Verify review logs & facets remapped properly
        val logs = logDao.getAllLogsOnce()
        assertEquals(2, logs.size)
        assertEquals(1, logs.count { it.wordId == ciao.word.id && it.reviewedAt == 500L })
        assertEquals(1, logs.count { it.wordId == grazie.word.id && it.reviewedAt == 8000L })

        val ciaoFacets = facetDao.getFacetsForWord(ciao.word.id)
        val grazieFacets = facetDao.getFacetsForWord(grazie.word.id)
        assertEquals(1, ciaoFacets.single().passCount)
        assertFalse(ciaoFacets.single().isMastered)
        assertEquals(4, grazieFacets.single().passCount)
        assertTrue(grazieFacets.single().isMastered)
    }

    @Test
    fun `MERGE resolves conflicts by normalized key, backfills blank metadata only, picks newer SRS, dedups logs, and merges facets`() = runBlocking {
        val wordDao = database.wordDao()
        val logDao = database.reviewLogDao()
        val facetDao = database.wordFacetDao()

        val localId = wordDao.insertWord(
            WordEntity(
                italianWord = "frequenza",
                article = "la",
                partOfSpeech = "sostantivo",
                meaningVi = "tần suất (bản cục bộ đầy đủ)",
                englishMeaning = "", // blank -> should backfill from backup
                nuanceNote = "Ghi chú cục bộ phong phú", // non-blank -> must NOT be overwritten
                examplesJson = "[]", // empty -> should backfill
                sensesJson = "[]",
                prepositionGuideJson = "",
                createdAt = 1_000L
            )
        )
        wordDao.insertSrsProgress(
            SrsProgressEntity(
                wordId = localId,
                repetitions = 2,
                intervalDays = 4,
                nextReviewAt = 5_000L,
                lastReviewedAt = 2_000L,
                rememberCount = 2,
                forgetCount = 0
            )
        )
        logDao.insert(
            ReviewLogEntity(
                wordId = localId,
                reviewedAt = 2_000L,
                rating = 3,
                previousState = 1,
                newState = 2,
                elapsedDays = 1.0,
                scheduledDays = 4.0,
                stabilityAfter = 4.0,
                difficultyAfter = 5.0,
                exerciseType = "FLASHCARD"
            )
        )
        facetDao.upsert(
            WordFacetEntity(
                wordId = localId,
                facetKey = "MEANING",
                passCount = 3,
                failCount = 1,
                isMastered = true,
                lastTestedAt = 2_000L
            )
        )

        val backup = BackupPayload(
            dbSchemaVersion = AppDatabase.CURRENT_VERSION,
            words = listOf(
                BackupWordRecord(
                    id = 50L,
                    italianWord = "la frequenza", // article-prefixed duplicate!
                    article = "la",
                    partOfSpeech = "sostantivo",
                    meaningVi = "tần số (khác)", // must NOT overwrite local non-blank meaningVi
                    englishMeaning = "frequency; attendance", // backfills blank local englishMeaning
                    nuanceNote = "Ghi chú ngắn", // must NOT overwrite local nuanceNote
                    examplesJson = """[{"italian":"Con alta frequenza.","vietnamese":"Với tần suất cao."}]""",
                    sensesJson = """[{"meaningVi":"tần suất"}]""",
                    prepositionGuideJson = """{"contrastTip":"di frequenza","usages":[]}""",
                    enrichmentVersion = 2
                )
            ),
            srsProgress = listOf(
                BackupSrsProgressRecord(
                    wordId = 50L,
                    repetitions = 5,
                    intervalDays = 15,
                    nextReviewAt = 90_000L,
                    lastReviewedAt = 50_000L, // strictly newer than 2_000L -> wins!
                    rememberCount = 5,
                    forgetCount = 1,
                    fsrsStability = 15.0
                )
            ),
            reviewLogs = listOf(
                // Duplicate of local log (same mapped wordId, reviewedAt, rating) -> must be skipped
                BackupReviewLogRecord(wordId = 50L, reviewedAt = 2_000L, rating = 3),
                // Distinct log -> must be inserted
                BackupReviewLogRecord(wordId = 50L, reviewedAt = 50_000L, rating = 4)
            ),
            wordFacets = listOf(
                BackupWordFacetRecord(
                    wordId = 50L,
                    facetKey = "MEANING",
                    passCount = 2, // lower than local 3 -> keep max (3)
                    failCount = 2, // higher than local 1 -> keep max (2)
                    isMastered = false, // newer lastTestedAt (50_000 > 2_000) -> wins!
                    lastTestedAt = 50_000L
                )
            )
        )

        val summary = backupManager.importBackup(backup, mode = RestoreMode.MERGE).getOrThrow()
        assertEquals(0, summary.insertedWordsCount)
        assertEquals(1, summary.updatedWordsCount)
        assertEquals(1, summary.updatedSrsCount)
        assertEquals(1, summary.importedReviewLogsCount)
        assertEquals(1, summary.mergedFacetsCount)

        val mergedWord = wordDao.getAllWordsOnce().single()
        assertEquals("tần suất (bản cục bộ đầy đủ)", mergedWord.word.meaningVi)
        assertEquals("Ghi chú cục bộ phong phú", mergedWord.word.nuanceNote)
        assertEquals("frequency; attendance", mergedWord.word.englishMeaning)
        assertTrue(mergedWord.word.examplesJson.contains("alta frequenza"))
        assertTrue(mergedWord.word.sensesJson.contains("tần suất"))
        assertTrue(mergedWord.word.prepositionGuideJson.contains("di frequenza"))
        assertEquals(2, mergedWord.word.enrichmentVersion)

        assertEquals(15, mergedWord.srsProgress.intervalDays)
        assertEquals(50_000L, mergedWord.srsProgress.lastReviewedAt)

        assertEquals(2, logDao.getAllLogsOnce().size)

        val mergedFacet = facetDao.getFacetsForWord(localId).single()
        assertEquals(3, mergedFacet.passCount)
        assertEquals(2, mergedFacet.failCount)
        assertFalse(mergedFacet.isMastered)
        assertEquals(50_000L, mergedFacet.lastTestedAt)
    }

    @Test
    fun `invalid payload fails atomically without modifying existing local database`() = runBlocking {
        val wordDao = database.wordDao()
        val id = wordDao.insertWord(
            WordEntity(italianWord = "amare", partOfSpeech = "verbo", meaningVi = "yêu")
        )
        wordDao.insertSrsProgress(SrsProgressEntity(wordId = id, nextReviewAt = 1234L))

        val invalidPayload = BackupPayload(
            dbSchemaVersion = 99,
            words = listOf(BackupWordRecord(id = 1L, italianWord = "nuovo", meaningVi = "mới"))
        )
        val result = backupManager.importBackup(invalidPayload, mode = RestoreMode.REPLACE_ALL)
        assertTrue(result.isFailure)

        val existing = wordDao.getAllWordsOnce()
        assertEquals(1, existing.size)
        assertEquals("amare", existing.single().word.italianWord)
        assertNull(existing.single().srsProgress.lastReviewedAt)
        assertEquals(0, restoredCallbackCount)
    }
}
