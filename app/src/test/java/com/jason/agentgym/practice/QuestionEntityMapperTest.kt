package com.jason.agentgym.practice

import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.data.practice.QuestionEntityMapper
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Question mapping test (P1-04 §50): entity -> domain must carry EVERY field —
 * stem, scenarioContext, options, isCorrect, explanation, sourceRefs,
 * knowledgePointIds, difficulty, version, shuffleOptions, estimatedSeconds.
 */
class QuestionEntityMapperTest {

    private fun sourceRef(id: String) = SourceRefEntity(
        id = id,
        ownerType = "question",
        ownerId = "ha.q.ch01.001",
        orderIndex = 0,
        repository = "jason131415/hello-agents",
        path = "docs/ch01.md",
        sourceSha = "deadbeef",
        headingPathJson = """["第一章","智能体的四个基本要素","Agent 定义"]""",
        lineStart = 12,
        lineEnd = 18,
        url = "https://github.com/jason131415/hello-agents/blob/main/docs/ch01.md#L12-L18",
        attribution = "Hello-Agents 团队",
        license = "CC BY-NC 4.0",
    )

    @Test
    fun mapsEveryFieldCorrectly() {
        val entity = QuestionEntity(
            id = "ha.q.ch01.004",
            type = "multiple_choice",
            difficulty = "medium",
            scenarioContext = "你正在设计一个订餐 Agent…",
            stem = "以下哪些属于智能体基本要素？",
            explanation = "四要素是 A、B、C。",
            reviewStatus = "reviewed",
            reviewedBy = "reviewer-1",
            version = 1,
            shuffleOptions = true,
            estimatedSeconds = 70,
        )
        val options = listOf(
            QuestionOptionEntity("ha.q.ch01.004", "a", 0, "要素A", true),
            QuestionOptionEntity("ha.q.ch01.004", "b", 1, "要素B", true),
            QuestionOptionEntity("ha.q.ch01.004", "c", 2, "要素C", true),
            QuestionOptionEntity("ha.q.ch01.004", "d", 3, "干扰项", false,
                misconception = "把预设动作当成了自主决策"),
        )
        val kps = listOf(
            QuestionKnowledgePointEntity("ha.q.ch01.004", "ha.ch01.s01.kp03", 0),
        )
        val refs = listOf(sourceRef("ref-q004"))

        val question = QuestionEntityMapper.toDomain(entity, options, kps.map { it.knowledgePointId }, refs)

        assertEquals("ha.q.ch01.004", question.questionId)
        assertEquals(listOf("ha.ch01.s01.kp03"), question.knowledgePointIds)
        assertEquals(QuestionType.MULTIPLE_CHOICE, question.type)
        assertEquals(QuestionDifficulty.MEDIUM, question.difficulty)
        assertEquals("你正在设计一个订餐 Agent…", question.scenarioContext)
        assertEquals("以下哪些属于智能体基本要素？", question.stem)
        assertEquals("四要素是 A、B、C。", question.explanation)
        assertEquals(setOf("a", "b", "c"), question.correctOptionIds)
        assertEquals(4, question.options.size)
        assertEquals(listOf("a", "b", "c", "d"), question.options.map { it.optionId })
        assertEquals(setOf("a", "b", "c", "d"), question.optionIds)
        assertTrue(question.options[0].isCorrect)
        assertFalse(question.options[3].isCorrect)
        // AG-BEG-02: the per-option misconception rides through the mapping.
        assertEquals("把预设动作当成了自主决策", question.options[3].misconception)
        assertTrue(question.shuffleOptions)
        assertEquals(70, question.estimatedSeconds)
        assertEquals(1, question.version)
        assertEquals(1, question.sourceRefs.size)
        with(question.sourceRefs[0]) {
            assertEquals(listOf("第一章", "智能体的四个基本要素", "Agent 定义"), headingPath)
            assertEquals(12, lineStart)
            assertEquals(18, lineEnd)
            assertEquals("Hello-Agents 团队", attribution)
            assertEquals("CC BY-NC 4.0", license)
            assertEquals("https://github.com/jason131415/hello-agents/blob/main/docs/ch01.md#L12-L18", url)
        }
    }

    @Test
    fun nullableFieldsMapToNull() {
        val entity = QuestionEntity(
            id = "ha.q.ch01.002",
            type = "true_false",
            difficulty = "easy",
            scenarioContext = null,
            stem = "智能体必须联网？",
            explanation = "不需要。",
            reviewStatus = "reviewed",
            reviewedBy = null,
            version = 1,
            shuffleOptions = false,
            estimatedSeconds = null,
        )
        val question = QuestionEntityMapper.toDomain(entity, emptyList(), emptyList(), emptyList())
        assertNull(question.scenarioContext)
        assertNull(question.estimatedSeconds)
        assertEquals(QuestionType.TRUE_FALSE, question.type)
        assertEquals(QuestionDifficulty.EASY, question.difficulty)
        assertFalse(question.shuffleOptions)
        assertTrue(question.correctOptionIds.isEmpty())
        assertTrue(question.sourceRefs.isEmpty())
    }
}
