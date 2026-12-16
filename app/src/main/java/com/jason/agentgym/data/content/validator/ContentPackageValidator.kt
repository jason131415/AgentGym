package com.jason.agentgym.data.content.validator

import com.jason.agentgym.data.content.dto.ChapterDto
import com.jason.agentgym.data.content.dto.ContentPackageDto
import com.jason.agentgym.data.content.dto.KnowledgePointDto
import com.jason.agentgym.data.content.dto.QuestionDto
import com.jason.agentgym.data.content.dto.SourceRefDto

/**
 * Business validation, run on the strictly-parsed DTO BEFORE any database write.
 *
 * Every rule below is a hard package-level gate: any failure rejects the whole
 * package — partial imports never happen.
 *
 * Covered rules (P1-02 task §13):
 *  - key id uniqueness per kind (course / chapter / section / knowledge point /
 *    learning card / question);
 *  - prerequisite refs exist in the package;
 *  - checkpoint question refs exist in the package;
 *  - question -> knowledge point refs exist in the package;
 *  - correctOptionIds belong to the question's options;
 *  - single_choice / true_false have exactly one correct option;
 *  - every question is `reviewed`;
 *  - source ref lineEnd >= lineStart;
 *  - content block asset ids exist in the package assets;
 *  - integrity metadata is present (hash comparison happens in the importer).
 */
class ContentPackageValidator {

    fun validate(dto: ContentPackageDto): List<ContentValidationError> {
        idSets.clear()
        val errors = mutableListOf<ContentValidationError>()
        val knowledgePointIds = dto.knowledgePointIds()
        val questionIds = dto.questionIds()
        val assetIds = dto.assetIds()

        validateIdUniqueness(dto, errors)

        dto.chapters.forEach { chapter ->
            chapter.sections.forEach { section ->
                section.knowledgePoints.forEach { knowledgePoint ->
                    validatePrerequisites(knowledgePoint, knowledgePointIds, errors)
                    validateCheckpoints(knowledgePoint, questionIds, errors)
                    validateKnowledgePointSourceRefs(knowledgePoint, errors)
                }
            }
        }

        dto.questions.forEach { question ->
            validateQuestionKnowledgePointRefs(question, knowledgePointIds, errors)
            validateCorrectOptions(question, errors)
            validateReviewStatus(question, errors)
            validateQuestionSourceRefs(question, errors)
        }

        val activeIds = dto.chapters.flatMap { it.sections }.flatMap { it.knowledgePoints }
            .flatMap { it.cards }.flatMap { it.checkpointQuestionIds.orEmpty() }.toSet()
        dto.questions.filter { it.id in activeIds }.distinctBy { it.id }.groupBy { it.assessmentKey ?: it.id }.forEach { (key, questions) ->
            if (key.isBlank() || questions.size != 1) errors += ContentValidationError.InvalidLineage("Active lineage must have exactly one question: $key")
        }
        validateBlockAssets(dto, assetIds, errors)

        validateChapterTests(dto, errors)

        if (dto.integrity?.payloadSha256 == null) {
            errors.add(ContentValidationError.MissingIntegrity)
        }

        return errors
    }

    // ---- id uniqueness ----

    private fun validateIdUniqueness(
        dto: ContentPackageDto,
        errors: MutableList<ContentValidationError>,
    ) {
        validateUnique(dto.course.id, "course", errors)
        dto.chapters.forEach { chapter ->
            validateUnique(chapter.id, "chapter", errors)
            chapter.sections.forEach { section ->
                validateUnique(section.id, "section", errors)
                section.knowledgePoints.forEach { knowledgePoint ->
                    validateUnique(knowledgePoint.id, "knowledgePoint", errors)
                    knowledgePoint.cards.forEach { card ->
                        validateUnique(card.id, "learningCard", errors)
                    }
                }
            }
        }
        dto.questions.forEach { question ->
            validateUnique(question.id, "question", errors)
        }
    }

    private fun validateUnique(
        id: String,
        kind: String,
        errors: MutableList<ContentValidationError>,
    ) {
        val seen = idSets.getOrPut(kind) { mutableSetOf() }
        if (!seen.add(id)) {
            errors.add(ContentValidationError.DuplicateId(kind = kind, id = id))
        }
    }

    // ---- reference checks ----

    private fun validatePrerequisites(
        knowledgePoint: KnowledgePointDto,
        knowledgePointIds: Set<String>,
        errors: MutableList<ContentValidationError>,
    ) {
        knowledgePoint.prerequisiteIds.orEmpty().forEach { prerequisiteId ->
            if (prerequisiteId !in knowledgePointIds) {
                errors.add(
                    ContentValidationError.BrokenPrerequisite(
                        knowledgePointId = knowledgePoint.id,
                        prerequisiteId = prerequisiteId,
                    ),
                )
            }
        }
    }

    private fun validateCheckpoints(
        knowledgePoint: KnowledgePointDto,
        questionIds: Set<String>,
        errors: MutableList<ContentValidationError>,
    ) {
        knowledgePoint.cards.forEach { card ->
            card.checkpointQuestionIds.orEmpty().forEach { questionId ->
                if (questionId !in questionIds) {
                    errors.add(
                        ContentValidationError.BrokenCheckpointQuestion(
                            cardId = card.id,
                            questionId = questionId,
                        ),
                    )
                }
            }
        }
    }

    private fun validateQuestionKnowledgePointRefs(
        question: QuestionDto,
        knowledgePointIds: Set<String>,
        errors: MutableList<ContentValidationError>,
    ) {
        question.knowledgePointIds.forEach { knowledgePointId ->
            if (knowledgePointId !in knowledgePointIds) {
                errors.add(
                    ContentValidationError.BrokenReference(
                        questionId = question.id,
                        knowledgePointId = knowledgePointId,
                    ),
                )
            }
        }
    }

    private fun validateCorrectOptions(
        question: QuestionDto,
        errors: MutableList<ContentValidationError>,
    ) {
        val optionIds = question.options.mapTo(mutableSetOf()) { it.id }
        question.correctOptionIds.forEach { correctId ->
            if (correctId !in optionIds) {
                errors.add(
                    ContentValidationError.CorrectOptionNotInOptions(
                        questionId = question.id,
                        optionId = correctId,
                    ),
                )
            }
        }
        val expectsSingleCorrect = question.type == "single_choice" || question.type == "true_false"
        if (expectsSingleCorrect && question.correctOptionIds.size != 1) {
            errors.add(
                ContentValidationError.InvalidCorrectOptionCount(
                    questionId = question.id,
                    expected = 1,
                    actual = question.correctOptionIds.size,
                ),
            )
        }
    }

    private fun validateReviewStatus(
        question: QuestionDto,
        errors: MutableList<ContentValidationError>,
    ) {
        if (question.reviewStatus != "reviewed") {
            errors.add(
                ContentValidationError.UnreviewedQuestion(
                    questionId = question.id,
                    reviewStatus = question.reviewStatus,
                ),
            )
        }
    }

    private fun validateKnowledgePointSourceRefs(
        knowledgePoint: KnowledgePointDto,
        errors: MutableList<ContentValidationError>,
    ) {
        knowledgePoint.sourceRefs.forEachIndexed { index, sourceRef ->
            validateSourceRef(
                sourceRef = sourceRef,
                id = "knowledgePoint.${knowledgePoint.id}.source.${index.toString().padStart(3, '0')}",
                errors = errors,
            )
        }
    }

    private fun validateQuestionSourceRefs(
        question: QuestionDto,
        errors: MutableList<ContentValidationError>,
    ) {
        question.sourceRefs.forEachIndexed { index, sourceRef ->
            validateSourceRef(
                sourceRef = sourceRef,
                id = "question.${question.id}.source.${index.toString().padStart(3, '0')}",
                errors = errors,
            )
        }
    }

    private fun validateSourceRef(
        sourceRef: SourceRefDto,
        id: String,
        errors: MutableList<ContentValidationError>,
    ) {
        val lineStart = sourceRef.lineStart
        val lineEnd = sourceRef.lineEnd
        if (lineStart != null && lineEnd != null && lineEnd < lineStart) {
            errors.add(
                ContentValidationError.InvalidLineRange(
                    sourceRefId = id,
                    lineStart = lineStart,
                    lineEnd = lineEnd,
                ),
            )
        }
    }

    private fun validateBlockAssets(
        dto: ContentPackageDto,
        assetIds: Set<String>,
        errors: MutableList<ContentValidationError>,
    ) {
        dto.chapters.forEach { chapter ->
            chapter.sections.forEach { section ->
                section.knowledgePoints.forEach { knowledgePoint ->
                    knowledgePoint.cards.forEach { card ->
                        card.blocks.forEachIndexed { blockIndex, block ->
                            val assetId = block.assetId ?: return@forEachIndexed
                            if (assetId !in assetIds) {
                                errors.add(
                                    ContentValidationError.MissingAsset(
                                        contentBlockId =
                                            "${card.id}.block.${blockIndex.toString().padStart(3, '0')}",
                                        assetId = assetId,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- P4-01 chapter test rules (Content Package V1.1) ----

    /**
     * Validates every chapter's `chapterTestQuestionIds` (P4-01 spec §5):
     *  1. every referenced question exists;
     *  2. no duplicated refs within one chapter;
     *  3. every referenced question is `reviewed`;
     *  4. every referenced question relates to at least two knowledge points;
     *  5. all knowledge points of a chapter test question belong to the SAME
     *     chapter (cross-chapter KP refs are rejected);
     *  6. the union of all chapter test questions' knowledge points covers every
     *     knowledge point of the chapter;
     *  7. a chapter test question never appears in ANY learning card's
     *     checkpointQuestionIds (strict CHECKPOINT / Chapter Test isolation).
     */
    private fun validateChapterTests(
        dto: ContentPackageDto,
        errors: MutableList<ContentValidationError>,
    ) {
        val questionsById = dto.questions.associateBy { it.id }
        val checkpointQuestionIds = dto.allCheckpointQuestionIds()

        dto.chapters.forEach { chapter ->
            val chapterKnowledgePointIds = chapter.knowledgePointIds()
            val testRefs = chapter.chapterTestQuestionIds.orEmpty()

            // A chapter WITHOUT a chapter test (V1.0: null / empty) triggers no
            // chapter-test rule — there is nothing to cover or isolate.
            if (testRefs.isEmpty()) return@forEach

            testRefs.forEach { questionId ->
                val question = questionsById[questionId]
                if (question == null) {
                    errors.add(
                        ContentValidationError.BrokenChapterTestRef(
                            chapterId = chapter.id,
                            questionId = questionId,
                        ),
                    )
                    return@forEach
                }
                if (question.reviewStatus != "reviewed") {
                    errors.add(
                        ContentValidationError.UnreviewedChapterTestQuestion(
                            questionId = questionId,
                            reviewStatus = question.reviewStatus,
                        ),
                    )
                }
                if (question.knowledgePointIds.size < MIN_CHAPTER_TEST_KNOWLEDGE_POINTS) {
                    errors.add(
                        ContentValidationError.ChapterTestTooFewKnowledgePoints(
                            questionId = questionId,
                            knowledgePointCount = question.knowledgePointIds.size,
                        ),
                    )
                }
                question.knowledgePointIds.forEach { knowledgePointId ->
                    if (knowledgePointId !in chapterKnowledgePointIds) {
                        errors.add(
                            ContentValidationError.ChapterTestCrossChapterKnowledgePoint(
                                questionId = questionId,
                                knowledgePointId = knowledgePointId,
                                chapterId = chapter.id,
                            ),
                        )
                    }
                }
                if (questionId in checkpointQuestionIds) {
                    errors.add(
                        ContentValidationError.ChapterTestOverlapsCheckpoint(
                            chapterId = chapter.id,
                            questionId = questionId,
                        ),
                    )
                }
            }

            val covered = testRefs
                .mapNotNull { questionsById[it] }
                .flatMap { it.knowledgePointIds }
                .toSet()
            val missing = chapterKnowledgePointIds.filterNot { it in covered }
            if (missing.isNotEmpty()) {
                errors.add(
                    ContentValidationError.ChapterTestCoverageMissing(
                        chapterId = chapter.id,
                        missingKnowledgePointIds = missing,
                    ),
                )
            }

            val seen = mutableSetOf<String>()
            testRefs.forEach { questionId ->
                if (!seen.add(questionId)) {
                    errors.add(
                        ContentValidationError.DuplicateChapterTestRef(
                            chapterId = chapter.id,
                            questionId = questionId,
                        ),
                    )
                }
            }
        }
    }

    // ---- helpers ----

    private fun ContentPackageDto.knowledgePointIds(): Set<String> =
        chapters.asSequence()
            .flatMap { it.sections.asSequence() }
            .flatMap { it.knowledgePoints.asSequence() }
            .map { it.id }
            .toSet()

    private fun ChapterDto.knowledgePointIds(): Set<String> =
        sections.asSequence()
            .flatMap { it.knowledgePoints.asSequence() }
            .map { it.id }
            .toSet()

    /** Every question referenced as a CHECKPOINT question by any learning card. */
    private fun ContentPackageDto.allCheckpointQuestionIds(): Set<String> =
        chapters.asSequence()
            .flatMap { it.sections.asSequence() }
            .flatMap { it.knowledgePoints.asSequence() }
            .flatMap { it.cards.asSequence() }
            .flatMap { it.checkpointQuestionIds.orEmpty().asSequence() }
            .toSet()

    private fun ContentPackageDto.questionIds(): Set<String> =
        questions.mapTo(mutableSetOf()) { it.id }

    private fun ContentPackageDto.assetIds(): Set<String> =
        assets.orEmpty().mapTo(mutableSetOf()) { it.id }

    private val idSets: MutableMap<String, MutableSet<String>> = mutableMapOf()

    private companion object {
        /** P4-01 §5: every chapter test question must relate to at least 2 KPs. */
        const val MIN_CHAPTER_TEST_KNOWLEDGE_POINTS = 2
    }
}
