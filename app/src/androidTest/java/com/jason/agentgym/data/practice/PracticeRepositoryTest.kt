package com.jason.agentgym.data.practice

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.MIGRATION_1_2
import com.jason.agentgym.core.database.MIGRATION_2_3
import com.jason.agentgym.core.database.MIGRATION_3_4
import com.jason.agentgym.core.database.MIGRATION_4_5
import com.jason.agentgym.core.database.MIGRATION_5_6
import com.jason.agentgym.core.database.MIGRATION_6_7
import com.jason.agentgym.core.database.MIGRATION_7_8
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.PracticeRepositoryImpl
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.domain.model.OptionShuffler
import com.jason.agentgym.domain.model.PracticeSessionStatus
import com.jason.agentgym.domain.repository.PracticeRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * PracticeRepository instrumented tests (P1-04 §24-27, §53-57, §61) on the REAL
 * bundled content:
 *  - NoQuestions / resume IN_PROGRESS / new session after completion;
 *  - questionIdsJson frozen at creation (session order can never regenerate);
 *  - submit = transaction: answer INSERT + index advance; last answer completes;
 *  - duplicate (sessionId, questionId) rejected (AlreadyAnswered, 1 row);
 *  - illegal option ids rejected (no row written);
 *  - full UserAnswer snapshot (selected / correct / questionVersion /
 *    contentVersion / answeredAt / isCorrect);
 *  - multiple_choice: a+b wrong, a+b+c+d wrong, a+b+c correct;
 *  - session resume across DB close/reopen (continues at Q2);
 *  - option order derived from (sessionId, questionId) stays identical after
 *    reopen.
 */
@RunWith(AndroidJUnit4::class)
class PracticeRepositoryTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var context: android.content.Context
    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var practiceDao: PracticeDao
    private lateinit var importer: ContentImporter
    private lateinit var questionRepository: QuestionRepositoryImpl
    private lateinit var contentRepository: ContentRepositoryImpl
    private lateinit var practiceRepository: PracticeRepositoryImpl
    private lateinit var clock: FakeClock

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        practiceDao = db.practiceDao()
        importer = ContentImporter(database = db, dao = dao)
        clock = FakeClock()
        questionRepository = QuestionRepositoryImpl(contentDao = dao)
        contentRepository = ContentRepositoryImpl(context = context, contentDao = dao, contentImporter = importer)
        practiceRepository = PracticeRepositoryImpl(
            database = db,
            practiceDao = practiceDao,
            questionRepository = questionRepository,
            contentRepository = contentRepository,
            contentDao = dao,
            reviewDao = db.reviewDao(),
            timeProvider = clock,
        )
        runBlocking {
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            val result = importer.import(raw)
            assertTrue("expected Imported, got $result", result is ContentImportResult.Imported)
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ---- §24: NoQuestions / resume / new-session rules ----

    @Test
    fun startOrResumeNoQuestionsNeverCreatesEmptySession() = runBlocking {
        val result = practiceRepository.startOrResume("ha.ch01.no-such-kp")
        assertEquals(PracticeRepository.StartResult.NoQuestions, result)
        assertEquals(0, practiceDao.findAnswersForSession("x").size)
        // no session rows at all
        assertTrue(db.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM practice_session") { st ->
                st.step()
                st.getLong(0) == 0L
            }
        })
    }

    @Test
    fun createResumeCompleteThenCreateNewSession() = runBlocking {
        val first = practiceRepository.startOrResume("ha.ch01.s01.kp01")
        assertTrue(first is PracticeRepository.StartResult.Started)
        val s1 = (first as PracticeRepository.StartResult.Started).session
        assertEquals("CHECKPOINT", s1.mode)
        assertEquals(listOf("ha.q.ch01.001", "ha.q.ch01.002"), s1.questionIds)
        assertEquals(0, s1.currentQuestionIndex)
        assertEquals(PracticeSessionStatus.IN_PROGRESS, s1.status)
        assertTrue(s1.contentVersion.isNotBlank())

        // Second startOrResume resumes the SAME in-progress session.
        val resumed = practiceRepository.startOrResume("ha.ch01.s01.kp01")
        assertTrue(resumed is PracticeRepository.StartResult.Resumed)
        assertEquals(s1.id, (resumed as PracticeRepository.StartResult.Resumed).session.id)

        // Answer both questions -> COMPLETED.
        practiceRepository.submitAnswer(s1.id, "ha.q.ch01.001", setOf("a")) // wrong
        val finished = practiceRepository.submitAnswer(s1.id, "ha.q.ch01.002", setOf("false")) // correct
        assertTrue(finished is PracticeRepository.SubmitResult.Submitted)
        val completedSession = (finished as PracticeRepository.SubmitResult.Submitted).session
        assertEquals(PracticeSessionStatus.COMPLETED, completedSession.status)
        assertEquals(2, completedSession.currentQuestionIndex)
        assertNotNull(completedSession.completedAt)

        // Completed session is not resumed; a NEW session is created.
        val second = practiceRepository.startOrResume("ha.ch01.s01.kp01")
        assertTrue(second is PracticeRepository.StartResult.Started)
        assertTrue((second as PracticeRepository.StartResult.Started).session.id != s1.id)
        // Historical answers are kept.
        assertEquals(2, practiceDao.findAnswersForSession(s1.id).size)
    }

    // ---- §54: UserAnswer snapshot ----

    @Test
    fun submittedAnswerPersistsFullSnapshot() = runBlocking {
        clock.now = 1_700_123_456_789L
        val started = practiceRepository.startOrResume("ha.ch01.s01.kp01")
        val session = (started as PracticeRepository.StartResult.Started).session

        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("a"))
        assertTrue(result is PracticeRepository.SubmitResult.Submitted)
        val answer = (result as PracticeRepository.SubmitResult.Submitted).answer

        assertEquals(session.id, answer.sessionId)
        assertEquals("ha.q.ch01.001", answer.questionId)
        assertEquals("ha.ch01.s01.kp01", answer.knowledgePointId)
        assertEquals(listOf("a"), answer.selectedOptionIds)
        assertEquals(listOf("b"), answer.correctOptionIds)
        assertEquals(1, answer.questionVersion)
        assertEquals(session.contentVersion, answer.contentVersion)
        assertFalse(answer.isCorrect)
        assertEquals(1_700_123_456_789L, answer.answeredAt)

        // Read back from the DB (persistence round-trip).
        val fromDb = practiceDao.findAnswersForSession(session.id).first()
        assertEquals(listOf("a"), com.jason.agentgym.data.content.util.StringListCodec.decode(fromDb.selectedOptionIdsJson))
        assertEquals(listOf("b"), com.jason.agentgym.data.content.util.StringListCodec.decode(fromDb.correctOptionIdsJson))
        assertFalse(fromDb.isCorrect)
    }

    // ---- §27 / §55: duplicate submission ----

    @Test
    fun duplicateSubmissionIsRejected() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        val first = practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("b"))
        assertTrue(first is PracticeRepository.SubmitResult.Submitted)

        val second = practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("b"))
        assertEquals(PracticeRepository.SubmitResult.AlreadyAnswered, second)

        // only one row exists for (sessionId, questionId)
        assertEquals(1, practiceDao.findAnswersForSession(session.id).size)
    }

    // ---- §53: illegal option ids ----

    @Test
    fun illegalOptionIdIsRejectedWithoutWriting() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("zzz-not-an-option"))
        assertTrue(result is PracticeRepository.SubmitResult.InvalidSelection)
        assertEquals(0, practiceDao.findAnswersForSession(session.id).size)
        // session index unchanged
        assertEquals(0, practiceRepository.getSession(session.id)!!.currentQuestionIndex)
    }

    @Test
    fun wrongQuestionForCurrentIndexIsRejected() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        // current question is 001; submitting 002 must fail
        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.002", setOf("false"))
        assertTrue(result is PracticeRepository.SubmitResult.InvalidSelection)
        assertEquals(0, practiceDao.findAnswersForSession(session.id).size)
    }

    @Test
    fun completedSessionRejectsFurtherAnswers() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("a"))
        practiceRepository.submitAnswer(session.id, "ha.q.ch01.002", setOf("false"))
        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("b"))
        assertEquals(PracticeRepository.SubmitResult.SessionAlreadyCompleted, result)
    }

    // ---- §61: multiple_choice exact-set judging (a+b / a+b+c+d / a+b+c) ----

    @Test
    fun multipleChoiceMissingOptionIsWrong() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp03") as PracticeRepository.StartResult.Started).session
        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.004", setOf("a", "b"))
        assertTrue(result is PracticeRepository.SubmitResult.Submitted)
        assertFalse((result as PracticeRepository.SubmitResult.Submitted).answer.isCorrect)
    }

    @Test
    fun multipleChoiceExtraOptionIsWrong() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp03") as PracticeRepository.StartResult.Started).session
        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.004", setOf("a", "b", "c", "d"))
        assertTrue(result is PracticeRepository.SubmitResult.Submitted)
        assertFalse((result as PracticeRepository.SubmitResult.Submitted).answer.isCorrect)
    }

    @Test
    fun multipleChoiceExactSetIsCorrect() = runBlocking {
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp03") as PracticeRepository.StartResult.Started).session
        val result = practiceRepository.submitAnswer(session.id, "ha.q.ch01.004", setOf("a", "b", "c"))
        assertTrue(result is PracticeRepository.SubmitResult.Submitted)
        val submitted = result as PracticeRepository.SubmitResult.Submitted
        assertTrue(submitted.answer.isCorrect)
        assertEquals(listOf("a", "b", "c"), submitted.answer.correctOptionIds)
        assertEquals(listOf("a", "b", "c"), submitted.answer.selectedOptionIds)
    }

    // ---- §52: true_false / scenario correctness via the real flow ----

    @Test
    fun trueFalseAndScenarioJudging() = runBlocking {
        val tf = (practiceRepository.startOrResume("ha.ch01.s04.kp01") as PracticeRepository.StartResult.Started).session
        val tfResult = practiceRepository.submitAnswer(tf.id, "ha.q.ch01.009", setOf("true"))
        assertTrue((tfResult as PracticeRepository.SubmitResult.Submitted).answer.isCorrect)

        val sc = (practiceRepository.startOrResume("ha.ch01.s02.kp02") as PracticeRepository.StartResult.Started).session
        val wrong = practiceRepository.submitAnswer(sc.id, "ha.q.ch01.006", setOf("b"))
        assertFalse((wrong as PracticeRepository.SubmitResult.Submitted).answer.isCorrect)
        val right = practiceRepository.submitAnswer(sc.id, "ha.q.ch01.007", setOf("a"))
        assertTrue((right as PracticeRepository.SubmitResult.Submitted).answer.isCorrect)
    }

    // ---- §56 / §57: session resume + option order across DB reopen ----

    @Test
    fun sessionResumesAfterDatabaseReopenAtNextQuestion() = runBlocking {
        val dbName = "practice_resume_test.db"
        context.deleteDatabase(dbName)

        // Phase 1: file-backed DB, import, start kp01, answer Q1.
        val db1 = Room.databaseBuilder(context, AppDatabase::class.java, dbName).build()
        val importer1 = ContentImporter(database = db1, dao = db1.contentDao())
        val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue(importer1.import(raw) is ContentImportResult.Imported)
        val repo1 = PracticeRepositoryImpl(
            database = db1,
            practiceDao = db1.practiceDao(),
            questionRepository = QuestionRepositoryImpl(db1.contentDao()),
            contentRepository = ContentRepositoryImpl(context, db1.contentDao(), importer1),
            contentDao = db1.contentDao(),
            reviewDao = db1.reviewDao(),
            timeProvider = clock,
        )
        val session = (repo1.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        repo1.submitAnswer(session.id, "ha.q.ch01.001", setOf("b")) // index -> 1
        val expectedOptions = OptionShuffler.displayOptions(
            options = QuestionRepositoryImpl(db1.contentDao()).getQuestion("ha.q.ch01.002")!!.options,
            shuffleOptions = true,
            sessionId = session.id,
            questionId = "ha.q.ch01.002",
        ).map { it.optionId }
        db1.close()

        // Phase 2: reopen the SAME file with explicit migrations -> resume.
        val db2 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
            .build()
        try {
            val repo2 = PracticeRepositoryImpl(
                database = db2,
                practiceDao = db2.practiceDao(),
                questionRepository = QuestionRepositoryImpl(db2.contentDao()),
                contentRepository = ContentRepositoryImpl(context, db2.contentDao(), importer1),
                contentDao = db2.contentDao(),
                reviewDao = db2.reviewDao(),
                timeProvider = clock,
            )
            val resumed = repo2.getSession(session.id)
            assertNotNull("session must survive reopen", resumed)
            assertEquals(1, resumed!!.currentQuestionIndex)
            assertEquals("ha.q.ch01.002", resumed.currentQuestionId)
            assertEquals(listOf("ha.q.ch01.001", "ha.q.ch01.002"), resumed.questionIds)
            assertEquals(1, repo2.getAnswersForSession(session.id).size)
            assertEquals("b", repo2.getAnswersForSession(session.id)[0].correctOptionIds.joinToString())

            // Option order for Q2 derived from (sessionId, questionId) is identical.
            val afterOptions = OptionShuffler.displayOptions(
                options = QuestionRepositoryImpl(db2.contentDao()).getQuestion("ha.q.ch01.002")!!.options,
                shuffleOptions = true,
                sessionId = session.id,
                questionId = "ha.q.ch01.002",
            ).map { it.optionId }
            assertEquals("option order must be stable across reopen", expectedOptions, afterOptions)

            // Answer Q2 -> COMPLETED, all history persisted.
            val last = repo2.submitAnswer(session.id, "ha.q.ch01.002", setOf("false"))
            assertTrue(last is PracticeRepository.SubmitResult.Submitted)
            assertTrue((last as PracticeRepository.SubmitResult.Submitted).session.status == PracticeSessionStatus.COMPLETED)
            assertEquals(2, repo2.getAnswersForSession(session.id).size)
        } finally {
            db2.close()
            context.deleteDatabase(dbName)
        }
    }
}
