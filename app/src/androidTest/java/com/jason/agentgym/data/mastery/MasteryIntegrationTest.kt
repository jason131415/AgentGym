package com.jason.agentgym.data.mastery

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.mastery.dao.MasteryDao
import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.LearningProgressRepositoryImpl
import com.jason.agentgym.data.repository.MasteryRepositoryImpl
import com.jason.agentgym.data.repository.PracticeRepositoryImpl
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.data.repository.ReviewRepositoryImpl
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.ReviewRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MasteryIntegrationTest {
    private class Clock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private val kp = "ha.ch01.s01.kp02"
    private val question = "ha.q.ch01.003"
    private lateinit var db: AppDatabase
    private lateinit var clock: Clock
    private lateinit var mastery: MasteryRepositoryImpl
    private lateinit var progress: LearningProgressRepositoryImpl
    private lateinit var practice: PracticeRepositoryImpl
    private lateinit var review: ReviewRepositoryImpl
    private lateinit var importer: ContentImporter
    private lateinit var raw: String

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        clock = Clock()
        val contentDao = db.contentDao()
        importer = ContentImporter(db, contentDao)
        raw = context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader().use { it.readText() }
        assertTrue(importer.import(raw) is ContentImportResult.Imported)
        val updater = MasteryUpdater(contentDao, db.learningProgressDao(), db.practiceDao(), db.reviewDao(), db.masteryDao())
        mastery = MasteryRepositoryImpl(db, contentDao, db.masteryDao(), updater, clock)
        progress = LearningProgressRepositoryImpl(db, contentDao, db.learningProgressDao(), clock, updater)
        val questions = QuestionRepositoryImpl(contentDao)
        val content = ContentRepositoryImpl(context, contentDao, importer)
        practice = PracticeRepositoryImpl(db, db.practiceDao(), questions, content, contentDao, db.reviewDao(), clock, updater)
        review = ReviewRepositoryImpl(db, db.reviewDao(), db.practiceDao(), questions, content, contentDao, clock)
    }

    @After fun tearDown() { db.close() }

    private suspend fun score(): Int? = mastery.getKnowledgePointMastery(kp)?.score

    private suspend fun checkpoint(option: String): PracticeRepository.SubmitResult {
        val started = practice.startOrResume(kp) as PracticeRepository.StartResult.Started
        return practice.submitAnswer(started.session.id, question, setOf(option))
    }

    private suspend fun completeReading() {
        progress.startKnowledgePoint(kp, "1.0")
        progress.completeKnowledgePoint(kp, "1.0")
    }

    private fun repack(
        version: String,
        changeCorrectAnswer: Boolean = false,
        removeQuestionId: String? = null,
    ): String {
        val original = Json.parseToJsonElement(raw) as JsonObject
        val questions = original["questions"] as JsonArray
        val changed = JsonArray(questions.filterNot { (it as JsonObject)["id"] == JsonPrimitive(removeQuestionId) }.map { entry ->
            val questionObject = entry as JsonObject
            if (changeCorrectAnswer && questionObject["id"] == JsonPrimitive(question)) {
                JsonObject(questionObject.toMutableMap().apply {
                    put("correctOptionIds", JsonArray(listOf(JsonPrimitive("a"))))
                })
            } else questionObject
        })
        fun withoutCheckpointRef(element: JsonElement): JsonElement = when (element) {
            is JsonObject -> JsonObject(element.mapValues { (key, value) ->
                if (key == "checkpointQuestionIds" && value is JsonArray && removeQuestionId != null) {
                    JsonArray(value.filterNot { it == JsonPrimitive(removeQuestionId) })
                } else withoutCheckpointRef(value)
            })
            is JsonArray -> JsonArray(element.map(::withoutCheckpointRef))
            else -> element
        }
        val payload = JsonObject(original.toMutableMap().apply {
            put("contentVersion", JsonPrimitive(version))
            put("questions", changed)
            if (removeQuestionId != null) put("chapters", withoutCheckpointRef(original["chapters"]!!))
        })
        val sha = CanonicalSha256.of(payload)
        return Json.encodeToString(JsonElement.serializer(), JsonObject(payload.toMutableMap().apply {
            put("integrity", buildJsonObject {
                put("algorithm", "sha256")
                put("payloadSha256", sha)
            })
        }))
    }

    @Test fun firstRealPositionPersistsTenAndEvidenceThenSkipsRepeatedCalculation() = runBlocking {
        mastery.ensureMissingForCourse("hello-agents.zh-cn")
        val untouched = db.masteryDao().find("ha.ch01.s01.kp01")
        val firstStarted = clock.now
        progress.saveReadingPosition(kp, "$kp.card01", 1)
        val first = mastery.getKnowledgePointMastery(kp)!!
        assertEquals(10, first.readingScore)
        assertEquals(10, first.score)
        assertEquals(firstStarted, first.lastEvidenceAt)
        repeat(20) { index ->
            clock.now += 1_000
            progress.saveReadingPosition(kp, "$kp.card01", index + 2)
            assertEquals(first, mastery.getKnowledgePointMastery(kp))
        }
        assertEquals(firstStarted, db.learningProgressDao().findKnowledgeProgress(kp)?.firstStartedAt)
        assertEquals(21, db.learningProgressDao().findKnowledgeProgress(kp)?.currentBlockIndex)
        assertEquals(untouched, db.masteryDao().find("ha.ch01.s01.kp01"))
    }

    @Test fun noReadingBackfillCreatesZeroWithoutProgressFacts() = runBlocking {
        mastery.ensureMissingForCourse("hello-agents.zh-cn")
        val before = mastery.getKnowledgePointMastery(kp)!!
        assertEquals(0, before.readingScore)
        assertEquals(0, before.score)
        assertEquals(null, before.lastEvidenceAt)
        assertEquals(null, db.learningProgressDao().findKnowledgeProgress(kp))
        clock.now += 1_000
        mastery.ensureMissingForCourse("hello-agents.zh-cn")
        assertEquals(before, mastery.getKnowledgePointMastery(kp))
        assertEquals(null, db.learningProgressDao().findKnowledgeProgress(kp))
    }

    @Test fun sameVersionStaleSnapshotsRepairWithoutRejudgingOrDroppingHistory() = runBlocking {
        progress.saveReadingPosition(kp, "$kp.card01", 1)
        checkpoint("a") // Historical wrong verdict remains wrong after content changes.
        assertTrue(importer.import(repack("same-version-repair", changeCorrectAnswer = true)) is ContentImportResult.Imported)
        mastery.recalculateKnowledgePoint(kp)
        val expected = db.masteryDao().find(kp)!!
        assertEquals(2, expected.algorithmVersion)
        assertEquals("same-version-repair", expected.contentVersionAtCalculation)
        db.masteryDao().upsert(expected.copy(score = 0, readingScore = 0, lastEvidenceAt = null))
        val facts = db.learningProgressDao().findAllKnowledgeProgress()
        val cards = db.learningProgressDao().findAllCardProgress()
        val sessions = db.learningProgressDao().findAllSessions()
        val answers = db.practiceDao().masteryAnswersForKnowledgePoint(kp)
        val fullAnswers = db.practiceDao().findAnswersForSession(answers.single().sessionId)
        val practiceSession = db.practiceDao().findSession(answers.single().sessionId)
        val schedules = db.reviewDao().findSchedulesForKnowledgePoint(kp)
        clock.now += 1_000
        mastery.ensureMissingForCourse("hello-agents.zh-cn")
        val repaired = db.masteryDao().find(kp)!!
        assertEquals(expected.copy(calculatedAt = clock.now), repaired)
        assertEquals(10, repaired.readingScore)
        assertEquals(0, repaired.assessmentScore)
        assertEquals(facts, db.learningProgressDao().findAllKnowledgeProgress())
        assertEquals(cards, db.learningProgressDao().findAllCardProgress())
        assertEquals(sessions, db.learningProgressDao().findAllSessions())
        assertEquals(answers, db.practiceDao().masteryAnswersForKnowledgePoint(kp))
        assertEquals(fullAnswers, db.practiceDao().findAnswersForSession(answers.single().sessionId))
        assertEquals(practiceSession, db.practiceDao().findSession(answers.single().sessionId))
        assertEquals(false, answers.single().isCorrect)
        assertEquals(question, answers.single().assessmentKey)
        assertEquals(schedules, db.reviewDao().findSchedulesForKnowledgePoint(kp))
        clock.now += 1_000
        mastery.ensureMissingForCourse("hello-agents.zh-cn")
        assertEquals(repaired, db.masteryDao().find(kp))
    }

    @Test fun completedPositionKeepsTwentyAndFirstStartAndRepairsStaleSnapshot() = runBlocking {
        completeReading()
        val facts = db.learningProgressDao().findKnowledgeProgress(kp)!!
        val expected = db.masteryDao().find(kp)!!
        db.masteryDao().upsert(expected.copy(score = 10, readingScore = 10))
        clock.now += 1_000
        progress.saveReadingPosition(kp, "$kp.card01", 3)
        assertEquals(expected.copy(calculatedAt = clock.now), db.masteryDao().find(kp))
        val after = db.learningProgressDao().findKnowledgeProgress(kp)!!
        assertEquals("COMPLETED", after.status)
        assertEquals(facts.firstStartedAt, after.firstStartedAt)
        assertEquals(facts.completedAt, after.completedAt)
        assertEquals(facts.completedContentVersion, after.completedContentVersion)
        val repaired = db.masteryDao().find(kp)
        clock.now += 1_000
        progress.saveReadingPosition(kp, "$kp.card01", 4)
        assertEquals(repaired, db.masteryDao().find(kp))
    }

    @Test fun explicitStartAndRepeatedCompleteAlsoRepairReadingDrift() = runBlocking {
        progress.startKnowledgePoint(kp, "1.0")
        val start = db.learningProgressDao().findKnowledgeProgress(kp)!!.firstStartedAt
        db.masteryDao().upsert(db.masteryDao().find(kp)!!.copy(score = 0, readingScore = 0))
        clock.now += 1_000
        progress.startKnowledgePoint(kp, "1.0")
        assertEquals(10, score())
        progress.completeKnowledgePoint(kp, "1.0")
        val completed = db.learningProgressDao().findKnowledgeProgress(kp)!!
        db.masteryDao().upsert(db.masteryDao().find(kp)!!.copy(score = 10, readingScore = 10))
        clock.now += 1_000
        progress.completeKnowledgePoint(kp, "ignored-repeat-version")
        assertEquals(20, score())
        assertEquals(start, db.learningProgressDao().findKnowledgeProgress(kp)?.firstStartedAt)
        assertEquals(completed.completedAt, db.learningProgressDao().findKnowledgeProgress(kp)?.completedAt)
        assertEquals(completed.completedContentVersion, db.learningProgressDao().findKnowledgeProgress(kp)?.completedContentVersion)
    }

    @Test fun masteryFailureRollsBackFirstPositionInTheSameTransaction() = runBlocking {
        val failingDao = object : MasteryDao by db.masteryDao() {
            override suspend fun upsert(entity: UserMasteryEntity) { error("injected mastery failure") }
        }
        val updater = MasteryUpdater(db.contentDao(), db.learningProgressDao(), db.practiceDao(), db.reviewDao(), failingDao)
        val repository = LearningProgressRepositoryImpl(db, db.contentDao(), db.learningProgressDao(), clock, updater)
        var failed = false
        try { repository.saveReadingPosition(kp, "$kp.card01", 1) } catch (expected: IllegalStateException) {
            assertEquals("injected mastery failure", expected.message)
            failed = true
        }
        assertTrue(failed)
        assertEquals(null, db.learningProgressDao().findKnowledgeProgress(kp))
        assertEquals(null, db.masteryDao().find(kp))
    }

    @Test fun readingAndCrossDayCorrectAreAtomicAndIdempotent() = runBlocking {
        assertEquals(null, score())
        progress.startKnowledgePoint(kp, "1.0")
        assertEquals(10, score())
        progress.completeKnowledgePoint(kp, "1.0")
        assertEquals(20, score())
        assertTrue(checkpoint("d") is PracticeRepository.SubmitResult.Submitted)
        assertEquals(80, score())
        val first = mastery.getKnowledgePointMastery(kp)!!
        assertEquals(1, first.questionCountAtCalculation)
        assertEquals(2, first.algorithmVersion)
        clock.now += 86_399_999
        checkpoint("d")
        assertEquals(80, score())
        clock.now += 1
        checkpoint("d")
        assertEquals(100, score())
        val old = mastery.getKnowledgePointMastery(kp)!!
        progress.startKnowledgePoint(kp, "1.0") // completed Reader re-entry
        assertEquals(old.calculatedAt, mastery.getKnowledgePointMastery(kp)!!.calculatedAt)
    }

    @Test fun wrongCheckpointAndFourReviewStagesStayConsistent() = runBlocking {
        completeReading()
        assertTrue(checkpoint("a") is PracticeRepository.SubmitResult.Submitted)
        val scheduleId = "review:$kp:$question"
        assertEquals(20, score())
        assertEquals(0, db.reviewDao().findSchedule(scheduleId)?.stage)
        val expected = listOf(70, 80, 90, 100)
        expected.forEachIndexed { index, expectedScore ->
            clock.now = db.reviewDao().findSchedule(scheduleId)!!.nextDueAt!!
            val session = (review.startOrResumeReview(scheduleId) as ReviewRepository.StartReviewResult.Started).session
            assertTrue(practice.submitAnswer(session.id, question, setOf("d")) is PracticeRepository.SubmitResult.Submitted)
            assertEquals(expectedScore, score())
            assertEquals(if (index == 3) "COMPLETED" else "ACTIVE", db.reviewDao().findSchedule(scheduleId)?.status)
        }
        assertEquals(4, db.reviewDao().findSchedule(scheduleId)?.reviewCount)
    }

    @Test fun wrongReviewResetsScoreAndStage() = runBlocking {
        completeReading()
        checkpoint("a")
        val scheduleId = "review:$kp:$question"
        clock.now = db.reviewDao().findSchedule(scheduleId)!!.nextDueAt!!
        val first = (review.startOrResumeReview(scheduleId) as ReviewRepository.StartReviewResult.Started).session
        practice.submitAnswer(first.id, question, setOf("d"))
        assertEquals(70, score())
        clock.now = db.reviewDao().findSchedule(scheduleId)!!.nextDueAt!!
        val second = (review.startOrResumeReview(scheduleId) as ReviewRepository.StartReviewResult.Started).session
        practice.submitAnswer(second.id, question, setOf("a"))
        assertEquals(0, db.reviewDao().findSchedule(scheduleId)?.stage)
        assertEquals(20, score())
    }

    @Test fun twoQuestionKnowledgePointAveragesLatestPerQuestionEvidence() = runBlocking {
        val multiKp = "ha.ch01.s01.kp01"
        progress.startKnowledgePoint(multiKp, "1.0")
        progress.completeKnowledgePoint(multiKp, "1.0")
        val session = (practice.startOrResume(multiKp) as PracticeRepository.StartResult.Started).session
        assertEquals(listOf("ha.q.ch01.001", "ha.q.ch01.002"), session.questionIds)
        practice.submitAnswer(session.id, "ha.q.ch01.001", setOf("b"))
        practice.submitAnswer(session.id, "ha.q.ch01.002", setOf("true"))
        val result = mastery.getKnowledgePointMastery(multiKp)!!
        assertEquals(2, result.questionCountAtCalculation)
        assertEquals(20, result.assessmentScore)
        assertEquals(10, result.retentionScore)
        assertEquals(50, result.score)
    }

    @Test fun duplicateAndIllegalSubmissionCannotChangeMastery() = runBlocking {
        completeReading()
        val session = (practice.startOrResume(kp) as PracticeRepository.StartResult.Started).session
        assertTrue(practice.submitAnswer(session.id, question, setOf("invalid")) is PracticeRepository.SubmitResult.InvalidSelection)
        assertEquals(20, score())
        practice.submitAnswer(session.id, question, setOf("d"))
        val snapshot = mastery.getKnowledgePointMastery(kp)!!
        assertTrue(practice.submitAnswer(session.id, question, setOf("d")) !is PracticeRepository.SubmitResult.Submitted)
        assertEquals(snapshot, mastery.getKnowledgePointMastery(kp))
        assertEquals(1, db.practiceDao().findAnswersForSession(session.id).size)
        assertEquals("COMPLETED", db.practiceDao().findSession(session.id)?.status)
    }

    @Test fun masteryWriteFailureRollsBackAnswerSessionAndReviewSchedule() = runBlocking {
        completeReading()
        val original = mastery.getKnowledgePointMastery(kp)!!
        val session = (practice.startOrResume(kp) as PracticeRepository.StartResult.Started).session
        val failingDao = object : MasteryDao {
            private val delegate = db.masteryDao()
            override fun observeForKnowledgePoints(knowledgePointIds: List<String>) = delegate.observeForKnowledgePoints(knowledgePointIds)
            override fun observe(knowledgePointId: String) = delegate.observe(knowledgePointId)
            override suspend fun find(knowledgePointId: String) = delegate.find(knowledgePointId)
            override suspend fun existingIds(knowledgePointIds: List<String>) = delegate.existingIds(knowledgePointIds)
            override suspend fun upsert(entity: UserMasteryEntity) { error("injected mastery failure") }
        }
        val failingUpdater = MasteryUpdater(db.contentDao(), db.learningProgressDao(), db.practiceDao(), db.reviewDao(), failingDao)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val content = ContentRepositoryImpl(context, db.contentDao(), ContentImporter(db, db.contentDao()))
        val failingPractice = PracticeRepositoryImpl(
            db, db.practiceDao(), QuestionRepositoryImpl(db.contentDao()), content,
            db.contentDao(), db.reviewDao(), clock, failingUpdater,
        )
        assertTrue(failingPractice.submitAnswer(session.id, question, setOf("a")) is PracticeRepository.SubmitResult.InvalidSelection)
        assertEquals(0, db.practiceDao().findAnswersForSession(session.id).size)
        assertEquals("IN_PROGRESS", db.practiceDao().findSession(session.id)?.status)
        assertEquals(null, db.reviewDao().findSchedule("review:$kp:$question"))
        assertEquals(original, mastery.getKnowledgePointMastery(kp))
    }

    // missingOnlyBackfillNeverOverwritesExistingRows was retired with the
    // AG-BEG-02 bundled-course replacement: its "bootstrap cutover preserves
    // mastery" scenario required the fixture KP ids (ha.ch01.*) to still exist
    // in the shipped pack, which the 5-KP beginner pilot no longer guarantees.
    // Mastery for KPs removed by a cutover now legitimately degrades to the
    // reading-only score (MasteryUpdater.recalculate).

    @Test fun contentUpdateDeleteAndRestorePreserveSnapshotAndHistoricalVerdict() = runBlocking {
        completeReading()
        checkpoint("a") // historically wrong: v1 expects d
        val before = mastery.getKnowledgePointMastery(kp)!!
        assertEquals(20, before.score)
        val answer = db.practiceDao().masteryAnswersForKnowledgePoint(kp).single()
        assertEquals(false, answer.isCorrect)
        assertTrue(importer.import(repack("2.0-mastery", changeCorrectAnswer = true)) is ContentImportResult.Imported)
        assertEquals(before.score, mastery.getKnowledgePointMastery(kp)?.score)
        mastery.recalculateKnowledgePoint(kp)
        assertEquals(0, mastery.getKnowledgePointMastery(kp)!!.assessmentScore)
        assertEquals("2.0-mastery", mastery.getKnowledgePointMastery(kp)!!.contentVersionAtCalculation)
        val afterRecalculation = mastery.getKnowledgePointMastery(kp)!!
        mastery.ensureMissingForCourse("hello-agents.zh-cn")
        val deletedQuestionKp = "ha.ch01.s01.kp01"
        val beforeDelete = mastery.getKnowledgePointMastery(deletedQuestionKp)!!
        assertTrue(importer.import(repack("3.0-mastery", removeQuestionId = "ha.q.ch01.001")) is ContentImportResult.Imported)
        assertEquals(afterRecalculation.score, mastery.getKnowledgePointMastery(kp)?.score)
        assertEquals(beforeDelete.score, mastery.getKnowledgePointMastery(deletedQuestionKp)?.score)
        assertTrue(importer.import(repack("4.0-mastery")) is ContentImportResult.Imported)
        assertEquals(afterRecalculation.score, mastery.getKnowledgePointMastery(kp)?.score)
        assertEquals(beforeDelete.score, mastery.getKnowledgePointMastery(deletedQuestionKp)?.score)
        assertEquals(false, db.practiceDao().masteryAnswersForKnowledgePoint(kp).single().isCorrect)
        db.contentDao().deleteCourse("hello-agents.zh-cn")
        assertEquals(afterRecalculation.score, mastery.getKnowledgePointMastery(kp)?.score)
        assertEquals(beforeDelete.score, mastery.getKnowledgePointMastery(deletedQuestionKp)?.score)
    }
}
