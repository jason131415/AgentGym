package com.jason.agentgym.domain.repository

import com.jason.agentgym.domain.model.PracticeQuestion
import kotlinx.coroutines.flow.Flow

/**
 * Question repository (P1-04): exposes REVIEWED checkpoint questions from Room
 * as domain models.
 *
 * Contract:
 *  - checkpoint question ORDER comes from `learning_card.orderIndex` +
 *    `card_checkpoint_question.orderIndex` (P1-04 §15) — never questionId or
 *    SQLite default order;
 *  - ONLY `reviewStatus = 'reviewed'` questions are ever returned (P1-04 §51):
 *    draft / rejected / deprecated rows can never reach the user;
 *  - options come back in BASE order (question_option.orderIndex); the per-session
 *    deterministic shuffle lives in the practice layer ([OptionShuffler]);
 *  - the UI never sees Room entities and never parses JSON itself.
 */
interface QuestionRepository {

    /**
     * Reviewed checkpoint questions for one knowledge point, in session order.
     * Empty when the knowledge point has no reviewed checkpoint questions.
     */
    suspend fun getCheckpointQuestions(knowledgePointId: String): List<PracticeQuestion>

    /** A single question by stable id, or null when missing / not reviewed. */
    suspend fun getQuestion(questionId: String): PracticeQuestion?

    /** Number of reviewed checkpoint questions for one knowledge point. */
    suspend fun countCheckpointQuestions(knowledgePointId: String): Int

    /**
     * Observable map knowledgePointId -> reviewed checkpoint question count for
     * every knowledge point under a chapter (Practice tab / Reader entry).
     */
    fun observeQuestionCountByKnowledgePoint(chapterId: String): Flow<Map<String, Int>>

    /**
     * Observable reviewed checkpoint question count for ONE knowledge point.
     * Used by the Reader entry so the「开始随堂练习（N题）」button appears as soon
     * as the count is known (also re-emits when content is imported later on a
     * first-run race).
     */
    fun observeCheckpointQuestionCount(knowledgePointId: String): Flow<Int>
}
