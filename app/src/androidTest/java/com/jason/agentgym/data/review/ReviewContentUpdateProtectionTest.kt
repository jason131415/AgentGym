package com.jason.agentgym.data.review

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.database.StudySessionEntity
import com.jason.agentgym.core.database.UserCardProgressEntity
import com.jason.agentgym.core.database.UserKnowledgeProgressEntity
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.PracticeRepositoryImpl
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.data.repository.ReviewRepositoryImpl
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.repository.PracticeRepository
import com.jason.agentgym.domain.repository.ReviewRepository
import com.jason.agentgym.domain.review.ReviewScheduler
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * P2-01 Content Update Protection (§56-58) — the critical review regressions:
 *
 *  Scenario A (question content updated, stable id):
 *   import v1 -> CHECKPOINT wrong -> ACTIVE schedule -> import same course with
 *   NEW contentVersion and MODIFIED stem/options -> schedule SURVIVES with stage
 *   and nextDueAt unchanged; the next review uses the CURRENT question content.
 *
 *  Scenario B (question deleted from a new content version):
 *   ACTIVE schedule -> import version WITHOUT the question -> schedule SURVIVES
 *   (no CASCADE, no auto-delete, no auto-COMPLETE); the Review dashboard marks
 *   the item 题目内容暂不可用 and startOrResumeReview refuses to create a session.
 *
 *  Scenario C (question restored):
 *   a later version brings the SAME questionId back -> the ORIGINAL ACTIVE
 *   schedule becomes reviewable again WITHOUT a new schedule row.
 *
 * The content mutation harness mirrors PracticeContentUpdateProtectionTest.
 */
@RunWith(AndroidJUnit4::class)
class ReviewContentUpdateProtectionTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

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
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        practiceDao = db.practiceDao()
        reviewDao = db.reviewDao()
        clock = FakeClock()
        importer = ContentImporter(database = db, dao = dao)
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun bundledRaw(): String {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return context.assets.open("content/hello-agents/hello-agents-ch01-v1.0.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun repack(mutated: JsonObject): String {
        val sha = CanonicalSha256.of(mutated)
        return Json.encodeToString(
            JsonElement.serializer(),
            JsonObject(
                mutated.toMutableMap().apply {
                    put(
                        "integrity",
                        buildJsonObject {
                            put("algorithm", "sha256")
                            put("payloadSha256", sha)
                        },
                    )
                },
            ),
        )
    }

    /** Same course, NEW contentVersion, q001 stem/options MODIFIED, stable ids. */
    private fun updatedContentV2(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val questions = element["questions"]!! as JsonArray
        val newQuestions = JsonArray(
            questions.map { q ->
                val obj = q as JsonObject
                if (obj["id"] == JsonPrimitive(q1)) {
                    val newOptions = JsonArray(
                        (obj["options"] as JsonArray).map { o ->
                            val option = o as JsonObject
                            JsonObject(
                                option.toMutableMap().apply {
                                    if (option["id"] == JsonPrimitive("d")) {
                                        put("text", JsonPrimitive("使用云端 API（已更新）"))
                                    }
                                },
                            )
                        },
                    )
                    JsonObject(
                        obj.toMutableMap().apply {
                            put("stem", JsonPrimitive("（已更新）智能体的四个基本要素包括哪一项？"))
                            put("options", newOptions)
                        },
                    )
                } else {
                    obj
                }
            },
        )
        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("2.0-review-protect"))
                put("questions", newQuestions)
            },
        )
        return repack(mutated)
    }

    /** Content version WITHOUT question q1 (deleted everywhere, refs removed). */
    private fun removedQuestionContentV3(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val questions = element["questions"]!! as JsonArray
        val newQuestions = JsonArray(
            questions.filterNot { (it as JsonObject)["id"] == JsonPrimitive(q1) },
        )
        val chapters = element["chapters"]!! as JsonArray
        val newChapters = JsonArray(
            chapters.map { chapter ->
                val c = chapter as JsonObject
                JsonObject(
                    c.toMutableMap().apply {
                        val sections = c["sections"]!! as JsonArray
                        val newSections = JsonArray(
                            sections.map { s ->
                                val section = s as JsonObject
                                JsonObject(
                                    section.toMutableMap().apply {
                                        val kps = section["knowledgePoints"]!! as JsonArray
                                        val newKps = JsonArray(
                                            kps.map { kpObj ->
                                                val k = kpObj as JsonObject
                                                JsonObject(
                                                    k.toMutableMap().apply {
                                                        val cards = k["cards"]!! as JsonArray
                                                        val newCards = JsonArray(
                                                            cards.map { card ->
                                                                val c2 = card as JsonObject
                                                                JsonObject(
                                                                    c2.toMutableMap().apply {
                                                                        val refs = c2["checkpointQuestionIds"] as JsonArray
                                                                        put(
                                                                            "checkpointQuestionIds",
                                                                            JsonArray(
                                                                                refs.filterNot {
                                                                                    it == JsonPrimitive(q1)
                                                                                },
                                                                            ),
                                                                        )
                                                                    },
                                                                )
                                                            },
                                                        )
                                                        put("cards", newCards)
                                                    },
                                                )
                                            },
                                        )
                                        put("knowledgePoints", newKps)
                                    },
                                )
                            },
                        )
                        put("sections", newSections)
                    },
                )
            },
        )
        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("3.0-question-removed"))
                put("chapters", newChapters)
                put("questions", newQuestions)
            },
        )
        return repack(mutated)
    }

    /** Content version that RESTORES question q1 (stable id, version bumped). */
    private fun restoredQuestionContentV4(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("4.0-question-restored"))
            },
        )
        return repack(mutated)
    }

    private suspend fun checkpointWrongQ1() {
        val started = practiceRepository.startOrResume(kp)
        val session = (started as PracticeRepository.StartResult.Started).session
        practiceRepository.submitAnswer(session.id, q1, setOf("a")) // wrong
    }

    // ---- §56: Scenario A — content update keeps the schedule ----

    @Test
    fun questionUpdateKeepsScheduleStageAndDue() = runBlocking {
        clock.now = 1_700_000_000_000L
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        checkpointWrongQ1()
        val before = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(ReviewScheduler.STATUS_ACTIVE, before.status)
        assertEquals(0, before.stage)
        assertEquals(1_700_000_000_000L + day, before.nextDueAt)

        // Import the SAME course with a new contentVersion and MODIFIED question.
        val second = importer.import(updatedContentV2())
        assertTrue("expected Imported, got $second", second is ContentImportResult.Imported)
        assertTrue(dao.findQuestion(q1)!!.stem.startsWith("（已更新）"))

        // Schedule SURVIVES: same row, stage unchanged, due unchanged.
        val after = reviewDao.findScheduleByKey(kp, q1)!!
        assertEquals(before.id, after.id)
        assertEquals(ReviewScheduler.STATUS_ACTIVE, after.status)
        assertEquals(0, after.stage)
        assertEquals(1_700_000_000_000L + day, after.nextDueAt)
        assertEquals(1, reviewDao.countAll())

        // The next review uses the CURRENT (updated) question content.
        clock.now += day
        val review = reviewRepository.startOrResumeReview(after.id)
        assertTrue(review is ReviewRepository.StartReviewResult.Started)
        val session = (review as ReviewRepository.StartReviewResult.Started).session
        assertEquals(q1, session.questionIds.single())
        // The session froze the CURRENT content version.
        assertEquals("2.0-review-protect", practiceDao.findSession(session.id)!!.contentVersion)
    }

    // ---- §57: Scenario B — question deleted, schedule kept & unusable ----

    @Test
    fun deletedQuestionKeepsScheduleAndBlocksReviewStart() = runBlocking {
        clock.now = 1_700_000_000_000L
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        checkpointWrongQ1()
        assertEquals(1, reviewDao.countAll())

        // Import a version WITHOUT question q1.
        val removed = importer.import(removedQuestionContentV3())
        assertTrue("expected Imported, got $removed", removed is ContentImportResult.Imported)
        assertNull("question must be gone from content", dao.findQuestion(q1))

        // Schedule SURVIVES — no CASCADE, no auto-delete, no auto-COMPLETE.
        val schedule = reviewDao.findScheduleByKey(kp, q1)
        assertNotNull("ReviewSchedule must survive question deletion", schedule)
        assertEquals(ReviewScheduler.STATUS_ACTIVE, schedule!!.status)
        assertEquals(0, schedule.stage)
        assertEquals(1, reviewDao.countAll())

        // The Review dashboard marks the item unavailable (题目内容暂不可用).
        val dashboard = reviewRepository.observeReviewDashboard(clock.now).first()
        val item = dashboard.due.firstOrNull { it.scheduleId == schedule.id }
            ?: dashboard.upcoming.firstOrNull { it.scheduleId == schedule.id }
        assertNotNull("schedule must still be listed", item)
        assertTrue("question must be flagged unavailable", !item!!.questionAvailable)
        assertNull(item.questionStem)

        // Starting the review is REFUSED — no REVIEW session is created.
        clock.now = checkNotNull(schedule.nextDueAt)
        val start = reviewRepository.startOrResumeReview(schedule.id)
        assertEquals(ReviewRepository.StartReviewResult.QuestionUnavailable, start)
        assertEquals(0, practiceDao.findInProgressReviewSession(schedule.id)?.let { 1 } ?: 0)

        // Answer history for the deleted question is kept (no CASCADE).
        assertTrue(db.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM user_answer WHERE questionId = '$q1'") { st ->
                st.step()
                st.getLong(0) >= 1L
            }
        })
    }

    // ---- §58: Scenario C — question restored, original schedule reviewable ----

    @Test
    fun restoredQuestionReactivatesOriginalSchedule() = runBlocking {
        clock.now = 1_700_000_000_000L
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        checkpointWrongQ1()
        val original = reviewDao.findScheduleByKey(kp, q1)!!

        // Delete then restore the question.
        assertTrue(importer.import(removedQuestionContentV3()) is ContentImportResult.Imported)
        assertTrue(importer.import(restoredQuestionContentV4()) is ContentImportResult.Imported)
        assertNotNull("question must be back", dao.findQuestion(q1))

        // The ORIGINAL schedule row is now reviewable again — no NEW schedule.
        assertEquals(1, reviewDao.countAll())
        assertEquals(original.id, reviewDao.findScheduleByKey(kp, q1)!!.id)

        // The dashboard shows it as available again.
        val dashboard = reviewRepository.observeReviewDashboard(clock.now).first()
        val item = dashboard.upcoming.firstOrNull { it.scheduleId == original.id }
        assertNotNull("restored question must re-enter the review list", item)
        assertTrue("restored question must be available again", item!!.questionAvailable)

        // The restored question can be reviewed once the original due time arrives.
        clock.now = checkNotNull(original.nextDueAt)
        val start = reviewRepository.startOrResumeReview(original.id)
        assertTrue(start is ReviewRepository.StartReviewResult.Started)
    }

    // ---- ContentImporter never deletes user tables (P2-01 §70) ----

    @Test
    fun contentImportNeverDeletesUserData() = runBlocking {
        clock.now = 1_700_000_000_000L
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        checkpointWrongQ1()

        // Seed REAL P1-03 user learning rows so every user table has data that
        // must survive every content import (P2-01 §70).
        val progressDao = db.learningProgressDao()
        progressDao.upsertKnowledgeProgress(
            UserKnowledgeProgressEntity(
                knowledgePointId = kp,
                status = "COMPLETED",
                firstStartedAt = 1000L,
                lastStudiedAt = 2000L,
                completedAt = 2000L,
                completedContentVersion = "1.0",
                currentCardId = null,
                currentBlockIndex = null,
                updatedAt = 2000L,
            ),
        )
        progressDao.upsertCardProgress(
            UserCardProgressEntity(
                cardId = "$kp.card01",
                knowledgePointId = kp,
                lastBlockIndex = 3,
                completedAt = 2000L,
                updatedAt = 2000L,
            ),
        )
        progressDao.insertSession(
            StudySessionEntity(
                id = "study-session-1",
                knowledgePointId = kp,
                cardId = "$kp.card01",
                startedAt = 1500L,
                lastResumedAt = null,
                endedAt = 2000L,
                durationMillis = 500L,
                createdAt = 1500L,
                updatedAt = 2000L,
            ),
        )

        // Re-import twice (update + delete variants) and verify every user table
        // keeps its rows: user_knowledge_progress, user_card_progress,
        // study_session, practice_session, user_answer, review_schedule.
        val tables = listOf(
            "user_knowledge_progress",
            "user_card_progress",
            "study_session",
            "practice_session",
            "user_answer",
            "review_schedule",
        )
        assertTrue(importer.import(updatedContentV2()) is ContentImportResult.Imported)
        assertTrue(importer.import(removedQuestionContentV3()) is ContentImportResult.Imported)

        for (table in tables) {
            val count = db.useReaderConnection { connection ->
                connection.usePrepared("SELECT COUNT(*) FROM `$table`") { st ->
                    st.step()
                    st.getLong(0)
                }
            }
            assertTrue("user data in $table must never be deleted by content import", count >= 1L)
        }
    }
}
