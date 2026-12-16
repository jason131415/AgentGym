package com.jason.agentgym.data.chaptertest

import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.data.content.util.StringListCodec
import com.jason.agentgym.domain.model.ChapterTestOptionSnapshot
import com.jason.agentgym.domain.model.ChapterTestQuestionSnapshot
import com.jason.agentgym.domain.model.QuestionDifficulty
import com.jason.agentgym.domain.model.QuestionSourceRef
import com.jason.agentgym.domain.model.QuestionType

/**
 * Pure mapper: chapter test refs (orderIndex order) + entity maps ->
 * ordered [ChapterTestQuestionSnapshot] list (P4-01 §10 / §11).
 *
 * Deliberately a pure object with no Room dependency so the snapshot mapping
 * (all fields the attempt freezes) is JVM-unit-testable.
 *
 * Order is preserved exactly as the caller supplied the refs (the DAO orders by
 * chapter_test_question.orderIndex — never random). A ref whose question row is
 * missing from the current content is skipped; the caller treats a shrunk
 * snapshot set as NoTest rather than starting a partial test.
 */
object ChapterTestQuestionAssembler {

    fun assembleSnapshots(
        refIds: List<String>,
        entitiesById: Map<String, QuestionEntity>,
        optionsByQuestion: Map<String, List<QuestionOptionEntity>>,
        knowledgePointsByQuestion: Map<String, List<QuestionKnowledgePointEntity>>,
        sourceRefsByQuestion: Map<String, List<SourceRefEntity>>,
    ): List<ChapterTestQuestionSnapshot> = refIds.mapNotNull { questionId ->
        val entity = entitiesById[questionId] ?: return@mapNotNull null
        ChapterTestQuestionSnapshot(
            questionId = entity.id,
            knowledgePointIds = knowledgePointsByQuestion[questionId].orEmpty()
                .sortedBy { it.orderIndex }
                .map { it.knowledgePointId },
            type = QuestionType.fromStorage(entity.type),
            difficulty = QuestionDifficulty.fromStorage(entity.difficulty),
            scenarioContext = entity.scenarioContext,
            stem = entity.stem,
            options = optionsByQuestion[questionId].orEmpty()
                .sortedBy { it.orderIndex }
                .map { option ->
                    ChapterTestOptionSnapshot(
                        optionId = option.optionId,
                        text = option.text,
                        isCorrect = option.isCorrect,
                    )
                },
            explanation = entity.explanation,
            sourceRefs = sourceRefsByQuestion[questionId].orEmpty()
                .sortedBy { it.orderIndex }
                .map { it.toSnapshot() },
            shuffleOptions = entity.shuffleOptions ?: false,
            estimatedSeconds = entity.estimatedSeconds,
            version = entity.version,
        )
    }

    private fun SourceRefEntity.toSnapshot(): QuestionSourceRef =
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
