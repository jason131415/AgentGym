package com.jason.agentgym.data.practice

import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.domain.model.PracticeQuestion
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionOption
import com.jason.agentgym.domain.model.QuestionSourceRef
import com.jason.agentgym.domain.model.QuestionType

/**
 * Pure mapper: Room entities -> [PracticeQuestion] domain model (P1-04 §13).
 *
 * This is deliberately a pure object with no Room dependency so the full field
 * mapping (stem / scenarioContext / options / isCorrect / explanation /
 * sourceRefs / knowledgePointIds / difficulty / version / shuffleOptions /
 * estimatedSeconds) is JVM-unit-testable.
 */
object QuestionEntityMapper {

    fun toDomain(
        entity: QuestionEntity,
        options: List<QuestionOptionEntity>,
        knowledgePointIds: List<String>,
        sourceRefs: List<SourceRefEntity>,
    ): PracticeQuestion = PracticeQuestion(
        questionId = entity.id,
        assessmentKey = entity.assessmentKey,
        knowledgePointIds = knowledgePointIds,
        type = QuestionType.fromStorage(entity.type),
        difficulty = QuestionDifficulty.fromStorage(entity.difficulty),
        scenarioContext = entity.scenarioContext,
        stem = entity.stem,
        options = options.map { option ->
            QuestionOption(
                optionId = option.optionId,
                orderIndex = option.orderIndex,
                text = option.text,
                isCorrect = option.isCorrect,
                misconception = option.misconception,
            )
        },
        explanation = entity.explanation,
        sourceRefs = sourceRefs.map { it.toDomain() },
        shuffleOptions = entity.shuffleOptions ?: false,
        estimatedSeconds = entity.estimatedSeconds,
        version = entity.version,
    )

    private fun SourceRefEntity.toDomain(): QuestionSourceRef =
        QuestionSourceRef(
            repository = repository,
            path = path,
            headingPath = StringListCodec.decode(headingPathJson),
            lineStart = lineStart,
            lineEnd = lineEnd,
            url = url,
            attribution = attribution,
            license = license,
        )
}

/**
 * Pure assembly: ordered checkpoint rows + entity maps -> ordered reviewed
 * [PracticeQuestion] list (P1-04 §15 / §51).
 *
 * Filtering rules:
 *  - a question row whose entity is missing (deleted from content) is skipped;
 *  - a question whose reviewStatus != 'reviewed' is skipped (draft / rejected /
 *    deprecated can never reach the user).
 * Order is preserved exactly as the caller supplied it (which the DAO query
 * orders by card.orderIndex + ref.orderIndex).
 */
object CheckpointQuestionAssembler {

    fun assemble(
        orderRows: List<com.jason.agentgym.data.content.dao.CheckpointQuestionOrderRow>,
        entitiesById: Map<String, QuestionEntity>,
        optionsByQuestion: Map<String, List<QuestionOptionEntity>>,
        knowledgePointsByQuestion: Map<String, List<QuestionKnowledgePointEntity>>,
        sourceRefsByQuestion: Map<String, List<SourceRefEntity>>,
    ): List<PracticeQuestion> = orderRows.mapNotNull { row ->
        val entity = entitiesById[row.questionId] ?: return@mapNotNull null
        if (entity.reviewStatus != REVIEWED) return@mapNotNull null
        QuestionEntityMapper.toDomain(
            entity = entity,
            options = optionsByQuestion[row.questionId].orEmpty(),
            knowledgePointIds = knowledgePointsByQuestion[row.questionId].orEmpty()
                .sortedBy { it.orderIndex }
                .map { it.knowledgePointId },
            sourceRefs = sourceRefsByQuestion[row.questionId].orEmpty()
                .sortedBy { it.orderIndex },
        )
    }

    private const val REVIEWED = "reviewed"
}
