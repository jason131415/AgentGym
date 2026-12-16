package com.jason.agentgym.data.mastery

import com.jason.agentgym.core.database.UserMasteryEntity
import com.jason.agentgym.data.content.dao.ContentDao
import com.jason.agentgym.data.mastery.dao.MasteryDao
import com.jason.agentgym.data.practice.dao.PracticeDao
import com.jason.agentgym.data.progress.dao.LearningProgressDao
import com.jason.agentgym.data.review.dao.ReviewDao
import com.jason.agentgym.domain.mastery.AnswerEvidence
import com.jason.agentgym.domain.mastery.MasteryCalculator
import com.jason.agentgym.domain.mastery.MasteryEvidence
import com.jason.agentgym.domain.mastery.QuestionEvidence
import com.jason.agentgym.domain.mastery.ScheduleEvidence

/** Caller owns the write transaction. This class deliberately starts none. */
class MasteryUpdater(
    private val contentDao: ContentDao,
    private val progressDao: LearningProgressDao,
    private val practiceDao: PracticeDao,
    private val reviewDao: ReviewDao,
    private val masteryDao: MasteryDao,
) {
    /** Caller owns the transaction; repeated position writes only check this knowledge point. */
    suspend fun ensureReadingConsistent(knowledgePointId: String, calculatedAt: Long) {
        if (ReadingMasteryConsistency.needsRepair(
                masteryDao.find(knowledgePointId),
                progressDao.findKnowledgeProgress(knowledgePointId),
                contentDao.contentVersionForKnowledgePoint(knowledgePointId),
            )
        ) recalculate(knowledgePointId, calculatedAt)
    }

    suspend fun recalculate(knowledgePointId: String, calculatedAt: Long): UserMasteryEntity {
        val progress = progressDao.findKnowledgeProgress(knowledgePointId)
        val questionIds = contentDao.reviewedCheckpointQuestionIds(knowledgePointId)
        val active = contentDao.findQuestions(questionIds)
        val keys = active.map { it.assessmentKey }.toSet()
        val answers = practiceDao.masteryAnswersForKnowledgePoint(knowledgePointId)
            .filter { it.assessmentKey in keys }
        val schedules = reviewDao.findSchedulesForKnowledgePoint(knowledgePointId)
            .associateBy { it.assessmentKey }
        val byQuestion = answers.groupBy { it.assessmentKey }
        val questions = active.distinctBy { it.assessmentKey }.map { question ->
            val id = question.assessmentKey
            QuestionEvidence(
                questionId = question.id,
                assessmentKey = id,
                answers = byQuestion[id].orEmpty().map { row ->
                    AnswerEvidence(row.questionId, row.answerId, row.mode, row.isCorrect, row.answeredAt, row.assessmentKey)
                },
                schedule = schedules[id]?.let { ScheduleEvidence(it.status, it.stage, it.updatedAt) },
            )
        }
        val breakdown = MasteryCalculator.calculate(MasteryEvidence(progress?.status, questions))
        val lastEvidence = listOfNotNull(
            progress?.firstStartedAt,
            progress?.completedAt,
            answers.maxOfOrNull { it.answeredAt },
            schedules.values.filter { it.assessmentKey in keys }.maxOfOrNull { it.updatedAt },
        ).maxOrNull()
        val row = UserMasteryEntity(
            knowledgePointId = knowledgePointId,
            score = breakdown.score,
            readingScore = breakdown.readingScore,
            assessmentScore = breakdown.assessmentScore,
            retentionScore = breakdown.retentionScore,
            questionCountAtCalculation = breakdown.questionCount,
            algorithmVersion = MasteryCalculator.ALGORITHM_VERSION,
            contentVersionAtCalculation = contentDao.contentVersionForKnowledgePoint(knowledgePointId),
            lastEvidenceAt = lastEvidence,
            calculatedAt = calculatedAt,
        )
        masteryDao.upsert(row)
        return row
    }
}
