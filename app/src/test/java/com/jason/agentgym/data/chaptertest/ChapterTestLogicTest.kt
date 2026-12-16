package com.jason.agentgym.data.chaptertest

import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot
import com.jason.agentgym.domain.model.ChapterTestScoring
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for the PURE chapter test logic (P4-01 §18 / §10):
 * scoring formula + pass line, snapshot JSON codec round-trip, and the
 * entity -> snapshot assembler (order preservation, KP ordering, skip-missing).
 */
class ChapterTestLogicTest {

    // ---- §18: scoring ----

    @Test
    fun scorePercentFollowsTheOfficialFormula() {
        assertEquals(80, ChapterTestScoring.scorePercent(8, 10))
        assertEquals(70, ChapterTestScoring.scorePercent(7, 10))
        assertEquals(100, ChapterTestScoring.scorePercent(10, 10))
        assertEquals(0, ChapterTestScoring.scorePercent(0, 10))
        assertEquals(90, ChapterTestScoring.scorePercent(9, 10))
        assertEquals(50, ChapterTestScoring.scorePercent(5, 10))
    }

    @Test
    fun passLineIsExactly80() {
        assertTrue(ChapterTestScoring.passed(80))
        assertTrue(ChapterTestScoring.passed(100))
        assertTrue(!ChapterTestScoring.passed(79))
        assertTrue(!ChapterTestScoring.passed(70))
        assertTrue(!ChapterTestScoring.passed(0))
    }

    // ---- §10: snapshot codec round trip ----

    @Test
    fun snapshotCodecRoundTripsEveryField() {
        val snapshot = ChapterTestQuestionSnapshot(
            questionId = "ha.qt.ch01.001",
            knowledgePointIds = listOf("ha.ch01.s01.kp01", "ha.ch01.s01.kp03"),
            type = QuestionType.SCENARIO,
            difficulty = QuestionDifficulty.MEDIUM,
            scenarioContext = "某自主智能体在陌生环境中…",
            stem = "判断该智能体的行为属于哪种决策模式？",
            options = listOf(
                com.jason.agentgym.domain.model.ChapterTestOptionSnapshot("a", "目标驱动", true),
                com.jason.agentgym.domain.model.ChapterTestOptionSnapshot("b", "固定脚本", false),
            ),
            explanation = "自主智能体基于目标与环境反馈决策…",
            sourceRefs = listOf(
                com.jason.agentgym.domain.model.QuestionSourceRef(
                    repository = "jason131415/hello-agents",
                    path = "docs/chapter1/第一章 初识智能体.md",
                    headingPath = listOf("智能体", "自主性"),
                    lineStart = 12,
                    lineEnd = 18,
                    url = null,
                    attribution = null,
                    license = null,
                ),
            ),
            shuffleOptions = true,
            estimatedSeconds = 75,
            version = 1,
        )
        val json = ChapterTestSnapshotCodec.encode(listOf(snapshot))
        val decoded = ChapterTestSnapshotCodec.decode(json)
        assertEquals(listOf(snapshot), decoded)
    }

    @Test
    fun snapshotCodecDecodesGarbageToEmptyList() {
        assertEquals(emptyList<ChapterTestQuestionSnapshot>(), ChapterTestSnapshotCodec.decode("not json"))
        assertEquals(emptyList<ChapterTestQuestionSnapshot>(), ChapterTestSnapshotCodec.decode(null))
        assertEquals(emptyList<ChapterTestQuestionSnapshot>(), ChapterTestSnapshotCodec.decode("[]"))
    }

    // ---- §11: assembler preserves ref order and KP order ----

    @Test
    fun assemblerMapsEntitiesInRefOrderAndSkipsMissingQuestions() {
        val entitiesById = mapOf(
            "q2" to QuestionEntity(
                id = "q2", type = "single_choice", difficulty = "medium",
                scenarioContext = null, stem = "q2 stem", explanation = "q2 expl",
                reviewStatus = "reviewed", reviewedBy = "AgentGym-P4-01", version = 1,
                shuffleOptions = true, estimatedSeconds = 60,
            ),
            "q3" to QuestionEntity(
                id = "q3", type = "scenario", difficulty = "hard",
                scenarioContext = "ctx", stem = "q3 stem", explanation = "q3 expl",
                reviewStatus = "reviewed", reviewedBy = "AgentGym-P4-01", version = 2,
                shuffleOptions = true, estimatedSeconds = 90,
            ),
        )
        val options = mapOf(
            "q2" to listOf(
                QuestionOptionEntity("q2", "o1", 0, "opt a", true),
                QuestionOptionEntity("q2", "o2", 1, "opt b", false),
            ),
        )
        val knowledgePoints = mapOf(
            "q2" to listOf(
                QuestionKnowledgePointEntity("q2", "kp-1", 1),
                QuestionKnowledgePointEntity("q2", "kp-0", 0),
            ),
            "q3" to listOf(
                QuestionKnowledgePointEntity("q3", "kp-x", 0),
            ),
        )
        val sourceRefs = mapOf(
            "q3" to listOf(
                SourceRefEntity(
                    id = "sr-1", ownerType = "question", ownerId = "q3", orderIndex = 0,
                    repository = "repo", path = "path", sourceSha = "abc",
                    headingPathJson = "[\"h1\"]", lineStart = 1, lineEnd = 2, url = null,
                    attribution = null, license = null,
                ),
            ),
        )
        // q1 is MISSING from entities (deleted) -> skipped; order q1,q2,q3 kept.
        val snapshots = ChapterTestQuestionAssembler.assembleSnapshots(
            refIds = listOf("q1", "q2", "q3"),
            entitiesById = entitiesById,
            optionsByQuestion = options,
            knowledgePointsByQuestion = knowledgePoints,
            sourceRefsByQuestion = sourceRefs,
        )
        assertEquals(listOf("q2", "q3"), snapshots.map { it.questionId })
        // KP order follows question_knowledge_point.orderIndex.
        assertEquals(listOf("kp-0", "kp-1"), snapshots[0].knowledgePointIds)
        assertEquals(QuestionType.SCENARIO, snapshots[1].type)
        assertEquals(QuestionDifficulty.HARD, snapshots[1].difficulty)
        assertEquals(listOf("h1"), snapshots[1].sourceRefs.single().headingPath)
        assertEquals(true, snapshots[0].options.single { it.optionId == "o1" }.isCorrect)
    }
}
