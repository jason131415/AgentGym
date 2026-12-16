package com.jason.agentgym.practice

import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.data.content.dao.CheckpointQuestionOrderRow
import com.jason.agentgym.data.practice.CheckpointQuestionAssembler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checkpoint assembly tests (P1-04 §15 / §49 / §51):
 *  - order comes ONLY from the supplied row order (card.orderIndex +
 *    ref.orderIndex from the DAO) — never questionId / SQLite default;
 *  - draft / rejected / deprecated questions are filtered out; only reviewed
 *    questions reach the user.
 */
class CheckpointQuestionAssemblerTest {

    private fun question(id: String, reviewStatus: String = "reviewed") = QuestionEntity(
        id = id,
        type = "single_choice",
        difficulty = "easy",
        scenarioContext = null,
        stem = "Q $id",
        explanation = "E",
        reviewStatus = reviewStatus,
        reviewedBy = "reviewer",
        version = 1,
        shuffleOptions = true,
        estimatedSeconds = 30,
    )

    @Test
    fun preservesSuppliedOrder() {
        // Card order is what the DAO emits; assembly must NOT re-sort by id.
        val orderRows = listOf(
            CheckpointQuestionOrderRow("ha.q.ch01.002", cardOrderIndex = 1, refOrderIndex = 1),
            CheckpointQuestionOrderRow("ha.q.ch01.001", cardOrderIndex = 0, refOrderIndex = 0),
            CheckpointQuestionOrderRow("ha.q.ch01.010", cardOrderIndex = 0, refOrderIndex = 2),
        )
        val ids = orderRows.map { it.questionId }
        val result = CheckpointQuestionAssembler.assemble(
            orderRows = orderRows,
            entitiesById = ids.associateWith { question(it) },
            optionsByQuestion = emptyMap(),
            knowledgePointsByQuestion = emptyMap(),
            sourceRefsByQuestion = emptyMap(),
        )
        assertEquals(listOf("ha.q.ch01.002", "ha.q.ch01.001", "ha.q.ch01.010"), result.map { it.questionId })
    }

    @Test
    fun skipsMissingEntities() {
        val orderRows = listOf(
            CheckpointQuestionOrderRow("ha.q.ch01.001", 0, 0),
            // question deleted from content:
            CheckpointQuestionOrderRow("ha.q.ch01.deleted", 0, 1),
            CheckpointQuestionOrderRow("ha.q.ch01.002", 0, 2),
        )
        val result = CheckpointQuestionAssembler.assemble(
            orderRows = orderRows,
            entitiesById = mapOf(
                "ha.q.ch01.001" to question("ha.q.ch01.001"),
                "ha.q.ch01.002" to question("ha.q.ch01.002"),
            ),
            optionsByQuestion = emptyMap(),
            knowledgePointsByQuestion = emptyMap(),
            sourceRefsByQuestion = emptyMap(),
        )
        assertEquals(listOf("ha.q.ch01.001", "ha.q.ch01.002"), result.map { it.questionId })
    }

    @Test
    fun onlyReviewedQuestionsReachTheUser() {
        val orderRows = listOf(
            CheckpointQuestionOrderRow("ha.q.ch01.001", 0, 0), // reviewed
            CheckpointQuestionOrderRow("ha.q.ch01.draft", 0, 1), // draft
            CheckpointQuestionOrderRow("ha.q.ch01.rejected", 0, 2), // rejected
            CheckpointQuestionOrderRow("ha.q.ch01.deprecated", 0, 3), // deprecated
        )
        val result = CheckpointQuestionAssembler.assemble(
            orderRows = orderRows,
            entitiesById = mapOf(
                "ha.q.ch01.001" to question("ha.q.ch01.001"),
                "ha.q.ch01.draft" to question("ha.q.ch01.draft", "draft"),
                "ha.q.ch01.rejected" to question("ha.q.ch01.rejected", "rejected"),
                "ha.q.ch01.deprecated" to question("ha.q.ch01.deprecated", "deprecated"),
            ),
            optionsByQuestion = emptyMap(),
            knowledgePointsByQuestion = emptyMap(),
            sourceRefsByQuestion = emptyMap(),
        )
        assertEquals(listOf("ha.q.ch01.001"), result.map { it.questionId })
        assertTrue(result.size == 1)
    }

    @Test
    fun emptyRowsProduceEmptyList() {
        assertTrue(
            CheckpointQuestionAssembler.assemble(
                orderRows = emptyList(),
                entitiesById = emptyMap(),
                optionsByQuestion = emptyMap(),
                knowledgePointsByQuestion = emptyMap(),
                sourceRefsByQuestion = emptyMap(),
            ).isEmpty(),
        )
    }
}
