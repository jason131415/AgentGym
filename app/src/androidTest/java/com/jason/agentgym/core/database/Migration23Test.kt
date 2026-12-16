package com.jason.agentgym.core.database

import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImporter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v2 (P1-02 content schema) -> v3 (P1-03 user learning data) -> v4 (P1-04
 * practice schema) migration test.
 *
 * Strategy — build a REAL v2 database with the Room engine (test-only
 * [TestV2Database] exposing the exact 15 P1-02 content entities), seed it with
 * the REAL importer using the bundled sample pack (byte-exact baseline), then
 * reopen the SAME file with [AppDatabase] + [MIGRATION_2_3] +
 * [MIGRATION_3_4] and verify:
 *  - every P1-02 row survives untouched (1 course / 1 chapter / 3 sections /
 *    8 KP / 8 cards / 15 blocks / 11 questions / 40 options / …);
 *  - the three P1-03 user tables exist and stay FK-free;
 *  - the two P1-04 practice tables exist and stay FK-free (user-owned history
 *    can never be cascade-deleted by a course content update).
 */
@RunWith(AndroidJUnit4::class)
class Migration23Test {

    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null

    private val dbName = "migration23_test.db"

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
    fun migrateV2ContentSchemaToV3UserLearningSchema() = runBlocking {
        // ---- 1. Create a REAL v2 database and import the exact P1-02 content ----
        val v2 = Room.databaseBuilder(context, TestV2Database::class.java, dbName).build()
        val importer = ContentImporter(database = v2, dao = v2.contentDao())
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val result = importer.import(raw)
        assertTrue("expected Imported, got $result", result is com.jason.agentgym.data.content.importer.ContentImportResult.Imported)
        assertEquals("v2 database must be at version 2", 2, userVersion(v2))
        v2.close()

        // ---- 2. Reopen the SAME file as v7 with the explicit migrations ----
        rewindF0AColumns(context, dbName)
        val v3 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .build()
        db = v3
        val dao: ContentDao = v3.contentDao()
        val progressDao = v3.learningProgressDao()

        // Forcing a query opens the database and runs the migration.
        assertEquals("migrated database must be at version 11", 11, userVersion(v3))

        // ---- 3. P1-02 content preserved with ZERO loss ----
        assertEquals(1, dao.countPackages())
        assertEquals(1, dao.countCourses())
        assertEquals(1, dao.countChapters())
        assertEquals(3, dao.countSections())
        assertEquals(8, dao.countKnowledgePoints())
        assertEquals(7, dao.countPrerequisites())
        assertEquals(20, dao.countTags())
        assertEquals(8, dao.countLearningCards())
        assertEquals(15, dao.countContentBlocks())
        assertEquals(11, dao.countCheckpointRefs())
        assertEquals(11, dao.countQuestions())
        assertEquals(40, dao.countQuestionOptions())
        assertEquals(11, dao.countQuestionKnowledgePoints())
        assertEquals(19, dao.countSourceRefs())
        assertEquals(0, dao.countAssets())

        // ---- 4. The three new user tables exist and are empty ----
        val existingTables = v3.useReaderConnection { connection ->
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
        listOf("user_knowledge_progress", "user_card_progress", "study_session").forEach { table ->
            assertTrue("missing user table: $table", existingTables.contains(table))
        }
        assertEquals(0, progressDao.findAllKnowledgeProgress().size)
        assertEquals(0, progressDao.findAllCardProgress().size)
        assertEquals(0, progressDao.findAllSessions().size)

        // ---- 4b. P1-04 practice tables exist and are empty ----
        listOf("practice_session", "user_answer", "review_schedule").forEach { table ->
            assertTrue("missing practice table: $table", existingTables.contains(table))
        }
        val practiceDao = v3.practiceDao()
        assertEquals(0, practiceDao.findAnswersForSession("any").size)

        // ---- 4c. P4-01 chapter test tables exist; user tables are empty ----
        listOf("chapter_test_question", "chapter_test_attempt", "chapter_test_answer").forEach { table ->
            assertTrue("missing chapter test table: $table", existingTables.contains(table))
        }
        assertEquals(0, v3.chapterTestDao().findAttempt("no-such-attempt")?.let { 1 } ?: 0)

        // ---- 5. User tables carry NO foreign keys to content tables ----
        listOf(
            "user_knowledge_progress",
            "user_card_progress",
            "study_session",
            "practice_session",
            "user_answer",
            "review_schedule",
            "chapter_test_attempt",
            "chapter_test_answer",
        ).forEach { table ->
            val fkCount = v3.useReaderConnection { connection ->
                connection.usePrepared("PRAGMA foreign_key_list(`$table`)") { statement ->
                    var count = 0
                    while (statement.step()) {
                        count++
                    }
                    count
                }
            }
            assertEquals("$table must have no FK to content tables", 0, fkCount)
        }
    }

    /** Reads PRAGMA user_version (works for any Room3 database instance). */
    private suspend fun userVersion(database: RoomDatabase): Int =
        database.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA user_version") { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        }

    /** Test-only v2 database: exactly the 15 P1-02 content entities. */
    @Database(
        entities = [
            ContentPackageEntity::class,
            CourseEntity::class,
            ChapterEntity::class,
            SectionEntity::class,
            KnowledgePointEntity::class,
            KnowledgePointPrerequisiteEntity::class,
            KnowledgePointTagEntity::class,
            LearningCardEntity::class,
            ContentBlockEntity::class,
            CardCheckpointQuestionEntity::class,
            QuestionEntity::class,
            QuestionOptionEntity::class,
            QuestionKnowledgePointEntity::class,
            SourceRefEntity::class,
            AssetEntity::class,
        ],
        version = 2,
        exportSchema = false,
    )
    abstract class TestV2Database : RoomDatabase() {
        abstract fun contentDao(): ContentDao
    }
}
