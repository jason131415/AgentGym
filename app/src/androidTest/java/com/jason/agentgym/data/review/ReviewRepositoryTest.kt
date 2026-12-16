package com.jason.agentgym.data.review

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.ReviewScheduleEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.PracticeRepositoryImpl
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.data.repository.ReviewRepositoryImpl
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.model.PracticeSessionStatus
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.ReviewRepository
import com.jason.agentgym.domain.review.ReviewScheduler
import kotlinx.coroutines.flow.first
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
 * ReviewRepository / PracticeRepository P2-01 integration tests (§45-52, §54,
 * §62, §65) on the REAL bundled content with a FakeClock.
 *
 * Covered:
 *  - CHECKPOINT wrong creates ACTIVE stage-0 schedule due +1 day (reviewCount 0);
 *  - CHECKPOINT correct never creates/advances a schedule;
 *  - repeated CHECKPOINT wrong never duplicates (review_schedule count stays 1)
 *    and resets stage 0 due +1 day;
 *  - a COMPLETED schedule is reactivated by a new CHECKPOINT wrong;
 *  - full 1 -> 3 -> 7 -> 30 -> COMPLETED chain (reviewCount = 4);
 *  - REVIEW wrong resets from ANY stage to stage 0 due +1 day;
 *  - REVIEW session create / resume / recreate + mode + reviewScheduleId;
 *  - REVIEW answers are recorded as full UserAnswer snapshots;
 *  - practice stats isolation: REVIEW answers never pollute CHECKPOINT accuracy;
 *  - transaction rollback: a failing ReviewSchedule write rolls back the whole
 *    submit (no UserAnswer, no session advance, no schedule).
 */
@RunWith(AndroidJUnit4::class)
class ReviewRepositoryTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var context: android.content.Context
    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var practiceDao: PracticeDao
    private lateinit var reviewDao: ReviewDao
    private lateinit var importer: ContentImporter
    private lateinit var clock: FakeClock
    private lateinit var practiceRepository: PracticeRepositoryImpl
    private lateinit var reviewRepository: ReviewRepositoryImpl

    private val kp = "ha.ch01.s01.kp01"
    private val q1 = "ha.q.ch01.001"
    private val q2 = "ha.q.ch01.002"
    private val day = ReviewScheduler.DAY_MILLIS

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        practiceDao = db.practiceDao()
        reviewDao = db.reviewDao()
        importer = ContentImporter(database = db, dao = dao)
        clock = FakeClock()
        val questionRepository = QuestionRepositoryImpl(dao)
        val contentRepository = ContentRepositoryImpl(context, dao, importer)
        practiceRepository = PracticeRepositoryImpl(
            database = db,
            practiceDao = practiceDao,
            questionRepository = questionRepository,
            contentRepository = contentRepository,
            contentDao = dao,
            reviewDao = reviewDao,
            timeProvider = clock,
        )
        reviewRepository = ReviewRepositoryImpl(
            database = db,
            reviewDao = reviewDao,
            practiceDao = practiceDao,
            questionRepository = questionRepository,
            contentRepository = contentRepository,
            contentDao = dao,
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

    /** Answer Q1 wrong in a fresh CHECKPOINT session, then COMPLETE the session
     * (Q2 correct) so a later startOrResume creates a NEW session — repeated
     * wrong answers each go through a fresh session, never a resume. */
    private suspend fun checkpointWrongQ1(): com.jason.agentgym.domain.model.PracticeSession {
        val started = practiceRepository.startOrResume(kp)
        val session = (started as PracticeRepository.StartResult.Started).session
        val result = practiceRepository.submitAnswer(session.id, q1, setOf("a")) // wrong (correct = b)
        assertTrue("expected Submitted, got $result", result is PracticeRepository.SubmitResult.Submitted)
        // Complete the session so the next startOrResume creates a new one.
        practiceRepository.submitAnswer(session.id, q2, setOf("false")) // correct
        return session
    }

    private suspend fun advanceToDue(scheduleId: String) {
        clock.now = checkNotNull(reviewDao.findSchedule(scheduleId)?.nextDueAt)
    }

    @Test
    fun upcomingScheduleCannotStartReview() = runBlocking {
        val startedAt = clock.now
        checkpointWrongQ1()
        val schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(startedAt + day, schedule.nextDueAt)

        assertEquals(
            ReviewRepository.StartReviewResult.NotDue(startedAt + day),
            reviewRepository.startOrResumeReview(schedule.id),
        )
        assertNull(practiceDao.findInProgressReviewSession(schedule.id))

        clock.now = startedAt + day
        val started = reviewRepository.startOrResumeReview(schedule.id)
        assertTrue(started is ReviewRepository.StartReviewResult.Started)
        assertEquals(schedule.id, (started as ReviewRepository.StartReviewResult.Started).session.reviewScheduleId)
    }

    @Test
    fun resetScheduleBlocksOldInProgressReviewUntilDue() = runBlocking {
        checkpointWrongQ1()
        val scheduleId = reviewDao.findScheduleByKey(kp, q1)!!.id
        advanceToDue(scheduleId)
        val first = reviewRepository.startOrResumeReview(scheduleId)
        assertTrue(first is ReviewRepository.StartReviewResult.Started)
        val oldSessionId = (first as ReviewRepository.StartReviewResult.Started).session.id

        clock.now += 3_600_000L
        checkpointWrongQ1()
        val resetDueAt = checkNotNull(reviewDao.findSchedule(scheduleId)?.nextDueAt)
        assertEquals(clock.now + day, resetDueAt)
        assertEquals(
            ReviewRepository.StartReviewResult.NotDue(resetDueAt),
            reviewRepository.startOrResumeReview(scheduleId),
        )
        assertEquals(oldSessionId, practiceDao.findInProgressReviewSession(scheduleId)?.id)

        clock.now = resetDueAt
        val resumed = reviewRepository.startOrResumeReview(scheduleId)
        assertTrue(resumed is ReviewRepository.StartReviewResult.Resumed)
        assertEquals(oldSessionId, (resumed as ReviewRepository.StartReviewResult.Resumed).session.id)
    }

    // ---- §45: CHECKPOINT wrong -> ACTIVE stage 0 due +1 day, reviewCount 0 ----

    @Test
    fun checkpointWrongCreatesStage0ScheduleDueIn1Day() = runBlocking {
        clock.now = 1_700_000_000_000L
        val session = checkpointWrongQ1()

        val schedule = reviewDao.findScheduleByKey(kp, q1)
        assertNotNull("CHECKPOINT wrong must create a ReviewSchedule", schedule)
        assertEquals(ReviewScheduler.STATUS_ACTIVE, schedule!!.status)
        assertEquals(0, schedule.stage)
        assertEquals(1_700_000_000_000L + day, schedule.nextDueAt)
        assertEquals(1_700_000_000_000L, schedule.firstScheduledAt)
        assertEquals(0, schedule.reviewCount)
        assertNull(schedule.completedAt)
        assertNull("lastReviewedAt must stay null (CHECKPOINT is not a review)", schedule.lastReviewedAt)
        assertEquals("review:$kp:$q1", schedule.id)

        // The UserAnswer is persisted with the full snapshot.
        val answers = practiceDao.findAnswersForSession(session.id)
        val answer = answers.first { it.questionId == q1 }
        assertFalse(answer.isCorrect)
        assertEquals(listOf("a"), com.jason.agentgym.data.content.util.StringListCodec.decode(answer.selectedOptionIdsJson))
        assertEquals(listOf("b"), com.jason.agentgym.data.content.util.StringListCodec.decode(answer.correctOptionIdsJson))
        assertEquals(1, answer.questionVersion)
        assertEquals(1_700_000_000_000L, answer.answeredAt)

        // Due/upcoming classification (FakeClock, no real waiting).
        assertTrue(reviewDao.observeDueSchedules(1_700_000_000_000L).first().isEmpty())
        assertEquals(1, reviewDao.observeUpcomingSchedules(1_700_000_000_000L).first().size)
        // One day later -> due.
        assertEquals(1, reviewDao.observeDueSchedules(1_700_000_000_000L + day).first().size)
        assertTrue(reviewDao.observeUpcomingSchedules(1_700_000_000_000L + day).first().isEmpty())
    }

    // ---- §14: CHECKPOINT correct never creates / advances ----

    @Test
    fun checkpointCorrectDoesNotCreateSchedule() = runBlocking {
        // Q1 wrong (creates the Q1 schedule), Q2 correct (must NOT create one).
        val session = checkpointWrongQ1()
        assertNotNull(reviewDao.findScheduleByKey(kp, q1))
        assertNull("a correct CHECKPOINT answer must never create a schedule", reviewDao.findScheduleByKey(kp, q2))
        assertEquals(1, reviewDao.countAll())
    }

    @Test
    fun checkpointCorrectDoesNotAdvanceExistingSchedule() = runBlocking {
        // Create schedule at stage 1 via checkpoint wrong + one review correct.
        checkpointWrongQ1()
        advanceToDue(reviewDao.findScheduleByKey(kp, q1)!!.id)
        val firstReview = reviewRepository.startOrResumeReview(reviewDao.findScheduleByKey(kp, q1)!!.id)
        assertTrue(firstReview is ReviewRepository.StartReviewResult.Started)
        practiceRepository.submitAnswer(
            (firstReview as ReviewRepository.StartReviewResult.Started).session.id,
            q1,
            setOf("b"),
        ) // review correct -> stage 1
        assertEquals(1, reviewDao.findScheduleByKey(kp, q1)!!.stage)

        // A CHECKPOINT correct answer must NOT advance the review stage.
        val session = (practiceRepository.startOrResume(kp) as PracticeRepository.StartResult.Started).session
        practiceRepository.submitAnswer(session.id, q1, setOf("b")) // correct
        val schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals("CHECKPOINT correct must not advance the review stage", 1, schedule.stage)
        assertEquals(1, schedule.reviewCount)
    }

    // ---- §49: dedup — repeated wrong answers never create extra rows ----

    @Test
    fun repeatedCheckpointWrongNeverDuplicatesSchedule() = runBlocking {
        var now = 1_700_000_000_000L
        repeat(3) {
            now += 3_600_000L
            clock.now = now
            checkpointWrongQ1()
        }
        assertEquals("3 wrong answers -> exactly 1 schedule", 1, reviewDao.countAll())
        val schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(0, schedule.stage)
        assertEquals("reset due: now + 1 day", clock.now + day, schedule.nextDueAt)
        assertEquals("reviewCount only counts REVIEW answers", 0, schedule.reviewCount)
        // Stable identity across resets.
        assertEquals("review:$kp:$q1", schedule.id)
    }

    // ---- §45: a COMPLETED schedule is reactivated by a new CHECKPOINT wrong ----

    @Test
    fun completedScheduleWrongCheckpointReactivates() = runBlocking {
        // 1. Build a COMPLETED schedule (1 checkpoint wrong + 4 review corrects).
        clock.now = 1_700_000_000_000L
        checkpointWrongQ1()
        repeat(4) {
            val schedule = reviewDao.findScheduleByKey(kp, q1)!!
            clock.now = checkNotNull(schedule.nextDueAt)
            val review = reviewRepository.startOrResumeReview(schedule.id)
            assertTrue(review is ReviewRepository.StartReviewResult.Started)
            practiceRepository.submitAnswer(
                (review as ReviewRepository.StartReviewResult.Started).session.id,
                q1,
                setOf("b"),
            )
        }
        val completed = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(ReviewScheduler.STATUS_COMPLETED, completed.status)
        assertNull(completed.nextDueAt)
        assertEquals(4, completed.reviewCount)

        // 2. New CHECKPOINT wrong -> reactivated.
        clock.now += 2 * day
        checkpointWrongQ1()
        val reactivated = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(ReviewScheduler.STATUS_ACTIVE, reactivated.status)
        assertEquals(0, reactivated.stage)
        assertEquals(clock.now + day, reactivated.nextDueAt)
        assertNull("reactivation clears completedAt", reactivated.completedAt)
        assertEquals("history is preserved, not wiped", 4, reactivated.reviewCount)
        assertEquals(1, reviewDao.countAll())
    }

    // ---- §62: full 1 -> 3 -> 7 -> 30 chain, reviewCount = 4 ----

    @Test
    fun fullReviewCycle1To3To7To30Completes() = runBlocking {
        var now = 1_700_000_000_000L
        clock.now = now

        // CHECKPOINT wrong -> stage 0, due +1d
        checkpointWrongQ1()
        var schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(0, schedule.stage)
        assertEquals(now + day, schedule.nextDueAt)

        // Review 1 correct (+1d due) -> stage 1, +3d
        now += day
        clock.now = now
        var review = reviewRepository.startOrResumeReview(schedule.id)
        practiceRepository.submitAnswer((review as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("b"))
        schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(1, schedule.stage)
        assertEquals(now + 3 * day, schedule.nextDueAt)
        assertEquals(1, schedule.reviewCount)
        assertEquals(now, schedule.lastReviewedAt)
        assertNotNull(schedule.lastReviewAnswerId)

        // Review 2 correct (+3d due) -> stage 2, +7d
        now += 3 * day
        clock.now = now
        review = reviewRepository.startOrResumeReview(schedule.id)
        practiceRepository.submitAnswer((review as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("b"))
        schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(2, schedule.stage)
        assertEquals(now + 7 * day, schedule.nextDueAt)
        assertEquals(2, schedule.reviewCount)

        // Review 3 correct (+7d due) -> stage 3, +30d
        now += 7 * day
        clock.now = now
        review = reviewRepository.startOrResumeReview(schedule.id)
        practiceRepository.submitAnswer((review as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("b"))
        schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(3, schedule.stage)
        assertEquals(now + 30 * day, schedule.nextDueAt)
        assertEquals(3, schedule.reviewCount)

        // Review 4 correct (+30d due) -> COMPLETED
        now += 30 * day
        clock.now = now
        review = reviewRepository.startOrResumeReview(schedule.id)
        practiceRepository.submitAnswer((review as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("b"))
        schedule = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(ReviewScheduler.STATUS_COMPLETED, schedule.status)
        assertNull(schedule.nextDueAt)
        assertEquals(now, schedule.completedAt)
        assertEquals(4, schedule.reviewCount)
    }

    // ---- §47: REVIEW wrong resets from ANY stage ----

    @Test
    fun reviewWrongResetsToStage0FromAnyStage() = runBlocking {
        var now = 1_700_000_000_000L
        clock.now = now
        checkpointWrongQ1()
        var schedule = reviewDao.findScheduleByKey(kp, q1)!!

        // Advance to stage 2 with 2 review-corrects.
        repeat(2) {
            now = checkNotNull(schedule.nextDueAt)
            clock.now = now
            val review = reviewRepository.startOrResumeReview(schedule.id)
            practiceRepository.submitAnswer((review as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("b"))
            schedule = reviewDao.findScheduleByKey(kp, q1)!!
        }
        assertEquals(2, schedule.stage)
        assertEquals(2, schedule.reviewCount)

        // Wrong review at stage 2 -> reset stage 0 due +1 day.
        now = checkNotNull(schedule.nextDueAt)
        clock.now = now
        val wrongReview = reviewRepository.startOrResumeReview(schedule.id)
        practiceRepository.submitAnswer((wrongReview as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("a"))
        val reset = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(ReviewScheduler.STATUS_ACTIVE, reset.status)
        assertEquals(0, reset.stage)
        assertEquals(now + day, reset.nextDueAt)
        assertNull(reset.completedAt)
        assertEquals(3, reset.reviewCount)
        assertEquals(now, reset.lastReviewedAt)
    }

    // ---- §24-25 / §54: REVIEW session create / resume / mode / recreate ----

    @Test
    fun reviewSessionCreateResumeAndRecreate() = runBlocking {
        clock.now = 1_700_000_000_000L
        checkpointWrongQ1()
        val scheduleId = reviewDao.findScheduleByKey(kp, q1)!!.id
        advanceToDue(scheduleId)

        // First click -> new REVIEW session (mode REVIEW, reviewScheduleId set, 1 question).
        val first = reviewRepository.startOrResumeReview(scheduleId)
        assertTrue(first is ReviewRepository.StartReviewResult.Started)
        val session1 = (first as ReviewRepository.StartReviewResult.Started).session
        assertEquals("REVIEW", session1.mode)
        assertEquals(scheduleId, session1.reviewScheduleId)
        assertEquals(listOf(q1), session1.questionIds)
        assertEquals(1, session1.totalQuestions)
        assertEquals(PracticeSessionStatus.IN_PROGRESS, session1.status)

        // Second click before answering -> RESUMED, same session (never duplicate).
        val second = reviewRepository.startOrResumeReview(scheduleId)
        assertTrue(second is ReviewRepository.StartReviewResult.Resumed)
        assertEquals(session1.id, (second as ReviewRepository.StartReviewResult.Resumed).session.id)

        // Complete the review (answer the single question).
        val submitted = practiceRepository.submitAnswer(session1.id, q1, setOf("b"))
        assertTrue(submitted is PracticeRepository.SubmitResult.Submitted)
        assertEquals(PracticeSessionStatus.COMPLETED, (submitted as PracticeRepository.SubmitResult.Submitted).session.status)

        // Third click after completion -> a NEW session (the old one is done).
        advanceToDue(scheduleId)
        val third = reviewRepository.startOrResumeReview(scheduleId)
        assertTrue(third is ReviewRepository.StartReviewResult.Started)
        assertTrue((third as ReviewRepository.StartReviewResult.Started).session.id != session1.id)
    }

    @Test
    fun unfinishedReviewDoesNotResumeAsCheckpointPractice() = runBlocking {
        checkpointWrongQ1()
        val scheduleId = reviewDao.findScheduleByKey(kp, q1)!!.id
        advanceToDue(scheduleId)
        val review = reviewRepository.startOrResumeReview(scheduleId)
        assertTrue(review is ReviewRepository.StartReviewResult.Started)
        val reviewSessionId = (review as ReviewRepository.StartReviewResult.Started).session.id

        // Practice's Continue state must only represent CHECKPOINT work.
        assertTrue(practiceDao.observeInProgressSessions(listOf(kp)).first().isEmpty())
        val checkpoint = practiceRepository.startOrResume(kp)
        assertTrue(checkpoint is PracticeRepository.StartResult.Started)
        val checkpointSessionId = (checkpoint as PracticeRepository.StartResult.Started).session.id
        assertTrue(checkpointSessionId != reviewSessionId)
        assertEquals("CHECKPOINT", practiceDao.findSession(checkpointSessionId)!!.mode)
        assertEquals(
            listOf(checkpointSessionId),
            practiceDao.observeInProgressSessions(listOf(kp)).first().map { it.id },
        )
        assertEquals(reviewSessionId, practiceDao.findInProgressReviewSession(scheduleId)!!.id)
    }

    // ---- §54 / §67: REVIEW answers are full UserAnswer snapshots ----

    @Test
    fun reviewAnswerPersistsFullSnapshot() = runBlocking {
        clock.now = 1_700_000_000_000L
        checkpointWrongQ1()
        clock.now = 1_700_086_400_000L
        val schedule = reviewDao.findScheduleByKey(kp, q1)!!
        val review = reviewRepository.startOrResumeReview(schedule.id)
        val session = (review as ReviewRepository.StartReviewResult.Started).session

        practiceRepository.submitAnswer(session.id, q1, setOf("b")) // correct review

        val answers = practiceDao.findAnswersForSession(session.id)
        assertEquals(1, answers.size)
        val answer = answers.first()
        assertEquals("REVIEW", practiceDao.findSession(session.id)!!.mode)
        assertEquals(listOf("b"), com.jason.agentgym.data.content.util.StringListCodec.decode(answer.selectedOptionIdsJson))
        assertEquals(listOf("b"), com.jason.agentgym.data.content.util.StringListCodec.decode(answer.correctOptionIdsJson))
        assertTrue(answer.isCorrect)
        assertEquals(1, answer.questionVersion)
        assertEquals(1_700_086_400_000L, answer.answeredAt)
    }

    // ---- §65: REVIEW answers never pollute CHECKPOINT practice stats ----

    @Test
    fun reviewAnswersDoNotPolluteCheckpointStats() = runBlocking {
        clock.now = 1_700_000_000_000L
        // CHECKPOINT: answer ONLY Q1 (wrong) — 1 checkpoint answer, 0 correct.
        // The session stays IN_PROGRESS, which is fine: stats filter by mode.
        val started = practiceRepository.startOrResume(kp)
        val session = (started as PracticeRepository.StartResult.Started).session
        assertTrue(practiceRepository.submitAnswer(session.id, q1, setOf("a")) is PracticeRepository.SubmitResult.Submitted)

        // REVIEW: Q1 correct twice (2 review answers — same question, same KP).
        repeat(2) {
            val schedule = reviewDao.findScheduleByKey(kp, q1)!!
            clock.now = checkNotNull(schedule.nextDueAt)
            val review = reviewRepository.startOrResumeReview(schedule.id)
            practiceRepository.submitAnswer((review as ReviewRepository.StartReviewResult.Started).session.id, q1, setOf("b"))
        }

        // All 3 answers for Q1 ARE recorded as full UserAnswer history
        // (1 CHECKPOINT + 2 REVIEW — each a complete snapshot)…
        val totalAnswersForQ1 = db.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM user_answer WHERE questionId = '$q1'") { st ->
                st.step()
                st.getLong(0)
            }
        }
        assertEquals(3, totalAnswersForQ1)

        // …but the Practice tab stats count ONLY mode = CHECKPOINT answers.
        val stats = practiceDao.observeAnswerStats(listOf(kp)).first()
        assertEquals(1, stats.size)
        assertEquals("answeredCount must be 1 (only the CHECKPOINT answer)", 1, stats[0].answeredCount)
        assertEquals("correctCount must be 0 (CHECKPOINT Q1 was wrong)", 0, stats[0].correctCount)
    }

    // ---- §50-51: transaction rollback ----

    @Test
    fun failedScheduleWriteRollsBackWholeSubmit() = runBlocking {
        clock.now = 1_700_000_000_000L
        // Replace the reviewDao with one whose upsert ALWAYS throws.
        val throwingDao = ThrowingReviewDao(reviewDao)
        val throwingPracticeRepo = PracticeRepositoryImpl(
            database = db,
            practiceDao = practiceDao,
            questionRepository = QuestionRepositoryImpl(dao),
            contentRepository = ContentRepositoryImpl(context, dao, importer),
            contentDao = dao,
            reviewDao = throwingDao,
            timeProvider = clock,
        )

        val started = throwingPracticeRepo.startOrResume(kp)
        val session = (started as PracticeRepository.StartResult.Started).session
        val result = throwingPracticeRepo.submitAnswer(session.id, q1, setOf("a")) // wrong
        assertTrue("schedule write failure must surface as InvalidSelection", result is PracticeRepository.SubmitResult.InvalidSelection)

        // The whole transaction rolled back: no answer row, no index advance,
        // no schedule — no half state.
        assertEquals(0, practiceDao.findAnswersForSession(session.id).size)
        assertEquals(0, practiceDao.findSession(session.id)!!.currentQuestionIndex)
        assertEquals("IN_PROGRESS", practiceDao.findSession(session.id)!!.status)
        assertEquals(0, reviewDao.countAll())
    }

    /** ReviewDao that fails ONLY on upsert (simulates a mid-transaction failure). */
    private class ThrowingReviewDao(private val delegate: ReviewDao) : ReviewDao {
        override fun observeSchedulesForKnowledgePoints(knowledgePointIds: List<String>) =
            delegate.observeSchedulesForKnowledgePoints(knowledgePointIds)
        override suspend fun findSchedulesForKnowledgePoint(knowledgePointId: String) =
            delegate.findSchedulesForKnowledgePoint(knowledgePointId)

        override suspend fun findSchedule(scheduleId: String) = delegate.findSchedule(scheduleId)

        override suspend fun findScheduleByLineage(knowledgePointId: String, assessmentKey: String) = delegate.findScheduleByLineage(knowledgePointId, assessmentKey)

        override suspend fun findScheduleByKey(knowledgePointId: String, questionId: String) =
            delegate.findScheduleByKey(knowledgePointId, questionId)

        override fun observeSchedule(scheduleId: String) = delegate.observeSchedule(scheduleId)

        override fun observeActiveSchedules() = delegate.observeActiveSchedules()

        override fun observeDueSchedules(now: Long) = delegate.observeDueSchedules(now)

        override fun observeUpcomingSchedules(now: Long) = delegate.observeUpcomingSchedules(now)

        override fun observeCompletedCount() = delegate.observeCompletedCount()

        override suspend fun countAll() = delegate.countAll()

        override suspend fun upsertSchedule(entity: ReviewScheduleEntity) {
            throw IllegalStateException("boom: schedule write failed")
        }

        override suspend fun deleteAllReviewSchedules() = delegate.deleteAllReviewSchedules()
    }
}
