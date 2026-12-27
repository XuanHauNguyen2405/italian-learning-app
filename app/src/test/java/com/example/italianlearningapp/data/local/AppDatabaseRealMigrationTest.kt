package com.example.italianlearningapp.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.italianlearningapp.domain.FsrsState
import com.example.italianlearningapp.domain.ReviewRating
import com.example.italianlearningapp.domain.SrsScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Headless Robolectric SQLite integration tests executing the real sequential Room migration chain
 * (v1 -> ... -> v9) against populated SQLite databases and verifying Room's v9 schema integrity,
 * full data preservation, FSRS-6 backfill accuracy, and review_logs persistence + CASCADE delete.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseRealMigrationTest {

    private val createdDbNames = mutableListOf<String>()

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        createdDbNames.forEach { context.deleteDatabase(it) }
        createdDbNames.clear()
    }

    @Test
    fun migrateV1ToV9PreservesSeededDataBackfillsFsrsAndCreatesReviewLogs() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "m19.db"
            createdDbNames += dbName

            val createdAt1 = 1_700_000_000_000L
            val nextReviewAt1 = 1_701_209_600_000L
            val lastReviewedAt1 = 1_700_000_500_000L
            val createdAt2 = 1_700_000_100_000L
            val nextReviewAt2 = 1_700_518_400_000L
            val examplesJson1 =
                """[{"italian":"Parliamo di musica.","vietnamese":"Chúng ta nói về âm nhạc."}]"""
            val tensesJson1 =
                """{"Presente":["parlo","parli","parla","parliamo","parlate","parlano"]}"""

            // 1. Create and populate a real historical v1 SQLite database
            openRawSqliteDatabase(context, dbName, version = 1) { db ->
                createV1Schema(db)
                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, createdAt)
                    VALUES (1, 'parlare', NULL, 'verbo', 'A1', 'nói chuyện', 'Đi với giới từ di / con', ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(examplesJson1, createdAt1)
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt)
                    VALUES (1, 4, 2.65, 14, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(nextReviewAt1, lastReviewedAt1)
                )
                db.execSQL(
                    """
                    INSERT INTO verb_conjugations (wordId, verbGroup, auxiliaryVerb, pastParticiple, isIrregular, tensesJson)
                    VALUES (1, '-are', 'avere', 'parlato', 0, ?)
                    """.trimIndent(),
                    arrayOf<Any>(tensesJson1)
                )

                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, createdAt)
                    VALUES (2, 'abitudine', 'l''', 'sostantivo', 'B1', 'thói quen', 'Danh từ giống cái', '[]', ?)
                    """.trimIndent(),
                    arrayOf<Any>(createdAt2)
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt)
                    VALUES (2, 2, 2.3, 6, ?, NULL)
                    """.trimIndent(),
                    arrayOf<Any>(nextReviewAt2)
                )
            }

            // 2. Open with Room using ALL_MIGRATIONS (executes 1->2->3->4->5->6->7->8 + Room schema validation)
            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()

            try {
                // Verify SQLite user_version reached 8
                val userVersion = migratedDb.openHelper.readableDatabase
                    .query("PRAGMA user_version")
                    .use { cursor ->
                        cursor.moveToFirst()
                        cursor.getInt(0)
                    }
                assertEquals(AppDatabase.CURRENT_VERSION, userVersion)

                // 3. Query through Room DAO and assert all data survived intact with backfilled v8 FSRS fields
                val allWords = migratedDb.wordDao().getAllWordsOnce().associateBy { it.word.id }
                assertEquals(2, allWords.size)

                val parlare = allWords[1L]
                assertNotNull(parlare)
                parlare!!
                assertEquals("parlare", parlare.word.italianWord)
                assertNull(parlare.word.article)
                assertEquals("verbo", parlare.word.partOfSpeech)
                assertEquals("A1", parlare.word.cefrLevel)
                assertEquals("nói chuyện", parlare.word.meaningVi)
                assertEquals("Đi với giới từ di / con", parlare.word.nuanceNote)
                assertEquals(examplesJson1, parlare.word.examplesJson)
                assertEquals(createdAt1, parlare.word.createdAt)
                // Newly added columns from v2..v8 migrations
                assertNull(parlare.word.lemma)
                assertEquals("[]", parlare.word.sensesJson)
                assertEquals("[]", parlare.word.relatedWordsJson)
                assertEquals("", parlare.word.prepositionGuideJson)
                assertEquals("", parlare.word.genderFormsJson)
                assertEquals(0, parlare.word.enrichmentVersion)

                // SRS progress preserved + v7->v8 FSRS backfill applied cleanly
                assertEquals(4, parlare.srsProgress.repetitions)
                assertEquals(2.65f, parlare.srsProgress.easeFactor, 0.0001f)
                assertEquals(14, parlare.srsProgress.intervalDays)
                assertEquals(nextReviewAt1, parlare.srsProgress.nextReviewAt)
                assertEquals(lastReviewedAt1, parlare.srsProgress.lastReviewedAt)
                assertEquals(0, parlare.srsProgress.rememberCount)
                assertEquals(0, parlare.srsProgress.forgetCount)
                assertEquals(14.0, parlare.srsProgress.fsrsStability, 1e-4)
                assertEquals(5.6, parlare.srsProgress.fsrsDifficulty, 1e-2)
                assertEquals(FsrsState.REVIEW, parlare.srsProgress.fsrsState)
                assertEquals(0, parlare.srsProgress.lapses)

                // Verb conjugation preserved intact
                val conjugation = parlare.verbConjugation
                assertNotNull(conjugation)
                conjugation!!
                assertEquals("-are", conjugation.verbGroup)
                assertEquals("avere", conjugation.auxiliaryVerb)
                assertEquals("parlato", conjugation.pastParticiple)
                assertFalse(conjugation.isIrregular)
                assertEquals(tensesJson1, conjugation.tensesJson)

                // Second word (noun with elided article and null lastReviewedAt)
                val abitudine = allWords[2L]
                assertNotNull(abitudine)
                abitudine!!
                assertEquals("abitudine", abitudine.word.italianWord)
                assertEquals("l'", abitudine.word.article)
                assertEquals("sostantivo", abitudine.word.partOfSpeech)
                assertEquals("thói quen", abitudine.word.meaningVi)
                assertEquals(2, abitudine.srsProgress.repetitions)
                assertEquals(2.3f, abitudine.srsProgress.easeFactor, 0.0001f)
                assertEquals(6, abitudine.srsProgress.intervalDays)
                assertEquals(nextReviewAt2, abitudine.srsProgress.nextReviewAt)
                assertNull(abitudine.srsProgress.lastReviewedAt)
                assertEquals(6.0, abitudine.srsProgress.fsrsStability, 1e-4)
                assertEquals(7.0, abitudine.srsProgress.fsrsDifficulty, 1e-2)
                assertEquals(FsrsState.REVIEW, abitudine.srsProgress.fsrsState)
                assertNull(abitudine.verbConjugation)

                // Verify migrated cards schedule valid next FSRS-6 reviews
                val nextParlare = SrsScheduler.schedule(
                    progress = parlare.srsProgress,
                    rating = ReviewRating.GOOD,
                    now = nextReviewAt1
                )
                assertEquals(FsrsState.REVIEW, nextParlare.fsrsState)
                assertTrue(nextParlare.fsrsStability > 14.0)
                assertTrue(nextParlare.intervalDays > 14)

                val nextAbitudine = SrsScheduler.schedule(
                    progress = abitudine.srsProgress,
                    rating = ReviewRating.GOOD,
                    now = nextReviewAt2
                )
                assertEquals(FsrsState.REVIEW, nextAbitudine.fsrsState)
                assertTrue(nextAbitudine.fsrsStability > 6.0)
                assertTrue(nextAbitudine.intervalDays > 6)

                // Verify v9 review_logs table works cleanly after full v1->v9 migration
                val insertedLogId = migratedDb.reviewLogDao().insert(
                    ReviewLogEntity(
                        wordId = 1L,
                        reviewedAt = nextReviewAt1,
                        rating = ReviewRating.GOOD.grade,
                        previousState = FsrsState.REVIEW,
                        newState = nextParlare.fsrsState,
                        elapsedDays = 14.0,
                        scheduledDays = nextParlare.intervalDays.toDouble(),
                        stabilityAfter = nextParlare.fsrsStability,
                        difficultyAfter = nextParlare.fsrsDifficulty,
                        exerciseType = ExerciseTypeKey.FLASHCARD
                    )
                )
                assertTrue(insertedLogId > 0L)
                val logs = migratedDb.reviewLogDao().observeAllLogs().first()
                assertEquals(1, logs.size)
                assertEquals(1L, logs.first().wordId)
            } finally {
                migratedDb.close()
            }
        }

    @Test
    fun migrateV5ToV7BackfillsEnrichmentVersion() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "m57.db"
            createdDbNames += dbName

            openRawSqliteDatabase(context, dbName, version = 5) { db ->
                createV1Schema(db)
                AppDatabase.MIGRATION_1_2.migrate(db)
                AppDatabase.MIGRATION_2_3.migrate(db)
                AppDatabase.MIGRATION_3_4.migrate(db)
                AppDatabase.MIGRATION_4_5.migrate(db)

                // Enriched word (has sensesJson + relatedWordsJson) -> should backfill to CURRENT_ENRICHMENT_VERSION
                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, lemma, sensesJson, relatedWordsJson, prepositionGuideJson, createdAt)
                    VALUES (10, 'rendersi', NULL, 'verbo', 'B2', 'trở nên', '', '[]', 'rendere', '[{"partOfSpeech":"verbo","meaningVi":"trở nên"}]', '[{"word":"rendere","relation":"root"}]', '', 1700000000000)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt, rememberCount, forgetCount)
                    VALUES (10, 3, 2.5, 7, 1700600000000, 1700000000000, 5, 1)
                    """.trimIndent()
                )

                // Unenriched word (empty sensesJson) -> should stay enrichmentVersion = 0
                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, lemma, sensesJson, relatedWordsJson, prepositionGuideJson, createdAt)
                    VALUES (11, 'magari', NULL, 'avverbio', 'B1', 'giá như', '', '[]', NULL, '[]', '[]', '', 1700000001000)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt, rememberCount, forgetCount)
                    VALUES (11, 1, 2.4, 1, 1700086400000, NULL, 1, 2)
                    """.trimIndent()
                )
            }

            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()

            try {
                val words = migratedDb.wordDao().getAllWordsOnce().associateBy { it.word.id }
                val rendersi = words[10L]!!
                val magari = words[11L]!!

                assertEquals(WordEntity.CURRENT_ENRICHMENT_VERSION, rendersi.word.enrichmentVersion)
                assertEquals("", rendersi.word.genderFormsJson)
                assertEquals(5, rendersi.srsProgress.rememberCount)
                assertEquals(1, rendersi.srsProgress.forgetCount)

                assertEquals(0, magari.word.enrichmentVersion)
                assertEquals("", magari.word.genderFormsJson)
                assertEquals(1, magari.srsProgress.rememberCount)
                assertEquals(2, magari.srsProgress.forgetCount)
                assertEquals(1.0, magari.srsProgress.fsrsStability, 1e-4)
                assertEquals(FsrsState.REVIEW, magari.srsProgress.fsrsState)
                assertEquals(2, magari.srsProgress.lapses)
            } finally {
                migratedDb.close()
            }
        }

    @Test
    fun migrateV7ToV8BackfillsReviewedAndKeepsNewCardsFresh() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "m78.db"
            createdDbNames += dbName

            val now = 1_700_000_000_000L
            openRawSqliteDatabase(context, dbName, version = 7) { db ->
                createV1Schema(db)
                AppDatabase.MIGRATION_1_2.migrate(db)
                AppDatabase.MIGRATION_2_3.migrate(db)
                AppDatabase.MIGRATION_3_4.migrate(db)
                AppDatabase.MIGRATION_4_5.migrate(db)
                AppDatabase.MIGRATION_5_6.migrate(db)
                AppDatabase.MIGRATION_6_7.migrate(db)

                // Reviewed card (easeFactor 1.3 -> difficulty clamped to 10.0, lapses == forgetCount == 3)
                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, lemma, sensesJson, relatedWordsJson, prepositionGuideJson, enrichmentVersion, genderFormsJson, createdAt)
                    VALUES (20, 'ostinato', NULL, 'aggettivo', 'B2', 'bướng bỉnh', '', '[]', NULL, '[]', '[]', '', 0, '', ?)
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt, rememberCount, forgetCount)
                    VALUES (20, 3, 1.3, 10, ?, ?, 4, 3)
                    """.trimIndent(),
                    arrayOf<Any>(now, now - 10L * SrsScheduler.ONE_DAY_MS)
                )

                // Brand-new unreviewed card (repetitions = 0, intervalDays = 0 -> stays NEW with 0.0 stability/difficulty)
                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, lemma, sensesJson, relatedWordsJson, prepositionGuideJson, enrichmentVersion, genderFormsJson, createdAt)
                    VALUES (21, 'sfumatura', 'la', 'sostantivo', 'B2', 'sắc thái', '', '[]', NULL, '[]', '[]', '', 0, '', ?)
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt, rememberCount, forgetCount)
                    VALUES (21, 0, 2.5, 0, ?, NULL, 0, 0)
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
            }

            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()

            try {
                val words = migratedDb.wordDao().getAllWordsOnce().associateBy { it.word.id }
                val ostinato = words[20L]!!
                val sfumatura = words[21L]!!

                assertEquals(10.0, ostinato.srsProgress.fsrsStability, 1e-4)
                assertEquals(10.0, ostinato.srsProgress.fsrsDifficulty, 1e-4)
                assertEquals(FsrsState.REVIEW, ostinato.srsProgress.fsrsState)
                assertEquals(3, ostinato.srsProgress.lapses)

                assertEquals(0.0, sfumatura.srsProgress.fsrsStability, 1e-9)
                assertEquals(0.0, sfumatura.srsProgress.fsrsDifficulty, 1e-9)
                assertEquals(FsrsState.NEW, sfumatura.srsProgress.fsrsState)
                assertEquals(0, sfumatura.srsProgress.lapses)

                // Both cards produce valid next FSRS-6 reviews
                val nextOstinato = SrsScheduler.schedule(ostinato.srsProgress, ReviewRating.AGAIN, now)
                assertEquals(FsrsState.RELEARNING, nextOstinato.fsrsState)
                assertEquals(4, nextOstinato.lapses)
                assertTrue(SrsScheduler.isLeech(nextOstinato))

                val nextSfumatura = SrsScheduler.schedule(sfumatura.srsProgress, ReviewRating.GOOD, now)
                assertEquals(FsrsState.REVIEW, nextSfumatura.fsrsState)
                assertEquals(SrsScheduler.initialStability(ReviewRating.GOOD), nextSfumatura.fsrsStability, 1e-6)
                assertTrue(nextSfumatura.intervalDays >= 1)
            } finally {
                migratedDb.close()
            }
        }

    @Test
    fun migrateV8ToV9CreatesReviewLogsWithCascadeDelete() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "m89.db"
            createdDbNames += dbName

            val now = 1_700_000_000_000L
            openRawSqliteDatabase(context, dbName, version = 8) { db ->
                createV1Schema(db)
                AppDatabase.MIGRATION_1_2.migrate(db)
                AppDatabase.MIGRATION_2_3.migrate(db)
                AppDatabase.MIGRATION_3_4.migrate(db)
                AppDatabase.MIGRATION_4_5.migrate(db)
                AppDatabase.MIGRATION_5_6.migrate(db)
                AppDatabase.MIGRATION_6_7.migrate(db)
                AppDatabase.MIGRATION_7_8.migrate(db)

                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, lemma, sensesJson, relatedWordsJson, prepositionGuideJson, enrichmentVersion, genderFormsJson, createdAt)
                    VALUES (30, 'fiducia', 'la', 'sostantivo', 'B1', 'niềm tin', '', '[]', NULL, '[]', '[]', '', 0, '', ?)
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt, rememberCount, forgetCount, fsrsStability, fsrsDifficulty, fsrsState, lapses)
                    VALUES (30, 3, 2.5, 8, ?, ?, 3, 0, 8.0, 5.0, 2, 0)
                    """.trimIndent(),
                    arrayOf<Any>(now, now - 8L * SrsScheduler.ONE_DAY_MS)
                )
            }

            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()

            try {
                // Existing v8 data survived untouched
                val savedWord = migratedDb.wordDao().getAllWordsOnce().single()
                assertEquals(30L, savedWord.word.id)
                assertEquals("fiducia", savedWord.word.italianWord)
                assertEquals(8.0, savedWord.srsProgress.fsrsStability, 1e-6)
                assertEquals(FsrsState.REVIEW, savedWord.srsProgress.fsrsState)

                // Insert two logs, verify observeLogsSince & deleteById
                val oldLogId = migratedDb.reviewLogDao().insert(
                    ReviewLogEntity(
                        wordId = 30L,
                        reviewedAt = now - 10L * SrsScheduler.ONE_DAY_MS,
                        rating = ReviewRating.GOOD.grade,
                        previousState = FsrsState.REVIEW,
                        newState = FsrsState.REVIEW,
                        elapsedDays = 4.0,
                        scheduledDays = 8.0,
                        stabilityAfter = 8.0,
                        difficultyAfter = 5.0,
                        exerciseType = ExerciseTypeKey.CLOZE_TYPING
                    )
                )
                val recentLogId = migratedDb.reviewLogDao().insert(
                    ReviewLogEntity(
                        wordId = 30L,
                        reviewedAt = now,
                        rating = ReviewRating.EASY.grade,
                        previousState = FsrsState.REVIEW,
                        newState = FsrsState.REVIEW,
                        elapsedDays = 8.0,
                        scheduledDays = 20.0,
                        stabilityAfter = 20.0,
                        difficultyAfter = 4.5,
                        exerciseType = ExerciseTypeKey.FLASHCARD
                    )
                )

                assertEquals(2, migratedDb.reviewLogDao().observeAllLogs().first().size)
                assertEquals(
                    listOf(recentLogId),
                    migratedDb.reviewLogDao().observeLogsSince(now - SrsScheduler.ONE_DAY_MS).first().map { it.id }
                )

                // Explicit deleteById removes only the specified row (Atomic Undo path)
                migratedDb.reviewLogDao().deleteById(oldLogId)
                assertEquals(
                    listOf(recentLogId),
                    migratedDb.reviewLogDao().observeAllLogs().first().map { it.id }
                )

                // Deleting the parent word triggers ForeignKey.CASCADE on review_logs
                migratedDb.wordDao().deleteWordById(30L)
                assertTrue(migratedDb.wordDao().getAllWordsOnce().isEmpty())
                assertTrue(migratedDb.reviewLogDao().observeAllLogs().first().isEmpty())
            } finally {
                migratedDb.close()
            }
        }

    @Test
    fun migrateV9ToV10AddsEnglishMeaningAndWordFacetsWithCascadeDelete() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "m910.db"
            createdDbNames += dbName

            val now = 1_700_000_000_000L
            openRawSqliteDatabase(context, dbName, version = 9) { db ->
                createV1Schema(db)
                AppDatabase.MIGRATION_1_2.migrate(db)
                AppDatabase.MIGRATION_2_3.migrate(db)
                AppDatabase.MIGRATION_3_4.migrate(db)
                AppDatabase.MIGRATION_4_5.migrate(db)
                AppDatabase.MIGRATION_5_6.migrate(db)
                AppDatabase.MIGRATION_6_7.migrate(db)
                AppDatabase.MIGRATION_7_8.migrate(db)
                AppDatabase.MIGRATION_8_9.migrate(db)

                db.execSQL(
                    """
                    INSERT INTO words (id, italianWord, article, partOfSpeech, cefrLevel, meaningVi, nuanceNote, examplesJson, lemma, sensesJson, relatedWordsJson, prepositionGuideJson, enrichmentVersion, genderFormsJson, createdAt)
                    VALUES (40, 'spesa', 'la', 'sostantivo', 'B1', 'chi phí', '', '[]', NULL, '[]', '[]', '', 1, '', ?)
                    """.trimIndent(),
                    arrayOf<Any>(now)
                )
                db.execSQL(
                    """
                    INSERT INTO srs_progress (wordId, repetitions, easeFactor, intervalDays, nextReviewAt, lastReviewedAt, rememberCount, forgetCount, fsrsStability, fsrsDifficulty, fsrsState, lapses)
                    VALUES (40, 4, 2.5, 14, ?, ?, 4, 0, 14.0, 4.8, 2, 0)
                    """.trimIndent(),
                    arrayOf<Any>(now, now - 14L * SrsScheduler.ONE_DAY_MS)
                )
                db.execSQL(
                    """
                    INSERT INTO review_logs (wordId, reviewedAt, rating, previousState, newState, elapsedDays, scheduledDays, stabilityAfter, difficultyAfter, exerciseType)
                    VALUES (40, ?, 3, 2, 2, 7.0, 14.0, 14.0, 4.8, 'FLASHCARD')
                    """.trimIndent(),
                    arrayOf<Any>(now - 14L * SrsScheduler.ONE_DAY_MS)
                )
            }

            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()

            try {
                val savedWord = migratedDb.wordDao().getAllWordsOnce().single()
                assertEquals(40L, savedWord.word.id)
                assertEquals("spesa", savedWord.word.italianWord)
                assertEquals("", savedWord.word.englishMeaning)
                assertEquals(14.0, savedWord.srsProgress.fsrsStability, 1e-6)
                assertEquals(1, migratedDb.reviewLogDao().observeAllLogs().first().size)

                // Upsert & read word_facets
                migratedDb.wordFacetDao().upsert(
                    WordFacetEntity(
                        wordId = 40L,
                        facetKey = "MEANING",
                        passCount = 2,
                        failCount = 0,
                        isMastered = true,
                        lastTestedAt = now
                    )
                )
                assertEquals(1, migratedDb.wordFacetDao().countFacets())
                assertTrue(migratedDb.wordFacetDao().getFacetsForWord(40L).single().isMastered)

                // Deleting parent word cascades to both word_facets and review_logs
                migratedDb.wordDao().deleteWordById(40L)
                assertTrue(migratedDb.wordDao().getAllWordsOnce().isEmpty())
                assertTrue(migratedDb.wordFacetDao().getFacetsForWord(40L).isEmpty())
                assertTrue(migratedDb.reviewLogDao().observeAllLogs().first().isEmpty())
            } finally {
                migratedDb.close()
            }
        }

    private fun openRawSqliteDatabase(
        context: Context,
        dbName: String,
        version: Int,
        onCreate: (SupportSQLiteDatabase) -> Unit
    ) {
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        onCreate(db)
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) = Unit
                }
            )
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.use { /* triggers onCreate */ }
        helper.close()
    }

    private fun createV1Schema(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `words` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `italianWord` TEXT NOT NULL,
                `article` TEXT,
                `partOfSpeech` TEXT NOT NULL,
                `cefrLevel` TEXT NOT NULL,
                `meaningVi` TEXT NOT NULL,
                `nuanceNote` TEXT NOT NULL,
                `examplesJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_words_italianWord` ON `words` (`italianWord`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_words_meaningVi` ON `words` (`meaningVi`)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `verb_conjugations` (
                `wordId` INTEGER NOT NULL,
                `verbGroup` TEXT NOT NULL,
                `auxiliaryVerb` TEXT NOT NULL,
                `pastParticiple` TEXT NOT NULL,
                `isIrregular` INTEGER NOT NULL,
                `tensesJson` TEXT NOT NULL,
                PRIMARY KEY(`wordId`),
                FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `srs_progress` (
                `wordId` INTEGER NOT NULL,
                `repetitions` INTEGER NOT NULL,
                `easeFactor` REAL NOT NULL,
                `intervalDays` INTEGER NOT NULL,
                `nextReviewAt` INTEGER NOT NULL,
                `lastReviewedAt` INTEGER,
                PRIMARY KEY(`wordId`),
                FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_srs_progress_nextReviewAt` ON `srs_progress` (`nextReviewAt`)"
        )
    }
}
