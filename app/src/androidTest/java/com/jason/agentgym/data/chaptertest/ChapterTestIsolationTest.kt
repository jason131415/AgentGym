package com.jason.agentgym.data.chaptertest

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.PracticeSessionEntity
import com.jason.agentgym.core.database.ReviewScheduleEntity
import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.database.UserAnswerEntity
import com.jason.agentgym.core.database.UserCardProgressEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.chaptertest.dao.ChapterTestDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.data.repository.LearningToolsRepositoryImpl
import com.jason.agentgym.data.repository.LearningSearchRepositoryImpl
import com.jason.agentgym.data.repository.ChapterTestRepositoryImpl
import com.jason.agentgym.domain.repository.ChapterTestRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * STRONG ISOLATION (P4-01 §20 / §28): completing a full chapter test must leave
 * every other user-data domain byte-for-byte unchanged:
 *  - UserMastery (mastery scores / algorithmVersion / timestamps)
 *  - ReviewSchedule (no create, no reset, no advance)
 *  - CHECKPOINT accuracy = user_answer + practice_session rows
 *  - Reading Progress = user_knowledge_progress + user_card_progress
 *  - StudySession rows
 *
 * Rows are seeded FIRST so the assertion is meaningful (existing rows exist and
 * must not change), then a full 10-question chapter test is answered, then every
 * table is dumped again and compared.
 */
@RunWith(AndroidJUnit4::class)
class ChapterTestIsolationTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var context: android.content.Context
    private lateinit var db: AppDatabase
    private lateinit var chapterTestDao: ChapterTestDao
    private lateinit var repository: ChapterTestRepositoryImpl
    private lateinit var clock: FakeClock
    private val chapterId = "ha.ch01"
    private val kpIds = listOf(
        "ha.ch01.s01.kp01", "ha.ch01.s01.kp02", "ha.ch01.s01.kp03",
        "ha.ch01.s02.kp01", "ha.ch01.s02.kp02", "ha.ch01.s02.kp03",
        "ha.ch01.s04.kp01", "ha.ch01.s04.kp02",
    )
    private val isolatedTables = listOf(
        "user_mastery",
        "review_schedule",
        "user_answer",
        "practice_session",
        "user_knowledge_progress",
        "user_card_progress",
        "study_session",
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        chapterTestDao = db.chapterTestDao()
        clock = FakeClock()
        repository = ChapterTestRepositoryImpl(
            database = db,
            chapterTestDao = chapterTestDao,
            contentDao = db.contentDao(),
            learningProgressDao = db.learningProgressDao(),
            timeProvider = clock,
        )
        runBlocking {
            val importer = ContentImporter(database = db, dao = db.contentDao(), chapterTestDao = chapterTestDao)
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.1.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            assertTrue(importer.import(raw) is ContentImportResult.Imported)
            seedNonChapterTestState()
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedNonChapterTestState() {
        kpIds.forEachIndexed { index, kp ->
            // Reading progress: mix of COMPLETED / IN_PROGRESS / NOT_STARTED.
            val status = when (index % 3) {
                0 -> "COMPLETED"
                1 -> "IN_PROGRESS"
                else -> "NOT_STARTED"
            }
            db.learningProgressDao().upsertKnowledgeProgress(
                UserKnowledgeProgressEntity(kp, status, 1_000L, 2_000L, 3_000L, null, null, null, 2_000L),
            )
            db.learningProgressDao().upsertCardProgress(
                UserCardProgressEntity("card-$kp", kp, 1, 4_000L, 5_000L),
            )
            db.learningProgressDao().insertSession(
                StudySessionEntity(
                    "study-$kp", kp, null, 1_000L, null, 6_000L, 1_000L, 1_000L, 6_000L,
                ),
            )
            db.practiceDao().insertSession(
                PracticeSessionEntity(
                    "practice-$kp", "CHECKPOINT", kp, null, "v1.1",
                    StringListCodec.encode(listOf("ha.q.ch01.001")), 1, "COMPLETED",
                    1_000L, 7_000L, 7_000L, null,
                ),
            )
            db.practiceDao().insertAnswer(
                UserAnswerEntity(
                    "answer-$kp", "practice-$kp", "ha.q.ch01.001", kp, 1, "v1.1",
                    StringListCodec.encode(listOf("a")), StringListCodec.encode(listOf("a")), true, 7_000L,
                ),
            )
            db.reviewDao().upsertSchedule(
                ReviewScheduleEntity(
                    "review:$kp:ha.q.ch01.001", kp, "ha.q.ch01.001", "ACTIVE", 1,
                    9_000L, 1_000L, 7_000L, null, 1, "answer-$kp", 7_000L,
                ),
            )
            db.masteryDao().upsert(
                UserMasteryEntity(kp, 70 + index, 70 + index, 70 + index, 70 + index, 1, 1, "v1.1", 7_000L, 7_000L),
            )
        }
    }

    /**
     * Byte-for-byte dump of a table (column order = entity declaration order).
     * Column counts are hard-coded to avoid depending on a dynamic columnCount
     * API; they match the Room entities of the CURRENT schema.
     */
    private suspend fun dumpTable(table: String, columnCount: Int): String =
        db.useReaderConnection { connection ->
            connection.usePrepared("SELECT * FROM $table") { statement ->
                val sb = StringBuilder()
                while (statement.step()) {
                    for (i in 0 until columnCount) {
                        // Nullable columns must not crash the byte-dump.
                        val value = runCatching { statement.getText(i) }.getOrNull() ?: "NULL"
                        sb.append(value).append('|')
                    }
                    sb.append('\n')
                }
                sb.toString()
            }
        }

    private suspend fun dumpAll(): Map<String, String> = mapOf(
        "user_mastery" to dumpTable("user_mastery", 10),
        "review_schedule" to dumpTable("review_schedule", 12),
        "user_answer" to dumpTable("user_answer", 10),
        "practice_session" to dumpTable("practice_session", 12),
        "user_knowledge_progress" to dumpTable("user_knowledge_progress", 9),
        "user_card_progress" to dumpTable("user_card_progress", 5),
        "study_session" to dumpTable("study_session", 9),
    )

    @Test
    fun fullChapterTestLeavesAllOtherDomainsUntouched() = runBlocking {
        // Seed reading COMPLETED for ALL KPs so the test can actually start
        // (the unlock rule needs it) — this is PRE-state, not part of the test.
        kpIds.forEach { kp ->
            db.learningProgressDao().upsertKnowledgeProgress(
                UserKnowledgeProgressEntity(kp, "COMPLETED", 1_000L, 2_000L, 3_000L, null, null, null, 2_000L),
            )
        }
        val before = dumpAll()

        // Full chapter test: answer all 10 questions (mix correct / wrong).
        val started = repository.startOrResume(chapterId) as ChapterTestRepository.StartResult.Started
        val attemptId = started.attempt.id
        repeat(10) { index ->
            val attempt = repository.observeAttempt(attemptId).first()!!
            val snapshot = attempt.questions[attempt.currentQuestionIndex]
            val selection = if (index % 2 == 0) {
                snapshot.correctOptionIds
            } else {
                setOf(snapshot.options.first { it.optionId !in snapshot.correctOptionIds }.optionId)
            }
            repository.submitAnswer(attemptId, snapshot.questionId, selection)
        }
        assertEquals("COMPLETED", chapterTestDao.findAttempt(attemptId)?.status)

        // Every isolated domain is byte-for-byte identical.
        val after = dumpAll()
        isolatedTables.forEach { table ->
            assertEquals("$table changed after a chapter test", before.getValue(table), after.getValue(table))
        }
        // And the ONLY rows written by the chapter test live in its own tables.
        assertEquals(10, chapterTestDao.findAnswersForAttempt(attemptId).size)
    }

    /** P5-02F: annotation CRUD and search preserve nonzero state in every business domain. */
    @Test
    fun learningToolsAndSearchLeaveAllBusinessDomainsUntouched() = runBlocking {
        kpIds.forEach { kp ->
            db.learningProgressDao().upsertKnowledgeProgress(
                UserKnowledgeProgressEntity(kp, "COMPLETED", 1_000L, 2_000L, 3_000L, null, null, null, 2_000L),
            )
        }
        val started = repository.startOrResume(chapterId) as ChapterTestRepository.StartResult.Started
        val attemptId = started.attempt.id
        repeat(10) {
            val attempt = repository.observeAttempt(attemptId).first()!!
            val question = attempt.questions[attempt.currentQuestionIndex]
            repository.submitAnswer(attemptId, question.questionId, question.correctOptionIds)
        }
        assertEquals("COMPLETED", chapterTestDao.findAttempt(attemptId)?.status)
        val tables = isolatedTables + listOf("chapter_test_attempt", "chapter_test_answer")
        suspend fun snapshot(): Map<String, List<List<String?>>> = db.useReaderConnection { connection ->
            tables.associateWith { table ->
                val columns = connection.usePrepared("PRAGMA table_info($table)") { statement ->
                    var count = 0
                    while (statement.step()) count++
                    count
                }
                connection.usePrepared("SELECT * FROM $table ORDER BY 1") { statement ->
                    buildList {
                        while (statement.step()) add((0 until columns).map { index ->
                            if (statement.isNull(index)) null else statement.getText(index)
                        })
                    }
                }
            }
        }
        val before = snapshot()
        before.forEach { (table, rows) -> assertTrue("$table fixture must be nonempty", rows.isNotEmpty()) }
        suspend fun assertUnchanged(stage: String) {
            val after = snapshot()
            tables.forEach { table -> assertEquals("$table changed after $stage", before[table], after[table]) }
        }
        val tools = LearningToolsRepositoryImpl(db, db.learningToolsDao(), clock)
        val search = LearningSearchRepositoryImpl(db.contentDao(), tools)
        val kp = kpIds.first()
        val block = "$kp.card01.block.000"
        assertTrue(tools.setFavorite(kp, true))
        assertTrue(tools.saveNote(block, "isolation-note-token"))
        assertTrue(tools.setHighlight(block, true))
        assertEquals(1, tools.observeFavoriteCount().first())
        assertEquals(1, tools.observeNoteCount().first())
        assertEquals(1, tools.observeHighlightCount().first())
        assertUnchanged("favorite/note/highlight creation")
        assertTrue(search.search("hello-agents.zh-cn", "isolation-note-token").any { it.stableResultId == "note:$block" })
        assertTrue(search.search("hello-agents.zh-cn", "智能体").isNotEmpty())
        assertTrue(search.search("hello-agents.zh-cn", " ").isEmpty())
        assertUnchanged("content/note/empty search")
        assertTrue(tools.saveNote(block, "edited-isolation-note"))
        assertTrue(tools.setFavorite(kp, false))
        assertTrue(tools.setHighlight(block, false))
        tools.deleteNote(block)
        assertEquals(0, tools.observeFavoriteCount().first())
        assertEquals(0, tools.observeNoteCount().first())
        assertEquals(0, tools.observeHighlightCount().first())
        assertUnchanged("annotation edit/removal")
    }

}
