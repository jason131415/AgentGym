package com.jason.agentgym.data.content.validator

/**
 * Business validation failures. Every error carries enough context to locate the
 * offending object (ids / indexes), never a bare "import failed".
 */
sealed interface ContentValidationError {
    data class InvalidLineage(val message: String) : ContentValidationError


    /** Two objects of the same kind share one id. */
    data class DuplicateId(
        val kind: String,
        val id: String,
    ) : ContentValidationError

    /** A knowledge point lists a prerequisite that does not exist in the package. */
    data class BrokenPrerequisite(
        val knowledgePointId: String,
        val prerequisiteId: String,
    ) : ContentValidationError

    /** A card checkpoint references a question that does not exist in the package. */
    data class BrokenCheckpointQuestion(
        val cardId: String,
        val questionId: String,
    ) : ContentValidationError

    /** A question references a knowledge point that does not exist in the package. */
    data class BrokenReference(
        val questionId: String,
        val knowledgePointId: String,
    ) : ContentValidationError

    /** correctOptionIds contains an id that is not among the question's options. */
    data class CorrectOptionNotInOptions(
        val questionId: String,
        val optionId: String,
    ) : ContentValidationError

    /** single_choice / true_false must have exactly one correct option. */
    data class InvalidCorrectOptionCount(
        val questionId: String,
        val expected: Int,
        val actual: Int,
    ) : ContentValidationError

    /** P1-02 requires every imported question to be reviewed. */
    data class UnreviewedQuestion(
        val questionId: String,
        val reviewStatus: String,
    ) : ContentValidationError

    /** lineEnd must be >= lineStart when both are present. */
    data class InvalidLineRange(
        val sourceRefId: String,
        val lineStart: Int,
        val lineEnd: Int,
    ) : ContentValidationError

    /** A content block references an asset id that is not declared in the package. */
    data class MissingAsset(
        val contentBlockId: String,
        val assetId: String,
    ) : ContentValidationError

    /** The package carries no `integrity.payloadSha256`; integrity cannot be verified. */
    data object MissingIntegrity : ContentValidationError

    // ---- P4-01 chapter test rules (Content Package V1.1) ----

    /** A chapter's chapterTestQuestionIds references a question that does not exist. */
    data class BrokenChapterTestRef(
        val chapterId: String,
        val questionId: String,
    ) : ContentValidationError

    /** The same question id appears twice in one chapter's chapterTestQuestionIds. */
    data class DuplicateChapterTestRef(
        val chapterId: String,
        val questionId: String,
    ) : ContentValidationError

    /** A chapter test question must be `reviewed` before it can reach the user. */
    data class UnreviewedChapterTestQuestion(
        val questionId: String,
        val reviewStatus: String,
    ) : ContentValidationError

    /** Every chapter test question must relate to at least two knowledge points. */
    data class ChapterTestTooFewKnowledgePoints(
        val questionId: String,
        val knowledgePointCount: Int,
    ) : ContentValidationError

    /** A chapter test question references a knowledge point outside its chapter. */
    data class ChapterTestCrossChapterKnowledgePoint(
        val questionId: String,
        val knowledgePointId: String,
        val chapterId: String,
    ) : ContentValidationError

    /**
     * The union of all chapter test questions' knowledge points must cover every
     * knowledge point of the chapter.
     */
    data class ChapterTestCoverageMissing(
        val chapterId: String,
        val missingKnowledgePointIds: List<String>,
    ) : ContentValidationError

    /**
     * Strict isolation: a chapter test question must never also be a CHECKPOINT
     * question of any learning card.
     */
    data class ChapterTestOverlapsCheckpoint(
        val chapterId: String,
        val questionId: String,
    ) : ContentValidationError
}
