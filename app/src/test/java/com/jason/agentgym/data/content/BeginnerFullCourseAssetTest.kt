package com.jason.agentgym.data.content

import com.jason.agentgym.data.content.parser.CanonicalSha256
import com.jason.agentgym.data.content.parser.ContentPackageParser
import com.jason.agentgym.data.content.validator.ContentPackageValidator
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AG-BEG-03: the shipped full beginner course (16 chapters / 176 knowledge
 * points) is the app's only bundled course.
 *
 * Gates:
 *  - strict parse + full business validation pass;
 *  - canonical integrity hash matches (exactly the bytes the app verifies);
 *  - full-course shape: 16 chapters, 176 knowledge points, >= 352 questions,
 *    every KP carries two checkpoint questions on an untitled main card plus
 *    常见误区 / 进阶补充 cards;
 *  - every question is reviewed, has exactly one correct option (single
 *    choice) carrying no misconception, and wrong options that explain
 *    themselves;
 *  - the 5 accepted AG-BEG-01-R1 pilot knowledge points and 10 questions are
 *    reused verbatim (ids preserved so the pilot -> full upgrade keeps
 *    question lineage);
 *  - the bundled terms asset parses and holds the full-course glossary;
 *  - the bundled learning-path asset parses and covers every knowledge point
 *    exactly once (recommended path over the same content, no duplication).
 */
class BeginnerFullCourseAssetTest {
    private val packPath = "src/main/assets/content/hello-agents/beginner-full-v1.0.json"
    private val termsPath = "src/main/assets/content/beginner/beginner-terms.json"
    private val learningPathPath = "src/main/assets/content/beginner/learning-path.json"

    private fun parsePack() = ContentPackageParser().parse(File(packPath).readText(Charsets.UTF_8))

    @Test fun fullPackParsesValidatesAndMatchesCanonicalIntegrity() {
        val parsed = parsePack()
        assertEquals("1.2", parsed.dto.schemaVersion)
        assertEquals("hello-agents.zh-cn.chapter01.sample", parsed.dto.packageId)
        assertEquals("hello-agents.zh-cn", parsed.dto.course.id)
        assertEquals(parsed.dto.integrity!!.payloadSha256, CanonicalSha256.of(parsed.jsonElement))
        assertEquals(emptyList<Any>(), ContentPackageValidator().validate(parsed.dto))
    }

    @Test fun fullCourseShapeIsSixteenChaptersAndHundredSeventySixPoints() {
        val dto = parsePack().dto
        val kps = dto.chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }
        assertEquals(16, dto.chapters.size)
        assertEquals(176, kps.size)
        assertTrue("expected >= 352 questions", dto.questions.size >= 352)
        // Every KP: untitled main card with exactly 2 checkpoints, plus
        // 常见误区 and 进阶补充 cards (AG-BEG-01-R1 structure).
        assertTrue(kps.all { kp -> kp.cards.map { it.title } == listOf("", "常见误区", "进阶补充") })
        val checkpointIds = kps.flatMap { kp -> kp.cards }
            .filter { it.title.isBlank() }
            .flatMap { it.checkpointQuestionIds.orEmpty() }
        assertEquals(kps.size * 2, checkpointIds.size)
        assertEquals(dto.questions.map { it.id }.toSet(), checkpointIds.toSet())
        assertTrue(dto.questions.all { it.reviewStatus == "reviewed" })
    }

    @Test fun pilotKnowledgePointsAndQuestionsAreReusedVerbatim() {
        val dto = parsePack().dto
        val kpById = dto.chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }
            .associateBy { it.id }
        val questionById = dto.questions.associateBy { it.id }
        val pilot = ContentPackageParser()
            .parse(File("src/main/assets/content/hello-agents/beginner-pilot-v1.0.json").readText(Charsets.UTF_8)).dto
        pilot.chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }.forEach { pilotKp ->
            val full = kpById[pilotKp.id]
            assertTrue("pilot kp ${pilotKp.id} missing from full pack", full != null)
            assertEquals("pilot kp ${pilotKp.id} must be reused verbatim", pilotKp, full)
        }
        pilot.questions.forEach { pilotQuestion ->
            assertEquals("pilot question ${pilotQuestion.id} must be reused verbatim",
                pilotQuestion, questionById[pilotQuestion.id])
        }
    }

    @Test fun everyQuestionCarriesPerOptionMisconceptions() {
        val dto = parsePack().dto
        dto.questions.forEach { question ->
            val correct = question.options.filter { it.id in question.correctOptionIds }
            assertEquals(1, correct.size)
            assertNull("correct option must not carry a misconception", correct.single().misconception)
            val wrongWithMisconception = question.options
                .filter { it.id !in question.correctOptionIds && !it.misconception.isNullOrBlank() }
            assertTrue("wrong options must explain their misconception", wrongWithMisconception.isNotEmpty())
        }
    }

    @Test fun bundledTermsAssetHoldsTheFullCourseGlossary() {
        val raw = File(termsPath).readText(Charsets.UTF_8)
        val json = Json { ignoreUnknownKeys = false }
        val terms = json.decodeFromString(TermsAssetDto.serializer(), raw)
        assertTrue("expected a full-course glossary, got ${terms.terms.size}",
            terms.terms.size >= 100)
        assertEquals(terms.terms.map { it.id }.toSet().size, terms.terms.size)
        assertTrue(terms.terms.all { it.definition.isNotBlank() && it.term.isNotBlank() })
    }

    @Test fun nonPilotQuestionsShuffleAndCarryNoPositionOrLengthSignal() {
        // AG-BEG-03-R1: the 342 authored questions must not leak the answer
        // through option order or length (the accepted pilot's 10 questions
        // stay verbatim and are excluded). Mirrors tools/content_ag3/audit_questions.py.
        val dto = parsePack().dto
        val nonPilot = dto.questions.filter { !it.id.startsWith("ha.beg.q.p") }
        assertEquals(342, nonPilot.size)
        assertTrue("every non-pilot question must shuffle options",
            nonPilot.all { it.shuffleOptions == true })

        val kpChapter = dto.chapters.flatMap { ch ->
            ch.sections.flatMap { s -> s.knowledgePoints.map { it.id to ch.order } }
        }.toMap()

        data class Row(val chapter: Int, val letter: Char, val lens: List<Int>, val ci: Int)
        val rows = nonPilot.map { q ->
            val ids = q.options.map { it.id }
            val ci = ids.indexOf(q.correctOptionIds.single())
            Row(kpChapter.getValue(q.knowledgePointIds.first()), ids[ci].single(),
                q.options.map { it.text.length }, ci)
        }
        // no option towers over the others within a question
        rows.forEach { r ->
            assertTrue("question ratio ${r.lens}: ${r.lens.maxOrNull()!!.toDouble() / r.lens.minOrNull()!!} > 1.8",
                r.lens.maxOrNull()!! * 10 <= r.lens.minOrNull()!! * 18)
        }
        // per-chapter correct-letter shares within [15%, 35%]
        rows.groupBy { it.chapter }.forEach { (chapter, chapterRows) ->
            "abcd".forEach { letter ->
                val share = chapterRows.count { it.letter == letter }.toDouble() / chapterRows.size
                assertTrue("ch$chapter letter $letter share $share", share in 0.15..0.35)
            }
            val longest = chapterRows.count { it.lens[it.ci] == it.lens.maxOrNull() }
            assertTrue("ch$chapter correct-is-longest $longest/${chapterRows.size}",
                longest.toDouble() / chapterRows.size <= 0.45)
        }
        // global: correct is the longest option at most 32% of the time
        val longestTotal = rows.count { it.lens[it.ci] == it.lens.maxOrNull() }
        assertTrue("correct-is-longest $longestTotal/${rows.size}",
            longestTotal.toDouble() / rows.size <= 0.32)
        // global: median len(correct)/mean(wrong) within [0.9, 1.2]
        val ratios = rows.map { r ->
            r.lens[r.ci].toDouble() / (r.lens.filterIndexed { i, _ -> i != r.ci }.average())
        }.sorted()
        val median = ratios[ratios.size / 2]
        assertTrue("median length ratio $median", median in 0.9..1.2)
    }

    @Test fun learningPathCoversEveryKnowledgePointExactlyOnce() {
        val dto = parsePack().dto
        val raw = File(learningPathPath).readText(Charsets.UTF_8)
        val json = Json { ignoreUnknownKeys = false }
        val path = json.decodeFromString(LearningPathAssetDto.serializer(), raw)
        val unitIds = path.recommended.units
            .flatMap { it.kpIds + it.optionalKpIds }
        val kpIds = dto.chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }.map { it.id }
        assertEquals("every knowledge point appears in the recommended path exactly once",
            kpIds.count(), unitIds.count { kpIds.contains(it) })
        assertEquals(kpIds.toSet(), unitIds.filter { kpIds.contains(it) }.toSet())
        assertEquals("no duplicate stops", unitIds.size, unitIds.toSet().size)
    }
}

@Serializable
private data class TermsAssetDto(val version: Int, val terms: List<TermDto>)

@Serializable
private data class TermDto(
    val id: String,
    val term: String,
    val en: String,
    val definition: String,
    val knowledgePointId: String,
    val knowledgePointTitle: String,
)

@Serializable
private data class LearningPathAssetDto(val version: Int, val courseId: String, val recommended: RecommendedDto)

@Serializable
private data class RecommendedDto(val title: String, val description: String, val units: List<UnitDto>)

@Serializable
private data class UnitDto(
    val id: String,
    val title: String,
    val summary: String,
    val kpIds: List<String> = emptyList(),
    val optionalKpIds: List<String> = emptyList(),
)
