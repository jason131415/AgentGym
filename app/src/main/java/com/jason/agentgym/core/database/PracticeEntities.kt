package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Practice (P1-04) user-owned tables.
 *
 * ARCHITECTURE CONTRACT — same rule as P1-03 user data:
 *  - `practice_session` and `user_answer` are the USER's own historical data.
 *    They hold NO ForeignKey to any content table (question / knowledge_point /
 *    content_package / …), so a course content update or question deletion can
 *    never cascade-delete answer history (see docs/practice.md).
 *  - They reference stable logical ids only: `knowledgePointId`, `questionId`.
 *  - All time fields are Long epochMillis.
 *
 * Snapshot semantics (see docs/practice.md §UserAnswer Snapshot):
 *  - `practice_session.questionIdsJson` freezes the question ORDER at session
 *    creation — Compose recomposition / Activity recreate / App restart can never
 *    regenerate a different set or order.
 *  - `user_answer` stores `selectedOptionIdsJson` / `correctOptionIdsJson` /
 *    `questionVersion` / `contentVersion` as a HISTORICAL SNAPSHOT: if Question
 *    content later changes or the question is deleted, the answer still explains
 *    what the user faced at answer time.
 */
@Entity(
    tableName = "practice_session",
    indices = [Index(value = ["knowledgePointId"], name = "idx_practice_session_kp")],
)
data class PracticeSessionEntity(
    /** Random UUID is allowed: a session is user-event data, not a stable content id. */
    @PrimaryKey val id: String,
    /**
     * CHECKPOINT (随堂练习) or REVIEW (错题复习) — see docs/review.md.
     * P2-01: mode = CHECKPOINT -> reviewScheduleId = null;
     *         mode = REVIEW    -> reviewScheduleId = the ReviewSchedule.id.
     */
    val mode: String,
    /** Stable logical reference — NO FK, protected from content replacement. */
    val knowledgePointId: String?,
    val cardId: String?,
    /** Content version the session was created under (snapshot). */
    val contentVersion: String,
    /** JSON array of question ids, frozen at session creation. */
    val questionIdsJson: String,
    /** 0-based index of the next unanswered question. */
    val currentQuestionIndex: Int,
    /** IN_PROGRESS | COMPLETED. */
    val status: String,
    val startedAt: Long,
    val completedAt: Long?,
    val updatedAt: Long,
    /**
     * P2-01 (DB v5): set ONLY when mode = REVIEW — the stable
     * ReviewSchedule.id (`review:{knowledgePointId}:{questionId}`) this review
     * session belongs to. Always null for CHECKPOINT sessions.
     */
    val reviewScheduleId: String?,
    /** KNOWLEDGE_POINT | REVIEW | RANDOM_COURSE. */
    val sessionKind: String = if (mode == "REVIEW") "REVIEW" else "KNOWLEDGE_POINT",
    /** Index-aligned owner snapshot; [] only for migrated v7 sessions. */
    val questionKnowledgePointIdsJson: String = "[]",
    @androidx.room3.ColumnInfo(defaultValue = "'[]'")
    val questionSnapshotsJson: String = "[]",
)

@Entity(
    tableName = "user_answer",
    indices = [
        // Hard dedupe: one answer per (sessionId, questionId). Repository +
        // DB both defend against double submission.
        Index(
            value = ["sessionId", "questionId"],
            unique = true,
            name = "index_user_answer_sessionId_questionId",
        ),
        Index(value = ["knowledgePointId"], name = "idx_user_answer_kp"),
    ],
)
data class UserAnswerEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    /** Stable logical reference — NO FK to question (content may be replaced). */
    val questionId: String,
    val knowledgePointId: String,
    /** Question.version at answer time (historical snapshot). */
    val questionVersion: Int?,
    /** Content version the user was practicing under (historical snapshot). */
    val contentVersion: String,
    /** JSON array of selected option ids, sorted (historical snapshot). */
    val selectedOptionIdsJson: String,
    /** JSON array of correct option ids, sorted (historical snapshot). */
    val correctOptionIdsJson: String,
    val isCorrect: Boolean,
    val answeredAt: Long,
    @androidx.room3.ColumnInfo(defaultValue = "''")
    val assessmentKey: String = questionId,
    val questionSnapshotJson: String? = null,
    @androidx.room3.ColumnInfo(defaultValue = "'UNAVAILABLE'")
    val snapshotProvenance: String = "UNAVAILABLE",
)
