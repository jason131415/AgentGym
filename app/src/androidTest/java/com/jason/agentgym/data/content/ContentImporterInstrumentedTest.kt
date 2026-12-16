package com.jason.agentgym.data.content

import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jason.agentgym.core.database.AppDatabase
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.content.importer.ContentImportResult
import com.jason.agentgym.data.content.importer.ContentImporter
import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.content.validator.ContentValidationError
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end importer tests on a fresh in-memory Room3 database (P1-02 §23/§24):
 *  - first import lands with the EXACT fixed acceptance counts;
 *  - chapter / section / knowledge point ordering is preserved;
 *  - re-importing the identical package returns AlreadyCurrent and grows nothing;
 *  - forged integrity / unsupported schema / broken references are rejected
 *    with zero rows written (full rollback);
 *  - a new content version replaces the whole course atomically and stable ids
 *    stay stable.
 */
@RunWith(AndroidJUnit4::class)
class ContentImporterInstrumentedTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: ContentDao
    private lateinit var importer: ContentImporter

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.contentDao()
        importer = ContentImporter(database = db, dao = dao)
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

    @Test
    fun firstImportSucceedsWithExactBaselineCounts() = runBlocking {
        val result = importer.import(bundledRaw())

        assertTrue("expected Imported, got $result", result is ContentImportResult.Imported)
        val imported = result as ContentImportResult.Imported
        assertEquals("hello-agents.zh-cn.chapter01.sample", imported.packageId)
        assertEquals("1.0+bcfac6b01120", imported.contentVersion)

        assertBaselineCounts()
    }

    @Test
    fun reImportIsAlreadyCurrentAndCountsDoNotGrow() = runBlocking {
        val first = importer.import(bundledRaw())
        assertTrue(first is ContentImportResult.Imported)

        val second = importer.import(bundledRaw())
        assertTrue("expected AlreadyCurrent, got $second", second is ContentImportResult.AlreadyCurrent)
        val already = second as ContentImportResult.AlreadyCurrent
        assertEquals("hello-agents.zh-cn.chapter01.sample", already.packageId)
        assertEquals("1.0+bcfac6b01120", already.contentVersion)

        assertBaselineCounts()
    }

    @Test
    fun forgedIntegrityIsRejectedAndNothingIsWritten() = runBlocking {
        val forged = packWithIntegrity(
            bundledRaw(),
            "0000000000000000000000000000000000000000000000000000000000000000",
        )

        val result = importer.import(forged)
        assertTrue("expected IntegrityMismatch, got $result", result is ContentImportResult.IntegrityMismatch)
        val mismatch = result as ContentImportResult.IntegrityMismatch
        assertEquals(
            "1b09aeaeb136cbd20259b89d7f358a904e72784336293bac51335302e3df0fb7",
            mismatch.actual,
        )

        assertAllCountsZero()
    }

    @Test
    fun unsupportedSchemaIsRejectedAndNothingIsWritten() = runBlocking {
        val raw = bundledRaw()
        val element = Json.parseToJsonElement(raw) as JsonObject
        val mutated = JsonObject(element.toMutableMap().apply { put("schemaVersion", JsonPrimitive("2.0")) })
        val repacked = withComputedIntegrity(Json.encodeToString(JsonElement.serializer(), mutated))

        val result = importer.import(repacked)
        assertTrue("expected UnsupportedSchema, got $result", result is ContentImportResult.UnsupportedSchema)
        assertEquals("2.0", (result as ContentImportResult.UnsupportedSchema).schemaVersion)

        assertAllCountsZero()
    }

    @Test
    fun invalidPackageRollsBackCompletely() = runBlocking {
        // Remove a knowledge point -> broken prerequisites AND broken question refs.
        val raw = bundledRaw()
        val element = Json.parseToJsonElement(raw) as JsonObject
        val chapters = element["chapters"]!! as kotlinx.serialization.json.JsonArray
        val newChapters = kotlinx.serialization.json.JsonArray(
            chapters.map { chapter ->
                val chapterObj = chapter as JsonObject
                val sections = chapterObj["sections"]!! as kotlinx.serialization.json.JsonArray
                val newSections = kotlinx.serialization.json.JsonArray(
                    sections.map { section ->
                        val sectionObj = section as JsonObject
                        val kps = sectionObj["knowledgePoints"]!! as kotlinx.serialization.json.JsonArray
                        kotlinx.serialization.json.JsonObject(
                            sectionObj.toMutableMap().apply {
                                put(
                                    "knowledgePoints",
                                    kotlinx.serialization.json.JsonArray(
                                        kps.filterNot { (it as JsonObject)["id"] == JsonPrimitive("ha.ch01.s01.kp01") },
                                    ),
                                )
                            },
                        )
                    },
                )
                kotlinx.serialization.json.JsonObject(
                    chapterObj.toMutableMap().apply { put("sections", newSections) },
                )
            },
        )
        val broken = withComputedIntegrity(
            Json.encodeToString(JsonElement.serializer(), JsonObject(element.toMutableMap().apply { put("chapters", newChapters) })),
        )

        val result = importer.import(broken)
        assertTrue("expected InvalidPackage, got $result", result is ContentImportResult.InvalidPackage)
        val errors = (result as ContentImportResult.InvalidPackage).errors
        assertTrue(errors.any { it is ContentValidationError.BrokenPrerequisite })
        assertTrue(errors.any { it is ContentValidationError.BrokenReference })

        assertAllCountsZero()
    }

    @Test
    fun newContentVersionReplacesWholeCourseAtomicallyAndKeepsStableIds() = runBlocking {
        val first = importer.import(bundledRaw())
        assertTrue(first is ContentImportResult.Imported)

        // Same packageId, new contentVersion; section s04 and its 3 questions removed,
        // course title changed. Integrity is recomputed for the mutated payload.
        val raw = bundledRaw()
        val element = Json.parseToJsonElement(raw) as JsonObject
        val chapters = element["chapters"]!! as kotlinx.serialization.json.JsonArray
        val chapterObj = chapters.first() as JsonObject
        val sections = chapterObj["sections"]!! as kotlinx.serialization.json.JsonArray
        val newSections = kotlinx.serialization.json.JsonArray(
            sections.filterNot { (it as JsonObject)["id"] == JsonPrimitive("ha.ch01.s04") },
        )
        val newChapters = kotlinx.serialization.json.JsonArray(
            listOf(
                JsonObject(chapterObj.toMutableMap().apply { put("sections", newSections) }),
            ),
        )
        val questions = element["questions"]!! as kotlinx.serialization.json.JsonArray
        val newQuestions = kotlinx.serialization.json.JsonArray(
            questions.filterNot { question ->
                val q = question as JsonObject
                val kpRefs = q["knowledgePointIds"] as kotlinx.serialization.json.JsonArray
                kpRefs.any {
                    it == JsonPrimitive("ha.ch01.s04.kp01") ||
                        it == JsonPrimitive("ha.ch01.s04.kp02")
                }
            },
        )
        val mutatedRoot = JsonObject(
            element.toMutableMap().apply {
                put("contentVersion", JsonPrimitive("2.0-test"))
                put("chapters", newChapters)
                put("questions", newQuestions)
                put(
                    "course",
                    JsonObject(
                        (element["course"] as JsonObject).toMutableMap().apply {
                            put("title", JsonPrimitive("Hello-Agents v2"))
                        },
                    ),
                )
            },
        )
        val repacked = withComputedIntegrity(Json.encodeToString(JsonElement.serializer(), mutatedRoot))

        val second = importer.import(repacked)
        assertTrue("expected Imported, got $second", second is ContentImportResult.Imported)

        // Whole course replaced: counts match the NEW pack, not the old one.
        assertEquals(1, dao.countPackages())
        assertEquals(1, dao.countCourses())
        assertEquals(1, dao.countChapters())
        assertEquals(2, dao.countSections()) // s04 removed
        assertEquals(6, dao.countKnowledgePoints()) // 2 KPs removed
        assertEquals(6, dao.countLearningCards())
        assertEquals(12, dao.countContentBlocks()) // 3 blocks removed
        assertEquals(8, dao.countQuestions()) // q009..q011 removed
        assertEquals(30, dao.countQuestionOptions())
        assertEquals(8, dao.countQuestionKnowledgePoints())
        assertEquals(14, dao.countSourceRefs())
        assertEquals(0, dao.countAssets())

        // Old rows are gone: course title reflects the new pack.
        val course = dao.observeCourse("hello-agents.zh-cn").first()
        assertEquals("Hello-Agents v2", course?.title)

        // Stable ids survive content updates for untouched objects.
        assertTrue(
            dao.observeKnowledgePoints(listOf("ha.ch01.s01", "ha.ch01.s02")).first()
                .any { it.id == "ha.ch01.s01.kp01" },
        )
        assertEquals(
            1,
            dao.observeChapters("hello-agents.zh-cn").first().size,
        )
    }

    @Test
    fun chapterSectionAndKnowledgePointOrderingIsPreserved() = runBlocking {
        importer.import(bundledRaw())

        val chapters = dao.observeChapters("hello-agents.zh-cn").first()
        assertEquals(listOf("ha.ch01"), chapters.map { it.id })

        val sections = dao.observeSections(listOf("ha.ch01")).first()
        assertEquals(listOf("ha.ch01.s01", "ha.ch01.s02", "ha.ch01.s04"), sections.map { it.id })

        val kps = dao.observeKnowledgePoints(listOf("ha.ch01.s01", "ha.ch01.s02", "ha.ch01.s04")).first()
        assertEquals(
            listOf(
                "ha.ch01.s01.kp01",
                "ha.ch01.s01.kp02",
                "ha.ch01.s01.kp03",
                "ha.ch01.s02.kp01",
                "ha.ch01.s02.kp02",
                "ha.ch01.s02.kp03",
                "ha.ch01.s04.kp01",
                "ha.ch01.s04.kp02",
            ),
            kps.map { it.id },
        )
    }

    // ---- correctOptionIds persistence (P1-02 补证) ----
    //
    // P0-03's question.correctOptionIds is mapped to QuestionOptionEntity.isCorrect
    // during import; these tests prove the answer survives import -> Room -> DAO query.

    @Test
    fun singleChoiceCorrectAnswerIsPersisted() = runBlocking {
        importer.import(bundledRaw())

        // ha.q.ch01.001 (single_choice): options a/b/c/d, correctOptionIds = ["b"]
        assertEquals("single_choice", dao.findQuestion("ha.q.ch01.001")?.type)
        val options = dao.getOptionsForQuestion("ha.q.ch01.001")

        assertEquals(listOf("a", "b", "c", "d"), options.map { it.optionId })
        assertEquals(listOf(false, true, false, false), options.map { it.isCorrect })
        assertEquals(1, options.count { it.isCorrect })
        assertEquals("b", options.single { it.isCorrect }.optionId)
    }

    @Test
    fun multipleChoiceCorrectAnswersArePersisted() = runBlocking {
        importer.import(bundledRaw())

        // ha.q.ch01.004 (multiple_choice): options a/b/c/d, correctOptionIds = ["a","b","c"]
        assertEquals("multiple_choice", dao.findQuestion("ha.q.ch01.004")?.type)
        val options = dao.getOptionsForQuestion("ha.q.ch01.004")

        assertEquals(listOf("a", "b", "c", "d"), options.map { it.optionId })
        assertEquals(listOf(true, true, true, false), options.map { it.isCorrect })
        assertEquals(3, options.count { it.isCorrect })
        assertEquals(setOf("a", "b", "c"), options.filter { it.isCorrect }.map { it.optionId }.toSet())
    }

    @Test
    fun trueFalseCorrectAnswerIsPersisted() = runBlocking {
        importer.import(bundledRaw())

        // ha.q.ch01.002 (true_false): options true/false, correctOptionIds = ["false"]
        assertEquals("true_false", dao.findQuestion("ha.q.ch01.002")?.type)
        val options = dao.getOptionsForQuestion("ha.q.ch01.002")

        assertEquals(listOf("true", "false"), options.map { it.optionId })
        assertEquals(listOf(false, true), options.map { it.isCorrect })
        assertEquals(1, options.count { it.isCorrect })
        assertEquals("false", options.single { it.isCorrect }.optionId)
    }

    private suspend fun assertBaselineCounts() {
        assertEquals(1, dao.countPackages())
        assertEquals(1, dao.countCourses())
        assertEquals(1, dao.countChapters())
        assertEquals(3, dao.countSections())
        assertEquals(8, dao.countKnowledgePoints())
        assertEquals(7, dao.countPrerequisites())
        assertEquals(20, dao.countTags())
        assertEquals(8, dao.countLearningCards())
        assertEquals(15, dao.countContentBlocks())
        assertEquals(11, dao.countCheckpointRefs())
        assertEquals(11, dao.countQuestions())
        assertEquals(40, dao.countQuestionOptions())
        assertEquals(11, dao.countQuestionKnowledgePoints())
        assertEquals(19, dao.countSourceRefs())
        assertEquals(0, dao.countAssets())
    }

    private suspend fun assertAllCountsZero() {
        assertEquals(0, dao.countPackages())
        assertEquals(0, dao.countCourses())
        assertEquals(0, dao.countChapters())
        assertEquals(0, dao.countSections())
        assertEquals(0, dao.countKnowledgePoints())
        assertEquals(0, dao.countPrerequisites())
        assertEquals(0, dao.countTags())
        assertEquals(0, dao.countLearningCards())
        assertEquals(0, dao.countContentBlocks())
        assertEquals(0, dao.countCheckpointRefs())
        assertEquals(0, dao.countQuestions())
        assertEquals(0, dao.countQuestionOptions())
        assertEquals(0, dao.countQuestionKnowledgePoints())
        assertEquals(0, dao.countSourceRefs())
        assertEquals(0, dao.countAssets())
    }

    private fun packWithIntegrity(raw: String, sha256: String): String {
        val element = Json.parseToJsonElement(raw) as JsonObject
        return Json.encodeToString(
            JsonElement.serializer(),
            JsonObject(
                element.toMutableMap().apply {
                    put(
                        "integrity",
                        buildJsonObject {
                            put("algorithm", "sha256")
                            put("payloadSha256", sha256)
                        },
                    )
                },
            ),
        )
    }

    /** Producer behavior: recompute the canonical SHA-256 for a mutated payload. */
    private fun withComputedIntegrity(raw: String): String {
        val element = Json.parseToJsonElement(raw)
        val sha = CanonicalSha256.of(element)
        return Json.encodeToString(
            JsonElement.serializer(),
            JsonObject(
                (element as JsonObject).toMutableMap().apply {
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
}
