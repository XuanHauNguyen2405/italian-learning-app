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
        SrsProgressEntity::class
    ],
    version = AppDatabase.CURRENT_VERSION,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun wordDao(): WordDao

    companion object {
        private const val DATABASE_NAME = "italian_learning.db"
        const val CURRENT_VERSION = 7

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
            MIGRATION_6_7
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
