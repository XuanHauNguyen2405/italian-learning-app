package com.example.italianlearningapp.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Headless Robolectric SQLite integration tests executing the real sequential Room migration chain
 * (v1 -> v2 -> v3 -> v4 -> v5 -> v6 -> v7) against populated SQLite databases and verifying both
 * Room's v7 schema integrity check and full data preservation.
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
    fun migrateV1ToV7PreservesSeededDataAndDefaults() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "m17.db"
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

            // 2. Open with Room using ALL_MIGRATIONS (executes 1->2->3->4->5->6->7 + Room schema validation)
            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()

            try {
                // Verify SQLite user_version reached 7
                val userVersion = migratedDb.openHelper.readableDatabase
                    .query("PRAGMA user_version")
                    .use { cursor ->
                        cursor.moveToFirst()
                        cursor.getInt(0)
                    }
                assertEquals(AppDatabase.CURRENT_VERSION, userVersion)

                // 3. Query through Room DAO and assert all data survived intact with valid v7 defaults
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
                // Newly added columns from v2..v7 migrations
                assertNull(parlare.word.lemma)
                assertEquals("[]", parlare.word.sensesJson)
                assertEquals("[]", parlare.word.relatedWordsJson)
                assertEquals("", parlare.word.prepositionGuideJson)
                assertEquals("", parlare.word.genderFormsJson)
                assertEquals(0, parlare.word.enrichmentVersion)

                // SRS progress preserved + v1->v2 counters defaulted to 0
                assertEquals(4, parlare.srsProgress.repetitions)
                assertEquals(2.65f, parlare.srsProgress.easeFactor, 0.0001f)
                assertEquals(14, parlare.srsProgress.intervalDays)
                assertEquals(nextReviewAt1, parlare.srsProgress.nextReviewAt)
                assertEquals(lastReviewedAt1, parlare.srsProgress.lastReviewedAt)
                assertEquals(0, parlare.srsProgress.rememberCount)
                assertEquals(0, parlare.srsProgress.forgetCount)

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
                assertEquals(0, abitudine.srsProgress.rememberCount)
                assertEquals(0, abitudine.srsProgress.forgetCount)
                assertNull(abitudine.verbConjugation)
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
