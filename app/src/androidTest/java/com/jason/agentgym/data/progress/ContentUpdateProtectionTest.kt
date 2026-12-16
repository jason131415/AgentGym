package com.jason.agentgym.data.progress

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.core.time.TimeProvider
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.progress.session.RoomStudySessionStore
import com.jason.agentgym.data.progress.session.StudySessionTracker
import com.jason.agentgym.data.repository.LearningProgressRepositoryImpl
import com.jason.agentgym.domain.repository.LearningProgressRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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

/**
 * THE P1-03 critical regression: course content updates must never destroy user
 * learning data (P1-03 §7 / §31).
 *
 * Scenario:
 *  1. import content v1
 *  2. complete ha.ch01.s01.kp01 -> UserKnowledgeProgress + UserCardProgress
 *  3. open a StudySession
 *  4. import a NEW contentVersion of the SAME course whose replace pipeline
 *     performs DELETE + INSERT with identical stable content ids
 *  5. verify: UserKnowledgeProgress still exists with COMPLETED unchanged,
 *     UserCardProgress still exists, StudySession still exists.
 *
 * The replaceCourse path deletes every content row and re-inserts them with the
 * same stable ids — exactly the DELETE + INSERT scenario the architecture must
 * survive. User tables hold no content FK, so no cascade can touch them.
 */
@RunWith(AndroidJUnit4::class)
class ContentUpdateProtectionTest {

    private class FakeClock(var now: Long = 0L) : TimeProvider {
        override fun nowMillis(): Long = now
    }

    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var progressDao: LearningProgressDao
    private lateinit var importer: ContentImporter
    private lateinit var repository: LearningProgressRepository
    private lateinit var sessionTracker: StudySessionTracker

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        progressDao = db.learningProgressDao()
        val clock = FakeClock()
        importer = ContentImporter(database = db, dao = dao)
        repository = LearningProgressRepositoryImpl(
            database = db,
            contentDao = dao,
            learningProgressDao = progressDao,
            timeProvider = clock,
        )
        sessionTracker = StudySessionTracker(
            store = RoomStudySessionStore(progressDao),
            timeProvider = clock,
            sessionIdProvider = { "session-protect" },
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

    /** Same package, new contentVersion, stable ids untouched, course title changed. */
    private fun newContentVersionWithStableIds(): String {
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("2.0-protect"))
                put(
                    "course",
                    JsonObject(
                        (element["course"] as JsonObject).toMutableMap().apply {
                            put("title", JsonPrimitive("Hello-Agents (content updated)"))
                        },
                    ),
                )
            },
        )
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

    @Test
    fun completedProgressCardProgressAndSessionSurviveContentUpdate() = runBlocking {
        // 1. import v1
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)

        // 2. complete kp01 (+ card) and open a session
        repository.startKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")
        repository.completeCard("ha.ch01.s01.kp01", "ha.ch01.s01.kp01.card01")
        repository.completeKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")
        sessionTracker.startSession("ha.ch01.s01.kp01")
        assertNotNull(progressDao.findKnowledgeProgress("ha.ch01.s01.kp01"))
        assertEquals(1, progressDao.findCardProgressForKnowledgePoint("ha.ch01.s01.kp01").size)

        // 3. import the new content version (DELETE + INSERT same stable ids)
        val second = importer.import(newContentVersionWithStableIds())
        assertTrue("expected Imported, got $second", second is ContentImportResult.Imported)
        assertEquals("2.0-protect", (second as ContentImportResult.Imported).contentVersion)

        // content really was replaced
        assertEquals("Hello-Agents (content updated)", dao.observeCourse("hello-agents.zh-cn").first()?.title)
        // stable content ids are intact in the new version
        assertNotNull(dao.observeKnowledgePoint("ha.ch01.s01.kp01").first())

        // 4. user data MUST survive
        val kpProgress = progressDao.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertNotNull("UserKnowledgeProgress must survive content update", kpProgress)
        assertEquals("COMPLETED status must be preserved", "COMPLETED", kpProgress?.status)
        assertEquals("1.0+bcfac6b01120", kpProgress?.completedContentVersion)

        val cardProgress = progressDao.findCardProgress("ha.ch01.s01.kp01.card01")
        assertNotNull("UserCardProgress must survive content update", cardProgress)
        assertNotNull("card completedAt must survive", cardProgress?.completedAt)

        val openSession = progressDao.findOpenSessionForKnowledgePoint("ha.ch01.s01.kp01")
        assertNotNull("StudySession must survive content update", openSession)
    }

    @Test
    fun userHistoryForRemovedKnowledgePointIsKept() = runBlocking {
        assertTrue(importer.import(bundledRaw()) is ContentImportResult.Imported)
        repository.completeKnowledgePoint("ha.ch01.s01.kp01", "1.0+bcfac6b01120")
        sessionTracker.startSession("ha.ch01.s01.kp01")

        // New version REMOVES the whole s01 section (kp01 disappears from content).
        // The questions referencing s01 KPs must go too, or the validator rejects
        // the pack (BrokenReference).
        val element = Json.parseToJsonElement(bundledRaw()) as JsonObject
        val chapters = element["chapters"]!! as kotlinx.serialization.json.JsonArray
        val chapterObj = chapters.first() as JsonObject
        val sections = chapterObj["sections"]!! as kotlinx.serialization.json.JsonArray
        val newSections = kotlinx.serialization.json.JsonArray(
            sections.filterNot { (it as JsonObject)["id"] == JsonPrimitive("ha.ch01.s01") },
        )
        val questions = element["questions"]!! as kotlinx.serialization.json.JsonArray
        val newQuestions = kotlinx.serialization.json.JsonArray(
            questions.filterNot { question ->
                val q = question as JsonObject
                val kpRefs = q["knowledgePointIds"] as kotlinx.serialization.json.JsonArray
                kpRefs.any { it.toString().contains("ha.ch01.s01.") }
            },
        )
        // Remaining KPs must not reference removed s01 KPs as prerequisites.
        val newSectionsSanitized = kotlinx.serialization.json.JsonArray(
            newSections.map { section ->
                val s = section as JsonObject
                val kps = s["knowledgePoints"]!! as kotlinx.serialization.json.JsonArray
                val sanitizedKps = kotlinx.serialization.json.JsonArray(
                    kps.map { kp ->
                        val k = kp as JsonObject
                        val prereqs = k["prerequisiteIds"] as kotlinx.serialization.json.JsonArray
                        val keptPrereqs = kotlinx.serialization.json.JsonArray(
                            prereqs.filterNot { it.toString().contains("ha.ch01.s01.") },
                        )
                        JsonObject(k.toMutableMap().apply { put("prerequisiteIds", keptPrereqs) })
                    },
                )
                JsonObject(s.toMutableMap().apply { put("knowledgePoints", sanitizedKps) })
            },
        )
        val mutated = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("3.0-removed-s01"))
                put(
                    "chapters",
                    kotlinx.serialization.json.JsonArray(
                        listOf(
                            JsonObject(chapterObj.toMutableMap().apply { put("sections", newSectionsSanitized) }),
                        ),
                    ),
                )
                put("questions", newQuestions)
            },
        )
        val sha = CanonicalSha256.of(mutated)
        val repacked = Json.encodeToString(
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
        val second = importer.import(repacked)
        assertTrue("expected Imported, got $second", second is ContentImportResult.Imported)

        // kp01 no longer exists in the content tree
        assertEquals(0, dao.observeKnowledgePoints(listOf("ha.ch01.s01")).first().size)

        // historical user data is KEPT (never auto-deleted when content disappears)
        val kpProgress = progressDao.findKnowledgeProgress("ha.ch01.s01.kp01")
        assertNotNull("historical UserKnowledgeProgress must be kept", kpProgress)
        assertEquals("COMPLETED", kpProgress?.status)
        val openSession = progressDao.findOpenSessionForKnowledgePoint("ha.ch01.s01.kp01")
        assertNotNull("historical StudySession must be kept", openSession)
    }
}
