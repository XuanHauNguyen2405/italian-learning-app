package com.example.italianlearningapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WordEntity::class,
        VerbConjugationEntity::class,
        SrsProgressEntity::class,
        ReviewLogEntity::class,
        WordFacetEntity::class
    ],
    version = AppDatabase.CURRENT_VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun wordDao(): WordDao

    abstract fun reviewLogDao(): ReviewLogDao

    abstract fun wordFacetDao(): WordFacetDao

    companion object {
        private const val DATABASE_NAME = "italian_learning.db"
        const val CURRENT_VERSION = 10

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE srs_progress ADD COLUMN rememberCount INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE srs_progress ADD COLUMN forgetCount INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN lemma TEXT DEFAULT NULL"
                )
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN sensesJson TEXT NOT NULL DEFAULT '[]'"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN relatedWordsJson TEXT NOT NULL DEFAULT '[]'"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN prepositionGuideJson TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN enrichmentVersion INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE words SET enrichmentVersion = ${WordEntity.CURRENT_ENRICHMENT_VERSION} " +
                        "WHERE TRIM(sensesJson) != '' AND TRIM(sensesJson) != '[]' " +
                        "AND (" +
                        "(TRIM(relatedWordsJson) != '' AND TRIM(relatedWordsJson) != '[]') " +
                        "OR TRIM(prepositionGuideJson) != ''" +
                        ")"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN genderFormsJson TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE srs_progress ADD COLUMN fsrsStability REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE srs_progress ADD COLUMN fsrsDifficulty REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE srs_progress ADD COLUMN fsrsState INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE srs_progress ADD COLUMN lapses INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE srs_progress SET " +
                        "fsrsStability = MAX(CAST(intervalDays AS REAL), 0.5), " +
                        "fsrsDifficulty = MIN(10.0, MAX(1.0, 11.0 - (easeFactor - 1.3) * 4.0)), " +
                        "fsrsState = 2, " +
                        "lapses = forgetCount " +
                        "WHERE repetitions > 0 OR intervalDays > 0"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `review_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `wordId` INTEGER NOT NULL,
                        `reviewedAt` INTEGER NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `previousState` INTEGER NOT NULL,
                        `newState` INTEGER NOT NULL,
                        `elapsedDays` REAL NOT NULL,
                        `scheduledDays` REAL NOT NULL,
                        `stabilityAfter` REAL NOT NULL,
                        `difficultyAfter` REAL NOT NULL,
                        `exerciseType` TEXT NOT NULL,
                        FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_review_logs_wordId` ON `review_logs` (`wordId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_review_logs_reviewedAt` ON `review_logs` (`reviewedAt`)"
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE words ADD COLUMN englishMeaning TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `word_facets` (
                        `wordId` INTEGER NOT NULL,
                        `facetKey` TEXT NOT NULL,
                        `passCount` INTEGER NOT NULL DEFAULT 0,
                        `failCount` INTEGER NOT NULL DEFAULT 0,
                        `isMastered` INTEGER NOT NULL DEFAULT 0,
                        `lastTestedAt` INTEGER,
                        PRIMARY KEY(`wordId`, `facetKey`),
                        FOREIGN KEY(`wordId`) REFERENCES `words`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_word_facets_wordId` ON `word_facets` (`wordId`)"
                )
            }
        }

        /**
         * Complete, strictly non-destructive migration chain from schema v1 through [CURRENT_VERSION].
         * NEVER add fallbackToDestructiveMigration() — every future schema bump must append an
         * explicit additive Migration(CURRENT_VERSION, CURRENT_VERSION + 1) here.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10
        )

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { db ->
                        instance = db
                    }
            }
        }
    }
}
