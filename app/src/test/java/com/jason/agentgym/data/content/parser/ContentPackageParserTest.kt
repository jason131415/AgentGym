package com.jason.agentgym.data.content.parser

import com.jason.agentgym.data.content.PackFixtures
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Strict parsing (P1-02 task §11 / §23):
 *  - the valid sample pack parses to a fully populated DTO;
 *  - missing required fields throw (no silent default-filling);
 *  - unknown keys throw (schema sets additionalProperties: false).
 */
class ContentPackageParserTest {

    private val parser = ContentPackageParser()

    @Test
    fun validSamplePackParsesStrictly() {
        val parsed = parser.parse(PackFixtures.sampleRaw)

        assertEquals("1.0", parsed.dto.schemaVersion)
        assertEquals("hello-agents.zh-cn.chapter01.sample", parsed.dto.packageId)
        assertEquals("1.0+bcfac6b01120", parsed.dto.contentVersion)
        assertEquals("hello-agents.zh-cn", parsed.dto.course.id)
        assertEquals("Hello-Agents", parsed.dto.course.title)

        // Baseline counts are validated end-to-end by the importer test; spot-check
        // a few structure invariants here.
        assertEquals(1, parsed.dto.chapters.size)
        assertEquals(3, parsed.dto.chapters[0].sections.size)
        assertEquals(11, parsed.dto.questions.size)
        assertEquals(0, parsed.dto.assets.orEmpty().size)
        assertEquals(
            "1b09aeaeb136cbd20259b89d7f358a904e72784336293bac51335302e3df0fb7",
            parsed.dto.integrity?.payloadSha256,
        )
    }

    @Test
    fun missingRequiredFieldThrows() {
        val raw = PackFixtures.mutatedRaw { root ->
            kotlinx.serialization.json.JsonObject(
                root.toMutableMap().apply { remove("course") },
            )
        }
        assertThrows(SerializationException::class.java) {
            parser.parse(raw)
        }
    }

    @Test
    fun unknownKeyThrows() {
        val raw = PackFixtures.mutatedRaw { root ->
            kotlinx.serialization.json.JsonObject(
                root.toMutableMap().apply { put("unexpectedField", kotlinx.serialization.json.JsonPrimitive("x")) },
            )
        }
        assertThrows(SerializationException::class.java) {
            parser.parse(raw)
        }
    }

    @Test
    fun invalidJsonThrows() {
        assertThrows(SerializationException::class.java) {
            parser.parse("{ not valid json")
        }
    }

    // ---- P4-01: Content Package V1.1 ----

    @Test
    fun v11PackParsesStrictly() {
        val parsed = parser.parse(PackFixtures.v11Raw)

        assertEquals("1.1", parsed.dto.schemaVersion)
        assertEquals("hello-agents.zh-cn.chapter01.sample", parsed.dto.packageId)
        assertEquals("2.0+bcfac6b01120", parsed.dto.contentVersion)

        // 11 original checkpoint questions + 10 chapter test questions = 21.
        assertEquals(21, parsed.dto.questions.size)
        assertEquals(1, parsed.dto.chapters.size)
        assertEquals(10, parsed.dto.chapters[0].chapterTestQuestionIds.orEmpty().size)
        assertEquals(
            "ha.qt.ch01.001",
            parsed.dto.chapters[0].chapterTestQuestionIds.orEmpty().first(),
        )
        assertEquals(
            "b3157360de1bb480ec60d3ebcc551730bb14f4bd038f146c843fdc1810f3e765",
            parsed.dto.integrity?.payloadSha256,
        )

        // Every chapter test question relates to >= 2 knowledge points.
        val testIds = parsed.dto.chapters[0].chapterTestQuestionIds.orEmpty().toSet()
        parsed.dto.questions.filter { it.id in testIds }.forEach { question ->
            assertTrue(
                "chapter test question ${question.id} must relate to >= 2 KPs",
                question.knowledgePointIds.size >= 2,
            )
        }
    }

    @Test
    fun v11PackHasExactlyTenMultiKpChapterTestQuestions() {
        val parsed = parser.parse(PackFixtures.v11Raw)
        val testIds = parsed.dto.chapters[0].chapterTestQuestionIds.orEmpty().toSet()
        assertEquals(10, testIds.size)
        // All 10 are multi-KP.
        val multiKp = parsed.dto.questions.filter { it.id in testIds }
            .filter { it.knowledgePointIds.size >= 2 }
        assertEquals(10, multiKp.size)
        // The 8 chapter knowledge points are all covered by the union.
        val chapterKps = parsed.dto.chapters[0].sections.flatMap { it.knowledgePoints }
            .map { it.id }.toSet()
        val covered = multiKp.flatMap { it.knowledgePointIds }.toSet()
        assertEquals(chapterKps, covered)
    }

    @Test
    fun v11UnknownFieldStillThrows() {
        // V1.1 keeps additionalProperties:false — a typo'd chapter key must fail.
        val raw = PackFixtures.mutatedRawV11 { root ->
            val chapters = root["chapters"]!! as JsonArray
            val first = chapters.first() as JsonObject
            val newFirst = JsonObject(
                first.toMutableMap().apply {
                    put("chapterTestQustionIds", JsonArray(listOf(JsonPrimitive("ha.qt.ch01.001"))))
                },
            )
            JsonObject(
                root.toMutableMap().apply {
                    put("chapters", JsonArray(listOf(newFirst) + chapters.drop(1)))
                },
            )
        }
        assertThrows(SerializationException::class.java) {
            parser.parse(raw)
        }
    }
}
