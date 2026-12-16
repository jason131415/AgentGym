package com.jason.agentgym.core.database

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.data.content.dao.ContentDao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TEMP INFRA (v1) -> formal content schema (v2) -> user learning schema (v3)
 * -> practice schema (v4) -> review schema (v5) -> mastery schema (v6) ->
 * chapter test schema (v7) -> random practice schema (v8) -> learning tools
 * schema (v9) migration test (P5-02B §20: chain updated to v9).
 *
 * Builds a real v1 database exactly as P1-01 shipped it (single
 * `temp_infra_meta` table with a seeded row) — created with the raw SQLite
 * framework so the test never depends on a Room3 `_Impl` for the legacy schema —
 * then reopens the SAME file with [AppDatabase] + [MIGRATION_1_2] +
 * [MIGRATION_2_3] + [MIGRATION_3_4] + [MIGRATION_4_5] + [MIGRATION_5_6] +
 * [MIGRATION_6_7] + [MIGRATION_7_8] + [MIGRATION_8_9] and verifies:
 *  - the placeholder table is gone;
 *  - all 16 content tables exist (incl. chapter_test_question);
 *  - the user-owned tables (P1-04 / P2-01 / P2-02 / P4-01 / P5-02B) exist with
 *    no content FK (practice_session / user_answer / review_schedule /
 *    chapter_test_attempt / chapter_test_answer / user_knowledge_favorite /
 *    user_block_note / user_block_highlight);
 *  - no half-written / stale rows survive.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null

    private val dbName = "migration_test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun migrateFromV1TempInfraToV2ContentSchema() = runBlocking {
        // ---- 1. Build the P1-01 v1 database and seed a row (raw SQLite) ----
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(DB_VERSION_V1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS temp_infra_meta (" +
                                "id INTEGER NOT NULL PRIMARY KEY, " +
                                "note TEXT NOT NULL)",
                        )
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                },
            )
            .build()
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(config)
        val v1 = helper.writableDatabase
        v1.execSQL("INSERT INTO temp_infra_meta (id, note) VALUES (0, 'seed row from v1')")
        v1.close()
        helper.close()

        // ---- 2. Reopen the same file with all migrations (v1 -> v7) ----
        val v2 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10, MIGRATION_10_11,
            )
            .build()
        db = v2
        val dao: ContentDao = v2.contentDao()

        // Forcing a query opens the database and runs the migration.
        assertEquals(0, dao.countPackages())

        // ---- 3. TEMP INFRA table is gone ----
        val tempTableStillExists = v2.useReaderConnection { connection ->
            connection.usePrepared(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'temp_infra_meta'",
            ) { statement ->
                statement.step()
                statement.getLong(0) > 0
            }
        }
        assertFalse("temp_infra_meta must be dropped by MIGRATION_1_2", tempTableStillExists)

        // ---- 4. All 16 content tables exist (15 P1-02 + chapter_test_question) ----
        val expectedTables = listOf(
            "content_package",
            "course",
            "chapter",
            "section",
            "knowledge_point",
            "knowledge_point_prerequisite",
            "knowledge_point_tag",
            "learning_card",
            "content_block",
            "card_checkpoint_question",
            "question",
            "question_option",
            "question_knowledge_point",
            "source_ref",
            "asset",
            "chapter_test_question",
        )
        val existingTables = v2.useReaderConnection { connection ->
            connection.usePrepared(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
            ) { statement ->
                val names = mutableListOf<String>()
                while (statement.step()) {
                    names += statement.getText(0)
                }
                names
            }
        }
        expectedTables.forEach { table ->
            assertTrue("missing content table: $table", existingTables.contains(table))
        }

        // ---- 5. P1-04 practice tables exist and carry NO content foreign keys ----
        listOf("practice_session", "user_answer", "review_schedule").forEach { table ->
            assertTrue("missing practice table: $table", existingTables.contains(table))
        }
        val practiceSessionFks = v2.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA foreign_key_list(`practice_session`)") { statement ->
                var count = 0L
                while (statement.step()) {
                    count++
                }
                count
            }
        }
        val userAnswerFks = v2.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA foreign_key_list(`user_answer`)") { statement ->
                var count = 0L
                while (statement.step()) {
                    count++
                }
                count
            }
        }
        assertEquals(
            "practice_session must not reference content tables (no CASCADE)",
            0L,
            practiceSessionFks,
        )
        assertEquals(
            "user_answer must not reference content tables (no CASCADE)",
            0L,
            userAnswerFks,
        )

        // ---- 5b. P4-01 user tables exist and carry NO content foreign keys ----
        listOf("chapter_test_attempt", "chapter_test_answer").forEach { table ->
            assertTrue("missing P4-01 user table: $table", existingTables.contains(table))
        }
        listOf("chapter_test_attempt", "chapter_test_answer").forEach { table ->
            val fkCount = v2.useReaderConnection { connection ->
                connection.usePrepared("PRAGMA foreign_key_list(`$table`)") { statement ->
                    var count = 0L
                    while (statement.step()) {
                        count++
                    }
                    count
                }
            }
            assertEquals("$table must have no FK to content tables", 0L, fkCount)
        }

        // ---- 5c. P5-02B learning-tools tables exist and carry NO content FK ----
        listOf("user_knowledge_favorite", "user_block_note", "user_block_highlight").forEach { table ->
            assertTrue("missing P5-02B user table: $table", existingTables.contains(table))
        }
        listOf("user_knowledge_favorite", "user_block_note", "user_block_highlight").forEach { table ->
            val fkCount = v2.useReaderConnection { connection ->
                connection.usePrepared("PRAGMA foreign_key_list(`$table`)") { statement ->
                    var count = 0L
                    while (statement.step()) {
                        count++
                    }
                    count
                }
            }
            assertEquals("$table must have no FK to content tables", 0L, fkCount)
        }

        // ---- 6. No stale data survived the migration ----
        assertEquals(0, dao.countCourses())
        assertEquals(0, dao.countChapters())
        assertEquals(0, dao.countQuestions())
        assertEquals(0, dao.countSourceRefs())
        assertEquals(0, dao.countAssets())
    }

    private companion object {
        const val DB_VERSION_V1 = 1
    }
}
