package com.jason.agentgym.data.repository

import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.practice.CheckpointQuestionAssembler
import com.jason.agentgym.domain.model.PracticeQuestion
import com.jason.agentgym.domain.repository.QuestionRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * [QuestionRepository] backed by Room3 content tables.
 *
 * Ordering comes from the DAO's join query
 * (learning_card.orderIndex + card_checkpoint_question.orderIndex); the
 * repository applies the reviewed filter through [CheckpointQuestionAssembler].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class QuestionRepositoryImpl @Inject constructor(
    private val contentDao: ContentDao,
) : QuestionRepository {

    override suspend fun getCheckpointQuestions(knowledgePointId: String): List<PracticeQuestion> {
        val orderRows = contentDao.checkpointQuestionOrder(knowledgePointId)
        if (orderRows.isEmpty()) return emptyList()
        val questionIds = orderRows.map { it.questionId }
        return CheckpointQuestionAssembler.assemble(
            orderRows = orderRows,
            entitiesById = contentDao.findQuestions(questionIds).associateBy { it.id },
            optionsByQuestion = contentDao.getOptionsForQuestions(questionIds).groupBy { it.questionId },
            knowledgePointsByQuestion = contentDao.getQuestionKnowledgePointsForQuestions(questionIds)
                .groupBy { it.questionId },
            sourceRefsByQuestion = contentDao.getSourceRefsForQuestions(questionIds).groupBy { it.ownerId },
        )
    }

    override suspend fun getQuestion(questionId: String): PracticeQuestion? {
        val entity = contentDao.findQuestion(questionId) ?: return null
        if (entity.reviewStatus != REVIEWED) return null
        return CheckpointQuestionAssembler.assemble(
            orderRows = listOf(
                com.jason.agentgym.data.content.dao.CheckpointQuestionOrderRow(
                    questionId = questionId,
                    cardOrderIndex = 0,
                    refOrderIndex = 0,
                ),
            ),
            entitiesById = mapOf(questionId to entity),
            optionsByQuestion = mapOf(questionId to contentDao.getOptionsForQuestion(questionId)),
            knowledgePointsByQuestion = mapOf(
                questionId to contentDao.getQuestionKnowledgePoints(questionId),
            ),
            sourceRefsByQuestion = mapOf(
                questionId to contentDao.getSourceRefsForQuestion(questionId),
            ),
        ).firstOrNull()
    }

    override suspend fun countCheckpointQuestions(knowledgePointId: String): Int =
        getCheckpointQuestions(knowledgePointId).size

    override fun observeCheckpointQuestionCount(knowledgePointId: String): Flow<Int> =
        contentDao.observeReviewedCheckpointQuestions(listOf(knowledgePointId))
            .map { rows -> rows.count { it.knowledgePointId == knowledgePointId } }

    override fun observeQuestionCountByKnowledgePoint(chapterId: String): Flow<Map<String, Int>> =
        contentDao.observeSections(listOf(chapterId)).flatMapLatest { sections ->
            if (sections.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val sectionIds = sections.map { it.id }
                contentDao.observeKnowledgePoints(sectionIds).flatMapLatest { knowledgePoints ->
                    if (knowledgePoints.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        val kpIds = knowledgePoints.map { it.id }
                        contentDao.observeReviewedCheckpointQuestions(kpIds).map { rows ->
                            rows.groupingBy { it.knowledgePointId }.eachCount()
                        }
                    }
                }
            }
        }

    private companion object {
        const val REVIEWED = "reviewed"
    }
}
