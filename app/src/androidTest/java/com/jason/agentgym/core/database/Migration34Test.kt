package com.jason.agentgym.core.database

import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v3 (P1-03 user learning schema) -> v4 (P1-04 practice schema) migration test
 * (P1-04 §11-12).
 *
 * Strategy — build a REAL v3 database with the Room engine (test-only
 * [TestV3Database]: 15 content entities + 3 user entities), seed it with the
 * REAL importer (bundled pack) + REAL user learning rows, then reopen the SAME
 * file with [AppDatabase] + [MIGRATION_3_4] and verify:
 *  - P1-02 content preserved with ZERO loss (1/1/1/3/8/7/20/8/15/11/11/40/11/19/0);
 *  - P1-03 user rows preserved untouched (UserKnowledgeProgress /
 *    UserCardProgress / StudySession);
 *  - the two new practice tables exist (practice_session / user_answer) with
 *    the unique (sessionId, questionId) index;
 *  - practice tables declare NO foreign key to content tables (answer history
 *    can never be cascade-deleted by content updates).
 */
@RunWith(AndroidJUnit4::class)
class Migration34Test {

    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null

    private val dbName = "migration34_test.db"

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
    fun migrateV3SchemaToV4PracticeSchema() = runBlocking {
        // ---- 1. Create a REAL v3 database and import the exact P1-02 content ----
        val v3 = Room.databaseBuilder(context, TestV3Database::class.java, dbName).build()
        val importer = ContentImporter(database = v3, dao = v3.contentDao())
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val result = importer.import(raw)
        assertTrue("expected Imported, got $result", result is ContentImportResult.Imported)
        assertEquals("v3 database must be at version 3", 3, userVersion(v3))

        // ---- 2. Seed REAL P1-03 user learning rows ----
        val progressDao = v3.learningProgressDao()
        progressDao.upsertKnowledgeProgress(
            UserKnowledgeProgressEntity(
                knowledgePointId = "ha.ch01.s01.kp01",
                status = "COMPLETED",
                firstStartedAt = 1000L,
                lastStudiedAt = 2000L,
                completedAt = 2000L,
                completedContentVersion = "1.0+v3",
                currentCardId = null,
                currentBlockIndex = null,
                updatedAt = 2000L,
            ),
        )
        progressDao.upsertCardProgress(
            UserCardProgressEntity(
                cardId = "ha.ch01.s01.kp01.card01",
                knowledgePointId = "ha.ch01.s01.kp01",
                lastBlockIndex = 3,
                completedAt = 2000L,
                updatedAt = 2000L,
            ),
        )
        progressDao.insertSession(
            StudySessionEntity(
                id = "study-session-1",
                knowledgePointId = "ha.ch01.s01.kp01",
                cardId = "ha.ch01.s01.kp01.card01",
                startedAt = 1500L,
                lastResumedAt = null,
                endedAt = 2000L,
                durationMillis = 500L,
                createdAt = 1500L,
                updatedAt = 2000L,
            ),
        )
        v3.close()

        // ---- 3. Reopen the SAME file as v7 with the explicit migrations ----
        rewindF0AColumns(context, dbName)
        val v4 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .build()
        db = v4
        val dao: ContentDao = v4.contentDao()
        val migratedProgress = v4.learningProgressDao()

        // Forcing a query opens the database and runs the migration.
        assertEquals("migrated database must be at version 11", 11, userVersion(v4))

        // ---- 4. P1-02 content preserved with ZERO loss ----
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

        // ---- 5. P1-03 user rows preserved untouched ----
        val kpProgress = migratedProgress.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertEquals("COMPLETED", kpProgress?.status)
        assertEquals("1.0+v3", kpProgress?.completedContentVersion)
        assertEquals(1, migratedProgress.findCardProgressForKnowledgePoint("ha.ch01.s01.kp01").size)
        val session = migratedProgress.findAllSessions()
        assertEquals(1, session.size)
        assertEquals("study-session-1", session[0].id)

        // ---- 6. The two new practice tables exist ----
        val existingTables = v4.useReaderConnection { connection ->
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
        listOf("practice_session", "user_answer", "review_schedule").forEach { table ->
            assertTrue("missing practice table: $table", existingTables.contains(table))
        }
        assertEquals(0, v4.practiceDao().findAnswersForSession("no-such-session").size)

        // ---- 6b. P4-01 chapter test tables exist (content + user) ----
        listOf("chapter_test_question", "chapter_test_attempt", "chapter_test_answer").forEach { table ->
            assertTrue("missing chapter test table: $table", existingTables.contains(table))
        }
        listOf("chapter_test_attempt", "chapter_test_answer").forEach { table ->
            val fkCount = v4.useReaderConnection { connection ->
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

        // ---- 7. Unique (sessionId, questionId) index exists ----
        val uniqueIndex = v4.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA index_list(`user_answer`)") { statement ->
                val rows = mutableListOf<Pair<String, Boolean>>()
                while (statement.step()) {
                    rows += statement.getText(1) to (statement.getLong(2) == 1L)
                }
                rows
            }
        }
        assertTrue(
            "unique index on (sessionId, questionId) missing: $uniqueIndex",
            uniqueIndex.any { it.first == "index_user_answer_sessionId_questionId" && it.second },
        )

        // ---- 8. Practice tables carry NO foreign keys to content tables ----
        listOf("practice_session", "user_answer").forEach { table ->
            val fkCount = v4.useReaderConnection { connection ->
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

    /** Test-only v3 database: exactly the 15 P1-02 content + 3 P1-03 user entities. */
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
            UserKnowledgeProgressEntity::class,
            UserCardProgressEntity::class,
            StudySessionEntity::class,
        ],
        version = 3,
        exportSchema = false,
    )
    abstract class TestV3Database : RoomDatabase() {
        abstract fun contentDao(): ContentDao

        abstract fun learningProgressDao(): LearningProgressDao
    }
}
