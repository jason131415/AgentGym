package com.jason.agentgym.data.content.importer

import com.jason.agentgym.core.database.AssetEntity
import com.jason.agentgym.core.database.CardCheckpointQuestionEntity
import com.jason.agentgym.core.database.ChapterEntity
import com.jason.agentgym.core.database.ChapterTestQuestionEntity
import com.jason.agentgym.core.database.ContentBlockEntity
import com.jason.agentgym.core.database.ContentPackageEntity
import com.jason.agentgym.core.database.CourseEntity
import com.jason.agentgym.core.database.KnowledgePointEntity
import com.jason.agentgym.core.database.KnowledgePointPrerequisiteEntity
import com.jason.agentgym.core.database.KnowledgePointTagEntity
import com.jason.agentgym.core.database.LearningCardEntity
import com.jason.agentgym.core.database.QuestionEntity
import com.jason.agentgym.core.database.QuestionKnowledgePointEntity
import com.jason.agentgym.core.database.QuestionOptionEntity
import com.jason.agentgym.core.database.SectionEntity
import com.jason.agentgym.core.database.SourceRefEntity
import com.jason.agentgym.data.content.dto.ContentPackageDto
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** All rows produced from one package; inserted together in one transaction. */
data class ImportData(
    val packageEntity: ContentPackageEntity,
    val courseEntity: CourseEntity,
    val chapters: List<ChapterEntity>,
    val sections: List<SectionEntity>,
    val knowledgePoints: List<KnowledgePointEntity>,
    val prerequisites: List<KnowledgePointPrerequisiteEntity>,
    val tags: List<KnowledgePointTagEntity>,
    val learningCards: List<LearningCardEntity>,
    val contentBlocks: List<ContentBlockEntity>,
    val checkpointRefs: List<CardCheckpointQuestionEntity>,
    val questions: List<QuestionEntity>,
    val questionOptions: List<QuestionOptionEntity>,
    val questionKnowledgePoints: List<QuestionKnowledgePointEntity>,
    val sourceRefs: List<SourceRefEntity>,
    val assets: List<AssetEntity>,
    /** P4-01 (V1.1): chapter -> chapter test question refs. */
    val chapterTestRefs: List<ChapterTestQuestionEntity>,
)

/**
 * Maps a validated DTO to Room entities (P1-02 task §11).
 *
 * Determinism rules:
 *  - objects without a JSON id (ContentBlock, SourceRef) get stable ids derived
 *    from their parent ids + zero-padded array index — NEVER random UUIDs, so a
 *    re-import of the same package produces byte-identical ids;
 *  - array-ordered objects get `orderIndex` = JSON array position;
 *  - chapters / sections keep their explicit `order` from the JSON;
 *  - complex fields (items / headers / rows / headingPath) are JSON-encoded
 *    into a single string column (no extra low-value tables).
 */
object ContentPackageMapper {

    private val stringListSerializer = ListSerializer(String.serializer())
    private val json = Json

    fun map(dto: ContentPackageDto, payloadSha256: String, importedAt: Long): ImportData {
        val chapters = mutableListOf<ChapterEntity>()
        val sections = mutableListOf<SectionEntity>()
        val knowledgePoints = mutableListOf<KnowledgePointEntity>()
        val prerequisites = mutableListOf<KnowledgePointPrerequisiteEntity>()
        val tags = mutableListOf<KnowledgePointTagEntity>()
        val learningCards = mutableListOf<LearningCardEntity>()
        val contentBlocks = mutableListOf<ContentBlockEntity>()
        val checkpointRefs = mutableListOf<CardCheckpointQuestionEntity>()
        val chapterTestRefs = mutableListOf<ChapterTestQuestionEntity>()
        val sourceRefs = mutableListOf<SourceRefEntity>()

        dto.chapters.forEach { chapter ->
            chapters += ChapterEntity(
                id = chapter.id,
                courseId = dto.course.id,
                orderIndex = chapter.order,
                title = chapter.title,
                summary = chapter.summary,
            )
            chapter.sections.forEach { section ->
                sections += SectionEntity(
                    id = section.id,
                    chapterId = chapter.id,
                    orderIndex = section.order,
                    title = section.title,
                )
                section.knowledgePoints.forEachIndexed { kpIndex, knowledgePoint ->
                    knowledgePoints += KnowledgePointEntity(
                        id = knowledgePoint.id,
                        sectionId = section.id,
                        orderIndex = kpIndex,
                        title = knowledgePoint.title,
                        summary = knowledgePoint.summary,
                        estimatedMinutes = knowledgePoint.estimatedMinutes,
                        difficulty = knowledgePoint.difficulty,
                    )
                    knowledgePoint.prerequisiteIds.orEmpty().forEachIndexed { refIndex, prerequisiteId ->
                        prerequisites += KnowledgePointPrerequisiteEntity(
                            knowledgePointId = knowledgePoint.id,
                            prerequisiteId = prerequisiteId,
                            orderIndex = refIndex,
                        )
                    }
                    knowledgePoint.tags.orEmpty().forEachIndexed { tagIndex, tag ->
                        tags += KnowledgePointTagEntity(
                            knowledgePointId = knowledgePoint.id,
                            tag = tag,
                            orderIndex = tagIndex,
                        )
                    }
                    knowledgePoint.cards.forEachIndexed { cardIndex, card ->
                        learningCards += LearningCardEntity(
                            id = card.id,
                            knowledgePointId = knowledgePoint.id,
                            orderIndex = cardIndex,
                            title = card.title,
                        )
                        card.blocks.forEachIndexed { blockIndex, block ->
                            contentBlocks += ContentBlockEntity(
                                id = blockId(card.id, blockIndex),
                                cardId = card.id,
                                orderIndex = blockIndex,
                                type = block.type,
                                text = block.text,
                                itemsJson = encode(block.items),
                                language = block.language,
                                code = block.code,
                                assetId = block.assetId,
                                caption = block.caption,
                                headersJson = encode(block.headers),
                                rowsJson = encodeRows(block.rows),
                                style = block.style,
                            )
                        }
                        card.checkpointQuestionIds.orEmpty().forEachIndexed { refIndex, questionId ->
                            checkpointRefs += CardCheckpointQuestionEntity(
                                cardId = card.id,
                                questionId = questionId,
                                orderIndex = refIndex,
                            )
                        }
                    }
                    knowledgePoint.sourceRefs.forEachIndexed { refIndex, sourceRef ->
                        sourceRefs += sourceRefEntity(
                            ownerType = "knowledgePoint",
                            ownerId = knowledgePoint.id,
                            refIndex = refIndex,
                            dto = sourceRef,
                        )
                    }
                }
            }
            // P4-01 (V1.1): chapter test question refs keep JSON order (orderIndex).
            chapter.chapterTestQuestionIds.orEmpty().forEachIndexed { refIndex, questionId ->
                chapterTestRefs += ChapterTestQuestionEntity(
                    chapterId = chapter.id,
                    questionId = questionId,
                    orderIndex = refIndex,
                )
            }
        }

        val questions = mutableListOf<QuestionEntity>()
        val questionOptions = mutableListOf<QuestionOptionEntity>()
        val questionKnowledgePoints = mutableListOf<QuestionKnowledgePointEntity>()

        dto.questions.forEach { question ->
            questions += QuestionEntity(
                id = question.id,
                type = question.type,
                difficulty = question.difficulty,
                scenarioContext = question.scenarioContext,
                stem = question.stem,
                explanation = question.explanation,
                reviewStatus = question.reviewStatus,
                reviewedBy = question.reviewedBy,
                version = question.version,
                assessmentKey = question.assessmentKey ?: question.id,
                shuffleOptions = question.shuffleOptions,
                estimatedSeconds = question.estimatedSeconds,
            )
            question.options.forEachIndexed { optionIndex, option ->
                questionOptions += QuestionOptionEntity(
                    questionId = question.id,
                    optionId = option.id,
                    orderIndex = optionIndex,
                    text = option.text,
                    isCorrect = option.id in question.correctOptionIds,
                    misconception = option.misconception,
                )
            }
            question.knowledgePointIds.forEachIndexed { refIndex, knowledgePointId ->
                questionKnowledgePoints += QuestionKnowledgePointEntity(
                    questionId = question.id,
                    knowledgePointId = knowledgePointId,
                    orderIndex = refIndex,
                )
            }
            question.sourceRefs.forEachIndexed { refIndex, sourceRef ->
                sourceRefs += sourceRefEntity(
                    ownerType = "question",
                    ownerId = question.id,
                    refIndex = refIndex,
                    dto = sourceRef,
                )
            }
        }

        val assets = dto.assets.orEmpty().map { asset ->
            AssetEntity(
                id = asset.id,
                type = asset.type,
                path = asset.path,
                sha256 = asset.sha256,
            )
        }

        return ImportData(
            packageEntity = ContentPackageEntity(
                packageId = dto.packageId,
                schemaVersion = dto.schemaVersion,
                contentVersion = dto.contentVersion,
                generatedAt = dto.generatedAt,
                courseId = dto.course.id,
                payloadSha256 = payloadSha256,
                importedAt = importedAt,
            ),
            courseEntity = CourseEntity(
                id = dto.course.id,
                packageId = dto.packageId,
                title = dto.course.title,
                language = dto.course.language,
                sourceRepository = dto.course.sourceRepository,
                sourceBranch = dto.course.sourceBranch,
                license = dto.course.license,
                attribution = dto.course.attribution,
            ),
            chapters = chapters,
            sections = sections,
            knowledgePoints = knowledgePoints,
            prerequisites = prerequisites,
            tags = tags,
            learningCards = learningCards,
            contentBlocks = contentBlocks,
            checkpointRefs = checkpointRefs,
            chapterTestRefs = chapterTestRefs,
            questions = questions,
            questionOptions = questionOptions,
            questionKnowledgePoints = questionKnowledgePoints,
            sourceRefs = sourceRefs,
            assets = assets,
        )
    }

    /** Stable ContentBlock id: `{cardId}.block.{index 3位补零}`. */
    fun blockId(cardId: String, blockIndex: Int): String =
        "$cardId.block.${blockIndex.toString().padStart(3, '0')}"

    /** Stable SourceRef id: `{ownerType}.{ownerId}.source.{index 3位补零}`. */
    fun sourceRefId(ownerType: String, ownerId: String, refIndex: Int): String =
        "$ownerType.$ownerId.source.${refIndex.toString().padStart(3, '0')}"

    private fun sourceRefEntity(
        ownerType: String,
        ownerId: String,
        refIndex: Int,
        dto: com.jason.agentgym.data.content.dto.SourceRefDto,
    ) = SourceRefEntity(
        id = sourceRefId(ownerType, ownerId, refIndex),
        ownerType = ownerType,
        ownerId = ownerId,
        orderIndex = refIndex,
        repository = dto.repository,
        path = dto.path,
        sourceSha = dto.sourceSha,
        headingPathJson = encode(dto.headingPath)!!,
        lineStart = dto.lineStart,
        lineEnd = dto.lineEnd,
        url = dto.url,
        attribution = dto.attribution,
        license = dto.license,
    )

    private fun encode(items: List<String>?): String? =
        items?.let { json.encodeToString(stringListSerializer, it) }

    private fun encodeRows(rows: List<List<String>>?): String? {
        if (rows == null) return null
        val rowsSerializer = ListSerializer(ListSerializer(String.serializer()))
        return json.encodeToString(rowsSerializer, rows)
    }
}
