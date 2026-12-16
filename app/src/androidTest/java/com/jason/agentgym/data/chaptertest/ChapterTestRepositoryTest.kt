package com.jason.agentgym.data.chaptertest

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.ChapterTestAttemptEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.chaptertest.dao.ChapterTestDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.repository.ChapterTestRepositoryImpl
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.domain.model.ChapterTestStatus
import com.jason.agentgym.domain.model.QuestionType
import com.jason.agentgym.domain.repository.ChapterTestRepository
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
 * ChapterTestRepository instrumented tests (P4-01 §16-19, §28) on the REAL
 * bundled V1.1 content:
 *  - NoTest (V1.0 package has no chapterTestQuestionIds);
 *  - Locked until ALL current KPs are read COMPLETED (unlock rule §15);
 *  - Start freezes 10 multi-KP snapshots (≥2 KP each, 8/8 KP coverage);
 *  - Resume only the CURRENT content version's IN_PROGRESS attempt;
 *  - old-version IN_PROGRESS attempts are ABANDONED on a new start;
 *  - option order is stable per (attemptId, questionId) across DB reopen;
 *  - submit only the current question; snapshot-option validation;
 *  - duplicate submit rejected (repository + DB unique index);
 *  - 8/10 -> 80 PASS, 7/10 -> 70 FAIL (score rule §18);
 *  - retake creates a NEW attempt, completed attempts never overwritten;
 *  - overview bestScore / passedEver / attemptCount count ONLY the current
 *    content version; old-version history is kept and flagged (§19).
 */
@RunWith(AndroidJUnit4::class)
class ChapterTestRepositoryTest {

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
            val result = importer.import(raw)
            assertTrue("expected Imported, got $result", result is ContentImportResult.Imported)
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun completeReading() {
        kpIds.forEachIndexed { index, kp ->
            db.learningProgressDao().upsertKnowledgeProgress(
                com.jason.agentgym.core.database.UserKnowledgeProgressEntity(
                    knowledgePointId = kp,
                    status = "COMPLETED",
                    firstStartedAt = 1_000L,
                    lastStudiedAt = 2_000L + index,
                    completedAt = 2_000L + index,
                    completedContentVersion = null,
                    currentCardId = null,
                    currentBlockIndex = null,
                    updatedAt = 2_000L + index,
                ),
            )
        }
    }

    private suspend fun startedAttempt(): com.jason.agentgym.domain.model.ChapterTestAttempt {
        val result = repository.startOrResume(chapterId)
        assertTrue("expected Started, got $result", result is ChapterTestRepository.StartResult.Started)
        return (result as ChapterTestRepository.StartResult.Started).attempt
    }

    private suspend fun attemptById(id: String): com.jason.agentgym.domain.model.ChapterTestAttempt? =
        repository.observeAttempt(id).first()

    /** Submit the attempt's CURRENT question with its correct set. */
    private suspend fun submitCorrect(attemptId: String) {
        val attempt = attemptById(attemptId)!!
        val snapshot = attempt.questions[attempt.currentQuestionIndex]
        val result = repository.submitAnswer(attemptId, snapshot.questionId, snapshot.correctOptionIds)
        assertTrue("expected Submitted, got $result", result is ChapterTestRepository.SubmitResult.Submitted)
        assertTrue((result as ChapterTestRepository.SubmitResult.Submitted).answer.isCorrect)
    }

    /** Submit the attempt's CURRENT question with one wrong option (legal selection). */
    private suspend fun submitWrong(attemptId: String) {
        val attempt = attemptById(attemptId)!!
        val snapshot = attempt.questions[attempt.currentQuestionIndex]
        val wrongId = snapshot.options.first { it.optionId !in snapshot.correctOptionIds }.optionId
        val result = repository.submitAnswer(attemptId, snapshot.questionId, setOf(wrongId))
        assertTrue("expected Submitted, got $result", result is ChapterTestRepository.SubmitResult.Submitted)
        assertFalse((result as ChapterTestRepository.SubmitResult.Submitted).answer.isCorrect)
    }

    // ---- §16: NoTest ----

    @Test
    fun v1_0PackageWithoutChapterTestRefsIsNoTest() = runBlocking {
        val db10 = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val importer10 = ContentImporter(database = db10, dao = db10.contentDao())
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            assertTrue(importer10.import(raw) is ContentImportResult.Imported)
            val repo10 = ChapterTestRepositoryImpl(
                database = db10,
                chapterTestDao = db10.chapterTestDao(),
                contentDao = db10.contentDao(),
                learningProgressDao = db10.learningProgressDao(),
                timeProvider = clock,
            )
            assertEquals(ChapterTestRepository.StartResult.NoTest, repo10.startOrResume(chapterId))
            assertEquals(0, db10.chapterTestDao().countChapterTestRefs())
        } finally {
            db10.close()
        }
    }

    @Test
    fun unknownChapterIsNotFound() = runBlocking {
        assertEquals(ChapterTestRepository.StartResult.NotFound, repository.startOrResume("ha.ch99"))
    }

    // ---- §15: unlock rule ----

    @Test
    fun lockedUntilAllKnowledgePointsCompleted() = runBlocking {
        val locked0 = repository.startOrResume(chapterId)
        assertTrue(locked0 is ChapterTestRepository.StartResult.Locked)
        assertEquals(0, (locked0 as ChapterTestRepository.StartResult.Locked).readingCompleted)
        assertEquals(8, locked0.readingTotal)

        // Complete 7 of 8 -> still locked.
        kpIds.take(7).forEach { kp ->
            db.learningProgressDao().upsertKnowledgeProgress(
                com.jason.agentgym.core.database.UserKnowledgeProgressEntity(
                    kp, "COMPLETED", 1_000L, 2_000L, 2_000L, null, null, null, 2_000L,
                ),
            )
        }
        val locked7 = repository.startOrResume(chapterId)
        assertTrue(locked7 is ChapterTestRepository.StartResult.Locked)
        assertEquals(7, (locked7 as ChapterTestRepository.StartResult.Locked).readingCompleted)

        // All 8 -> ready.
        completeReading()
        assertTrue(repository.startOrResume(chapterId) is ChapterTestRepository.StartResult.Started)
    }

    // ---- §10 / §11 / §16: start, snapshot freeze, resume ----

    @Test
    fun startFreezesTenMultiKpSnapshotsWithFullCoverage() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        assertEquals(10, attempt.totalQuestions)
        assertEquals(10, attempt.questions.size)
        assertEquals(ChapterTestStatus.IN_PROGRESS, attempt.status)
        assertEquals(0, attempt.currentQuestionIndex)

        // Strict question order = chapter_test_question.orderIndex.
        assertEquals(
            chapterTestDao.chapterTestQuestionIds(chapterId),
            attempt.questionIds,
        )
        // Each snapshot: multi-KP (>= 2), all KPs in the chapter.
        val allKps = mutableSetOf<String>()
        attempt.questions.forEach { snapshot ->
            assertTrue(
                "question ${snapshot.questionId} must bind >= 2 KPs, got ${snapshot.knowledgePointIds}",
                snapshot.knowledgePointIds.size >= 2,
            )
            assertTrue(snapshot.knowledgePointIds.all { it in kpIds })
            assertFalse(snapshot.stem.isBlank())
            assertFalse(snapshot.explanation.isBlank())
            assertTrue(snapshot.sourceRefs.isNotEmpty())
            assertTrue(snapshot.options.isNotEmpty())
            assertTrue(snapshot.options.any { it.isCorrect })
            assertNotNull(snapshot.estimatedSeconds)
            allKps += snapshot.knowledgePointIds
        }
        // 8 / 8 knowledge point coverage across the 10 questions.
        assertEquals(8, allKps.size)
        assertTrue(allKps.containsAll(kpIds))
    }

    @Test
    fun startResumesCurrentVersionInProgressAttempt() = runBlocking {
        completeReading()
        val first = startedAttempt()
        val again = repository.startOrResume(chapterId)
        assertTrue(again is ChapterTestRepository.StartResult.Resumed)
        assertEquals(first.id, (again as ChapterTestRepository.StartResult.Resumed).attempt.id)
    }

    @Test
    fun oldVersionInProgressAttemptIsAbandonedOnNewStart() = runBlocking {
        completeReading()
        // Directly seed an IN_PROGRESS attempt stamped with an OLD content version.
        chapterTestDao.insertAttempt(
            ChapterTestAttemptEntity(
                id = "stale-attempt",
                chapterId = chapterId,
                chapterTitleSnapshot = "初识智能体",
                contentVersion = "2.0+deadbeef",
                questionIdsJson = "[]",
                questionSnapshotsJson = "[]",
                currentQuestionIndex = 2,
                status = "IN_PROGRESS",
                totalQuestions = 10,
                correctCount = 1,
                scorePercent = null,
                passed = null,
                startedAt = 1_000L,
                completedAt = null,
                updatedAt = 1_000L,
            ),
        )
        val result = repository.startOrResume(chapterId)
        assertTrue("expected Started (new attempt), got $result", result is ChapterTestRepository.StartResult.Started)
        assertFalse((result as ChapterTestRepository.StartResult.Started).attempt.id == "stale-attempt")
        // The old-version attempt is now ABANDONED, not resumed, not deleted.
        assertEquals("ABANDONED", chapterTestDao.findAttempt("stale-attempt")?.status)
    }

    // ---- §17: submit rules ----

    @Test
    fun submitOnlyTheCurrentQuestion() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        val firstSnapshot = attempt.questions.first()
        val wrongQuestionId = attempt.questionIds.last() // not the current one
        val result = repository.submitAnswer(attempt.id, wrongQuestionId, firstSnapshot.correctOptionIds)
        assertTrue(result is ChapterTestRepository.SubmitResult.InvalidSelection)
        assertEquals(0, chapterTestDao.findAnswersForAttempt(attempt.id).size)
        assertEquals(0, attemptById(attempt.id)!!.currentQuestionIndex)
    }

    @Test
    fun optionNotInSnapshotIsRejected() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        val current = attempt.questions.first()
        val result = repository.submitAnswer(attempt.id, current.questionId, setOf("zzz-not-an-option"))
        assertTrue(result is ChapterTestRepository.SubmitResult.InvalidSelection)
        assertEquals(0, chapterTestDao.findAnswersForAttempt(attempt.id).size)
    }

    @Test
    fun multipleChoiceRequiresAtLeastOneSelection() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        // Advance until the first MULTIPLE_CHOICE question.
        var current: com.jason.agentgym.domain.model.ChapterTestAttempt = attempt
        while (current.questions[current.currentQuestionIndex].type != QuestionType.MULTIPLE_CHOICE) {
            submitCorrect(current.id)
            current = attemptById(current.id)!!
        }
        val mc = current.questions[current.currentQuestionIndex]
        val result = repository.submitAnswer(current.id, mc.questionId, emptySet())
        assertTrue(result is ChapterTestRepository.SubmitResult.InvalidSelection)
    }

    @Test
    fun duplicateSubmitIsRejectedWithSingleRow() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        val current = attempt.questions[attempt.currentQuestionIndex]
        // Simulate a concurrent commit: an answer row for the current question
        // already exists -> the repository pre-check must refuse (the DB unique
        // index on (attemptId, questionId) is the second line of defence).
        chapterTestDao.insertAnswer(
            com.jason.agentgym.core.database.ChapterTestAnswerEntity(
                id = "concurrent-answer",
                attemptId = attempt.id,
                questionId = current.questionId,
                relatedKnowledgePointIdsJson = com.jason.agentgym.data.content.util.StringListCodec.encode(current.knowledgePointIds),
                selectedOptionIdsJson = com.jason.agentgym.data.content.util.StringListCodec.encode(listOf("x")),
                correctOptionIdsJson = com.jason.agentgym.data.content.util.StringListCodec.encode(current.correctOptionIds.sorted()),
                isCorrect = false,
                answeredAt = 1_000L,
            ),
        )
        val submitted = repository.submitAnswer(attempt.id, current.questionId, current.correctOptionIds)
        assertTrue(submitted is ChapterTestRepository.SubmitResult.AlreadyAnswered)
        assertEquals(1, chapterTestDao.findAnswersForAttempt(attempt.id).size)
        assertEquals(0, attemptById(attempt.id)!!.currentQuestionIndex)
    }

    @Test
    fun completedAttemptRejectsFurtherAnswers() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        repeat(10) { submitCorrect(attempt.id) }
        val completed = attemptById(attempt.id)!!
        assertEquals(ChapterTestStatus.COMPLETED, completed.status)
        val result = repository.submitAnswer(completed.id, completed.questionIds.last(), setOf("a"))
        assertEquals(ChapterTestRepository.SubmitResult.AttemptAlreadyCompleted, result)
    }

    // ---- §18: scoring ----

    @Test
    fun eightOfTenPassesAt80() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        repeat(8) { submitCorrect(attempt.id) }
        repeat(2) { submitWrong(attempt.id) }
        val completed = attemptById(attempt.id)!!
        assertEquals(ChapterTestStatus.COMPLETED, completed.status)
        assertEquals(8, completed.correctCount)
        assertEquals(80, completed.scorePercent)
        assertEquals(true, completed.passed)
        assertNotNull(completed.completedAt)
        assertEquals(10, chapterTestDao.findAnswersForAttempt(attempt.id).size)
    }

    @Test
    fun sevenOfTenFailsAt70() = runBlocking {
        completeReading()
        val attempt = startedAttempt()
        repeat(7) { submitCorrect(attempt.id) }
        repeat(3) { submitWrong(attempt.id) }
        val completed = attemptById(attempt.id)!!
        assertEquals(ChapterTestStatus.COMPLETED, completed.status)
        assertEquals(7, completed.correctCount)
        assertEquals(70, completed.scorePercent)
        assertEquals(false, completed.passed)
    }

    // ---- §19: retake + current/old version rules ----

    @Test
    fun retakeCreatesNewAttemptAndNeverOverwritesCompleted() = runBlocking {
        completeReading()
        val first = startedAttempt()
        repeat(10) { submitCorrect(first.id) }
        assertEquals(ChapterTestStatus.COMPLETED, attemptById(first.id)!!.status)

        val retake = repository.startOrResume(chapterId)
        assertTrue("expected Started (new attempt), got $retake", retake is ChapterTestRepository.StartResult.Started)
        val second = (retake as ChapterTestRepository.StartResult.Started).attempt
        assertFalse(second.id == first.id)
        assertEquals(0, second.currentQuestionIndex)
        // First attempt is untouched (completed, same score).
        val firstAfter = attemptById(first.id)!!
        assertEquals(ChapterTestStatus.COMPLETED, firstAfter.status)
        assertEquals(100, firstAfter.scorePercent)
    }

    @Test
    fun overviewCountsOnlyCurrentVersionAndKeepsOldVersionHistory() = runBlocking {
        completeReading()
        // One REAL current-version attempt (8/10 PASS).
        val real = startedAttempt()
        repeat(8) { submitCorrect(real.id) }
        repeat(2) { submitWrong(real.id) }

        // Seed user-table rows directly: an old-version PASS and an old-version FAIL.
        chapterTestDao.insertAttempt(
            ChapterTestAttemptEntity(
                id = "old-pass", chapterId = chapterId, chapterTitleSnapshot = "初识智能体",
                contentVersion = "2.0+old", questionIdsJson = "[]", questionSnapshotsJson = "[]",
                currentQuestionIndex = 10, status = "COMPLETED", totalQuestions = 10, correctCount = 9,
                scorePercent = 90, passed = true, startedAt = 500L, completedAt = 900L, updatedAt = 900L,
            ),
        )
        chapterTestDao.insertAttempt(
            ChapterTestAttemptEntity(
                id = "old-fail", chapterId = chapterId, chapterTitleSnapshot = "初识智能体",
                contentVersion = "2.0+old", questionIdsJson = "[]", questionSnapshotsJson = "[]",
                currentQuestionIndex = 10, status = "COMPLETED", totalQuestions = 10, correctCount = 6,
                scorePercent = 60, passed = false, startedAt = 600L, completedAt = 1_000L, updatedAt = 1_000L,
            ),
        )

        val overview = repository.observeChapterOverview(chapterId).first()!!
        val currentVersion = overview.currentVersion
        // Current-version stats exclude the old-version rows.
        assertEquals(1, overview.attemptCount)
        assertEquals(80, overview.bestScore)
        assertEquals(true, overview.passedEver)
        // History keeps ALL completed attempts across versions, old ones flagged.
        assertEquals(3, overview.history.size)
        assertEquals(1, overview.history.count { it.isCurrentVersion })
        assertEquals(2, overview.history.count { !it.isCurrentVersion })
        assertTrue(overview.history.any { it.attemptId == "old-pass" && !it.isCurrentVersion })
    }

    // ---- §11: option stability across DB reopen ----

    @Test
    fun optionOrderStaysIdenticalAcrossDatabaseReopen() = runBlocking {
        val dbName = "chapter_test_option_stability.db"
        context.deleteDatabase(dbName)
        try {
            val db1 = Room.databaseBuilder(context, AppDatabase::class.java, dbName).build()
            val importer1 = ContentImporter(database = db1, dao = db1.contentDao(), chapterTestDao = db1.chapterTestDao())
            val raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.1.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            assertTrue(importer1.import(raw) is ContentImportResult.Imported)
            val repo1 = ChapterTestRepositoryImpl(
                database = db1,
                chapterTestDao = db1.chapterTestDao(),
                contentDao = db1.contentDao(),
                learningProgressDao = db1.learningProgressDao(),
                timeProvider = clock,
            )
            kpIds.forEach { kp ->
                db1.learningProgressDao().upsertKnowledgeProgress(
                    com.jason.agentgym.core.database.UserKnowledgeProgressEntity(
                        kp, "COMPLETED", 1_000L, 2_000L, 2_000L, null, null, null, 2_000L,
                    ),
                )
            }
            val attempt1 = (repo1.startOrResume(chapterId) as ChapterTestRepository.StartResult.Started).attempt
            val before = attempt1.questions.first().displayOptions(attempt1.id).map { it.optionId }
            db1.close()

            // Reopen the SAME database file and observe the same attempt.
            val db2 = Room.databaseBuilder(context, AppDatabase::class.java, dbName).build()
            val repo2 = ChapterTestRepositoryImpl(
                database = db2,
                chapterTestDao = db2.chapterTestDao(),
                contentDao = db2.contentDao(),
                learningProgressDao = db2.learningProgressDao(),
                timeProvider = clock,
            )
            val attempt2 = repo2.observeAttempt(attempt1.id).first()!!
            val after = attempt2.questions.first().displayOptions(attempt2.id).map { it.optionId }
            assertEquals(before, after)
            // Display order is a permutation of the snapshot's options.
            assertEquals(attempt2.questions.first().options.map { it.optionId }.sorted(), after.sorted())
            db2.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }
}
