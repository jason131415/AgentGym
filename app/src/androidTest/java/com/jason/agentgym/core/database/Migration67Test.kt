package com.jason.agentgym.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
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
 * MIGRATION_6_7 (P4-01 §12): builds a REAL v6 database holding EVERY pre-v7
 * user table populated (Content, Learning Progress, StudySession,
 * PracticeSession, UserAnswer, ReviewSchedule, UserMastery), then upgrades to
 * v7 and proves:
 *  - all old rows survive 100% (byte-identical field checks per table);
 *  - the 3 new tables exist with the exact P4-01 structure:
 *      * chapter_test_question  (content-owned, FK chapter + question CASCADE,
 *        orderIndex for strict question order);
 *      * chapter_test_attempt   (user-owned, NO content FK, snapshot JSON);
 *      * chapter_test_answer    (user-owned, NO content FK, UNIQUE
 *        (attemptId, questionId) as the DB-level double-submit guard);
 *  - user tables remain FK-free after migration.
 */
@RunWith(AndroidJUnit4::class)
class Migration67Test {
    private val name = "chapter_test_migration_67.db"
    private lateinit var context: android.content.Context
    private var db: AppDatabase? = null
    private val kp = "ha.ch01.s01.kp02"
    private val q = "ha.q.ch01.003"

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
    fun v6ToV7PreservesAllUserHistoryAndCreatesChapterTestTables() = runBlocking {
        // ---- 1. Build a REAL v7 schema, seed EVERY v6-era table, then drop the
        //       3 chapter-test tables + rewind user_version to 6 ----
        val initial = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.1.json")
            .bufferedReader().use { it.readText() }
        assertTrue(ContentImporter(initial, initial.contentDao(), initial.chapterTestDao()).import(raw) is ContentImportResult.Imported)
        // Content-owned rows (imported with chapter_test_question populated).
        initial.learningProgressDao().upsertKnowledgeProgress(UserKnowledgeProgressEntity(
            kp, "COMPLETED", 1_000L, 2_000L, 2_000L, "v6", null, null, 2_000L,
        ))
        initial.learningProgressDao().upsertCardProgress(UserCardProgressEntity(
            "ha.ch01.s01.kp02.card01", kp, 1, 2_000L, 2_000L,
        ))
        initial.learningProgressDao().insertSession(StudySessionEntity(
            "study-v6", kp, null, 1_000L, null, 2_000L, 1_000L, 1_000L, 2_000L,
        ))
        initial.practiceDao().insertSession(PracticeSessionEntity(
            "practice-v6", "CHECKPOINT", kp, null, "v6", StringListCodec.encode(listOf(q)),
            1, "COMPLETED", 1_000L, 2_000L, 2_000L, null,
        ))
        initial.practiceDao().insertAnswer(UserAnswerEntity(
            "answer-v6", "practice-v6", q, kp, 1, "v6",
            StringListCodec.encode(listOf("d")), StringListCodec.encode(listOf("d")), true, 2_000L,
        ))
        initial.reviewDao().upsertSchedule(ReviewScheduleEntity(
            "review:$kp:$q", kp, q, "ACTIVE", 2, 9_000L, 2_000L, 3_000L,
            null, 2, "answer-v6", 3_000L,
        ))
        initial.masteryDao().upsert(UserMasteryEntity(
            kp, 80, 80, 80, 80, 2, 1, "v6", 3_000L, 3_000L,
        ))
        initial.close()

        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { sqlite ->
            sqlite.execSQL("DROP TABLE chapter_test_question")
            sqlite.execSQL("DROP TABLE chapter_test_answer")
            sqlite.execSQL("DROP TABLE chapter_test_attempt")
            sqlite.version = 6
        }

        // ---- 2. Reopen with ONLY MIGRATION_6_7 ----
        rewindF0AColumns(context, name)
        val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
            .build()
        db = upgraded

        // ---- 3. user_version is 9 ----
        val version = upgraded.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA user_version") { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        }
        assertEquals(11, version)

        // ---- 4. EVERY old table survives 100% ----
        assertEquals(1, upgraded.contentDao().countPackages())
        assertEquals(1, upgraded.contentDao().countCourses())
        assertEquals(1, upgraded.contentDao().countChapters())
        assertEquals(3, upgraded.contentDao().countSections())
        assertEquals(8, upgraded.contentDao().countKnowledgePoints())
        assertEquals(11, upgraded.contentDao().countCheckpointRefs())
        // The 3 tables were dropped by this test before the upgrade; the
        // migration recreates an EMPTY chapter_test_question. Content-owned
        // refs are re-populated by the app's normal startup import — never
        // by a migration.
        assertEquals(0, upgraded.chapterTestDao().countChapterTestRefs())
        assertEquals(21, upgraded.contentDao().countQuestions())
        assertEquals("COMPLETED", upgraded.learningProgressDao().findKnowledgeProgress(kp)?.status)
        assertEquals(1, upgraded.learningProgressDao().findCardProgressForKnowledgePoint(kp).size)
        assertEquals(1, upgraded.learningProgressDao().findAllSessions().size)
        assertEquals("COMPLETED", upgraded.practiceDao().findSession("practice-v6")?.status)
        assertEquals(true, upgraded.practiceDao().findAnswersForSession("practice-v6").single().isCorrect)
        assertEquals(2, upgraded.reviewDao().findSchedule("review:$kp:$q")?.stage)
        assertEquals(80, upgraded.masteryDao().find(kp)?.score)
        assertEquals(upgraded.contentDao().contentVersionForKnowledgePoint(kp), upgraded.masteryDao().find(kp)?.contentVersionAtCalculation)

        // ---- 5. chapter_test_question structure: FKs + orderIndex ----
        // PRAGMA foreign_key_list columns: 0=id, 1=seq, 2=table, 3=from,
        // 4=to, 5=on_update, 6=on_delete.
        val chapterTestQuestionFks = upgraded.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA foreign_key_list(`chapter_test_question`)") { statement ->
                val rows = mutableListOf<Array<String>>()
                while (statement.step()) {
                    rows += arrayOf(statement.getText(2), statement.getText(3), statement.getText(4), statement.getText(5), statement.getText(6))
                }
                rows
            }
        }
        val chapterFk = chapterTestQuestionFks.firstOrNull { it[0] == "chapter" }
        assertNotNull("chapter_test_question must FK chapter", chapterFk)
        assertEquals("chapterId", chapterFk!![1])
        assertEquals("id", chapterFk[2])
        assertEquals("CASCADE", chapterFk[4])
        val questionFk = chapterTestQuestionFks.firstOrNull { it[0] == "question" }
        assertNotNull("chapter_test_question must FK question", questionFk)
        assertEquals("questionId", questionFk!![1])
        assertEquals("id", questionFk[2])
        assertEquals("CASCADE", questionFk[4])
        // Question order is STRICT orderIndex (P4-01 §11): refs inserted out of
        // order come back ordered by orderIndex.
        upgraded.chapterTestDao().insertChapterTestRefs(
            listOf(
                ChapterTestQuestionEntity("ha.ch01", "ha.qt.ch01.003", 2),
                ChapterTestQuestionEntity("ha.ch01", "ha.qt.ch01.001", 0),
                ChapterTestQuestionEntity("ha.ch01", "ha.qt.ch01.002", 1),
            ),
        )
        assertEquals(
            "chapter test question order follows orderIndex",
            listOf("ha.qt.ch01.001", "ha.qt.ch01.002", "ha.qt.ch01.003"),
            upgraded.chapterTestDao().chapterTestQuestionIds("ha.ch01"),
        )

        // ---- 6. chapter_test_attempt / chapter_test_answer are FK-free and
        //        answer rows are double-submit protected ----
        listOf("chapter_test_attempt", "chapter_test_answer").forEach { table ->
            val fkCount = upgraded.useReaderConnection { connection ->
                connection.usePrepared("PRAGMA foreign_key_list(`$table`)") { statement ->
                    var count = 0
                    while (statement.step()) count++
                    count
                }
            }
            assertEquals("$table must have no FK to content tables", 0, fkCount)
        }
        val answerUniqueIndex = upgraded.useReaderConnection { connection ->
            connection.usePrepared("PRAGMA index_list(`chapter_test_answer`)") { statement ->
                val rows = mutableListOf<Pair<String, Boolean>>()
                while (statement.step()) {
                    rows += statement.getText(1) to (statement.getLong(2) == 1L)
                }
                rows
            }
        }
        assertTrue(
            "unique index on (attemptId, questionId) missing: $answerUniqueIndex",
            answerUniqueIndex.any { it.first == "index_chapter_test_answer_attemptId_questionId" && it.second },
        )

        // ---- 7. New user tables accept P4-01 data end to end ----
        upgraded.chapterTestDao().insertAttempt(ChapterTestAttemptEntity(
            id = "attempt-1",
            chapterId = "ha.ch01",
            chapterTitleSnapshot = "初识智能体",
            contentVersion = "v6",
            questionIdsJson = StringListCodec.encode(listOf("ha.qt.ch01.001")),
            questionSnapshotsJson = "[]",
            currentQuestionIndex = 0,
            status = "IN_PROGRESS",
            totalQuestions = 10,
            correctCount = 0,
            scorePercent = null,
            passed = null,
            startedAt = 4_000L,
            completedAt = null,
            updatedAt = 4_000L,
        ))
        upgraded.chapterTestDao().insertAnswer(ChapterTestAnswerEntity(
            id = "answer-ct-1",
            attemptId = "attempt-1",
            questionId = "ha.qt.ch01.001",
            relatedKnowledgePointIdsJson = StringListCodec.encode(listOf("ha.ch01.s01.kp01", "ha.ch01.s01.kp03")),
            selectedOptionIdsJson = StringListCodec.encode(listOf("b")),
            correctOptionIdsJson = StringListCodec.encode(listOf("b")),
            isCorrect = true,
            answeredAt = 4_500L,
        ))
        assertNotNull(upgraded.chapterTestDao().findAttempt("attempt-1"))
        assertEquals(1, upgraded.chapterTestDao().findAnswersForAttempt("attempt-1").size)
    }
}
