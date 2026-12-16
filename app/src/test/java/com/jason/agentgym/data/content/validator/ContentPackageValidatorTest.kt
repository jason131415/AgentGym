package com.jason.agentgym.data.content.validator

import com.jason.agentgym.data.content.PackFixtures
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Business validator (P1-02 task §13 / §23). Every bad-package case below must
 * produce a locatable [ContentValidationError]; the valid sample pack must pass
 * with zero errors.
 */
class ContentPackageValidatorTest {

    private val validator = ContentPackageValidator()

    private fun validatePack(transform: (kotlinx.serialization.json.JsonObject) -> kotlinx.serialization.json.JsonObject): List<ContentValidationError> =
        validator.validate(PackFixtures.dtoOf(PackFixtures.mutatedRaw(transform)))

    @Test
    fun validSamplePackPasses() {
        assertEquals(emptyList<ContentValidationError>(), validator.validate(PackFixtures.sampleDto))
    }

    @Test
    fun duplicateQuestionIdRejected() {
        val errors = validatePack(PackFixtures.duplicateFirstQuestion())
        assertEquals(
            listOf(ContentValidationError.DuplicateId(kind = "question", id = "ha.q.ch01.001")),
            errors,
        )
    }

    @Test
    fun brokenPrerequisiteRejected() {
        // Removing ha.ch01.s01.kp01 breaks kp02/kp03 prerequisites that point at it.
        val errors = validatePack(PackFixtures.removeKnowledgePoint("ha.ch01.s01.kp01"))
        assertTrue(errors.any { it is ContentValidationError.BrokenPrerequisite })
        val broken = errors.filterIsInstance<ContentValidationError.BrokenPrerequisite>()
        assertTrue(broken.any { it.knowledgePointId == "ha.ch01.s01.kp02" && it.prerequisiteId == "ha.ch01.s01.kp01" })
        assertTrue(broken.any { it.knowledgePointId == "ha.ch01.s01.kp03" && it.prerequisiteId == "ha.ch01.s01.kp01" })
    }

    @Test
    fun brokenCheckpointQuestionRejected() {
        // Point the first card's checkpoint at a question that does not exist.
        val errors = validatePack(PackFixtures.setFirstCardCheckpoints(listOf("ha.q.nonexistent")))
        assertEquals(
            listOf(
                ContentValidationError.BrokenCheckpointQuestion(
                    cardId = "ha.ch01.s01.kp01.card01",
                    questionId = "ha.q.nonexistent",
                ),
            ),
            errors,
        )
    }

    @Test
    fun brokenKnowledgePointRefRejected() {
        // Removing a knowledge point breaks question -> knowledge point refs.
        val errors = validatePack(PackFixtures.removeKnowledgePoint("ha.ch01.s02.kp03"))
        assertTrue(errors.any { it is ContentValidationError.BrokenReference })
        assertTrue(
            errors.any {
                it is ContentValidationError.BrokenReference &&
                    it.questionId == "ha.q.ch01.008" &&
                    it.knowledgePointId == "ha.ch01.s02.kp03"
            },
        )
    }

    @Test
    fun correctOptionNotInOptionsRejected() {
        val errors = validatePack(
            PackFixtures.setQuestionCorrectOptions("ha.q.ch01.001", listOf("z")),
        )
        assertTrue(
            errors.any {
                it is ContentValidationError.CorrectOptionNotInOptions &&
                    it.questionId == "ha.q.ch01.001" &&
                    it.optionId == "z"
            },
        )
    }

    @Test
    fun singleChoiceRequiresExactlyOneCorrectOption() {
        val errors = validatePack(
            PackFixtures.setQuestionCorrectOptions("ha.q.ch01.001", listOf("a", "b")),
        )
        assertTrue(
            errors.any {
                it is ContentValidationError.InvalidCorrectOptionCount &&
                    it.questionId == "ha.q.ch01.001" &&
                    it.expected == 1 &&
                    it.actual == 2
            },
        )
    }

    @Test
    fun unreviewedQuestionRejected() {
        val errors = validatePack(
            PackFixtures.setQuestionReviewStatus("ha.q.ch01.002", "draft"),
        )
        assertEquals(
            listOf(
                ContentValidationError.UnreviewedQuestion(
                    questionId = "ha.q.ch01.002",
                    reviewStatus = "draft",
                ),
            ),
            errors,
        )
    }

    @Test
    fun missingIntegrityRejected() {
        val errors = validatePack { root ->
            kotlinx.serialization.json.JsonObject(root.toMutableMap().apply { remove("integrity") })
        }
        assertTrue(errors.contains(ContentValidationError.MissingIntegrity))
    }

    // ---- P4-01: chapter test rules (Content Package V1.1) ----

    @Test
    fun v11ValidPackPasses() {
        val dto = PackFixtures.dtoOf(PackFixtures.v11Raw)
        assertEquals(emptyList<ContentValidationError>(), validator.validate(dto))
    }

    @Test
    fun v10PackWithoutChapterTestStillPasses() {
        // A pure V1.0 package (no chapterTestQuestionIds) must stay valid.
        assertEquals(emptyList<ContentValidationError>(), validator.validate(PackFixtures.sampleDto))
    }

    @Test
    fun brokenChapterTestRefRejected() {
        val errors = validatePackV11(
            PackFixtures.setChapterTestQuestionIds(
                listOf("ha.qt.ch01.001", "ha.qt.does-not-exist") + PackFixtures.v11ChapterTestIds.drop(2),
            ),
        )
        assertTrue(
            errors.any {
                it is ContentValidationError.BrokenChapterTestRef &&
                    it.chapterId == "ha.ch01" &&
                    it.questionId == "ha.qt.does-not-exist"
            },
        )
    }

    @Test
    fun duplicateChapterTestRefRejected() {
        val ids = PackFixtures.v11ChapterTestIds
        val errors = validatePackV11(
            PackFixtures.setChapterTestQuestionIds(listOf(ids[0], ids[0]) + ids.drop(1)),
        )
        assertTrue(
            errors.any {
                it is ContentValidationError.DuplicateChapterTestRef &&
                    it.chapterId == "ha.ch01" &&
                    it.questionId == ids[0]
            },
        )
    }

    @Test
    fun unreviewedChapterTestQuestionRejected() {
        val errors = validatePackV11(
            PackFixtures.setQuestionReviewStatus("ha.qt.ch01.002", "draft"),
        )
        assertTrue(
            errors.any {
                it is ContentValidationError.UnreviewedChapterTestQuestion &&
                    it.questionId == "ha.qt.ch01.002" &&
                    it.reviewStatus == "draft"
            },
        )
    }

    @Test
    fun chapterTestTooFewKnowledgePointsRejected() {
        // Remove one KP from ha.qt.ch01.001 (leaves 1) — needs a question-level
        // mutation on the V1.1 pack.
        val errors = validatePackV11 { root ->
            val questions = root["questions"]!! as JsonArray
            val newQuestions = JsonArray(
                questions.map { question ->
                    val q = question as JsonObject
                    if (q["id"] == JsonPrimitive("ha.qt.ch01.001")) {
                        JsonObject(
                            q.toMutableMap().apply {
                                put(
                                    "knowledgePointIds",
                                    JsonArray(listOf(JsonPrimitive("ha.ch01.s01.kp01"))),
                                )
                            },
                        )
                    } else {
                        question
                    }
                },
            )
            JsonObject(root.toMutableMap().apply { put("questions", newQuestions) })
        }
        assertTrue(
            errors.any {
                it is ContentValidationError.ChapterTestTooFewKnowledgePoints &&
                    it.questionId == "ha.qt.ch01.001" &&
                    it.knowledgePointCount == 1
            },
        )
    }

    @Test
    fun chapterTestCrossChapterKnowledgePointRejected() {
        val errors = validatePackV11 { root ->
            val questions = root["questions"]!! as JsonArray
            val newQuestions = JsonArray(
                questions.map { question ->
                    val q = question as JsonObject
                    if (q["id"] == JsonPrimitive("ha.qt.ch01.001")) {
                        JsonObject(
                            q.toMutableMap().apply {
                                put(
                                    "knowledgePointIds",
                                    JsonArray(
                                        listOf(
                                            JsonPrimitive("ha.ch01.s01.kp01"),
                                            JsonPrimitive("ha.ch99.s99.kp99"),
                                        ),
                                    ),
                                )
                            },
                        )
                    } else {
                        question
                    }
                },
            )
            JsonObject(root.toMutableMap().apply { put("questions", newQuestions) })
        }
        assertTrue(
            errors.any {
                it is ContentValidationError.ChapterTestCrossChapterKnowledgePoint &&
                    it.questionId == "ha.qt.ch01.001" &&
                    it.knowledgePointId == "ha.ch99.s99.kp99"
            },
        )
    }

    @Test
    fun chapterTestCoverageMissingRejected() {
        // Drop one of the 8 KPs from every test question that covers it.
        val errors = validatePackV11 { root ->
            val questions = root["questions"]!! as JsonArray
            val newQuestions = JsonArray(
                questions.map { question ->
                    val q = question as JsonObject
                    val original = q["knowledgePointIds"]!! as JsonArray
                    val kps = original.filterNot { it == JsonPrimitive("ha.ch01.s01.kp01") }
                    if (kps.size != original.size) {
                        JsonObject(
                            q.toMutableMap().apply {
                                put("knowledgePointIds", JsonArray(kps))
                            },
                        )
                    } else {
                        question
                    }
                },
            )
            JsonObject(root.toMutableMap().apply { put("questions", newQuestions) })
        }
        assertTrue(
            errors.any {
                it is ContentValidationError.ChapterTestCoverageMissing &&
                    it.chapterId == "ha.ch01" &&
                    it.missingKnowledgePointIds == listOf("ha.ch01.s01.kp01")
            },
        )
    }

    @Test
    fun chapterTestOverlapsCheckpointRejected() {
        // Put a chapter test question into the first card's checkpoint list.
        val errors = validatePackV11(
            PackFixtures.setFirstCardCheckpoints(listOf("ha.qt.ch01.001")),
        )
        assertTrue(
            errors.any {
                it is ContentValidationError.ChapterTestOverlapsCheckpoint &&
                    it.chapterId == "ha.ch01" &&
                    it.questionId == "ha.qt.ch01.001"
            },
        )
    }

    // ---- helpers ----

    private fun validatePackV11(transform: (kotlinx.serialization.json.JsonObject) -> kotlinx.serialization.json.JsonObject): List<ContentValidationError> =
        validator.validate(PackFixtures.dtoOf(PackFixtures.mutatedRawV11(transform)))
}
