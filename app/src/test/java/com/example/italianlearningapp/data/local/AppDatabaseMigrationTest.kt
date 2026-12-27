package com.example.italianlearningapp.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AppDatabaseMigrationTest {

    @Test
    fun `CURRENT_VERSION matches last registered migration endVersion`() {
        assertEquals(10, AppDatabase.CURRENT_VERSION)
        assertEquals(1, AppDatabase.ALL_MIGRATIONS.first().startVersion)
        assertEquals(AppDatabase.CURRENT_VERSION, AppDatabase.ALL_MIGRATIONS.last().endVersion)
    }

    @Test
    fun `ALL_MIGRATIONS forms an unbroken contiguous chain from version 1 to CURRENT_VERSION`() {
        val migrations = AppDatabase.ALL_MIGRATIONS
        assertEquals(AppDatabase.CURRENT_VERSION - 1, migrations.size)

        var expectedStart = 1
        for (migration in migrations) {
            assertEquals(expectedStart, migration.startVersion)
            assertEquals(expectedStart + 1, migration.endVersion)
            expectedStart++
        }
        assertEquals(AppDatabase.CURRENT_VERSION, expectedStart)
    }

    @Test
    fun `every registered Migration executes strictly non-destructive SQL`() {
        val executedSql = mutableListOf<String>()
        val recordingDb = createRecordingSqliteDatabase(executedSql)

        for (migration in AppDatabase.ALL_MIGRATIONS) {
            val beforeCount = executedSql.size
            migration.migrate(recordingDb)
            assertTrue(
                "Migration ${migration.startVersion}->${migration.endVersion} must execute at least one SQL statement",
                executedSql.size > beforeCount
            )
        }

        val forbiddenPatterns = listOf("DROP TABLE", "DELETE FROM", "TRUNCATE")
        for (sql in executedSql) {
            val upper = sql.uppercase()
            for (forbidden in forbiddenPatterns) {
                assertFalse(
                    "Destructive SQL '$forbidden' is forbidden in migrations, found: $sql",
                    upper.contains(forbidden)
                )
            }
        }

        // Verify all expected additive columns are present in the executed migration statements
        assertTrue(executedSql.any { it.contains("ADD COLUMN rememberCount") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN forgetCount") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN lemma") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN sensesJson") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN relatedWordsJson") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN prepositionGuideJson") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN enrichmentVersion") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN genderFormsJson") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN fsrsStability") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN fsrsDifficulty") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN fsrsState") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN lapses") })
        assertTrue(executedSql.any { it.contains("UPDATE srs_progress SET") })
        assertTrue(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS `review_logs`") })
        assertTrue(executedSql.any { it.contains("index_review_logs_wordId") })
        assertTrue(executedSql.any { it.contains("index_review_logs_reviewedAt") })
        assertTrue(executedSql.any { it.contains("ADD COLUMN englishMeaning") })
        assertTrue(executedSql.any { it.contains("CREATE TABLE IF NOT EXISTS `word_facets`") })
        assertTrue(executedSql.any { it.contains("index_word_facets_wordId") })
    }

    private fun createRecordingSqliteDatabase(
        executedSql: MutableList<String>
    ): SupportSQLiteDatabase {
        return Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                val sql = args[0] as? String
                if (sql != null) {
                    executedSql += sql
                }
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase
    }
}
