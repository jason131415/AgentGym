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
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.review.dao.ReviewDao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v4 (P1-04 practice schema) -> v5 (P2-01 review scheduling) migration test
 * (P2-01 §9-10).
 *
 * Strategy — build a REAL v4 database with the Room engine (test-only
 * [TestV4Database]: 15 content entities + 3 user learning entities + 2 practice
 * entities), seed it with the REAL importer (bundled pack) + REAL user learning
 * rows + REAL practice rows, then reopen the SAME file with [AppDatabase] +
 * [MIGRATION_4_5] and verify:
 *  - P1-02 content preserved with ZERO loss (1/1/1/3/8/7/20/8/15/11/11/40/11/19/0);
 *  - P1-03 user rows preserved untouched;
 *  - P1-04 practice rows preserved untouched (session + answers);
 *  - the new review_schedule table exists with its unique (knowledgePointId,
 *    questionId) index and NO foreign key to content tables;
 *  - practice_session.reviewScheduleId exists and is NULL for migrated rows.
 */
@RunWith(AndroidJUnit4::class)
class Migration45Test {

    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null

    private val dbName = "migration45_test.db"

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
    fun migrateV4SchemaToV5ReviewSchema() = runBlocking {
        // ---- 1. Create a REAL v4 database and import the exact P1-02 content ----
        val v4 = Room.databaseBuilder(context, TestV4Database::class.java, dbName).build()
        val importer = ContentImporter(database = v4, dao = v4.contentDao())
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val result = importer.import(raw)
        assertTrue("expected Imported, got $result", result is ContentImportResult.Imported)
        assertEquals("v4 database must be at version 4", 4, userVersion(v4))

        // ---- 2. Seed REAL P1-03 user learning rows ----
        val progressDao = v4.learningProgressDao()
        progressDao.upsertKnowledgeProgress(
            UserKnowledgeProgressEntity(
                knowledgePointId = "ha.ch01.s01.kp01",
                status = "COMPLETED",
                firstStartedAt = 1000L,
                lastStudiedAt = 2000L,
                completedAt = 2000L,
                completedContentVersion = "1.0+v4",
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

        // ---- 3. Seed REAL P1-04 practice rows (CHECKPOINT session + answers) ----
        val practiceDao = v4.practiceDao()
        practiceDao.insertSession(
            TestV4PracticeSessionEntity(
                id = "practice-session-1",
                mode = "CHECKPOINT",
                knowledgePointId = "ha.ch01.s01.kp01",
                cardId = null,
                contentVersion = "1.0+v4",
                questionIdsJson = StringListCodec.encode(listOf("ha.q.ch01.001", "ha.q.ch01.002")),
                currentQuestionIndex = 2,
                status = "COMPLETED",
                startedAt = 1600L,
                completedAt = 2600L,
                updatedAt = 2600L,
            ),
        )
        practiceDao.insertAnswer(
            UserAnswerEntity(
                id = "answer-1",
                sessionId = "practice-session-1",
                questionId = "ha.q.ch01.001",
                knowledgePointId = "ha.ch01.s01.kp01",
                questionVersion = 1,
                contentVersion = "1.0+v4",
                selectedOptionIdsJson = StringListCodec.encode(listOf("a")),
                correctOptionIdsJson = StringListCodec.encode(listOf("b")),
                isCorrect = false,
                answeredAt = 2000L,
            ),
        )
        v4.close()

        // ---- 4. Reopen the SAME file as v7 with the explicit migrations ----
        rewindF0AColumns(context, dbName)
        val v5 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .build()
        db = v5
        val dao: ContentDao = v5.contentDao()
        val migratedProgress = v5.learningProgressDao()
        val migratedPractice = v5.practiceDao()
        val reviewDao: ReviewDao = v5.reviewDao()

        // Forcing a query opens the database and runs the migration.
        assertEquals("migrated database must be at version 11", 11, userVersion(v5))

        // ---- 5. P1-02 content preserved with ZERO loss ----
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

        // ---- 6. P1-03 user rows preserved untouched ----
        val kpProgress = migratedProgress.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertEquals("COMPLETED", kpProgress?.status)
        assertEquals("1.0+v4", kpProgress?.completedContentVersion)
        assertEquals(1, migratedProgress.findCardProgressForKnowledgePoint("ha.ch01.s01.kp01").size)
        assertEquals(1, migratedProgress.findAllSessions().size)

        // ---- 7. P1-04 practice rows preserved untouched ----
        val session = migratedPractice.findSession("practice-session-1")
        assertEquals("CHECKPOINT", session?.mode)
        assertEquals(2, session?.currentQuestionIndex)
        assertEquals(listOf("ha.q.ch01.001", "ha.q.ch01.002"), StringListCodec.decode(session!!.questionIdsJson))
        assertEquals(1, migratedPractice.findAnswersForSession("practice-session-1").size)
        // Old CHECKPOINT rows keep reviewScheduleId = null (P2-01 §9).
        assertNull("migrated CHECKPOINT session must keep reviewScheduleId = null", session.reviewScheduleId)

        // ---- 8. review_schedule table exists + empty ----
        val existingTables = v5.useReaderConnection { connection ->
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
        assertTrue("missing review_schedule table", existingTables.contains("review_schedule"))
        assertEquals(0, reviewDao.countAll())

        // ---- 8b. P4-01 chapter test tables exist (content + user) ----
        listOf("chapter_test_question", "chapter_test_attempt", "chapter_test_answer").forEach { table ->
            assertTrue("missing chapter test table: $table", existingTables.contains(table))
        }
        listOf("chapter_test_attempt", "chapter_test_answer").forEach { table ->
            val fkCount = v5.useReaderConnection { connection ->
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

        // ---- 9. Unique (knowledgePointId, questionId) index exists ----
        val uniqueIndex = v5.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA index_list(`review_schedule`)") { statement ->
                val rows = mutableListOf<Pair<String, Boolean>>()
                while (statement.step()) {
                    rows += statement.getText(1) to (statement.getLong(2) == 1L)
                }
                rows
            }
        }
        assertTrue(
            "unique index on (knowledgePointId, assessmentKey) missing: $uniqueIndex",
            uniqueIndex.any { it.first == "index_review_schedule_kp_lineage" && it.second },
        )

        // ---- 10. review_schedule carries NO foreign keys to content tables ----
        val fkCount = v5.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA foreign_key_list(`review_schedule`)") { statement ->
                var count = 0
                while (statement.step()) {
                    count++
                }
                count
            }
        }
        assertEquals("review_schedule must have no FK to content tables", 0, fkCount)

        // ---- 11. practice_session.reviewScheduleId column exists ----
        val columns = v5.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA table_info(`practice_session`)") { statement ->
                val names = mutableListOf<String>()
                while (statement.step()) {
                    names += statement.getText(1)
                }
                names
            }
        }
        assertTrue("practice_session.reviewScheduleId missing", columns.contains("reviewScheduleId"))
    }

    /** Reads PRAGMA user_version (works for any Room3 database instance). */
    private suspend fun userVersion(database: RoomDatabase): Int =
        database.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA user_version") { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        }

    /** Test-only v4 database: exactly the 15 P1-02 content + 3 P1-03 user + 2 P1-04 practice entities. */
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
            TestV4PracticeSessionEntity::class,
            UserAnswerEntity::class,
        ],
        version = 4,
        exportSchema = false,
    )
    abstract class TestV4Database : RoomDatabase() {
        abstract fun contentDao(): ContentDao

        abstract fun learningProgressDao(): LearningProgressDao

        abstract fun practiceDao(): TestV4PracticeDao
    }

    /**
     * The v4 shape of `practice_session` — BEFORE the P2-01
     * `reviewScheduleId` column. Using the v5 entity here would create the
     * column at v4 build time and the migration's ALTER would then fail with
     * "duplicate column name". This is the honest "real v4 data" upgrade test.
     */
    @androidx.room3.Entity(
        tableName = "practice_session",
        indices = [androidx.room3.Index(value = ["knowledgePointId"], name = "idx_practice_session_kp")],
    )
    data class TestV4PracticeSessionEntity(
        @androidx.room3.PrimaryKey val id: String,
        val mode: String,
        val knowledgePointId: String,
        val cardId: String?,
        val contentVersion: String,
        val questionIdsJson: String,
        val currentQuestionIndex: Int,
        val status: String,
        val startedAt: Long,
        val completedAt: Long?,
        val updatedAt: Long,
    )

    @androidx.room3.Dao
    interface TestV4PracticeDao {
        @androidx.room3.Insert
        suspend fun insertSession(session: TestV4PracticeSessionEntity)

        @androidx.room3.Insert
        suspend fun insertAnswer(answer: UserAnswerEntity)
    }
}
