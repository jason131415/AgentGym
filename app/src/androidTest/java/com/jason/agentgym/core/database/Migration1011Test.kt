package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migration 10 -> 11 (AG-BEG-02): `question_option` gains the nullable
 * `misconception` column. Builds a real v10 database (current Room schema with
 * the column removed, exactly as v10 shipped it), reopens with
 * [MIGRATION_10_11] and verifies the version bump, row preservation and the
 * new column being writable.
 */
@RunWith(AndroidJUnit4::class)
class Migration1011Test {
    private val context: android.content.Context = ApplicationProvider.getApplicationContext()
    private val name = "migration_1011.db"

    @Test
    fun v10UpgradeAddsMisconceptionColumnAndPreservesRows() = runBlocking {
        context.deleteDatabase(name)
        // 1. Seed a CURRENT-schema (v11) database with one migrated-shape row set.
        val seed = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        seed.useWriterConnection { c ->
            // Parent question row first: question_option.questionId has a FK to question.
            c.usePrepared(
                "INSERT INTO question (id, type, difficulty, scenarioContext, stem, explanation, reviewStatus, " +
                    "reviewedBy, version, shuffleOptions, estimatedSeconds, assessmentKey) " +
                    "VALUES ('fixture-q', 'single_choice', 'easy', NULL, '题干', '解析', 'reviewed', NULL, 1, 0, 60, 'fixture-q')",
            ) { it.step() }
            c.usePrepared(
                "INSERT INTO question_option (questionId, optionId, orderIndex, text, isCorrect, misconception) " +
                    "VALUES ('fixture-q', 'b', 0, '正确项', 1, NULL)",
            ) { it.step() }
            c.usePrepared(
                "INSERT INTO question_option (questionId, optionId, orderIndex, text, isCorrect, misconception) " +
                    "VALUES ('fixture-q', 'a', 1, '干扰项', 0, '把预设动作当成了自主决策')",
            ) { it.step() }
        }
        seed.close()

        // 2. Rewind question_option to its exact v10 shape and stamp user_version=10.
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(name).path,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { db ->
            db.execSQL(
                "CREATE TABLE `question_option_v10` (`questionId` TEXT NOT NULL, `optionId` TEXT NOT NULL, " +
                    "`orderIndex` INTEGER NOT NULL, `text` TEXT NOT NULL, `isCorrect` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`questionId`, `optionId`), " +
                    "FOREIGN KEY(`questionId`) REFERENCES `question`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "INSERT INTO `question_option_v10` (`questionId`, `optionId`, `orderIndex`, `text`, `isCorrect`) " +
                    "SELECT `questionId`, `optionId`, `orderIndex`, `text`, `isCorrect` FROM `question_option`",
            )
            db.execSQL("DROP TABLE `question_option`")
            db.execSQL("ALTER TABLE `question_option_v10` RENAME TO `question_option`")
            db.version = 10
            db.rawQuery("PRAGMA table_info(question_option)", null).use { c ->
                val names = mutableListOf<String>()
                while (c.moveToNext()) names += c.getString(1)
                assertEquals(5, names.size)
                assertTrue(!names.contains("misconception"))
            }
        }

        // 3. Reopen with Room + MIGRATION_10_11 and verify.
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_10_11)
            .build()
        try {
            db.useWriterConnection { c ->
                c.usePrepared("PRAGMA user_version") { it.step(); assertEquals(11, it.getLong(0).toInt()) }
                c.usePrepared(
                    "SELECT optionId, isCorrect, COALESCE(misconception, '<null>') " +
                        "FROM question_option ORDER BY orderIndex",
                ) { cursor ->
                    // v10 rows carry no misconception data; the migration only
                    // adds the column (NULL for every pre-existing row).
                    cursor.step()
                    assertEquals("b", cursor.getText(0)); assertEquals(1L, cursor.getLong(1)); assertEquals("<null>", cursor.getText(2))
                    cursor.step()
                    assertEquals("a", cursor.getText(0)); assertEquals(0L, cursor.getLong(1)); assertEquals("<null>", cursor.getText(2))
                }
                // The migrated column is writable.
                c.usePrepared("UPDATE question_option SET misconception = '更新后的误解说明' WHERE optionId = 'a'") { it.step() }
                c.usePrepared("SELECT misconception FROM question_option WHERE optionId = 'a'") { cursor ->
                    cursor.step(); assertEquals("更新后的误解说明", cursor.getText(0))
                }
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
