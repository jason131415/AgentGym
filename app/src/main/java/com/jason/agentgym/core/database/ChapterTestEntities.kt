package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Chapter Test (P4-01) user-owned tables.
 *
 * ARCHITECTURE CONTRACT — same rule as P1-03 / P1-04 / P2-01 user data:
 *  - `chapter_test_attempt` and `chapter_test_answer` are the USER's own
 *    historical data. They hold NO ForeignKey to any content table (chapter /
 *    question / content_package / …), so a course content update, question
 *    deletion or content version change can NEVER cascade-delete chapter test
 *    history (see P4-01 §10 / §13 / §19).
 *  - They reference stable logical ids only: `chapterId`, `questionId`.
 *  - All time fields are Long epochMillis.
 *
 * Snapshot semantics (P4-01 §10): the attempt freezes the FULL question set at
 * creation time in `questionSnapshotsJson` — even if questions are later updated,
 * deleted or the content version changes, the historical result stays complete
 * and explainable. `questionIdsJson` is kept for ordering / diagnostics only;
 * rendering authority is `questionSnapshotsJson`.
 *
 * Isolation (P4-01 §20): chapter test history is written ONLY to these two
 * tables. Chapter Test never writes user_answer, never creates / resets
 * ReviewSchedule, never changes Mastery / Reading Progress / StudySession /
 * CHECKPOINT accuracy.
 */
@Entity(
    tableName = "chapter_test_attempt",
    indices = [
        // One IN_PROGRESS attempt per chapter at any time (query target).
        Index(value = ["chapterId", "status"], name = "idx_chapter_test_attempt_chapter_status"),
    ],
)
data class ChapterTestAttemptEntity(
    /** Random UUID is allowed: an attempt is user-event data, not a stable content id. */
    @PrimaryKey val id: String,
    /** Stable logical reference — NO FK to chapter (content may be replaced). */
    val chapterId: String,
    /** Chapter title at attempt creation (historical snapshot). */
    val chapterTitleSnapshot: String,
    /** Content version the attempt was started under (historical snapshot). */
    val contentVersion: String,
    /** JSON array of question ids, frozen at creation (ordering / diagnostics). */
    val questionIdsJson: String,
    /**
     * JSON array of full [ChapterTestQuestionSnapshot]s, frozen at creation.
     * THE rendering authority for any history view (P4-01 §10).
     */
    val questionSnapshotsJson: String,
    /** 0-based index of the next unanswered question. */
    val currentQuestionIndex: Int,
    /** IN_PROGRESS | COMPLETED | ABANDONED. */
    val status: String,
    val totalQuestions: Int,
    /** Number of correct answers at completion (0 while in progress). */
    val correctCount: Int,
    /** `(correctCount * 100 + totalQuestions / 2) / totalQuestions`; null while in progress. */
    val scorePercent: Int?,
    /** scorePercent >= 80; null while in progress. */
    val passed: Boolean?,
    val startedAt: Long,
    val completedAt: Long?,
    val updatedAt: Long,
)

@Entity(
    tableName = "chapter_test_answer",
    indices = [
        // Hard dedupe: one answer per (attemptId, questionId). Repository + DB
        // both defend against double submission (P4-01 §17).
        Index(
            value = ["attemptId", "questionId"],
            unique = true,
            name = "index_chapter_test_answer_attemptId_questionId",
        ),
        Index(value = ["attemptId"], name = "idx_chapter_test_answer_attempt"),
    ],
)
data class ChapterTestAnswerEntity(
    @PrimaryKey val id: String,
    /**
     * Stable logical reference — NO ForeignKey (user tables never reference each
     * other at the DB level; the repository deletes answers with the attempt and
     * enforces integrity by application logic).
     */
    val attemptId: String,
    /** Stable logical reference — NO FK to question (content may be replaced). */
    val questionId: String,
    /** JSON array of the question's related knowledge point ids (snapshot). */
    val relatedKnowledgePointIdsJson: String,
    /** JSON array of selected option ids, sorted (historical snapshot). */
    val selectedOptionIdsJson: String,
    /** JSON array of correct option ids, sorted (historical snapshot). */
    val correctOptionIdsJson: String,
    val isCorrect: Boolean,
    val answeredAt: Long,
)
