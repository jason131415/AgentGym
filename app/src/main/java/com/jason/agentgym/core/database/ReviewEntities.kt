package com.jason.agentgym.core.database

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Review scheduling (P2-01) user-owned table.
 *
 * ARCHITECTURE CONTRACT — same rule as P1-03 / P1-04 user data:
 *  - `review_schedule` is the USER's own review state. It holds NO ForeignKey to
 *    any content table (question / knowledge_point / content_package / …), so a
 *    course content update or question deletion can NEVER cascade-delete review
 *    state, and a deleted question leaves its schedule in place (docs/review.md
 *    §Question 删除保护).
 *  - It references stable logical ids only: `knowledgePointId`, `questionId`.
 *  - All time fields are Long epochMillis.
 *
 * Identity & dedup:
 *  - `id` is STABLE: `review:{knowledgePointId}:{assessmentKey}` (see
 *    [com.jason.agentgym.domain.review.ReviewScheduler.scheduleId]). A wrong
 *    answer in a normal practice never creates a second row for the same
 *    knowledge point + question.
 *  - The UNIQUE(knowledgePointId, assessmentKey) index is the database-level second
 *    guard — repository + DB both enforce one schedule per (KP, lineage).
 *
 * Fixed deterministic algorithm (P2-01, no SM-2 / FSRS / custom):
 *  - intervals are fixed 1 -> 3 -> 7 -> 30 days ([REVIEW_INTERVAL_DAYS]);
 *  - stage 0..3 map to the NEXT interval (stage 0 -> +1d … stage 3 -> +30d);
 *  - a REVIEW answer advances stage; a wrong REVIEW answer resets to stage 0.
 */
@Entity(
    tableName = "review_schedule",
    indices = [
        // One schedule per (knowledgePointId, assessmentKey) — hard dedup.
        Index(
            value = ["knowledgePointId", "assessmentKey"],
            unique = true,
            name = "index_review_schedule_kp_lineage",
        ),
        // Active-schedule listing by due time (due / upcoming split, ASC).
        Index(value = ["status", "nextDueAt"], name = "idx_review_schedule_status_due"),
    ],
)
data class ReviewScheduleEntity(
    /**
     * STABLE business id: `review:{knowledgePointId}:{assessmentKey}`.
     * Never a random UUID — the same knowledge point + lineage must always map
     * to the same schedule row.
     */
    @PrimaryKey val id: String,
    /** Stable logical reference — NO FK to knowledge_point. */
    val knowledgePointId: String,
    /** Stable logical reference — NO FK to question (content may be replaced). */
    val questionId: String,
    /** ACTIVE | COMPLETED. COMPLETED = one full 1/3/7/30 cycle done. */
    val status: String,
    /**
     * 0 -> next review in 1 day; 1 -> 3 days; 2 -> 7 days; 3 -> 30 days.
     * After stage 3 + correct REVIEW answer the schedule becomes COMPLETED.
     */
    val stage: Int,
    /** Epoch millis of the next due review; null when COMPLETED. */
    val nextDueAt: Long?,
    /** Epoch millis when the schedule row was first created. */
    val firstScheduledAt: Long,
    /** Epoch millis of the LAST REVIEW answer (not normal practice). */
    val lastReviewedAt: Long?,
    /** Epoch millis when the 1/3/7/30 cycle was completed; null while active. */
    val completedAt: Long?,
    /**
     * Count of REVIEW-mode submissions ONLY. A CHECKPOINT wrong answer that
     * creates / resets the schedule never increments this.
     */
    val reviewCount: Int,
    /** id of the last REVIEW-mode UserAnswer (full snapshot preserved there). */
    val lastReviewAnswerId: String?,
    /** Epoch millis of the last schedule-state change. */
    val updatedAt: Long,
    @androidx.room3.ColumnInfo(defaultValue = "''")
    val assessmentKey: String = questionId,
)
