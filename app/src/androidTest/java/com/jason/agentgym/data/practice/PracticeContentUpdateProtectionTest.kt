package com.jason.agentgym.data.practice

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.repository.ContentRepositoryImpl
import com.jason.agentgym.data.repository.PracticeRepositoryImpl
import com.jason.agentgym.data.repository.QuestionRepositoryImpl
import com.jason.agentgym.domain.repository.PracticeRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * THE P1-04 critical regression (P1-04 §47-48): course content updates / question
 * deletion must NEVER destroy practice history.
 *
 * Scenario A (content update):
 *  1. import content v1; 2. start practice on kp01; 3. submit answers;
 *  4. import the SAME course with a NEW contentVersion where question stems and
 *     options are MODIFIED (stable ids kept);
 *  5. verify: PracticeSession still exists, UserAnswer still exists, and the
 *     historical snapshot (selectedOptionIdsJson / correctOptionIdsJson /
 *     isCorrect) is UNCHANGED.
 *
 * Scenario B (question deletion):
 *  content v3 REMOVES question ha.q.ch01.001 entirely;
 *  verify: UserAnswer still exists, PracticeSession still exists — no CASCADE.
 */
@RunWith(AndroidJUnit4::class)
class PracticeContentUpdateProtectionTest {

    private class FakeClock(var now: Long = 1_700_000_000_000L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var practiceDao: PracticeDao
    private lateinit var importer: ContentImporter
    private lateinit var practiceRepository: PracticeRepositoryImpl
    private lateinit var clock: FakeClock

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        practiceDao = db.practiceDao()
        clock = FakeClock()
        importer = ContentImporter(database = db, dao = dao)
        practiceRepository = PracticeRepositoryImpl(
            database = db,
            practiceDao = practiceDao,
            questionRepository = QuestionRepositoryImpl(dao),
            contentRepository = ContentRepositoryImpl(context, dao, importer),
            contentDao = dao,
            reviewDao = db.reviewDao(),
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

    /** Same course, NEW contentVersion, q001 stem + option texts modified, stable ids. */
    private fun updatedContentVersionV2(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val questions = element["questions"]!! as JsonArray
        val newQuestions = JsonArray(
            questions.map { q ->
                val obj = q as JsonObject
                if (obj["id"] == JsonPrimitive("ha.q.ch01.001")) {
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
                put("contentVersion", JsonPrimitive("2.0-practice-protect"))
                put("questions", newQuestions)
            },
        )
        return repack(mutated)
    }

    /** Content v3: question ha.q.ch01.001 is REMOVED from the pack entirely. */
    private fun removedQuestionContentVersionV3(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val questions = element["questions"]!! as JsonArray
        val newQuestions = JsonArray(
            questions.filterNot { (it as JsonObject)["id"] == JsonPrimitive("ha.q.ch01.001") },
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
                                            kps.map { kp ->
                                                val k = kp as JsonObject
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
                                                                                    it == JsonPrimitive("ha.q.ch01.001")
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

    @Test
    fun practiceSessionAndAnswersSurviveContentUpdate() = runBlocking {
        // 1. import v1
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)

        // 2. practice kp01: answer Q1 (wrong) + Q2 (correct)
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("a")) // wrong
        practiceRepository.submitAnswer(session.id, "ha.q.ch01.002", setOf("false")) // correct
        val answersBefore = practiceDao.findAnswersForSession(session.id).associateBy { it.questionId }
        assertEquals("a", com.jason.agentgym.data.content.util.StringListCodec.decode(answersBefore["ha.q.ch01.001"]!!.selectedOptionIdsJson).joinToString())
        assertEquals("b", com.jason.agentgym.data.content.util.StringListCodec.decode(answersBefore["ha.q.ch01.001"]!!.correctOptionIdsJson).joinToString())
        assertFalse(answersBefore["ha.q.ch01.001"]!!.isCorrect)

        // 3. import the new content version (stem + option text modified, stable ids)
        val second = importer.import(updatedContentVersionV2())
        assertTrue("expected Imported, got $second", second is ContentImportResult.Imported)
        assertEquals("2.0-practice-protect", (second as ContentImportResult.Imported).contentVersion)

        // 4. content really changed (new stem), stable ids kept
        assertTrue(dao.findQuestion("ha.q.ch01.001")!!.stem.startsWith("（已更新）"))

        // 5. practice history MUST survive with the EXACT historical snapshot
        val persistedSession = practiceDao.findSession(session.id)
        assertNotNull("PracticeSession must survive content update", persistedSession)
        val answersAfter = practiceDao.findAnswersForSession(session.id).associateBy { it.questionId }
        assertEquals(2, answersAfter.size)
        val q1 = answersAfter["ha.q.ch01.001"]!!
        assertEquals("a", com.jason.agentgym.data.content.util.StringListCodec.decode(q1.selectedOptionIdsJson).joinToString())
        assertEquals("b", com.jason.agentgym.data.content.util.StringListCodec.decode(q1.correctOptionIdsJson).joinToString())
        assertFalse(q1.isCorrect)
        assertEquals(answersBefore["ha.q.ch01.001"]!!.questionVersion, q1.questionVersion)
        assertEquals(answersBefore["ha.q.ch01.001"]!!.contentVersion, q1.contentVersion)
        assertEquals(answersBefore["ha.q.ch01.001"]!!.answeredAt, q1.answeredAt)
    }

    @Test
    fun practiceHistorySurvivesQuestionDeletion() = runBlocking {
        // 1. import v1 + answer kp01 Q1/Q2
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        val session = (practiceRepository.startOrResume("ha.ch01.s01.kp01") as PracticeRepository.StartResult.Started).session
        practiceRepository.submitAnswer(session.id, "ha.q.ch01.001", setOf("a"))
        practiceRepository.submitAnswer(session.id, "ha.q.ch01.002", setOf("false"))
        assertEquals(2, practiceDao.findAnswersForSession(session.id).size)

        // 2. import content v3 where q001 is REMOVED
        val removed = importer.import(removedQuestionContentVersionV3())
        assertTrue("expected Imported, got $removed", removed is ContentImportResult.Imported)

        // question really is gone from content
        assertTrue(dao.findQuestion("ha.q.ch01.001") == null)

        // 3. history MUST be kept — no CASCADE deletion
        assertNotNull("PracticeSession must survive question deletion", practiceDao.findSession(session.id))
        val remaining = practiceDao.findAnswersForSession(session.id)
        assertEquals("UserAnswer must survive question deletion", 2, remaining.size)
        val q1 = remaining.first { it.questionId == "ha.q.ch01.001" }
        assertEquals(listOf("a"), com.jason.agentgym.data.content.util.StringListCodec.decode(q1.selectedOptionIdsJson))
        assertEquals(listOf("b"), com.jason.agentgym.data.content.util.StringListCodec.decode(q1.correctOptionIdsJson))
    }
}
