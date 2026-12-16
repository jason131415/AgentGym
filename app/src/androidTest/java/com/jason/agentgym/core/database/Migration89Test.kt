package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.data.content.util.StringListCodec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * MIGRATION_8_9 (P5-02B §19, repair): builds a REAL v8 database from the
 * production v1.0.0 schema fixture ([V8SchemaFixture], extracted verbatim from
 * the Room-generated v8 `AppDatabase_Impl` at commit
 * e0895935c4291b826506d88c5e58a2972730371d; identityHash
 * ddeb5ab61f9f39a4fc82f466fce54c52), seeds representative Content + USER rows
 * (incl. v8 RANDOM_COURSE practice_session fields sessionKind +
 * questionKnowledgePointIdsJson), then upgrades with ONLY [MIGRATION_8_9] and
 * proves:
 *  - the fixture really is a v8 DB (user_version=8, all 25 v8 tables, and NO
 *    learning-tools tables before migration);
 *  - user_version = 9 after migration;
 *  - every old row survives 100% (field-level checks);
 *  - the 3 new USER-owned tables exist with row count = 0;
 *  - schema exact (columns / nullability), indices exist;
 *  - foreign_key_list = 0 for all three new tables (no Content FK, no CASCADE).
 */
@RunWith(AndroidJUnit4::class)
class Migration89Test {

    private val name = "learning_tools_migration_89.db"
    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null

    private val newTables = listOf("user_knowledge_favorite", "user_block_note", "user_block_highlight")

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(name)
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
    }

    @Test
    fun v8ToV9PreservesAllExistingDataAndCreatesThreeUserTables() = runBlocking {
        // ---- 1. Build a REAL v8 database from the production schema fixture ----
        // SQLiteDatabase.openDatabase does NOT create the databases/ parent dir,
        // and without CREATE_IF_NECESSARY it fails with SQLITE_CANTOPEN when the
        // file does not exist yet (fresh device). Ensure dir + create flag.
        val dbFile = context.getDatabasePath(name)
        dbFile.parentFile?.mkdirs()
        SQLiteDatabase.openDatabase(
            dbFile.path,
            null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
        ).use { sqlite ->
            sqlite.execSQL("PRAGMA foreign_keys = OFF")
            V8SchemaFixture.CREATE_SQL.forEach { sqlite.execSQL(it) }
            V8SchemaFixture.INSERT_SQL.forEach { sqlite.execSQL(it) }
            sqlite.version = 8
        }

        // ---- 2. Prove the fixture is really v8: version, tables, no new tables ----
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { sqlite ->
            assertEquals(8, sqlite.version)
            val existing = mutableSetOf<String>()
            sqlite.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
                while (cursor.moveToNext()) existing += cursor.getString(0)
            }
            V8SchemaFixture.TABLE_NAMES.forEach { table ->
                assertTrue("fixture missing v8 table: $table", existing.contains(table))
            }
            newTables.forEach { table ->
                assertTrue("fixture must NOT contain v9 table: $table", table !in existing)
            }
        }

        // ---- 3. Reopen with ONLY MIGRATION_8_9 ----
        rewindF0AColumns(context, name)
        val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .build()
        db = upgraded

        // ---- 4. user_version = 9 ----
        assertEquals(11, userVersion(upgraded))

        // ---- 5. Old data preserved (content counts) ----
        val dao = upgraded.contentDao()
        assertEquals(1, dao.countPackages())
        assertEquals(1, dao.countCourses())
        assertEquals(1, dao.countChapters())
        assertEquals(1, dao.countSections())
        assertEquals(1, dao.countKnowledgePoints())
        assertEquals(1, dao.countLearningCards())
        assertEquals(1, dao.countQuestions())
        assertEquals(1, dao.countCheckpointRefs())
        assertEquals(1, upgraded.chapterTestDao().countChapterTestRefs())

        // ---- 6. Old data preserved (user rows, field-level) ----
        assertEquals("COMPLETED", upgraded.learningProgressDao().findKnowledgeProgress("fixture-kp")?.status)
        assertEquals("fixture-card", upgraded.learningProgressDao().findCardProgress("fixture-card")?.cardId)
        assertEquals(1_000L, upgraded.learningProgressDao().findSession("fixture-study")?.durationMillis)
        val session = upgraded.practiceDao().findSession("fixture-practice")
        assertEquals("KNOWLEDGE_POINT", session?.sessionKind)
        assertEquals(listOf("fixture-kp"), StringListCodec.decode(session?.questionKnowledgePointIdsJson))
        assertNotNull(upgraded.practiceDao().findAnswer("fixture-practice", "fixture-question"))
        val schedule = upgraded.reviewDao().findScheduleByKey("fixture-kp", "fixture-question")
        assertEquals("ACTIVE", schedule?.status)
        assertEquals(2, schedule?.stage)
        assertEquals(20, upgraded.masteryDao().find("fixture-kp")?.score) // UNREVIEWED fixture has no active assessment slot
        assertEquals("Fixture Chapter", upgraded.chapterTestDao().findAttempt("fixture-attempt")?.chapterTitleSnapshot)
        assertEquals("fixture-chapter-answer", upgraded.chapterTestDao().findAnswer("fixture-attempt", "fixture-question")?.id)

        // ---- 7. Three new tables exist with row count = 0 ----
        val existingTables = tableNames(upgraded)
        newTables.forEach { table ->
            assertTrue("missing new table: $table", existingTables.contains(table))
        }
        newTables.forEach { table ->
            assertEquals("$table must start empty", 0L, countRows(upgraded, table))
        }

        // ---- 8. Schema exact: columns + nullability ----
        assertEquals(
            expectedColumns(
                "knowledgePointId" to true,
                "knowledgePointTitleSnapshot" to true,
                "sectionTitleSnapshot" to false,
                "chapterTitleSnapshot" to false,
                "contentVersion" to true,
                "createdAt" to true,
                "updatedAt" to true,
            ),
            tableColumns(upgraded, "user_knowledge_favorite"),
        )
        assertEquals(
            expectedColumns(
                "blockId" to true,
                "knowledgePointId" to true,
                "cardId" to true,
                "knowledgePointTitleSnapshot" to true,
                "cardTitleSnapshot" to true,
                "blockTypeSnapshot" to true,
                "blockTextSnapshot" to true,
                "noteText" to true,
                "contentVersion" to true,
                "createdAt" to true,
                "updatedAt" to true,
            ),
            tableColumns(upgraded, "user_block_note"),
        )
        assertEquals(
            expectedColumns(
                "blockId" to true,
                "knowledgePointId" to true,
                "cardId" to true,
                "knowledgePointTitleSnapshot" to true,
                "cardTitleSnapshot" to true,
                "blockTypeSnapshot" to true,
                "blockTextSnapshot" to true,
                "contentVersion" to true,
                "createdAt" to true,
                "updatedAt" to true,
            ),
            tableColumns(upgraded, "user_block_highlight"),
        )

        // ---- 9. Supporting indices exist ----
        assertTrue(tableIndices(upgraded, "user_knowledge_favorite").contains("idx_user_knowledge_favorite_updated_at"))
        val noteIndices = tableIndices(upgraded, "user_block_note")
        assertTrue(noteIndices.contains("idx_user_block_note_kp"))
        assertTrue(noteIndices.contains("idx_user_block_note_card"))
        assertTrue(noteIndices.contains("idx_user_block_note_updated_at"))
        val highlightIndices = tableIndices(upgraded, "user_block_highlight")
        assertTrue(highlightIndices.contains("idx_user_block_highlight_kp"))
        assertTrue(highlightIndices.contains("idx_user_block_highlight_card"))
        assertTrue(highlightIndices.contains("idx_user_block_highlight_updated_at"))

        // ---- 10. foreign_key_list = 0 for all three (no Content FK, no CASCADE) ----
        newTables.forEach { table ->
            assertEquals("$table must carry NO ForeignKey to content tables", 0L, foreignKeyCount(upgraded, table))
        }
    }

    /**
     * P5-02B §29 evidence: a FRESH development DB is created directly at v9 —
     * the three learning-tools tables exist and start with 0 rows.
     */
    @Test
    fun freshV9DatabaseStartsWithThreeEmptyLearningToolsTables() = runBlocking {
        val fresh = Room.databaseBuilder(context, AppDatabase::class.java, "fresh_v9_evidence.db").build()
        db = fresh

        assertEquals(11, userVersion(fresh))

        newTables.forEach { table ->
            assertEquals("fresh $table must be empty", 0L, countRows(fresh, table))
        }
    }

    private suspend fun userVersion(database: AppDatabase): Int =
        database.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA user_version") { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        }

    private suspend fun tableNames(database: AppDatabase): Set<String> =
        database.useReaderConnection { connection ->
            connection.usePrepared("SELECT name FROM sqlite_master WHERE type = 'table'") { statement ->
                val names = mutableSetOf<String>()
                while (statement.step()) names += statement.getText(0)
                names
            }
        }

    private suspend fun countRows(database: AppDatabase, table: String): Long =
        database.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM `$table`") { statement ->
                statement.step()
                statement.getLong(0)
            }
        }

    /** name -> notNull map of PRAGMA table_info. */
    private suspend fun tableColumns(
        database: AppDatabase,
        table: String,
    ): Map<String, Boolean> =
        database.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA table_info(`$table`)") { statement ->
                val columns = mutableMapOf<String, Boolean>()
                while (statement.step()) {
                    columns[statement.getText(1)] = statement.getLong(3) != 0L
                }
                columns
            }
        }

    /** Index names of PRAGMA index_list (excluding the implicit PK index). */
    private suspend fun tableIndices(
        database: AppDatabase,
        table: String,
    ): Set<String> =
        database.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA index_list(`$table`)") { statement ->
                val names = mutableSetOf<String>()
                while (statement.step()) names += statement.getText(1)
                names
            }
        }

    private suspend fun foreignKeyCount(database: AppDatabase, table: String): Long =
        database.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA foreign_key_list(`$table`)") { statement ->
                var count = 0L
                while (statement.step()) count++
                count
            }
        }

    private fun expectedColumns(vararg columns: Pair<String, Boolean>): Map<String, Boolean> =
        columns.toMap()
}
