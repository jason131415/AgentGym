package com.jason.agentgym.data.chaptertest

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.chaptertest.dao.ChapterTestDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.repository.ChapterTestRepositoryImpl
import com.jason.agentgym.domain.model.ChapterTestStatus
import com.jason.agentgym.domain.repository.ChapterTestRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Content Update Protection (P4-01 §10 / §13 / §28): chapter test user history
 * MUST survive live content changes —
 *  - question UPDATE (stem changed in the live table);
 *  - question DELETE (whole course question set removed, refs cascade away);
 *  - content version UPDATE (package row bumped).
 * After all three, the attempt / answers / frozen snapshots / historical result
 * must still be present and complete, because the rendering authority is the
 * snapshot, never the live question table.
 */
@RunWith(AndroidJUnit4::class)
class ChapterTestContentUpdateProtectionTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var context: android.content.Context
    private lateinit var db: AppDatabase
    private lateinit var chapterTestDao: ChapterTestDao
    private lateinit var importer: ContentImporter
    private lateinit var repository: ChapterTestRepositoryImpl
    private lateinit var clock: FakeClock
    private val chapterId = "ha.ch01"
    private val kpIds = listOf(
        "ha.ch01.s01.kp01", "ha.ch01.s01.kp02", "ha.ch01.s01.kp03",
        "ha.ch01.s02.kp01", "ha.ch01.s02.kp02", "ha.ch01.s02.kp03",
        "ha.ch01.s04.kp01", "ha.ch01.s04.kp02",
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        chapterTestDao = db.chapterTestDao()
        importer = ContentImporter(database = db, dao = db.contentDao(), chapterTestDao = chapterTestDao)
        clock = FakeClock()
        repository = ChapterTestRepositoryImpl(
            database = db,
            chapterTestDao = chapterTestDao,
            contentDao = db.contentDao(),
            learningProgressDao = db.learningProgressDao(),
            timeProvider = clock,
        )
        runBlocking {
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.1.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            assertTrue(importer.import(raw) is ContentImportResult.Imported)
            kpIds.forEach { kp ->
                db.learningProgressDao().upsertKnowledgeProgress(
                    com.jason.agentgym.core.database.UserKnowledgeProgressEntity(
                        kp, "COMPLETED", 1_000L, 2_000L, 2_000L, null, null, null, 2_000L,
                    ),
                )
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun historySurvivesQuestionUpdateDeleteAndContentVersionBump() = runBlocking {
        // ---- 1. Start an attempt and answer ALL 10 questions (8 correct) ----
        val started = repository.startOrResume(chapterId) as ChapterTestRepository.StartResult.Started
        val attemptId = started.attempt.id
        val q1 = started.attempt.questions[0]
        repeat(10) { index ->
            val attempt = repository.observeAttempt(attemptId).first()!!
            val snapshot = attempt.questions[attempt.currentQuestionIndex]
            val selection = if (index < 8) snapshot.correctOptionIds
            else setOf(snapshot.options.first { it.optionId !in snapshot.correctOptionIds }.optionId)
            repository.submitAnswer(attemptId, snapshot.questionId, selection)
        }
        assertEquals("COMPLETED", chapterTestDao.findAttempt(attemptId)?.status)

        val snapshotStem = q1.stem
        val frozenVersion = started.attempt.contentVersion

        // ---- 2. Simulate content updates against the LIVE tables ----
        // 2a. Question UPDATE: change the stem of q1 in place.
        db.useWriterConnection { connection ->
            connection.usePrepared(
                "UPDATE question SET stem = 'UPDATED STEM SHOULD NOT LEAK INTO HISTORY' WHERE id = '${q1.questionId}'",
            ) { it.step() }
        }
        // 2b. Content version UPDATE: bump the package row.
        db.useWriterConnection { connection ->
            connection.usePrepared(
                "UPDATE content_package SET contentVersion = '2.1+new' WHERE packageId = 'hello-agents.zh-cn'",
            ) { it.step() }
        }
        // 2c. Question DELETE: remove every question of the course (refs cascade).
        db.contentDao().deleteQuestionsForCourse("hello-agents.zh-cn")

        // ---- 3. Attempt / answers / snapshots / result all still exist ----
        val attempt = chapterTestDao.findAttempt(attemptId)
        assertNotNull(attempt)
        // The attempt is stamped with the version it was created under, NOT the new one.
        assertEquals(frozenVersion, attempt?.contentVersion)

        val answers = chapterTestDao.findAnswersForAttempt(attemptId)
        assertEquals(10, answers.size)
        assertTrue(answers.any { it.questionId == q1.questionId && it.isCorrect })

        // The frozen snapshot still carries the ORIGINAL stem.
        val decoded = ChapterTestSnapshotCodec.decode(attempt?.questionSnapshotsJson)
        assertEquals(10, decoded.size)
        assertEquals(snapshotStem, decoded.first { it.questionId == q1.questionId }.stem)

        // getResult renders fully from snapshots despite deleted live content.
        val result = repository.getResult(attemptId)
        assertNotNull(result)
        assertEquals(ChapterTestStatus.COMPLETED, result!!.attempt.status)
        assertEquals(10, result.questionResults.size)
        assertEquals(80, result.attempt.scorePercent)
        assertEquals(snapshotStem, result.questionResults[0].snapshot.stem)

        // The current live content has no test anymore (questions deleted) ->
        // NoTest on a new start; the user history is untouched.
        assertEquals(ChapterTestRepository.StartResult.NoTest, repository.startOrResume(chapterId))
        assertNotNull(chapterTestDao.findAttempt(attemptId))
    }
}
